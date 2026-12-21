package com.example.myapplication.network

import com.example.myapplication.data.api.AuthApi
import com.example.myapplication.data.api.RefreshRequest
import com.example.myapplication.util.Constants
import com.example.myapplication.util.SessionManager
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TokenAuthenticator @Inject constructor(
    private val session: SessionManager
) : Authenticator {

    // Отдельный клиент без интерцепторов → нет рекурсии при 401 на /refresh
    private val refreshApi: AuthApi by lazy {
        Retrofit.Builder()
            .baseUrl(Constants.BASE_URL)
            .client(OkHttpClient.Builder().build())
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AuthApi::class.java)
    }

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) return null
        val refresh = session.refreshToken ?: return null

        synchronized(this) {
            val current = session.accessToken
            val sent = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()
            // Другой поток уже обновил токен — просто повторяем с новым
            if (current != null && current != sent) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $current").build()
            }

            val tokens = runBlocking {
                runCatching { refreshApi.refresh(RefreshRequest(refresh)) }.getOrNull()
            }?.body()

            if (tokens == null) {
                session.clear() // выкинет на экран логина
                return null
            }
            session.updateTokens(tokens.access_token, tokens.refresh_token)
            return response.request.newBuilder()
                .header("Authorization", "Bearer ${tokens.access_token}").build()
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) { count++; prior = prior.priorResponse }
        return count
    }
}