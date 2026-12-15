package com.example.myapplication.data.repository

import com.example.myapplication.data.api.FeedApi
import com.example.myapplication.data.models.FeedResponse
import javax.inject.Inject

class FeedRepository @Inject constructor(private val api: FeedApi) {
    suspend fun getFeed(
        userId: Long,
        onlySubscriptions: Boolean = false,
        page: Int = 1
    ): Result<FeedResponse> = runCatching {
        val r = api.getFeed(userId, page = page, onlySubscriptions = onlySubscriptions)
        r.body() ?: error("Ошибка сервера: ${r.code()}")
    }
}