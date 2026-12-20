package com.example.myapplication.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.myapplication.data.api.EventUpdate
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.ui.viewmodels.ProfileViewModel
import com.example.myapplication.util.DateUtils
import kotlinx.coroutines.flow.collectLatest
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Участники пока мок — публичных эндпоинтов нет
data class Participant(
    val id: Long,
    val name: String,
    val role: String,
    val phone: String,
    val email: String,
    val status: String,
    val totalHours: Int,
    val isHoursAssigned: Boolean = false,
    val birthYear: String = "",
    val profession: String = "",
    val skills: String = "",
    val comments: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizerEventsScreen(
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val upcoming by viewModel.organizerUpcoming.collectAsState()
    val past by viewModel.organizerPast.collectAsState()
    val isLoading by viewModel.organizerEventsLoading.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showParticipantsFor by remember { mutableStateOf<EventItem?>(null) }
    var detailsEvent by remember { mutableStateOf<EventItem?>(null) }
    var editEvent by remember { mutableStateOf<EventItem?>(null) }
    var isCreatingEvent by remember { mutableStateOf(false) }

    val participants = remember {
        mutableStateListOf(
            Participant(1, "Анна Смирнова", "Волонтер", "+7 (999) 123-45-67", "anna@example.com", "Подтвержден", 124,
                birthYear = "1998", profession = "Врач", skills = "Первая помощь, Вождение", comments = "Готова помогать в любое время!"),
            Participant(2, "Петр Иванов", "Фотограф", "+7 (999) 765-43-21", "petr@example.com", "Подтвержден", 87,
                birthYear = "2002", profession = "Студент", skills = "Фотография, Видеосъемка", comments = "Снимаю мероприятия бесплатно."),
            Participant(3, "Мария Сидорова", "Волонтер", "+7 (999) 111-22-33", "maria@example.com", "Ожидает", 15,
                birthYear = "2005", profession = "Школьница", skills = "Организация, Общение", comments = "Хочу помочь природе.")
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.toasts.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val currentEvents = if (selectedTab == 0) upcoming else past

    Box(modifier = Modifier.fillMaxSize()) {
        if (isCreatingEvent || editEvent != null) {
            EditEventScreen(
                event = editEvent,
                onBackClick = {
                    if (isCreatingEvent) {
                        isCreatingEvent = false
                        viewModel.isOrganizerSubScreenOpen.value = false
                    } else {
                        // Назад из редактирования → возвращаемся к деталям, флаг остаётся
                        editEvent = null
                    }
                },
                onCreate = { title, description, location, maxParticipants, hours, startIso, endIso ->
                    viewModel.createEvent(title, description, location, maxParticipants, hours, startIso, endIso) {
                        isCreatingEvent = false
                        // Багфикс: после сохранения нового события прячем суб-экран
                        viewModel.isOrganizerSubScreenOpen.value = false
                    }
                },
                onUpdate = { update ->
                    val eventId = editEvent?.id
                    if (eventId != null) {
                        viewModel.updateEvent(eventId, update) { updated ->
                            editEvent = null
                            detailsEvent = updated
                        }
                    }
                },
                onCancelEvent = {
                    val eventId = editEvent?.id
                    if (eventId != null) {
                        viewModel.cancelEvent(eventId) {
                            editEvent = null
                            detailsEvent = null
                            viewModel.isOrganizerSubScreenOpen.value = false
                        }
                    }
                }
            )
        } else if (detailsEvent != null) {
            OrganizerEventDetailsPage(
                event = detailsEvent!!,
                viewModel = viewModel,
                onBackClick = {
                    viewModel.isOrganizerSubScreenOpen.value = false
                    detailsEvent = null
                },
                onEditClick = {
                    viewModel.isOrganizerSubScreenOpen.value = true
                    editEvent = detailsEvent
                }
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                TabRow(selectedTabIndex = selectedTab, containerColor = Color.White, contentColor = Color(0xFF6200EE)) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Предстоящие") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Прошедшие") })
                }
                when {
                    isLoading && currentEvents.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF6200EE))
                    }
                    currentEvents.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Мероприятий пока нет", color = Color.Gray)
                    }
                    else -> LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, bottom = 88.dp)) {
                        items(currentEvents, key = { it.id }) { event ->
                            OrganizerEventCard(
                                event = event,
                                confirmedCount = participants.count { it.status == "Подтвержден" },
                                pendingCount = participants.count { it.status == "Ожидает" },
                                onDetailsClick = {
                                    viewModel.isOrganizerSubScreenOpen.value = true
                                    detailsEvent = event
                                },
                                onParticipantsClick = { showParticipantsFor = event }
                            )
                        }
                    }
                }
            }
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        viewModel.isOrganizerSubScreenOpen.value = true
                        isCreatingEvent = true
                    },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                    containerColor = Color(0xFF6200EE)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Создать", tint = Color.White)
                }
            }
        }

        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))

        if (showParticipantsFor != null) {
            ParticipantsSheet(event = showParticipantsFor!!, participants = participants, onDismiss = { showParticipantsFor = null })
        }
    }
}

