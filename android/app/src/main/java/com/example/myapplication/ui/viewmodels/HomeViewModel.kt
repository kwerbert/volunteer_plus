package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.models.FeedSection
import com.example.myapplication.data.repository.FeedRepository
import com.example.myapplication.util.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val session: SessionManager
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()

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
                    _state.update {
                        it.copy(isLoading = false, sections = feed.sections.filter { s -> s.events.isNotEmpty() })
                    }
                }
                .onFailure { e -> _state.update { it.copy(isLoading = false, error = e.message) } }
        }
    }

    fun setOnlySubscriptions(value: Boolean) {
        _state.update { it.copy(onlySubscriptions = value) }
        load()
    }
}