package com.example.myapplication.util

import com.example.myapplication.BuildConfig

object Constants {
    private const val BASE_URL_DEBUG = "http://10.0.2.2"
    private const val BASE_URL_RELEASE = "https://api.volunteer-plus.ru"

    val BASE_URL = if (BuildConfig.DEBUG) BASE_URL_DEBUG else BASE_URL_RELEASE

    val USER_SERVICE_URL get() = "$BASE_URL/api/v1/"
    val FEED_SERVICE_URL get() = "$BASE_URL/api/v1/"
    val EVENT_SERVICE_URL get() = "$BASE_URL/api/v1/"
    val ORGANIZATION_SERVICE_URL get() = "$BASE_URL/api/v1/"
    val CHAT_SERVICE_URL get() = "$BASE_URL/api/v1/"
    
    val CHAT_WS_BASE_URL = if (BuildConfig.DEBUG) "ws://10.0.2.2/ws/chat/" else "wss://api.volunteer-plus.ru/ws/chat/"

    const val CONNECT_TIMEOUT = 30L
    const val READ_TIMEOUT = 30L
    const val WRITE_TIMEOUT = 30L
    const val DEFAULT_PAGE_SIZE = 20
    const val INITIAL_PAGE = 1
    const val DEV_FALLBACK_USER_ID = 1L
}
