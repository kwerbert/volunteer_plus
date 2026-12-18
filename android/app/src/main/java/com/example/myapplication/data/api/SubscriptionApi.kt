package com.example.myapplication.data.api

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class SubscriptionResponse(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("user_id") val userId: Long = 0L,
    @SerializedName("org_id") val orgId: Long = 0L,
    @SerializedName("role") val role: String = "volunteer",
    @SerializedName("active") val active: Boolean = true,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null
)

data class SubscribeRequest(
    @SerializedName("user_id") val userId: Long = 0L,
    @SerializedName("org_id") val orgId: Long = 0L,
    @SerializedName("role") val role: String = "volunteer"
)

interface SubscriptionApi {
    /** Голый массив, без обёртки. */
    @GET("api/v1/subscriptions")
    suspend fun getSubscriptions(
        @Query("user_id") userId: Long,
        @Query("active_only") activeOnly: Boolean = true
    ): Response<List<SubscriptionResponse>>

    /** 201 + SubscriptionResponse (id нужен для отписки). */
    @POST("api/v1/subscriptions")
    suspend fun subscribe(@Body request: SubscribeRequest): Response<SubscriptionResponse>

    /** Отписка по sub_id, не по org_id. 204 — тело не требуется. */
    @DELETE("api/v1/subscriptions/{sub_id}")
    suspend fun unsubscribe(@Path("sub_id") subId: Long): Response<Unit>
}