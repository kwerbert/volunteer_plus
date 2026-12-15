package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

data class ChatItem(
    val id: Long,
    val title: String,
    val lastMessage: String,
    val time: String,
    val unreadCount: Int = 0
)

@HiltViewModel
class ChatViewModel @Inject constructor() : ViewModel() {
    private val _activeChats = MutableStateFlow<List<ChatItem>>(emptyList())
    val activeChats: StateFlow<List<ChatItem>> = _activeChats

    private val _pastChats = MutableStateFlow<List<ChatItem>>(emptyList())
    val pastChats: StateFlow<List<ChatItem>> = _pastChats

    init {
        // Для организатора это будут имена волонтеров, которые ему пишут
        _activeChats.value = listOf(
            ChatItem(1L, "Анна Смирнова", "Здравствуйте! А можно прийти с собакой?", "12:30", 1),
            ChatItem(2L, "Петр Иванов", "Добрый день, во сколько сбор в субботу?", "Вчера", 0),
            ChatItem(3L, "Мария Сидорова", "Спасибо за информацию!", "10 мая", 0)
        )
        _pastChats.value = listOf(
            ChatItem(4L, "Иван Волонтеров", "Чат закрыт. Спасибо за участие!", "5 апреля", 0)
        )
    }

    fun createChat(personName: String): ChatItem {
        val existingChat = _activeChats.value.find { it.title == personName }
        if (existingChat != null) return existingChat

        val newChat = ChatItem(
            id = System.currentTimeMillis(),
            title = personName,
            lastMessage = "Чат создан",
            time = "Только что",
            unreadCount = 0
        )
        _activeChats.value = listOf(newChat) + _activeChats.value
        return newChat
    }
}
