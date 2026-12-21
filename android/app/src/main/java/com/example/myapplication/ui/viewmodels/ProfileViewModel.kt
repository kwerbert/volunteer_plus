package com.example.myapplication.ui.viewmodels

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.api.AnalyticsApi
import com.example.myapplication.data.api.EventCreate
import com.example.myapplication.data.api.EventRoleCreate
import com.example.myapplication.data.api.EventUpdate
import com.example.myapplication.data.api.OrganizationResponse
import com.example.myapplication.data.api.UserApi
import com.example.myapplication.data.api.UserUpdateRequest
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.repository.EventRepository
import com.example.myapplication.data.repository.OrganizationRepository
import com.example.myapplication.data.repository.RegistrationStore
import com.example.myapplication.util.DateUtils
import com.example.myapplication.util.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.inject.Inject

enum class UserRole { VOLUNTEER, ORGANIZER, ADMIN }

/** Единый источник правды о под-экранах организатора: шапку рисует только MainAppScreen. */
sealed interface OrganizerRoute {
    object List : OrganizerRoute
    data class Details(val event: EventItem) : OrganizerRoute
    data class Edit(val event: EventItem) : OrganizerRoute
    object Create : OrganizerRoute
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val registrationStore: RegistrationStore,
    private val eventRepository: EventRepository,
    private val organizationRepository: OrganizationRepository,
    private val userApi: UserApi,
    private val analyticsApi: AnalyticsApi,
    private val session: SessionManager,
    @ApplicationContext context: Context
) : ViewModel() {

    private val prefs = context.getSharedPreferences("profile_extras", Context.MODE_PRIVATE)
    private fun k(base: String) = "u${session.getCurrentUserId()}_$base"

    val userName = MutableStateFlow("")
    val userEmail = MutableStateFlow("")
    val totalHours = MutableStateFlow("0")
    val birthYear = MutableStateFlow("")
    val profession = MutableStateFlow("")
    val skills = MutableStateFlow("")
    val comments = MutableStateFlow("")
    val currentRole = MutableStateFlow(UserRole.VOLUNTEER)

    /** Режим, выбранный вручную; фоновые обновления профиля его не сбрасывают. */
    private var manualRole: UserRole? = null
    val isAdmin = MutableStateFlow(false)

    val organizerRoute = MutableStateFlow<OrganizerRoute>(OrganizerRoute.List)
    val isOrgFormOpen = MutableStateFlow(false)
    val isEditProfileOpen = MutableStateFlow(false)

    private val _profileRefreshing = MutableStateFlow(false)
    val profileRefreshing: StateFlow<Boolean> = _profileRefreshing.asStateFlow()

    private val _organizerRefreshing = MutableStateFlow(false)
    val organizerRefreshing: StateFlow<Boolean> = _organizerRefreshing.asStateFlow()

    val organizationsCount: StateFlow<Int> = organizationRepository.subscriptionIds
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val myOrganization: StateFlow<OrganizationResponse?> = organizationRepository.myOrganization
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), organizationRepository.myOrganization.value)

    val myOrganizationName: StateFlow<String> = organizationRepository.myOrganization
        .map { it?.name.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), organizationRepository.myOrganization.value?.name.orEmpty())

    val myOrganizationDesc: StateFlow<String> = organizationRepository.myOrganization
        .map { it?.description.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), organizationRepository.myOrganization.value?.description.orEmpty())

    private val _organizerUpcoming = MutableStateFlow<List<EventItem>>(emptyList())
    val organizerUpcoming: StateFlow<List<EventItem>> = _organizerUpcoming.asStateFlow()

    private val _organizerPast = MutableStateFlow<List<EventItem>>(emptyList())
    val organizerPast: StateFlow<List<EventItem>> = _organizerPast.asStateFlow()

    private val _organizerEventsLoading = MutableStateFlow(false)
    val organizerEventsLoading: StateFlow<Boolean> = _organizerEventsLoading.asStateFlow()

    val registeredEvents: StateFlow<List<EventItem>> = registrationStore.registeredEventsFlow
        .map { events -> events.filter { !DateUtils.isPast(it.startTime) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pastEvents: StateFlow<List<EventItem>> = registrationStore.registeredEventsFlow
        .map { events -> events.filter { DateUtils.isPast(it.startTime) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mySubscriptions: StateFlow<List<OrganizationItem>> = organizationRepository.organizations
        .map { orgs -> orgs.filter { it.isSubscribed } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _toasts = MutableSharedFlow<String>()
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    val canBeOrganizer = MutableStateFlow(false)

    init {
        birthYear.value = prefs.getString(k(KEY_BIRTH_YEAR), "").orEmpty()
        profession.value = prefs.getString(k(KEY_PROFESSION), "").orEmpty()
        skills.value = prefs.getString(k(KEY_SKILLS), "").orEmpty()
        comments.value = prefs.getString(k(KEY_COMMENTS), "").orEmpty()

        viewModelScope.launch {
            eventRepository.toasts.collect { _toasts.emit(it) }
        }

        reloadAll()

        viewModelScope.launch {
            session.isLoggedInFlow.drop(1).collect { loggedIn ->
                if (loggedIn) {
                    resetSessionState()
                    reloadAll()
                }
            }
        }
    }

    private fun reloadAll() = refreshProfile(showIndicator = false)

    /** Полное обновление профиля: возврат на вкладку и pull-to-refresh. */
    fun refreshProfile(showIndicator: Boolean = true) {
        viewModelScope.launch {
            _profileRefreshing.value = showIndicator
            loadProfile()
            loadHours()
            organizationRepository.refresh()
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
            organizationRepository.loadMyOrganization()
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
            loadOrganizerEvents(silent = showIndicator)
            _profileRefreshing.value = false
        }
    }

    private fun resetSessionState() {
        userName.value = ""
        userEmail.value = ""
        totalHours.value = "0"
        canBeOrganizer.value = false
        currentRole.value = UserRole.VOLUNTEER
        manualRole = null
        organizerRoute.value = OrganizerRoute.List
        isOrgFormOpen.value = false
        isEditProfileOpen.value = false
        _organizerUpcoming.value = emptyList()
        _organizerPast.value = emptyList()
        birthYear.value = prefs.getString(k(KEY_BIRTH_YEAR), "").orEmpty()
        profession.value = prefs.getString(k(KEY_PROFESSION), "").orEmpty()
        skills.value = prefs.getString(k(KEY_SKILLS), "").orEmpty()
        comments.value = prefs.getString(k(KEY_COMMENTS), "").orEmpty()
    }

    private suspend fun loadProfile() {
        runCatching {
            val response = userApi.getMe()
            if (response.isSuccessful) {
                val user = response.body() ?: throw Exception("Пустой ответ сервера")
                userName.value = user.fullName ?: "Без имени"
                userEmail.value = user.email
                val backendRole = when (user.role.lowercase()) {
                    "organizer" -> UserRole.ORGANIZER
                    "admin" -> UserRole.ADMIN
                    else -> UserRole.VOLUNTEER
                }
                canBeOrganizer.value = backendRole == UserRole.ORGANIZER
                currentRole.value = manualRole ?: backendRole
                isAdmin.value = user.isAdmin
            } else {
                throw Exception(parseError(response.errorBody()?.string(), response.code()))
            }
        }.onFailure { Log.w(TAG, "Не удалось загрузить профиль", it) }
    }

    private suspend fun loadHours() {
        val userId = session.getCurrentUserId()
        if (userId == 0L) {
            Log.w(TAG, "Нет user_id в сессии — статистика не загружена")
            return
        }
        runCatching {
            val response = analyticsApi.getUserStats(userId)
            if (response.isSuccessful) {
                val stats = response.body() ?: throw Exception("Пустой ответ сервера")
                totalHours.value = formatHours(stats.totalHours)
            } else {
                throw Exception(parseError(response.errorBody()?.string(), response.code()))
            }
        }.onFailure { Log.w(TAG, "Не удалось загрузить статистику", it) }
    }

    private val _organizerSearch = MutableStateFlow("")
    val organizerSearch: StateFlow<String> = _organizerSearch.asStateFlow()

    fun onOrganizerSearchChange(q: String) { _organizerSearch.value = q }

    val filteredOrganizerUpcoming: StateFlow<List<EventItem>> =
        combine(_organizerUpcoming, _organizerSearch) { list, q -> list.filterByQuery(q) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredOrganizerPast: StateFlow<List<EventItem>> =
        combine(_organizerPast, _organizerSearch) { list, q -> list.filterByQuery(q) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun List<EventItem>.filterByQuery(q: String): List<EventItem> {
        val s = q.trim().lowercase()
        if (s.isEmpty()) return this
        return filter {
            it.title.lowercase().contains(s) ||
                    (it.descriptionPreview?.lowercase()?.contains(s) == true) ||
                    (it.location?.lowercase()?.contains(s) == true)
        }
    }

    fun loadOrganizerEvents(silent: Boolean = false) {
        val orgId = organizationRepository.myOrganization.value?.id ?: return
        viewModelScope.launch {
            _organizerEventsLoading.value = true
            _organizerRefreshing.value = silent
            kotlinx.coroutines.coroutineScope {
                launch {
                    eventRepository.getOrganizerEvents(orgId, listOf("active"))
                        .onSuccess { _organizerUpcoming.value = it }
                        .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
                }
                launch {
                    eventRepository.getOrganizerEvents(orgId, listOf("completed", "cancelled"))
                        .onSuccess { _organizerPast.value = it }
                        .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
                }
            }
            _organizerEventsLoading.value = false
            _organizerRefreshing.value = false
        }
    }

    fun loadEventDetail(eventId: Long, onSuccess: (EventItem) -> Unit, onFailure: () -> Unit = {}) {
        viewModelScope.launch {
            eventRepository.getDetail(eventId)
                .onSuccess(onSuccess)
                .onFailure {
                    _toasts.emit(it.message ?: "Неизвестная ошибка")
                    onFailure()
                }
        }
    }

    fun createEvent(
        title: String,
        description: String,
        location: String,
        maxParticipants: Int,
        hours: Float,
        startIso: String,
        endIso: String?,
        onSuccess: () -> Unit
    ) {
        val orgId = organizationRepository.myOrganization.value?.id
        if (orgId == null) {
            viewModelScope.launch { _toasts.emit("Организация не найдена — сначала создайте её в профиле") }
            return
        }
        viewModelScope.launch {
            eventRepository.createEvent(
                EventCreate(
                    orgId = orgId,
                    title = title,
                    description = description,
                    startDate = startIso,
                    endDate = endIso,
                    location = location.ifBlank { null },
                    maxParticipants = maxParticipants,
                    roles = listOf(EventRoleCreate(name = "Участник", hoursValue = hours))
                )
            ).onSuccess { event ->
                _organizerUpcoming.update { listOf(event) + it }
                _toasts.emit("Мероприятие создано")
                onSuccess()
            }.onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    fun updateEvent(eventId: Long, update: EventUpdate, onSuccess: (EventItem) -> Unit) {
        viewModelScope.launch {
            eventRepository.updateEvent(eventId, update)
                .onSuccess { event ->
                    _organizerUpcoming.update { list -> list.map { if (it.id == event.id) event else it } }
                    _toasts.emit("Изменения сохранены")
                    onSuccess(event)
                }
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    fun cancelEvent(eventId: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            eventRepository.cancelEvent(eventId)
                .onSuccess {
                    val cancelled = _organizerUpcoming.value.find { it.id == eventId }
                        ?.copy(status = "cancelled", isPast = true)
                    _organizerUpcoming.update { list -> list.filterNot { it.id == eventId } }
                    if (cancelled != null) _organizerPast.update { listOf(cancelled) + it }
                    _toasts.emit("Мероприятие отменено")
                    onSuccess()
                }
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    suspend fun saveOrganization(name: String, description: String): Boolean {
        val isCreating = organizationRepository.myOrganization.value == null
        return organizationRepository.updateOrganization(name, description)
            .onSuccess {
                _toasts.emit(if (isCreating) "Организация создана" else "Изменения сохранены")
            }
            .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
            .isSuccess
    }

    fun unsubscribe(orgId: Long) {
        viewModelScope.launch {
            organizationRepository.toggleSubscription(orgId)
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    fun switchRole(role: UserRole) {
        if (role == UserRole.ORGANIZER && !canBeOrganizer.value) return
        manualRole = role
        organizerRoute.value = OrganizerRoute.List
        currentRole.value = role
    }

    fun requestOrganizerRole() {
        viewModelScope.launch {
            _toasts.emit("Здесь будет переход в почтовый клиент для подтверждения владения организацией")
        }
    }

    suspend fun saveProfile(
        newName: String,
        newBirthYear: String,
        newProfession: String,
        newSkills: String,
        newComments: String
    ) {
        runCatching {
            val response = userApi.updateMe(
                UserUpdateRequest(fullName = newName.trim().ifBlank { null })
            )
            if (response.isSuccessful) {
                response.body() ?: throw Exception("Пустой ответ сервера")
            } else {
                throw Exception(parseError(response.errorBody()?.string(), response.code()))
            }
        }.onSuccess { user ->
            userName.value = user.fullName.orEmpty()
            userEmail.value = user.email
            prefs.edit()
                .putString(k(KEY_BIRTH_YEAR), newBirthYear)
                .putString(k(KEY_PROFESSION), newProfession)
                .putString(k(KEY_SKILLS), newSkills)
                .putString(k(KEY_COMMENTS), newComments)
                .apply()
            birthYear.value = newBirthYear
            profession.value = newProfession
            skills.value = newSkills
            comments.value = newComments
            isEditProfileOpen.value = false
            _toasts.emit("Сохранено")
        }.onFailure {
            _toasts.emit(it.message ?: "Неизвестная ошибка")
        }
    }

    fun cancelApplication(eventId: Long) {
        viewModelScope.launch {
            eventRepository.cancel(eventId)
        }
    }

    private fun formatHours(value: Float): String =
        if (value % 1f == 0f) value.toLong().toString() else value.toString()

    private fun parseError(errorBody: String?, code: Int): String {
        if (errorBody.isNullOrBlank()) return "Ошибка сервера: $code"
        return try {
            val detail = JSONObject(errorBody).opt("detail")
            if (detail is String && detail.isNotBlank()) detail else "Ошибка сервера: $code"
        } catch (e: Exception) {
            "Ошибка сервера: $code"
        }
    }

    private companion object {
        const val TAG = "ProfileViewModel"
        const val KEY_BIRTH_YEAR = "birth_year"
        const val KEY_PROFESSION = "profession"
        const val KEY_SKILLS = "skills"
        const val KEY_COMMENTS = "comments"
    }
}