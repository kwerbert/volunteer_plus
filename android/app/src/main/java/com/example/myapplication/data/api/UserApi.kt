package com.example.myapplication.data.api

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH

data class UserResponse(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("email") val email: String = "",
    @SerializedName("full_name") val fullName: String? = null,
    @SerializedName("phone") val phone: String? = null,
    @SerializedName("role") val role: String = "volunteer",
    @SerializedName("is_active") val isActive: Boolean = true,
    @SerializedName("is_verified") val isVerified: Boolean = false,
    @SerializedName("is_admin") val isAdmin: Boolean = false,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("last_login") val lastLogin: String? = null
)

data class UserUpdateRequest(
    @SerializedName("full_name") val fullName: String? = null,
    @SerializedName("phone") val phone: String? = null
)

interface UserApi {
    @GET("api/v1/users/me")
    suspend fun getMe(): Response<UserResponse>

    @PATCH("api/v1/users/me")
    suspend fun updateMe(@Body request: UserUpdateRequest): Response<UserResponse>
}