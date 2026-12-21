package com.example.myapplication.data.api

import com.example.myapplication.data.models.EventItem
import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class RegisterRequest(
    val user_id: Long,
    val event_role_id: Long? = null,
    val role_id: Long? = null
)

data class RegistrationResponse(
    val id: Long = 0,
    val event_id: Long = 0,
    val user_id: Long = 0,
    val status: String = "registered",
    val role_id: Long? = null,
    val registered_at: String? = null,
    val checked_in_at: String? = null
)

data class EventRoleCreate(
    @SerializedName("name") val name: String = "",
    @SerializedName("description") val description: String? = null,
    @SerializedName("hours_value") val hoursValue: Float = 4f,
    @SerializedName("max_participants") val maxParticipants: Int? = null
)

data class EventCreate(
    @SerializedName("org_id") val orgId: Long = 0L,
    @SerializedName("title") val title: String = "",
    @SerializedName("description") val description: String? = null,
    @SerializedName("start_date") val startDate: String = "",
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("location") val location: String? = null,
    @SerializedName("max_participants") val maxParticipants: Int? = null,
    @SerializedName("roles") val roles: List<EventRoleCreate> = emptyList(),
    @SerializedName("qr_check_enabled") val qrCheckEnabled: Boolean? = null,
    @SerializedName("image_url") val imageUrl: String? = null
)

/** Все поля опциональны, roles в патче НЕТ. */
data class EventUpdate(
    @SerializedName("title") val title: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("start_date") val startDate: String? = null,
    @SerializedName("end_date") val endDate: String? = null,
    @SerializedName("location") val location: String? = null,
    @SerializedName("max_participants") val maxParticipants: Int? = null,
    @SerializedName("image_url") val imageUrl: String? = null,
    @SerializedName("qr_check_enabled") val qrCheckEnabled: Boolean? = null
)

interface EventApi {
    /** org_ids=…&status=… (status можно несколько). В ответе roles всегда []. */
    @GET("api/v1/events")
    suspend fun getEvents(
        @Query("org_ids") orgIds: List<Long>,
        @Query("status") status: List<String>? = null
    ): Response<List<EventItem>>

    /** Деталь: роли и счётчики на месте. */
    @GET("api/v1/events/{event_id}")
    suspend fun getEventDetail(@Path("event_id") eventId: Long): Response<EventItem>

    /** 201; 400 «в прошлом», 403 не организатор орг. */
    @POST("api/v1/events")
    suspend fun createEvent(@Body request: EventCreate): Response<EventItem>

    /** 409 «нельзя редактировать отменённое или завершённое». Ответ — деталь (с ролями). */
    @PATCH("api/v1/events/{event_id}")
    suspend fun updateEvent(
        @Path("event_id") eventId: Long,
        @Body request: EventUpdate
    ): Response<EventItem>

    /** Мягкая отмена. Тело не требовать. */
    @DELETE("api/v1/events/{event_id}")
    suspend fun deleteEvent(@Path("event_id") eventId: Long): Response<Unit>

    @POST("api/v1/events/{event_id}/register")
    suspend fun register(
        @Path("event_id") eventId: Long,
        @Body request: RegisterRequest
    ): Response<RegistrationResponse>

    @DELETE("api/v1/events/{event_id}/register/{user_id}")
    suspend fun cancelRegistration(
        @Path("event_id") eventId: Long,
        @Path("user_id") userId: Long
    ): Response<Unit>
}