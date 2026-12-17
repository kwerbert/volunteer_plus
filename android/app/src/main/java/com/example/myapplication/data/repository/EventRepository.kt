package com.example.myapplication.data.repository

import com.example.myapplication.data.api.EventApi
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
            response.body() ?: throw Exception("Пустой ответ")
        } else {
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
            val json = JSONObject(errorBody)
            val detail = json.optString("detail")
            if (detail.isNotBlank()) detail else "Ошибка сервера: $code"
        } catch (e: Exception) {
            "Ошибка сервера: $code"
        }
    }
}