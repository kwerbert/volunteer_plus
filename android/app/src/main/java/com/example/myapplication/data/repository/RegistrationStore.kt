package com.example.myapplication.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.myapplication.data.models.EventItem
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RegistrationStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val gson = Gson()
    private val prefs: SharedPreferences = context.getSharedPreferences("registration_store", Context.MODE_PRIVATE)

    private val _registeredEvents = MutableStateFlow<List<EventItem>>(loadEvents())
    val registeredEventsFlow: StateFlow<List<EventItem>> = _registeredEvents.asStateFlow()

    private fun loadEvents(): List<EventItem> {
        val json = prefs.getString(KEY_EVENTS, null) ?: return emptyList()
        val type = object : TypeToken<List<EventItem>>() {}.type
        return try {
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveEvents(events: List<EventItem>) {
        prefs.edit().putString(KEY_EVENTS, gson.toJson(events)).apply()
        _registeredEvents.value = events
    }

    fun add(event: EventItem) {
        val current = _registeredEvents.value.toMutableList()
        if (current.none { it.id == event.id }) {
            current.add(event)
            saveEvents(current)
        }
    }

    fun remove(eventId: Long) {
        val current = _registeredEvents.value.toMutableList()
        if (current.removeAll { it.id == eventId }) {
            saveEvents(current)
        }
    }

    fun contains(eventId: Long): Boolean {
        return _registeredEvents.value.any { it.id == eventId }
    }

    private companion object {
        const val KEY_EVENTS = "registered_events"
    }

    fun clear() {
        prefs.edit().clear().apply()
        _registeredEvents.value = emptyList()
    }
}