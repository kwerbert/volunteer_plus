package com.example.myapplication.data.repository

import com.example.myapplication.data.api.FeedApi
import com.example.myapplication.data.models.FeedResponse
import javax.inject.Inject

class FeedRepository @Inject constructor(private val api: FeedApi) {
    suspend fun getFeed(
        userId: Long,
        onlySubscriptions: Boolean = false,
        page: Int = 1,
        dateFrom: String? = null,
        dateTo: String? = null,
        radiusKm: Int? = null
    ): Result<FeedResponse> = runCatching {
        val r = api.getFeed(
            userId,
            page = page,
            onlySubscriptions = onlySubscriptions,
            dateFrom = dateFrom,
            dateTo = dateTo,
            radiusKm = radiusKm
        )
        if (!r.isSuccessful) error("Ошибка сервера: ${r.code()}")
        r.body() ?: error("Пустой ответ сервера")
    }
}