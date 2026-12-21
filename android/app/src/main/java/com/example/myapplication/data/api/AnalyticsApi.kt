package com.example.myapplication.data.api

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path

data class UserStatsResponse(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("user_id") val userId: Long = 0L,
    @SerializedName("total_hours") val totalHours: Float = 0f,
    @SerializedName("total_events") val totalEvents: Int = 0,
    @SerializedName("organizations_count") val organizationsCount: Int = 0,
    @SerializedName("last_activity") val lastActivity: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null
)

interface AnalyticsApi {
    @GET("api/v1/analytics/users/{user_id}")
    suspend fun getUserStats(@Path("user_id") userId: Long): Response<UserStatsResponse>
}