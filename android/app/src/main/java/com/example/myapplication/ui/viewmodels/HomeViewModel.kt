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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

enum class DatePreset { ANY, TODAY, TOMORROW, WEEKEND, WEEK, CUSTOM }

/** Фильтры ленты, которые реально поддерживает feed_service. */
data class FeedFilters(
    val preset: DatePreset = DatePreset.ANY,
    val customFrom: LocalDate? = null,
    val customTo: LocalDate? = null,
    val radiusKm: Int? = null
) {
    val activeCount: Int
        get() = (if (preset != DatePreset.ANY) 1 else 0) + (if (radiusKm != null) 1 else 0)

    fun dateRange(): Pair<LocalDate, LocalDate>? = when (preset) {
        DatePreset.ANY -> null
        DatePreset.TODAY -> LocalDate.now().let { it to it }
        DatePreset.TOMORROW -> LocalDate.now().plusDays(1).let { it to it }
        DatePreset.WEEK -> LocalDate.now().let { it to it.plusDays(6) }
        DatePreset.WEEKEND -> LocalDate.now()
            .with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))
            .let { it to it.plusDays(1) }
        DatePreset.CUSTOM ->
            if (customFrom != null && customTo != null) customFrom to customTo else null
    }

    /**
     * Только YYYY-MM-DD, без времени и offset: символ '+' в offset
     * серверный parse_qsl превращает в пробел, и парсер даты падает с 500.
     */
    fun dateFromParam(): String? = dateRange()?.first?.format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun dateToParam(): String? = dateRange()?.second?.format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun dateLabel(): String = when (preset) {
        DatePreset.ANY -> "Любая дата"
        DatePreset.TODAY -> "Сегодня"
        DatePreset.TOMORROW -> "Завтра"
        DatePreset.WEEKEND -> "Выходные"
        DatePreset.WEEK -> "Ближайшие 7 дней"
        DatePreset.CUSTOM -> {
            val f = customFrom
            val t = customTo
            val fmt = DateTimeFormatter.ofPattern("d MMM", java.util.Locale("ru"))
            if (f != null && t != null) "${f.format(fmt)} – ${t.format(fmt)}" else "Свой период"
        }
    }
}

data class HomeUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val sections: List<FeedSection> = emptyList(),
    val onlySubscriptions: Boolean = false,
    val filters: FeedFilters = FeedFilters()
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

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredSections: StateFlow<List<FeedSection>> = combine(
        _state.map { it.sections },
        _searchQuery
    ) { sections, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) sections
        else sections.map { section ->
            section.copy(events = section.events.filter { event ->
                event.title.lowercase().contains(q) ||
                        event.organization.name.lowercase().contains(q) ||
                        (event.descriptionPreview?.lowercase()?.contains(q) == true) ||
                        (event.location?.lowercase()?.contains(q) == true)
            })
        }.filter { it.events.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    private val _refreshToasts = MutableSharedFlow<String>()
    val toasts = merge(eventRepository.toasts, _refreshToasts)

    private var loadJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            session.isLoggedInFlow.drop(1).collect { loggedIn ->
                if (loggedIn) {
                    _state.update { HomeUiState(onlySubscriptions = it.onlySubscriptions) }
                    load()
                }
            }
        }
    }

    fun load() {
        val userId = session.getCurrentUserId()
        if (userId == 0L) {
            _state.update {
                it.copy(isLoading = false, isRefreshing = false, error = "Сессия не найдена, войдите заново")
            }
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val hasData = _state.value.sections.isNotEmpty()
            _state.update { it.copy(isLoading = !hasData, isRefreshing = hasData, error = null) }
            val f = _state.value.filters
            feedRepository.getFeed(
                userId,
                onlySubscriptions = _state.value.onlySubscriptions,
                dateFrom = f.dateFromParam(),
                dateTo = f.dateToParam(),
                radiusKm = f.radiusKm
            ).onSuccess { feed ->
                val updatedSections = feed.sections.map { section ->
                    section.copy(events = section.events.map { event ->
                        event.copy(isApplied = registrationStore.contains(event.id))
                    })
                }.filter { it.events.isNotEmpty() }
                _state.update { it.copy(isLoading = false, isRefreshing = false, sections = updatedSections) }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                val message = e.message ?: "Не удалось обновить ленту"
                _state.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (it.sections.isEmpty()) message else null
                    )
                }
                if (_state.value.sections.isNotEmpty()) _refreshToasts.emit(message)
            }
        }
    }

    fun setOnlySubscriptions(value: Boolean) {
        _state.update { it.copy(onlySubscriptions = value) }
        load()
    }

    fun applyFilters(filters: FeedFilters) {
        _state.update { it.copy(filters = filters) }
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