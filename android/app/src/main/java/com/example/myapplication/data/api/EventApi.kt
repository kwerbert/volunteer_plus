package com.example.myapplication.data.api

import com.example.myapplication.data.models.EventItem
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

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

interface EventApi {
    @GET("api/v1/events/{event_id}")
    suspend fun getEventDetail(@Path("event_id") eventId: Long): Response<EventItem>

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