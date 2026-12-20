package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.api.EventCreate
import com.example.myapplication.data.api.EventRoleCreate
import com.example.myapplication.data.api.EventUpdate
import com.example.myapplication.data.api.OrganizationResponse
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.repository.EventRepository
import com.example.myapplication.data.repository.OrganizationRepository
import com.example.myapplication.data.repository.RegistrationStore
import com.example.myapplication.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class UserRole { VOLUNTEER, ORGANIZER, ADMIN }

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val registrationStore: RegistrationStore,
    private val eventRepository: EventRepository,
    private val organizationRepository: OrganizationRepository
) : ViewModel() {
    val userName = MutableStateFlow("Иван Волонтеров")
    val userEmail = MutableStateFlow("volunteer@example.com")
    val totalHours = MutableStateFlow("124 часа")
    val organizationsCount = MutableStateFlow(3)

    val birthYear = MutableStateFlow("")
    val profession = MutableStateFlow("")
    val skills = MutableStateFlow("")
    val comments = MutableStateFlow("")
    val currentRole = MutableStateFlow(UserRole.VOLUNTEER)
    val isAdmin = MutableStateFlow(false)
    val isOrganizerSubScreenOpen = MutableStateFlow(false)
    val isEditProfileOpen = MutableStateFlow(false)

    // --- Моя организация: GET /organizations/my, 404 → «Создать организацию» ---
    val myOrganization: StateFlow<OrganizationResponse?> = organizationRepository.myOrganization
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), organizationRepository.myOrganization.value)

    val myOrganizationName: StateFlow<String> = organizationRepository.myOrganization
        .map { it?.name.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), organizationRepository.myOrganization.value?.name.orEmpty())

    val myOrganizationDesc: StateFlow<String> = organizationRepository.myOrganization
        .map { it?.description.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), organizationRepository.myOrganization.value?.description.orEmpty())

    // --- Мероприятия организатора: два GET /events?org_ids=… ---
    private val _organizerUpcoming = MutableStateFlow<List<EventItem>>(emptyList())
    val organizerUpcoming: StateFlow<List<EventItem>> = _organizerUpcoming.asStateFlow()

    private val _organizerPast = MutableStateFlow<List<EventItem>>(emptyList())
    val organizerPast: StateFlow<List<EventItem>> = _organizerPast.asStateFlow()

    private val _organizerEventsLoading = MutableStateFlow(false)
    val organizerEventsLoading: StateFlow<Boolean> = _organizerEventsLoading.asStateFlow()

    val registeredEvents: StateFlow<List<EventItem>> = registrationStore.registeredEventsFlow
        .map { events -> events.filter { !DateUtils.isPast(it.startTime) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pastEvents: StateFlow<List<EventItem>> = registrationStore.registeredEventsFlow
        .map { events -> events.filter { DateUtils.isPast(it.startTime) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mySubscriptions: StateFlow<List<OrganizationItem>> = organizationRepository.organizations
        .map { orgs -> orgs.filter { it.isSubscribed } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _toasts = MutableSharedFlow<String>()
    val toasts: SharedFlow<String> = _toasts.asSharedFlow()

    init {
        viewModelScope.launch {
            eventRepository.toasts.collect { _toasts.emit(it) }
        }
        viewModelScope.launch {
            organizationRepository.refresh()
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
            organizationRepository.loadMyOrganization()
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
            loadOrganizerEvents()
        }
    }

    fun loadOrganizerEvents() {
        val orgId = organizationRepository.myOrganization.value?.id ?: return
        viewModelScope.launch {
            _organizerEventsLoading.value = true
            coroutineScope {
                launch {
                    eventRepository.getOrganizerEvents(orgId, listOf("active"))
                        .onSuccess { _organizerUpcoming.value = it }
                        .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
                }
                launch {
                    eventRepository.getOrganizerEvents(orgId, listOf("completed", "cancelled"))
                        .onSuccess { _organizerPast.value = it }
                        .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
                }
            }
            _organizerEventsLoading.value = false
        }
    }

    /** Деталь: роли/часы/счётчики — в списке их нет. */
    fun loadEventDetail(eventId: Long, onSuccess: (EventItem) -> Unit, onFailure: () -> Unit = {}) {
        viewModelScope.launch {
            eventRepository.getDetail(eventId)
                .onSuccess(onSuccess)
                .onFailure {
                    _toasts.emit(it.message ?: "Неизвестная ошибка")
                    onFailure()
                }
        }
    }

    fun createEvent(
        title: String,
        description: String,
        location: String,
        maxParticipants: Int,
        hours: Float,
        startIso: String,
        endIso: String?,
        onSuccess: () -> Unit
    ) {
        val orgId = organizationRepository.myOrganization.value?.id
        if (orgId == null) {
            viewModelScope.launch { _toasts.emit("Организация не найдена — сначала создайте её в профиле") }
            return
        }
        viewModelScope.launch {
            eventRepository.createEvent(
                EventCreate(
                    orgId = orgId,
                    title = title,
                    description = description,
                    startDate = startIso,
                    endDate = endIso,
                    location = location.ifBlank { null },
                    maxParticipants = maxParticipants,
                    roles = listOf(EventRoleCreate(name = "Участник", hoursValue = hours))
                )
            ).onSuccess { event ->
                _organizerUpcoming.update { listOf(event) + it }
                _toasts.emit("Мероприятие создано")
                onSuccess()
            }.onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    /** PATCH без roles. 409 «нельзя редактировать завершённое» придёт тостом. */
    fun updateEvent(eventId: Long, update: EventUpdate, onSuccess: (EventItem) -> Unit) {
        viewModelScope.launch {
            eventRepository.updateEvent(eventId, update)
                .onSuccess { event ->
                    _organizerUpcoming.update { list -> list.map { if (it.id == event.id) event else it } }
                    _toasts.emit("Изменения сохранены")
                    onSuccess(event)
                }
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    /** DELETE — мягкая отмена: переносим в «Прошедшие» со статусом cancelled. */
    fun cancelEvent(eventId: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            eventRepository.cancelEvent(eventId)
                .onSuccess {
                    val cancelled = _organizerUpcoming.value.find { it.id == eventId }
                        ?.copy(status = "cancelled", isPast = true)
                    _organizerUpcoming.update { list -> list.filterNot { it.id == eventId } }
                    if (cancelled != null) _organizerPast.update { listOf(cancelled) + it }
                    _toasts.emit("Мероприятие отменено")
                    onSuccess()
                }
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    /** Создание организации. 409 «уже есть» / 400 «имя занято» → тосты. */
    fun saveOrganization(name: String, description: String) {
        viewModelScope.launch {
            organizationRepository.createOrganization(name, description)
                .onSuccess {
                    _toasts.emit("Организация создана")
                    organizationRepository.refresh()
                }
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    fun unsubscribe(orgId: Long) {
        viewModelScope.launch {
            organizationRepository.toggleSubscription(orgId)
                .onFailure { _toasts.emit(it.message ?: "Неизвестная ошибка") }
        }
    }

    fun switchRole(role: UserRole) {
        currentRole.value = role
    }

    fun saveProfile(
        newName: String,
        newBirthYear: String,
        newProfession: String,
        newSkills: String,
        newComments: String
    ) {
        userName.value = newName
        birthYear.value = newBirthYear
        profession.value = newProfession
        skills.value = newSkills
        comments.value = newComments
        isEditProfileOpen.value = false
    }

    fun cancelApplication(eventId: Long) {
        viewModelScope.launch {
            eventRepository.cancel(eventId)
        }
    }
}