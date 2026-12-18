package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.repository.EventRepository
import com.example.myapplication.data.repository.OrganizationRepository
import com.example.myapplication.data.repository.RegistrationStore
import com.example.myapplication.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
    val myOrganizationName = MutableStateFlow("")
    val myOrganizationDesc = MutableStateFlow("")
    val organizedEvents = MutableStateFlow<List<EventItem>>(emptyList())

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

    fun updateEvent(updatedEvent: EventItem) {
        organizedEvents.value = organizedEvents.value.map {
            if (it.id == updatedEvent.id) updatedEvent else it
        }
    }

    fun addEvent(newEvent: EventItem) {
        organizedEvents.value = listOf(newEvent) + organizedEvents.value
    }

    fun saveOrganization(name: String, description: String) {
        myOrganizationName.value = name
        myOrganizationDesc.value = description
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