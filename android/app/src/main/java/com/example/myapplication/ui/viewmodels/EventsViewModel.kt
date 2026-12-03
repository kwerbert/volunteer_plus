package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.models.OrganizationInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

@HiltViewModel
class EventsViewModel @Inject constructor() : ViewModel() {

    sealed class UiState {
        object Loading : UiState()
        data class Success(val events: List<EventItem>) : UiState()
        data class Empty(val message: String) : UiState()
        data class Error(val message: String) : UiState()
    }

    private val _uiState = MutableStateFlow<UiState>(UiState.Success(getUpcomingEvents()))
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun selectTab(tabIndex: Int) {
        if (tabIndex == 0) {
            _uiState.value = UiState.Success(getUpcomingEvents())
        } else {
            _uiState.value = UiState.Empty("Нет прошедших мероприятий (заглушка)")
        }
    }

    fun applyForEvent(eventId: Long) {
        val currentState = _uiState.value
        if (currentState is UiState.Success) {
            val updatedEvents = currentState.events.map { 
                if (it.id == eventId) it.copy(isApplied = true) else it 
            }
            _uiState.value = UiState.Success(updatedEvents)
        }
    }

    fun cancelApplication(eventId: Long) {
        val currentState = _uiState.value
        if (currentState is UiState.Success) {
            val updatedEvents = currentState.events.map { 
                if (it.id == eventId) it.copy(isApplied = false) else it 
            }
            _uiState.value = UiState.Success(updatedEvents)
        }
    }

    private fun getUpcomingEvents(): List<EventItem> {
        return listOf(
            EventItem(
                id = 1L, title = "Уборка парка Горького",
                organization = OrganizationInfo(1L, "Эко-Движение"),
                startTime = "15 мая 2026",
                descriptionPreview = "Поможем природе и очистим парк от мусора.",
                isApplied = false
            ),
            EventItem(
                id = 2L, title = "Помощь приюту для животных",
                organization = OrganizationInfo(2L, "Добрые руки"),
                startTime = "20 мая 2026",
                descriptionPreview = "Погуляем с собаками и поможем с уборкой вольеров.",
                isApplied = false
            )
        )
    }
}
