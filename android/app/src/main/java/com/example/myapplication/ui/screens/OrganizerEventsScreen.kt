package com.example.myapplication.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.data.models.OrganizationInfo
import com.example.myapplication.ui.viewmodels.ProfileViewModel

// Добавили поля профиля волонтера в модель участника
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
    val events by viewModel.organizedEvents.collectAsState()
    val orgName by viewModel.myOrganizationName.collectAsState()
    
    var selectedTab by remember { mutableIntStateOf(0) }
    var showParticipantsFor by remember { mutableStateOf<EventItem?>(null) }
    var detailsEvent by remember { mutableStateOf<EventItem?>(null) }
    var editEvent by remember { mutableStateOf<EventItem?>(null) }
    var isCreatingEvent by remember { mutableStateOf(false) }

    // Моковые участники с заполненными данными профиля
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

    val currentEvents = events.filter { if (selectedTab == 0) !it.isPast else it.isPast }

    if (isCreatingEvent || editEvent != null) {
        EditEventScreen(
            event = editEvent,
            orgName = orgName,
            onBackClick = { 
                viewModel.isOrganizerSubScreenOpen.value = false
                isCreatingEvent = false
                editEvent = null 
            },
            onSaveClick = { updatedEvent ->
                if (isCreatingEvent) {
                    viewModel.addEvent(updatedEvent)
                    isCreatingEvent = false
                } else {
                    viewModel.updateEvent(updatedEvent)
                    editEvent = null
                    detailsEvent = updatedEvent
                }
            }
        )
    } else if (detailsEvent != null) {
        OrganizerEventDetailsPage(
            event = detailsEvent!!,
            onBackClick = { viewModel.isOrganizerSubScreenOpen.value = false; detailsEvent = null },
            onEditClick = { viewModel.isOrganizerSubScreenOpen.value = true; editEvent = detailsEvent }
        )
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TabRow(selectedTabIndex = selectedTab, containerColor = Color.White, contentColor = Color(0xFF6200EE)) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Предстоящие") })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Прошедшие") })
                }

                if (currentEvents.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Мероприятий пока нет", color = Color.Gray)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, bottom = 88.dp)) {
                        items(currentEvents) { event ->
                            OrganizerEventCard(
                                event = event,
                                confirmedCount = participants.count { it.status == "Подтвержден" },
                                pendingCount = participants.count { it.status == "Ожидает" },
                                onDetailsClick = { viewModel.isOrganizerSubScreenOpen.value = true; detailsEvent = event },
                                onParticipantsClick = { showParticipantsFor = event }
                            )
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = { viewModel.isOrganizerSubScreenOpen.value = true; isCreatingEvent = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                    containerColor = Color(0xFF6200EE)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Создать", tint = Color.White)
                }
            }
        }
    }

    if (showParticipantsFor != null) {
        ParticipantsSheet(event = showParticipantsFor!!, participants = participants, onDismiss = { showParticipantsFor = null })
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
            Text(text = event.startTime, fontSize = 14.sp, color = Color(0xFF6200EE))
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = event.descriptionPreview ?: "", fontSize = 14.sp, color = Color.Gray, maxLines = 2)
            Spacer(modifier = Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDetailsClick, modifier = Modifier.weight(1f)) { Text("Подробнее") }
                Button(onClick = onParticipantsClick, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6200EE))) {
                    Text("Участники ($confirmedCount/${event.requiredVolunteers ?: 0})")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (!event.isPast) Text("Ожидают: $pendingCount", fontSize = 12.sp, color = Color(0xFFFFA000), fontWeight = FontWeight.Medium)
                else Text("Завершено", fontSize = 12.sp, color = Color.Gray)
                Text("Нужно: ${event.requiredVolunteers ?: 0}", fontSize = 12.sp, color = Color.Gray)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrganizerEventDetailsPage(event: EventItem, onBackClick: () -> Unit, onEditClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(Color.White)) {
        TopAppBar(
            title = { Text("Детали", color = Color.White) },
            navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF6200EE))
        )
        Column(modifier = Modifier.padding(24.dp).weight(1f).verticalScroll(rememberScrollState())) {
            Text(text = event.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "📅 ${event.startTime}", fontSize = 16.sp, color = Color(0xFF6200EE))
            Spacer(modifier = Modifier.height(24.dp))
            Text("Что делать", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text = event.whatToDo ?: "—", fontSize = 15.sp, color = Color.DarkGray)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Требования", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text = event.volunteerRequirements ?: "—", fontSize = 15.sp, color = Color.DarkGray)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Нужно человек", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text = "${event.requiredVolunteers ?: 0}", fontSize = 15.sp, color = Color.DarkGray)
            Spacer(modifier = Modifier.height(16.dp))
            Text("Волонтерские часы", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text = "${event.hoursReward ?: 0} ч.", fontSize = 15.sp, color = Color(0xFF4CAF50))
            Spacer(modifier = Modifier.height(16.dp))
            Text("Доп. информация", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text = event.additionalInfo ?: "—", fontSize = 15.sp, color = Color.DarkGray)
        }
        Button(
            onClick = onEditClick,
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
    orgName: String,
    onBackClick: () -> Unit,
    onSaveClick: (EventItem) -> Unit
) {
    var title by remember { mutableStateOf(event?.title ?: "") }
    var startTime by remember { mutableStateOf(event?.startTime ?: "") }
    var whatToDo by remember { mutableStateOf(event?.whatToDo ?: "") }
    var requirements by remember { mutableStateOf(event?.volunteerRequirements ?: "") }
    var volunteersCount by remember { mutableStateOf(event?.requiredVolunteers?.toString() ?: "") }
    var additionalInfo by remember { mutableStateOf(event?.additionalInfo ?: "") }
    var hoursReward by remember { mutableStateOf(event?.hoursReward?.toString() ?: "") }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus(); keyboardController?.show() }

    Column(modifier = Modifier.fillMaxSize().background(Color.White).imePadding()) {
        TopAppBar(
            title = { Text(if (event == null) "Создание" else "Редактирование", color = Color.White) },
            navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF6200EE))
        )
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp)) {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Название") }, modifier = Modifier.fillMaxWidth().focusRequester(focusRequester), singleLine = true)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(value = startTime, onValueChange = { startTime = it }, label = { Text("Дата/время") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(value = whatToDo, onValueChange = { whatToDo = it }, label = { Text("Что делать") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(value = requirements, onValueChange = { requirements = it }, label = { Text("Требования") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(value = volunteersCount, onValueChange = { volunteersCount = it }, label = { Text("Нужно человек") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(value = hoursReward, onValueChange = { hoursReward = it }, label = { Text("Часы") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(modifier = Modifier.height(16.dp))
            OutlinedTextField(value = additionalInfo, onValueChange = { additionalInfo = it }, label = { Text("Доп. инфо") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
        }
        Button(
            onClick = {
                val newEvent = event?.copy(
                    title = title, startTime = startTime, whatToDo = whatToDo,
                    volunteerRequirements = requirements,
                    requiredVolunteers = volunteersCount.toIntOrNull() ?: 0,
                    additionalInfo = additionalInfo,
                    hoursReward = hoursReward.toIntOrNull() ?: 0
                ) ?: EventItem(
                    id = System.currentTimeMillis(),
                    title = title,
                    organization = OrganizationInfo(1L, orgName),
                    startTime = startTime,
                    descriptionPreview = "Новое",
                    whatToDo = whatToDo,
                    volunteerRequirements = requirements,
                    requiredVolunteers = volunteersCount.toIntOrNull() ?: 0,
                    additionalInfo = additionalInfo,
                    hoursReward = hoursReward.toIntOrNull() ?: 0,
                    isPast = false
                )
                onSaveClick(newEvent)
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
        ) { Text(if (event == null) "Создать" else "Сохранить", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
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
                    Text("Нужно: ${event.requiredVolunteers ?: 0}", fontSize = 14.sp, color = Color.Gray)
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
                // ЭКРАН ДЕТАЛЕЙ УЧАСТНИКА
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selectedParticipant = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color(0xFF6200EE)) }
                    Text("Информация", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6200EE))
                }
                Spacer(Modifier.height(16.dp))
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F5))) {
                    Column(Modifier.padding(16.dp)) {
                        Text(selectedParticipant!!.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(16.dp))
                        
                        // Основная информация
                        Text("Роль:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(selectedParticipant!!.role, fontSize = 16.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Телефон:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(selectedParticipant!!.phone, fontSize = 16.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Email:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(selectedParticipant!!.email, fontSize = 16.sp)
                        Spacer(Modifier.height(8.dp))
                        
                        // ДОБАВЛЕННЫЕ ПОЛЯ ПРОФИЛЯ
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

                        // Стаж
                        Text("Общий стаж:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("${selectedParticipant!!.totalHours} ч.", fontSize = 16.sp, color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Статус:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(selectedParticipant!!.status, fontSize = 16.sp, color = if (selectedParticipant!!.status == "Подтвержден") Color(0xFF4CAF50) else Color(0xFFFFA000))
                        
                        if (selectedParticipant!!.status == "Ожидает") {
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { 
                                    val i = participants.indexOfFirst { it.id == selectedParticipant!!.id }; 
                                    if (i != -1) { 
                                        val u = participants[i].copy(status = "Подтвержден"); 
                                        participants[i] = u; 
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
