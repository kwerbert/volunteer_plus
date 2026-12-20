package com.example.myapplication.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizationFormScreen(
    initialName: String,
    initialDesc: String,
    onBackClick: () -> Unit,
    onSaveClick: (String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDesc) }
    val isCreating = initialName.isEmpty()

    Column(modifier = Modifier.fillMaxSize().background(Color.White).imePadding()) {
        TopAppBar(
            title = { Text(if (isCreating) "Создание организации" else "Редактирование", color = Color.White) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF6200EE))
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            Text(
                text = "Расскажите о вашей организации",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp)
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Название организации") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                supportingText = { Text("Минимум 3 символа") }
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание (чем вы занимаетесь)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 5
            )
        }
        Button(
            onClick = { onSaveClick(name.trim(), description.trim()) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
                .height(56.dp),
            // На бэке name 3..255 — не отправляем заведомо невалидное
            enabled = name.trim().length >= 3,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
        ) {
            Text(if (isCreating) "Создать организацию" else "Сохранить изменения", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}