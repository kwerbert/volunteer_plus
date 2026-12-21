package com.example.myapplication.util

import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateUtils {
    private val out = DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale("ru"))
    private val clock = DateTimeFormatter.ofPattern("HH:mm")
    private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale("ru"))
    private val shortDate = DateTimeFormatter.ofPattern("dd.MM.yy")

    fun pretty(iso: String?): String {
        if (iso.isNullOrBlank()) return "Дата уточняется"
        return try { LocalDateTime.parse(iso.removeSuffix("Z")).format(out) }
        catch (e: Exception) {
            try { OffsetDateTime.parse(iso).format(out) }
            catch (e2: Exception) { iso.take(16).replace('T', ' ') }
        }
    }

    /** Компактная метка для списков чатов: сегодня — время, этот год — день+месяц, иначе дата. */
    fun chatStamp(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        val dt = parse(iso) ?: return iso.take(16).replace('T', ' ')
        val now = LocalDateTime.now()
        return when {
            dt.toLocalDate() == now.toLocalDate() -> dt.format(clock)
            dt.year == now.year -> dt.format(dayMonth)
            else -> dt.format(shortDate)
        }
    }

    fun isPast(iso: String?): Boolean {
        if (iso.isNullOrBlank()) return false
        return try {
            val time = LocalDateTime.parse(iso.removeSuffix("Z"))
            time.isBefore(LocalDateTime.now())
        } catch (e: Exception) {
            try {
                val time = OffsetDateTime.parse(iso)
                time.isBefore(OffsetDateTime.now())
            } catch (e2: Exception) {
                false
            }
        }
    }

    private fun parse(iso: String): LocalDateTime? = try {
        LocalDateTime.parse(iso.removeSuffix("Z"))
    } catch (e: Exception) {
        try {
            OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
        } catch (e2: Exception) {
            null
        }
    }
}