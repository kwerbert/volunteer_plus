package com.example.myapplication.data.repository

import com.example.myapplication.data.api.AuthApi
import com.example.myapplication.data.api.LoginRequest
import com.example.myapplication.data.api.RefreshRequest
import com.example.myapplication.data.api.TokenResponse
import com.example.myapplication.util.SessionManager
import javax.inject.Inject

class AuthRepository @Inject constructor(
    private val authApi: AuthApi,
    private val session: SessionManager
) {
    suspend fun login(email: String, password: String): Result<TokenResponse> = runCatching {
        val response = authApi.login(LoginRequest(email, password))
        val body = response.body()
        if (!response.isSuccessful || body == null) {
            error(if (response.code() == 401) "Неверный email или пароль"
            else "Ошибка сервера: ${response.code()}")
        }
        session.saveAuthData(body.access_token, body.refresh_token, body.user_id, body.expires_in)
        body
    }

    suspend fun logout() {
        val refresh = session.refreshToken
        runCatching { if (refresh != null) authApi.logout(RefreshRequest(refresh)) }
        session.clear()
    }
}