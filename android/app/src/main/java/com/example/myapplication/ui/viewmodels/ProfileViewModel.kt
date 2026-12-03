package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.models.OrganizationInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject

enum class UserRole { VOLUNTEER, ORGANIZER, ADMIN }

@HiltViewModel
class ProfileViewModel @Inject constructor() : ViewModel() {
    val userName = MutableStateFlow("Иван Волонтеров")
    val userEmail = MutableStateFlow("volunteer@example.com")
    val totalHours = MutableStateFlow("124 часа")
    val organizationsCount = MutableStateFlow(3)
    
    // Новые поля для профиля
    val birthYear = MutableStateFlow("")
    val profession = MutableStateFlow("")
    val skills = MutableStateFlow("")
    val comments = MutableStateFlow("")

    val currentRole = MutableStateFlow(UserRole.VOLUNTEER)
    val isAdmin = MutableStateFlow(false)
    val isOrganizerSubScreenOpen = MutableStateFlow(false)
    val isEditProfileOpen = MutableStateFlow(false) // Флаг для скрытия меню при редактировании

    val myOrganizationName = MutableStateFlow("")
    val myOrganizationDesc = MutableStateFlow("")

    val organizedEvents = MutableStateFlow<List<EventItem>>(emptyList())

    val registeredEvents = MutableStateFlow(
        listOf(
            EventItem(
                id = 101L, title = "Уборка парка Горького",
                organization = OrganizationInfo(1L, "Эко-Движение"),
                startTime = "15 мая 2026, 10:00",
                descriptionPreview = "Не забудьте взять перчатки!"
            )
        )
    )

    val pastEvents = MutableStateFlow(
        listOf(
            EventItem(
                id = 103L, title = "Сбор макулатуры",
                organization = OrganizationInfo(3L, "Зеленый мир"),
                startTime = "10 апреля 2026",
                descriptionPreview = "Собрали 500 кг бумаги. Спасибо!"
            )
        )
    )

    val mySubscriptions = MutableStateFlow(
        listOf(
            OrganizationItem(1L, "Эко-Движение", "Помощь природе и городским паркам", 4.9f, true),
            OrganizationItem(2L, "Добрые руки", "Приют для бездомных животных", 4.7f, true)
        )
    )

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

    // Сохранение профиля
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
}
