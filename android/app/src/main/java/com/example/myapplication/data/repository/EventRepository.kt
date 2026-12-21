package com.example.myapplication.data.repository

import com.example.myapplication.data.api.EventApi
import com.example.myapplication.data.api.EventCreate
import com.example.myapplication.data.api.EventUpdate
import com.example.myapplication.data.api.RegisterRequest
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.util.SessionManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventRepository @Inject constructor(
    private val api: EventApi,
    private val store: RegistrationStore,
    private val session: SessionManager
) {
    private val _toasts = MutableSharedFlow<String>()
    val toasts = _toasts.asSharedFlow()

    suspend fun getDetail(eventId: Long): Result<EventItem> = runCatching {
        val response = api.getEventDetail(eventId)
        if (response.isSuccessful) {
            val event = response.body() ?: throw Exception("Пустой ответ")
            event.copy(isPast = event.status != "active")
        } else {
            throw Exception(parseError(response.errorBody()?.string(), response.code()))
        }
    }

    /** Список мероприятий организатора. В элементе roles всегда [] — часы/счётчики только из детали. */
    suspend fun getOrganizerEvents(orgId: Long, statuses: List<String>): Result<List<EventItem>> = runCatching {
        val response = api.getEvents(orgIds = listOf(orgId), status = statuses)
        if (response.isSuccessful) {
            (response.body() ?: emptyList()).map { it.copy(isPast = it.status != "active") }
        } else {
            throw Exception(parseError(response.errorBody()?.string(), response.code()))
        }
    }

    suspend fun createEvent(request: EventCreate): Result<EventItem> = runCatching {
        val response = api.createEvent(request)
        if (response.isSuccessful) {
            val event = response.body() ?: throw Exception("Пустой ответ сервера")
            event.copy(isPast = event.status != "active")
        } else {
            throw Exception(parseError(response.errorBody()?.string(), response.code()))
        }
    }

    suspend fun updateEvent(eventId: Long, request: EventUpdate): Result<EventItem> = runCatching {
        val response = api.updateEvent(eventId, request)
        if (response.isSuccessful) {
            val event = response.body() ?: throw Exception("Пустой ответ сервера")
            event.copy(isPast = event.status != "active")
        } else {
            throw Exception(parseError(response.errorBody()?.string(), response.code()))
        }
    }

    /** Мягкая отмена мероприятия. */
    suspend fun cancelEvent(eventId: Long): Result<Unit> = runCatching {
        val response = api.deleteEvent(eventId)
        if (!response.isSuccessful) {
            throw Exception(parseError(response.errorBody()?.string(), response.code()))
        }
    }

    suspend fun register(event: EventItem, roleId: Long?) {
        val userId = session.getCurrentUserId()
        val request = RegisterRequest(
            user_id = userId,
            event_role_id = roleId,
            role_id = roleId
        )
        val response = api.register(event.id, request)
        if (response.isSuccessful) {
            store.add(event.copy(isApplied = true))
            _toasts.emit("Заявка отправлена!")
        } else {
            val errorBody = response.errorBody()?.string()
            val code = response.code()
            if (code == 409 && errorBody?.contains("уже зарегистрирован") == true) {
                store.add(event.copy(isApplied = true))
                _toasts.emit("Вы уже записаны")
            } else {
                _toasts.emit(parseError(errorBody, code))
            }
        }
    }

    suspend fun cancel(eventId: Long) {
        val userId = session.getCurrentUserId()
        val response = api.cancelRegistration(eventId, userId)
        if (response.isSuccessful || response.code() == 404) {
            store.remove(eventId)
            _toasts.emit("Заявка отменена")
        } else {
            _toasts.emit(parseError(response.errorBody()?.string(), response.code()))
        }
    }

    private fun parseError(errorBody: String?, code: Int): String {
        if (errorBody.isNullOrBlank()) return "Ошибка сервера: $code"
        return try {
            // detail может быть массивом (422) — показываем только строку
            val detail = JSONObject(errorBody).opt("detail")
            if (detail is String && detail.isNotBlank()) detail else "Ошибка сервера: $code"
        } catch (e: Exception) {
            "Ошибка сервера: $code"
        }
    }
}