package com.example.myapplication.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.ui.viewmodels.ChatMessage
import com.example.myapplication.ui.viewmodels.ChatViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun ChatDetailScreen(
    chatId: Long,
    viewModel: ChatViewModel
) {
    val messages by viewModel.messages.collectAsState()
    val isSending by viewModel.isSending.collectAsState()
    val isLoading by viewModel.isLoadingMessages.collectAsState()
    var inputText by remember(chatId) { mutableStateOf("") }
    val listState = rememberLazyListState()

    // WS: подключение при входе в чат (токен — session.accessToken внутри VM),
    // дисконнект при выходе и при смене chatId. Поллинг ниже остаётся страховкой.
    DisposableEffect(chatId) {
        viewModel.connectWebSocket(chatId)
        onDispose { viewModel.disconnectWebSocket() }
    }

    // Первая загрузка + read-all, затем поллинг раз в 4.5 сек.
    // Дедуп по id делает сосуществование WS и поллинга безопасным.
    LaunchedEffect(chatId) {
        viewModel.loadMessages(chatId)
        viewModel.markAllRead(chatId)
        while (isActive) {
            delay(4500)
            viewModel.loadMessages(chatId, silent = true)
        }
    }

    // Автоскролл вниз при новых сообщениях
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        when {
            isLoading && messages.isEmpty() -> Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFF6200EE))
            }
            messages.isEmpty() -> Box(
                Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text("Сообщений пока нет — напишите первым!", color = Color.Gray)
            }
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(message)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it.take(4096) },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Сообщение...") },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4
            )
            Spacer(modifier = Modifier.width(8.dp))
            val canSend = inputText.isNotBlank() && !isSending
            IconButton(
                onClick = {
                    // Поле очищаем только после 201 — при ошибке текст не теряется
                    viewModel.sendMessage(chatId, inputText) { inputText = "" }
                },
                enabled = canSend,
                modifier = Modifier
                    .background(if (canSend) Color(0xFF6200EE) else Color(0xFFE0E0E0), CircleShape)
                    .padding(4.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Отправить",
                    tint = if (canSend) Color.White else Color.Gray
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isMine) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .background(
                    color = if (message.isMine) Color(0xFF6200EE) else Color(0xFFE0E0E0),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(12.dp)
                .widthIn(max = 250.dp)
        ) {
            Text(
                text = message.text,
                color = if (message.isMine) Color.White else Color.Black
            )
            if (message.time.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = message.time,
                    fontSize = 10.sp,
                    color = if (message.isMine) Color.White.copy(alpha = 0.7f) else Color.Gray
                )
            }
        }
    }
}