package com.example.myapplication.network

import com.example.myapplication.util.SessionManager
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthInterceptor @Inject constructor(
    private val session: SessionManager
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.header("No-Auth") != null) {
            return chain.proceed(request.newBuilder().removeHeader("No-Auth").build())
        }
        val token = session.accessToken
        val authed = if (token.isNullOrBlank()) request
        else request.newBuilder().header("Authorization", "Bearer $token").build()
        return chain.proceed(authed)
    }
}