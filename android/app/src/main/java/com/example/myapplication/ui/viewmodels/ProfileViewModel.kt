package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.models.OrganizationInfo
import com.example.myapplication.data.repository.EventRepository
import com.example.myapplication.data.repository.RegistrationStore
import com.example.myapplication.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class UserRole { VOLUNTEER, ORGANIZER, ADMIN }

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val registrationStore: RegistrationStore,
    private val eventRepository: EventRepository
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

    val mySubscriptions = MutableStateFlow(
        listOf(
            OrganizationItem(1L, "Эко-Движение", "Помощь природе и городским паркам", 4.9f, true),
            OrganizationItem(2L, "Добрые руки", "Приют для бездомных животных", 4.7f, true)
        )
    )

    val toasts = eventRepository.toasts

    fun unsubscribe(orgId: Long) {
        mySubscriptions.value = mySubscriptions.value.filter { it.id != orgId }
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