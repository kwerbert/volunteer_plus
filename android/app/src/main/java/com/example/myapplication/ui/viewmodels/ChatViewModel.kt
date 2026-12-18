package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.api.ChatApi
import com.example.myapplication.data.api.ChatResponse
import com.example.myapplication.data.api.MessageCreateRequest
import com.example.myapplication.data.api.MessageResponse
import com.example.myapplication.data.repository.EventRepository
import com.example.myapplication.data.repository.OrganizationRepository
import com.example.myapplication.network.WebSocketManager
import com.example.myapplication.util.DateUtils
import com.example.myapplication.util.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.inject.Inject

data class ChatItem(
    val id: Long = 0L,
    val title: String = "",
    val lastMessage: String = "Нет сообщений",
    val time: String = "",
    val unreadCount: Int = 0,
    val chatType: String = "",
    val organizationId: Long? = null,
    val eventId: Long? = null
)

data class ChatMessage(
    val id: Long = 0L,
    val text: String = "",
    val isMine: Boolean = false,
    val time: String = "",
    val senderId: Long = 0L
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chatApi: ChatApi,
    private val organizationRepository: OrganizationRepository,
    private val eventRepository: EventRepository,
    private val session: SessionManager,
    private val webSocketManager: WebSocketManager
) : ViewModel() {

    private val _rawChats = MutableStateFlow<List<ChatResponse>>(emptyList())
    private val _eventTitles = MutableStateFlow<Map<Long, String>>(emptyMap())
    private val requestedEventIds = mutableSetOf<Long>()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** «Актуальные» = все чаты. Titles пересчитываются, когда доезжают орги/ивенты. */
    val activeChats: StateFlow<List<ChatItem>> = combine(
        _rawChats,
        organizationRepository.organizations,
        _eventTitles
    ) { chats, orgs, titles ->
        chats.map { it.toItem(orgs, titles) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** «Прошедшие» — пусто, заглушку рисует ChatListScreen. */
    val pastChats: StateFlow<List<ChatItem>> = MutableStateFlow(emptyList())

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isLoadingMessages = MutableStateFlow(false)
    val isLoadingMessages: StateFlow<Boolean> = _isLoadingMessages.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _toasts = MutableSharedFlow<String>()
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    private var messagesChatId: Long? = null

    private var wsJob: Job? = null
    private var wsChatId: Long? = null

    init { loadChats() }

    fun loadChats() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            // Имена организаций для title — подтянем, если репозиторий ещё пуст
            if (organizationRepository.organizations.value.isEmpty()) {
                launch { organizationRepository.refresh() }
            }
            runCatching {
                val response = chatApi.getChats()
                if (!response.isSuccessful) {
                    throw Exception(parseError(response.errorBody()?.string(), response.code()))
                }
                response.body() ?: throw Exception("Пустой ответ сервера")
            }.onSuccess { list ->
                _rawChats.value = list.chats
                loadEventTitles(list.chats)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                val message = e.message ?: "Неизвестная ошибка"
                _error.value = message
                _toasts.emit(message)
            }
            _isLoading.value = false
        }
    }

    /** POST идемпотентен. Возвращает ChatItem с title=orgName сразу, null при ошибке (тост уже отправлен). */
    suspend fun openOrganizerChat(orgId: Long, orgName: String): ChatItem? {
        return runCatching {
            val response = chatApi.createOrganizerChat(orgId)
            if (!response.isSuccessful) {
                throw Exception(parseError(response.errorBody()?.string(), response.code()))
            }
            val chat = response.body() ?: throw Exception("Пустой ответ сервера")
            _rawChats.update { current ->
                if (current.any { it.id == chat.id }) {
                    current.map { if (it.id == chat.id) chat else it }
                } else {
                    listOf(chat) + current
                }
            }
            chat.toItem(organizationRepository.organizations.value, _eventTitles.value)
                .copy(title = orgName.ifBlank { "Организация #$orgId" })
        }.onFailure { e ->
            if (e is CancellationException) throw e
            _toasts.emit(e.message ?: "Неизвестная ошибка")
        }.getOrNull()
    }

    /** suspend — вызывается из LaunchedEffect(chatId): первая загрузка и поллинг-страховка. */
    suspend fun loadMessages(chatId: Long, silent: Boolean = false) {
        if (messagesChatId != chatId) {
            messagesChatId = chatId
            _messages.value = emptyList()
        }
        if (!silent) _isLoadingMessages.value = true
        runCatching {
            val response = chatApi.getMessages(chatId)
            if (!response.isSuccessful) {
                throw Exception(parseError(response.errorBody()?.string(), response.code()))
            }
            response.body() ?: throw Exception("Пустой ответ сервера")
        }.onSuccess { wrapper ->
            if (messagesChatId == chatId) mergeMessages(chatId, wrapper.messages)
        }.onFailure { e ->
            if (e is CancellationException) throw e
            if (!silent) _toasts.emit(e.message ?: "Неизвестная ошибка")
        }
        if (!silent) _isLoadingMessages.value = false
    }

    fun sendMessage(chatId: Long, text: String, onSuccess: () -> Unit = {}) {
        val content = text.trim()
        if (content.isEmpty() || _isSending.value) return
        viewModelScope.launch {
            _isSending.value = true
            runCatching {
                val response = chatApi.sendMessage(chatId, MessageCreateRequest(content = content))
                if (!response.isSuccessful) {
                    throw Exception(parseError(response.errorBody()?.string(), response.code()))
                }
                response.body() ?: throw Exception("Пустой ответ сервера")
            }.onSuccess { message ->
                mergeMessages(chatId, listOf(message))
                _rawChats.update { chats ->
                    chats.map { chat ->
                        if (chat.id == chatId) {
                            chat.copy(
                                lastMessage = message.content,
                                updatedAt = message.createdAt ?: chat.updatedAt
                            )
                        } else chat
                    }
                }
                onSuccess()
            }.onFailure { e ->
                if (e is CancellationException) throw e
                _toasts.emit(e.message ?: "Неизвестная ошибка")
            }
            _isSending.value = false
        }
    }

    /** Fire-and-forget: ошибки не мешают переписке. */
    fun markAllRead(chatId: Long) {
        viewModelScope.launch {
            runCatching { chatApi.readAll(chatId) }.onSuccess { response ->
                if (response.isSuccessful) {
                    _rawChats.update { chats ->
                        chats.map { if (it.id == chatId) it.copy(unreadCount = 0) else it }
                    }
                }
            }
        }
    }

    /** WS: вызывается из ChatDetailScreen при входе в чат, токен — session.accessToken. */
    fun connectWebSocket(chatId: Long) {
        val token = session.accessToken
        // Без токена WS не подключаем (close 1008) — доставку страхует поллинг
        if (token.isNullOrBlank()) return
        if (wsChatId == chatId && wsJob?.isActive == true) return
        wsJob?.cancel()
        wsChatId = chatId
        wsJob = viewModelScope.launch {
            webSocketManager.incomingMessages.collect { payload ->
                if (payload.chatId == chatId && messagesChatId == chatId) {
                    // Тот же путь, что и у поллинга: дедуп по id + сортировка по id ↑
                    mergeMessages(chatId, listOf(payload.toMessageResponse()))
                    _rawChats.update { chats ->
                        chats.map { chat ->
                            if (chat.id == chatId) {
                                chat.copy(
                                    lastMessage = payload.content,
                                    updatedAt = payload.createdAt ?: chat.updatedAt
                                )
                            } else chat
                        }
                    }
                    // Чат открыт — входящее от других сразу помечаем прочитанным
                    if (payload.senderId != session.getCurrentUserId()) {
                        markAllRead(chatId)
                    }
                }
            }
        }
        webSocketManager.connect(chatId, token)
    }

    /** Дисконнект при выходе из чата (DisposableEffect.onDispose). */
    fun disconnectWebSocket() {
        wsJob?.cancel()
        wsJob = null
        wsChatId = null
        webSocketManager.disconnect()
    }

    override fun onCleared() {
        webSocketManager.disconnect()
        super.onCleared()
    }

    /** Дедуп по id (свежая версия побеждает), сортировка по id ↑. */
    private fun mergeMessages(chatId: Long, incoming: List<MessageResponse>) {
        val myId = session.getCurrentUserId()
        val mapped = incoming
            .filter { it.chatId == chatId }
            .map { msg ->
                ChatMessage(
                    id = msg.id,
                    text = msg.content.ifBlank { if (msg.attachmentUrl != null) "📎 Вложение" else "" },
                    isMine = msg.senderId == myId,
                    time = DateUtils.pretty(msg.createdAt),
                    senderId = msg.senderId
                )
            }
        if (mapped.isEmpty()) return
        _messages.value = (_messages.value + mapped)
            .associateBy { it.id }
            .values
            .sortedBy { it.id }
    }

    private fun WebSocketManager.MessagePayload.toMessageResponse(): MessageResponse = MessageResponse(
        id = id,
        chatId = chatId,
        senderId = senderId,
        content = content,
        messageType = messageType,
        attachmentUrl = attachmentUrl,
        isRead = isRead,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    /** GET /events/{id} по уникальным event_id, кэш в VM. */
    private fun loadEventTitles(chats: List<ChatResponse>) {
        chats.asSequence()
            .filter { it.chatType == "event" }
            .mapNotNull { it.eventId }
            .distinct()
            .forEach { eventId ->
                if (requestedEventIds.add(eventId)) {
                    viewModelScope.launch {
                        eventRepository.getDetail(eventId)
                            .onSuccess { event ->
                                _eventTitles.update { it + (eventId to event.title) }
                            }
                            .onFailure { requestedEventIds.remove(eventId) } // разрешить повтор при след. загрузке
                    }
                }
            }
    }

    private fun ChatResponse.toItem(
        orgs: List<OrganizationItem>,
        eventTitles: Map<Long, String>
    ): ChatItem {
        val resolvedTitle = when (chatType) {
            "organizer" -> organizationId?.let { oid ->
                orgs.find { it.id == oid }?.name ?: "Организация #$oid"
            }
            "event" -> eventId?.let { eid ->
                eventTitles[eid] ?: "Мероприятие #$eid"
            }
            else -> null
        } ?: title ?: "Чат #$id"

        return ChatItem(
            id = id,
            title = resolvedTitle,
            lastMessage = lastMessage ?: "Нет сообщений",
            time = DateUtils.pretty(updatedAt),
            unreadCount = unreadCount,
            chatType = chatType,
            organizationId = organizationId,
            eventId = eventId
        )
    }

    private fun parseError(errorBody: String?, code: Int): String {
        if (errorBody.isNullOrBlank()) return "Ошибка сервера: $code"
        return try {
            val detail = JSONObject(errorBody).opt("detail")
            if (detail is String && detail.isNotBlank()) detail else "Ошибка сервера: $code"
        } catch (e: Exception) {
            "Ошибка сервера: $code"
        }
    }
}