@Composable
fun OrganizerEventCard(
    event: EventItem,
    confirmedCount: Int,
    pendingCount: Int,
    onDetailsClick: () -> Unit,
    onParticipantsClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = event.title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text = DateUtils.pretty(event.startTime), fontSize = 14.sp, color = Color(0xFF6200EE))
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = event.descriptionPreview ?: "", fontSize = 14.sp, color = Color.Gray, maxLines = 2)
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDetailsClick, modifier = Modifier.weight(1f)) { Text("Подробнее") }
                Button(
                    onClick = onParticipantsClick,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
                ) {
                    Text("Участники ($confirmedCount/${event.maxParticipants ?: 0})")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (!event.isPast) {
                    Text("Ожидают: $pendingCount", fontSize = 12.sp, color = Color(0xFFFFA000), fontWeight = FontWeight.Medium)
                } else if (event.status == "cancelled") {
                    Text("Отменено", fontSize = 12.sp, color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold)
                } else {
                    Text("Завершено", fontSize = 12.sp, color = Color.Gray)
                }
                Text("Нужно: ${event.maxParticipants ?: 0}", fontSize = 12.sp, color = Color.Gray)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizerEventDetailsPage(
    event: EventItem,
    viewModel: ProfileViewModel,
    onBackClick: () -> Unit,
    onEditClick: () -> Unit
) {
    // В списке roles пустые — часы и счётчики только из детали
    var detail by remember(event) { mutableStateOf<EventItem?>(null) }
    var detailLoading by remember(event) { mutableStateOf(true) }

    LaunchedEffect(event) {
        viewModel.loadEventDetail(
            event.id,
            onSuccess = {
                detail = it
                detailLoading = false
            },
            onFailure = { detailLoading = false }
        )
    }

    val shown = detail ?: event
    val registeredCount = detail?.roles?.sumOf { it.registeredCount }
    val hoursValue = detail?.roles?.firstOrNull()?.hoursValue

    Column(modifier = Modifier.fillMaxSize().background(Color.White)) {
        TopAppBar(
            title = { Text("Детали", color = Color.White) },
            navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF6200EE))
        )
        Column(modifier = Modifier.padding(24.dp).weight(1f).verticalScroll(rememberScrollState())) {
            Text(text = shown.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "📅 ${DateUtils.pretty(shown.startTime)}", fontSize = 16.sp, color = Color(0xFF6200EE))
            if (shown.status == "cancelled") {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Отменено", fontSize = 14.sp, color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold)
            } else if (shown.status == "completed") {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Завершено", fontSize = 14.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text("Описание", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = shown.descriptionPreview ?: "—", fontSize = 15.sp, color = Color.DarkGray)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Место", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = shown.location ?: "—", fontSize = 15.sp, color = Color.DarkGray)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Участники", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            if (detailLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color(0xFF6200EE),
                    strokeWidth = 2.dp
                )
            } else {
                Text(text = "Зарегистрировано: ${registeredCount ?: 0} / ${shown.maxParticipants ?: 0}", fontSize = 15.sp, color = Color.DarkGray)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text("Волонтерские часы", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = hoursValue?.let { "${formatHours(it)} ч." } ?: "—",
                fontSize = 15.sp,
                color = Color(0xFF4CAF50)
            )
        }
        Button(
            onClick = onEditClick,
            enabled = shown.status == "active",
            modifier = Modifier.fillMaxWidth().padding(24.dp).height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))
        ) { Text("Редактировать", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditEventScreen(
    event: EventItem?,
    onBackClick: () -> Unit,
    onCreate: (title: String, description: String, location: String, maxParticipants: Int, hours: Float, startIso: String, endIso: String?) -> Unit,
    onUpdate: (EventUpdate) -> Unit,
    onCancelEvent: () -> Unit = {}
) {
    var title by remember { mutableStateOf(event?.title.orEmpty()) }
    var description by remember { mutableStateOf(event?.descriptionPreview.orEmpty()) }
    var location by remember { mutableStateOf(event?.location.orEmpty()) }
    var participants by remember { mutableStateOf(event?.maxParticipants?.toString().orEmpty()) }
    // «Часы» — только при создании (в PATCH ролей нет)
    var hours by remember { mutableStateOf(event?.roles?.firstOrNull()?.hoursValue?.let(::formatHours).orEmpty()) }

    var startDateTime by remember { mutableStateOf(event?.startTime?.let(::parseToLocal)) }
    var endDateTime by remember { mutableStateOf(event?.endTime?.let(::parseToLocal)) }
    var specifyEnd by remember { mutableStateOf(event?.endTime?.isNotBlank() == true) }
    var formError by remember { mutableStateOf<String?>(null) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var pendingDateMillis by remember { mutableStateOf<Long?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(Color.White).imePadding()) {
        TopAppBar(
            title = { Text(if (event == null) "Создание" else "Редактирование", color = Color.White) },
            navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF6200EE))
        )
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; formError = null },
                label = { Text("Название") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(16.dp))

            // Начало: DatePicker + TimePicker
            Text("Начало *", fontSize = 14.sp, color = Color.Gray)
            Spacer(modifier = Modifier.height(4.dp))
            Card(
                onClick = { showStartDatePicker = true },
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F9F9))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = startDateTime?.format(displayFormatter) ?: "Выберите дату и время",
                        fontSize = 16.sp,
                        color = if (startDateTime != null) Color.Black else Color.Gray
                    )
                }
            }
            val startForHint = startDateTime
            if (event == null && startForHint != null && !startForHint.isAfter(LocalDateTime.now())) {
                Text(
                    text = "Выбранная дата в прошлом",
                    color = Color.Red,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Конец — опционально
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = specifyEnd,
                    onCheckedChange = {
                        specifyEnd = it
                        if (!it) endDateTime = null
                    }
                )
                Text("Окончание (опционально)", fontSize = 14.sp)
            }
            if (specifyEnd) {
                Card(
                    onClick = { showEndDatePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F9F9))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = endDateTime?.format(displayFormatter) ?: "Выберите дату и время",
                            fontSize = 16.sp,
                            color = if (endDateTime != null) Color.Black else Color.Gray
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Место") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(
                value = participants,
                onValueChange = { participants = it.filter { c -> c.isDigit() } },
                label = { Text("Нужно человек") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Spacer(modifier = Modifier.height(16.dp))
            if (event == null) {
                OutlinedTextField(
                    value = hours,
                    onValueChange = { hours = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Волонтерские часы") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (formError != null) {
                Text(formError ?: "", color = Color.Red, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        if (event != null) {
            OutlinedButton(
                onClick = onCancelEvent,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(50.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD32F2F))
            ) { Text("Отменить мероприятие", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
        Button(
            onClick = {
                val maxP = participants.trim().toIntOrNull()
                val start = startDateTime
                val end = endDateTime
                val hoursValue = hours.trim().toFloatOrNull()
                when {
                    title.trim().length < 3 -> formError = "Название должно быть не короче 3 символов"
                    start == null -> formError = "Выберите дату и время начала"
                    maxP == null || maxP < 1 -> formError = "Укажите, сколько человек нужно"
                    event == null && (hoursValue == null || hoursValue <= 0f) -> formError = "Укажите волонтерские часы"
                    // Клиентская проверка «не в прошлом» — только для создания (иначе бэк вернёт 400)
                    event == null && !start.isAfter(LocalDateTime.now()) -> formError = "Нельзя создать мероприятие в прошлом"
                    specifyEnd && end != null && !end.isAfter(start) -> formError = "Окончание должно быть позже начала"
                    else -> {
                        formError = null
                        if (event == null) {
                            onCreate(
                                title.trim(),
                                description.trim(),
                                location.trim(),
                                maxP,
                                hoursValue ?: 0f,
                                start.toIso(),
                                if (specifyEnd) end?.toIso() else null
                            )
                        } else {
                            onUpdate(
                                EventUpdate(
                                    title = title.trim(),
                                    description = description.trim(),
                                    startDate = start.toIso(),
                                    endDate = if (specifyEnd) end?.toIso() else null,
                                    location = location.trim(),
                                    maxParticipants = maxP
                                )
                            )
                        }
                    }
                }
            },
            enabled = title.trim().length >= 3 &&
                    startDateTime != null &&
                    participants.trim().toIntOrNull() != null &&
                    (event != null || hours.trim().toFloatOrNull() != null),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
        ) { Text(if (event == null) "Создать" else "Сохранить", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }

    // --- ПИКЕРЫ ---
    if (showStartDatePicker || showEndDatePicker) {
        val forEnd = showEndDatePicker
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = (if (forEnd) endDateTime else startDateTime)
                ?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = {
                showStartDatePicker = false
                showEndDatePicker = false
            },
            confirmButton = {
                TextButton(onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        pendingDateMillis = millis
                        if (forEnd) {
                            showEndDatePicker = false
                            showEndTimePicker = true
                        } else {
                            showStartDatePicker = false
                            showStartTimePicker = true
                        }
                    }
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showStartDatePicker = false
                    showEndDatePicker = false
                }) { Text("Отмена") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showStartTimePicker || showEndTimePicker) {
        val forEnd = showEndTimePicker
        val current = if (forEnd) endDateTime else startDateTime
        val timePickerState = rememberTimePickerState(
            initialHour = current?.hour ?: 12,
            initialMinute = current?.minute ?: 0,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = {
                showStartTimePicker = false
                showEndTimePicker = false
                pendingDateMillis = null
            },
            title = { Text("Время") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pendingDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                        val dateTime = LocalDateTime.of(date, LocalTime.of(timePickerState.hour, timePickerState.minute))
                        if (forEnd) endDateTime = dateTime else startDateTime = dateTime
                        formError = null
                    }
                    pendingDateMillis = null
                    showStartTimePicker = false
                    showEndTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingDateMillis = null
                    showStartTimePicker = false
                    showEndTimePicker = false
                }) { Text("Отмена") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParticipantsSheet(event: EventItem, participants: SnapshotStateList<Participant>, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedParticipant by remember { mutableStateOf<Participant?>(null) }
    val displayParticipants = if (event.isPast) participants.filter { it.status == "Подтвержден" } else participants

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 32.dp)) {
            if (selectedParticipant == null) {
                Text("Участники: ${event.title}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Нужно: ${event.maxParticipants ?: 0}", fontSize = 14.sp, color = Color.Gray)
                    Text("Подтв.: ${displayParticipants.size}", fontSize = 14.sp, color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                    if (!event.isPast) Text("Ожид.: ${participants.count { it.status == "Ожидает" }}", fontSize = 14.sp, color = Color(0xFFFFA000))
                }
                HorizontalDivider()
                if (event.isPast) {
                    Button(
                        onClick = { for (i in participants.indices) if (participants[i].status == "Подтвержден") participants[i] = participants[i].copy(isHoursAssigned = true) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                    ) { Icon(Icons.Default.Check, null); Spacer(Modifier.width(8.dp)); Text("Проставить часы всем") }
                }
                displayParticipants.forEach { p ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { selectedParticipant = p },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F9F9))
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Person, null, tint = Color.Gray)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("Роль: ${p.role}", fontSize = 13.sp, color = Color.Gray)
                            }
                            if (event.isPast) {
                                Button(
                                    onClick = { val i = participants.indexOfFirst { it.id == p.id }; if (i != -1) participants[i] = participants[i].copy(isHoursAssigned = true) },
                                    enabled = !p.isHoursAssigned,
                                    modifier = Modifier.height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = if (p.isHoursAssigned) Color.LightGray else Color(0xFF6200EE))
                                ) { Text(if (p.isHoursAssigned) "✓" else "Часы", fontSize = 12.sp) }
                            } else {
                                Text(p.status, fontSize = 12.sp, color = if (p.status == "Подтвержден") Color(0xFF4CAF50) else Color(0xFFFFA000))
                            }
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selectedParticipant = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color(0xFF6200EE)) }
                    Text("Информация", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6200EE))
                }
                Spacer(Modifier.height(16.dp))
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F5))) {
                    Column(Modifier.padding(16.dp)) {
                        Text(selectedParticipant!!.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(16.dp))
                        Text("Роль:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(selectedParticipant!!.role, fontSize = 16.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Телефон:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(selectedParticipant!!.phone, fontSize = 16.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Email:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(selectedParticipant!!.email, fontSize = 16.sp)
                        Spacer(Modifier.height(8.dp))
                        if (selectedParticipant!!.birthYear.isNotEmpty()) {
                            Text("Год рождения:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(selectedParticipant!!.birthYear, fontSize = 16.sp)
                            Spacer(Modifier.height(8.dp))
                        }
                        if (selectedParticipant!!.profession.isNotEmpty()) {
                            Text("Профессия:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(selectedParticipant!!.profession, fontSize = 16.sp)
                            Spacer(Modifier.height(8.dp))
                        }
                        if (selectedParticipant!!.skills.isNotEmpty()) {
                            Text("Навыки:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(selectedParticipant!!.skills, fontSize = 16.sp)
                            Spacer(Modifier.height(8.dp))
                        }
                        if (selectedParticipant!!.comments.isNotEmpty()) {
                            Text("О себе:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(selectedParticipant!!.comments, fontSize = 16.sp)
                            Spacer(Modifier.height(8.dp))
                        }
                        Text("Общий стаж:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("${selectedParticipant!!.totalHours} ч.", fontSize = 16.sp, color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Статус:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(selectedParticipant!!.status, fontSize = 16.sp, color = if (selectedParticipant!!.status == "Подтвержден") Color(0xFF4CAF50) else Color(0xFFFFA000))
                        if (selectedParticipant!!.status == "Ожидает") {
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    val i = participants.indexOfFirst { it.id == selectedParticipant!!.id }
                                    if (i != -1) {
                                        val u = participants[i].copy(status = "Подтвержден")
                                        participants[i] = u
                                        selectedParticipant = u
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                            ) { Text("Подтвердить") }
                        }
                    }
                }
            }
        }
    }
}

// --- Хелперы дат/часов ---

private val displayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale("ru"))

private fun LocalDateTime.toIso(): String =
    atZone(ZoneId.systemDefault()).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

private fun parseToLocal(iso: String): LocalDateTime? = try {
    LocalDateTime.parse(iso.removeSuffix("Z"))
} catch (e: Exception) {
    try {
        OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
    } catch (e2: Exception) {
        null
    }
}

private fun formatHours(value: Float): String =
    if (value == value.toLong().toFloat()) "${value.toLong()}" else value.toString()