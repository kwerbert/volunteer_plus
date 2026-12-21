package com.example.myapplication.data.api

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Headers
import retrofit2.http.POST

data class LoginRequest(val email: String, val password: String)
data class RefreshRequest(val refresh_token: String)

data class TokenResponse(
    val access_token: String,
    val refresh_token: String,
    val user_id: Long,
    val expires_in: Int = 3600,
    val token_type: String = "bearer"
)

interface AuthApi {
    @Headers("No-Auth: true")
    @POST("api/v1/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<TokenResponse>

    @Headers("No-Auth: true")
    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body request: RefreshRequest): Response<TokenResponse>

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body request: RefreshRequest): Response<Unit>
}