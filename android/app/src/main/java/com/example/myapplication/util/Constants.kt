package com.example.myapplication.util

import com.example.myapplication.BuildConfig

object Constants {
    // Единая точка входа — nginx. Он сам маршрутизирует по /api/v1/...
    val BASE_URL: String = BuildConfig.API_BASE_URL

    // Алиасы, чтобы не ломать существующий код
    val USER_SERVICE_URL get() = BASE_URL
    val FEED_SERVICE_URL get() = BASE_URL
    val EVENT_SERVICE_URL get() = BASE_URL
    val ORGANIZATION_SERVICE_URL get() = BASE_URL
    val SUBSCRIPTION_SERVICE_URL get() = BASE_URL
    val ANALYTICS_SERVICE_URL get() = BASE_URL
    val NOTIFICATION_SERVICE_URL get() = BASE_URL
    val CHAT_SERVICE_URL get() = BASE_URL

    val CHAT_WS_BASE_URL: String
        get() = BASE_URL
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + "ws/chat/"

    const val CONNECT_TIMEOUT = 30L
    const val READ_TIMEOUT = 30L
    const val WRITE_TIMEOUT = 30L
    const val DEFAULT_PAGE_SIZE = 20
    const val INITIAL_PAGE = 1
}