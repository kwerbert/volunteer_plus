package com.example.myapplication.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.ui.components.EventDetailsSheet
import com.example.myapplication.ui.viewmodels.HomeViewModel
import com.example.myapplication.util.DateUtils
import kotlinx.coroutines.flow.collectLatest

@Composable
fun HomeScreen(
    onWriteClick: (Long, String) -> Unit = { _, _ -> },
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val rolesMap by viewModel.eventRoles.collectAsState()

    var selectedEventId by remember { mutableStateOf<Long?>(null) }
    val selectedEvent = selectedEventId?.let { id ->
        state.sections.flatMap { it.events }.find { it.id == id }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.toasts.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Только мои подписки", Modifier.weight(1f), fontSize = 15.sp)
                Switch(checked = state.onlySubscriptions, onCheckedChange = viewModel::setOnlySubscriptions)
            }
            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                state.error != null -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Ошибка: ${state.error}", color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = viewModel::load) { Text("Повторить") }
                }
                state.sections.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text("Пока нет мероприятий", color = Color.Gray)
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.sections.forEach { section ->
                        item(key = "h_${section.sectionType}") {
                            Text(section.sectionTitle, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                        items(section.events, key = { "${section.sectionType}_${it.id}" }) { event ->
                            HomeEventCard(event) { selectedEventId = event.id }
                        }
                    }
                }
            }
        }
    }

    selectedEvent?.let { event ->
        val roles = rolesMap[event.id] ?: emptyList()
        LaunchedEffect(event.id) {
            if (event.hasCustomRoles && roles.isEmpty()) {
                viewModel.loadEventDetails(event.id)
            }
        }
        EventDetailsSheet(
            event = event,
            roles = roles,
            onDismiss = { selectedEventId = null },
            onWriteClick = { orgId, orgName ->
                selectedEventId = null
                onWriteClick(orgId, orgName)
            },
            onActionClick = { roleId ->
                viewModel.applyForEvent(event, roleId)
            },
            onCancelClick = {
                viewModel.cancelApplication(event.id)
            }
        )
    }
}

@Composable
fun HomeEventCard(event: EventItem, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(event.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(event.organization.name, fontSize = 14.sp, color = Color(0xFF6200EE))
            Text(DateUtils.pretty(event.startTime), fontSize = 13.sp, color = Color.Gray)
            Spacer(Modifier.height(8.dp))
            Text(event.descriptionPreview ?: "Описание отсутствует",
                fontSize = 14.sp, color = Color.Gray, maxLines = 2)
        }
    }
}