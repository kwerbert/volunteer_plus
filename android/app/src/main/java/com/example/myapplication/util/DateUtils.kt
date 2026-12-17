package com.example.myapplication.util

import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateUtils {
    private val out = DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale("ru"))

    fun pretty(iso: String?): String {
        if (iso.isNullOrBlank()) return "Дата уточняется"
        return try { LocalDateTime.parse(iso.removeSuffix("Z")).format(out) }
        catch (e: Exception) {
            try { OffsetDateTime.parse(iso).format(out) }
            catch (e2: Exception) { iso.take(16).replace('T', ' ') }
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
}