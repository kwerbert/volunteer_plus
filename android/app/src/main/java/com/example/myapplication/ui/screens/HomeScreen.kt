package com.example.myapplication.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import com.example.myapplication.ui.viewmodels.DatePreset
import com.example.myapplication.ui.viewmodels.FeedFilters
import com.example.myapplication.ui.viewmodels.HomeViewModel
import com.example.myapplication.util.DateUtils
import kotlinx.coroutines.flow.collectLatest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onWriteClick: (Long, String) -> Unit = { _, _ -> },
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    val rolesMap by viewModel.eventRoles.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val filteredSections by viewModel.filteredSections.collectAsState()
    var selectedEventId by remember { mutableStateOf<Long?>(null) }
    var showFilters by remember { mutableStateOf(false) }
    val selectedEvent = selectedEventId?.let { id ->
        state.sections.flatMap { it.events }.find { it.id == id }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.toasts.collectLatest { snackbarHostState.showSnackbar(it) }
    }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.load() },
            modifier = Modifier.fillMaxSize()
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::onSearchQueryChange,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Поиск мероприятий...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    val active = state.filters.activeCount
                    FilledTonalButton(
                        onClick = { showFilters = true },
                        modifier = Modifier.height(56.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (active > 0) Color(0xFF6200EE) else Color(0xFFEDE7F6),
                            contentColor = if (active > 0) Color.White else Color(0xFF6200EE)
                        )
                    ) {
                        Text(if (active > 0) "Фильтры • $active" else "Фильтры", fontWeight = FontWeight.Medium)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Только мои подписки", Modifier.weight(1f), fontSize = 15.sp)
                    Switch(checked = state.onlySubscriptions, onCheckedChange = viewModel::setOnlySubscriptions)
                }
                if (state.filters.activeCount > 0) {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (state.filters.preset != DatePreset.ANY) {
                            AssistChip(
                                onClick = {
                                    viewModel.applyFilters(
                                        state.filters.copy(preset = DatePreset.ANY, customFrom = null, customTo = null)
                                    )
                                },
                                label = { Text(state.filters.dateLabel(), fontSize = 13.sp) },
                                trailingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = "Убрать фильтр даты", modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                        state.filters.radiusKm?.let { km ->
                            AssistChip(
                                onClick = { viewModel.applyFilters(state.filters.copy(radiusKm = null)) },
                                label = { Text("До $km км", fontSize = 13.sp) },
                                trailingIcon = {
                                    Icon(Icons.Default.Close, contentDescription = "Убрать фильтр радиуса", modifier = Modifier.size(16.dp))
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                when {
                    state.isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF6200EE))
                    }
                    state.error != null -> Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Ошибка: ${state.error}", color = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.load() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
                        ) { Text("Повторить") }
                    }
                    filteredSections.isEmpty() -> Box(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        Alignment.Center
                    ) {
                        Text(
                            if (searchQuery.isNotBlank()) "Ничего не найдено"
                            else if (state.filters.activeCount > 0) "Под фильтры ничего не подходит"
                            else "Пока нет мероприятий",
                            color = Color.Gray
                        )
                    }
                    else -> LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        filteredSections.forEach { section ->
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
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    if (showFilters) {
        FeedFilterSheet(
            current = state.filters,
            onDismiss = { showFilters = false },
            onApply = {
                viewModel.applyFilters(it)
                showFilters = false
            }
        )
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
            onActionClick = { roleId -> viewModel.applyForEvent(event, roleId) },
            onCancelClick = { viewModel.cancelApplication(event.id) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedFilterSheet(
    current: FeedFilters,
    onDismiss: () -> Unit,
    onApply: (FeedFilters) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var preset by remember { mutableStateOf(current.preset) }
    var customFrom by remember { mutableStateOf(current.customFrom) }
    var customTo by remember { mutableStateOf(current.customTo) }
    var radiusEnabled by remember { mutableStateOf(current.radiusKm != null) }
    var radius by remember { mutableFloatStateOf((current.radiusKm ?: 25).toFloat()) }
    var pickingFrom by remember { mutableStateOf(false) }
    var pickingTo by remember { mutableStateOf(false) }
    val shortFmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy", Locale("ru")) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).padding(bottom = 32.dp)
        ) {
            Text("Фильтры ленты", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            Text("Когда", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    DatePreset.ANY to "Любая дата",
                    DatePreset.TODAY to "Сегодня",
                    DatePreset.TOMORROW to "Завтра",
                    DatePreset.WEEKEND to "Выходные",
                    DatePreset.WEEK to "7 дней",
                    DatePreset.CUSTOM to "Свой период"
                ).forEach { (p, label) ->
                    FilterChip(
                        selected = preset == p,
                        onClick = {
                            preset = p
                            if (p == DatePreset.CUSTOM && customFrom == null) pickingFrom = true
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF6200EE),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
            if (preset == DatePreset.CUSTOM) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickingFrom = true }, modifier = Modifier.weight(1f)) {
                        Text(customFrom?.format(shortFmt) ?: "Начало")
                    }
                    OutlinedButton(onClick = { pickingTo = true }, modifier = Modifier.weight(1f)) {
                        Text(customTo?.format(shortFmt) ?: "Конец")
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Радиус поиска", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Switch(checked = radiusEnabled, onCheckedChange = { radiusEnabled = it })
            }
            if (radiusEnabled) {
                Text("До ${radius.toInt()} км", fontSize = 14.sp, color = Color(0xFF6200EE), fontWeight = FontWeight.Medium)
                Slider(
                    value = radius,
                    onValueChange = { radius = it },
                    valueRange = 1f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF6200EE),
                        activeTrackColor = Color(0xFF6200EE)
                    )
                )
            }
            Text(
                "Радиус считается от геолокации, сохранённой в вашем профиле.",
                fontSize = 12.sp,
                color = Color.Gray
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        preset = DatePreset.ANY
                        customFrom = null
                        customTo = null
                        radiusEnabled = false
                        radius = 25f
                    },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Сбросить") }
                Button(
                    onClick = {
                        onApply(
                            FeedFilters(
                                preset = preset,
                                customFrom = customFrom,
                                customTo = customTo,
                                radiusKm = if (radiusEnabled) radius.toInt() else null
                            )
                        )
                    },
                    enabled = preset != DatePreset.CUSTOM ||
                            (customFrom != null && customTo != null && !customTo!!.isBefore(customFrom)),
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
                ) { Text("Применить") }
            }
        }
    }

    if (pickingFrom || pickingTo) {
        val initial = (if (pickingFrom) customFrom else customTo)
            ?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { pickingFrom = false; pickingTo = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                        if (pickingFrom) {
                            customFrom = date
                            if (customTo == null || customTo!!.isBefore(date)) customTo = date
                            pickingFrom = false
                            pickingTo = true
                        } else {
                            customTo = date
                            pickingTo = false
                        }
                    } else {
                        pickingFrom = false
                        pickingTo = false
                    }
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { pickingFrom = false; pickingTo = false }) { Text("Отмена") }
            }
        ) { DatePicker(state = pickerState) }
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
            Text(
                event.descriptionPreview ?: "Описание отсутствует",
                fontSize = 14.sp,
                color = Color.Gray,
                maxLines = 2
            )
        }
    }
}