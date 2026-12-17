package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.models.EventRole
import com.example.myapplication.data.models.FeedSection
import com.example.myapplication.data.repository.EventRepository
import com.example.myapplication.data.repository.FeedRepository
import com.example.myapplication.data.repository.RegistrationStore
import com.example.myapplication.util.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = false,
    val error: String? = null,
    val sections: List<FeedSection> = emptyList(),
    val onlySubscriptions: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val feedRepository: FeedRepository,
    private val eventRepository: EventRepository,
    private val registrationStore: RegistrationStore,
    private val session: SessionManager
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()

    private val _eventRoles = MutableStateFlow<Map<Long, List<EventRole>>>(emptyMap())
    val eventRoles: StateFlow<Map<Long, List<EventRole>>> = _eventRoles.asStateFlow()

    val toasts = eventRepository.toasts

    init { load() }

    fun load() {
        val userId = session.getCurrentUserId()
        if (userId == 0L) {
            _state.update { it.copy(error = "Сессия не найдена, войдите заново") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            feedRepository.getFeed(userId, _state.value.onlySubscriptions)
                .onSuccess { feed ->
                    val updatedSections = feed.sections.map { section ->
                        section.copy(events = section.events.map { event ->
                            event.copy(isApplied = registrationStore.contains(event.id))
                        })
                    }.filter { it.events.isNotEmpty() }
                    _state.update {
                        it.copy(isLoading = false, sections = updatedSections)
                    }
                }
                .onFailure { e -> _state.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun setOnlySubscriptions(value: Boolean) {
        _state.update { it.copy(onlySubscriptions = value) }
        load()
    }

    fun loadEventDetails(eventId: Long) {
        viewModelScope.launch {
            eventRepository.getDetail(eventId).onSuccess { event ->
                _eventRoles.update { it + (eventId to event.roles) }
            }
        }
    }

    fun applyForEvent(event: EventItem, roleId: Long?) {
        viewModelScope.launch {
            eventRepository.register(event, roleId)
            refreshEventInSections(event.id)
        }
    }

    fun cancelApplication(eventId: Long) {
        viewModelScope.launch {
            eventRepository.cancel(eventId)
            refreshEventInSections(eventId)
        }
    }

    private fun refreshEventInSections(eventId: Long) {
        _state.update { currentState ->
            currentState.copy(
                sections = currentState.sections.map { section ->
                    section.copy(events = section.events.map { event ->
                        if (event.id == eventId) {
                            event.copy(isApplied = registrationStore.contains(eventId))
                        } else event
                    })
                }
            )
        }
    }
}