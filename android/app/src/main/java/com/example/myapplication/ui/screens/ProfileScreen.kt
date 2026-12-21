package com.example.myapplication.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.myapplication.data.models.EventItem
import com.example.myapplication.ui.components.EventDetailsSheet
import com.example.myapplication.ui.components.OrganizationDetailsSheet
import com.example.myapplication.ui.viewmodels.OrganizationItem
import com.example.myapplication.ui.viewmodels.ProfileViewModel
import com.example.myapplication.ui.viewmodels.UserRole
import com.example.myapplication.util.DateUtils
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = hiltViewModel(),
    onWriteClick: (Long, String) -> Unit = { _, _ -> },
    onLogoutClick: () -> Unit = {}
) {
    val name by viewModel.userName.collectAsState()
    val email by viewModel.userEmail.collectAsState()
    val hours by viewModel.totalHours.collectAsState()
    val orgs by viewModel.organizationsCount.collectAsState()
    val role by viewModel.currentRole.collectAsState()
    val myOrganization by viewModel.myOrganization.collectAsState()
    val myOrgName by viewModel.myOrganizationName.collectAsState()
    val myOrgDesc by viewModel.myOrganizationDesc.collectAsState()
    val mySubscriptions by viewModel.mySubscriptions.collectAsState()
    val registeredEvents by viewModel.registeredEvents.collectAsState()
    val pastEvents by viewModel.pastEvents.collectAsState()
    val isEditProfileOpen by viewModel.isEditProfileOpen.collectAsState()
    val isOrgFormOpen by viewModel.isOrgFormOpen.collectAsState()
    val isRefreshing by viewModel.profileRefreshing.collectAsState()
    val birthYear by viewModel.birthYear.collectAsState()
    val profession by viewModel.profession.collectAsState()
    val skills by viewModel.skills.collectAsState()
    val comments by viewModel.comments.collectAsState()

    var showSubscriptionsSheet by remember { mutableStateOf(false) }
    var selectedSubscription by remember { mutableStateOf<OrganizationItem?>(null) }
    var showMyOrgDetails by remember { mutableStateOf(false) }
    var selectedEventTab by remember { mutableIntStateOf(0) }
    var selectedEvent by remember { mutableStateOf<EventItem?>(null) }
    var showLogoutDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.toasts.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }
    val scope = rememberCoroutineScope()
    val canBeOrganizer by viewModel.canBeOrganizer.collectAsState()

    if (isOrgFormOpen) {
        OrganizationFormScreen(
            initialName = myOrgName,
            initialDesc = myOrgDesc,
            onSaveClick = { newName, newDesc ->
                scope.launch {
                    if (viewModel.saveOrganization(newName, newDesc)) viewModel.isOrgFormOpen.value = false
                }
            }
        )
    } else if (isEditProfileOpen) {
        EditProfileScreen(
            initialName = name,
            initialBirthYear = birthYear,
            initialProfession = profession,
            initialSkills = skills,
            initialComments = comments,
            onSaveClick = { newName, newYear, newProf, newSkills, newComments ->
                scope.launch {
                    viewModel.saveProfile(newName, newYear, newProf, newSkills, newComments)
                }
            }
        )
    } else {
        Box(Modifier.fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshProfile() },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item {
                        Box(
                            modifier = Modifier.size(96.dp).clip(CircleShape).background(Color(0xFFE0E0E0)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Person, contentDescription = "Аватар", modifier = Modifier.size(64.dp), tint = Color.Gray)
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(text = name.ifEmpty { "Загрузка…" }, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(text = email, fontSize = 14.sp, color = Color.Gray)
                        Spacer(modifier = Modifier.height(16.dp))
                        if (canBeOrganizer) {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                SegmentedButton(
                                    selected = role == UserRole.VOLUNTEER,
                                    onClick = { viewModel.switchRole(UserRole.VOLUNTEER) },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    colors = SegmentedButtonDefaults.colors(activeContainerColor = Color(0xFF6200EE), activeContentColor = Color.White)
                                ) { Text("Волонтер") }
                                SegmentedButton(
                                    selected = role == UserRole.ORGANIZER,
                                    onClick = { viewModel.switchRole(UserRole.ORGANIZER) },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    colors = SegmentedButtonDefaults.colors(activeContainerColor = Color(0xFF6200EE), activeContentColor = Color.White)
                                ) { Text("Организатор") }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }

                    if (role == UserRole.VOLUNTEER && (birthYear.isNotEmpty() || profession.isNotEmpty() || skills.isNotEmpty() || comments.isNotEmpty())) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F9F9))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("Обо мне", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (birthYear.isNotEmpty()) Text("Год рождения: $birthYear", fontSize = 14.sp)
                                    if (profession.isNotEmpty()) Text("Профессия: $profession", fontSize = 14.sp)
                                    if (skills.isNotEmpty()) Text("Навыки: $skills", fontSize = 14.sp)
                                    if (comments.isNotEmpty()) Text("О себе: $comments", fontSize = 14.sp)
                                }
                            }
                        }
                    }

                    if (role == UserRole.ORGANIZER) {
                        item {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 16.dp)
                                    .clickable {
                                        if (myOrgName.isEmpty()) viewModel.isOrgFormOpen.value = true else showMyOrgDetails = true
                                    },
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF3E5F5))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(if (myOrgName.isEmpty()) "Создать организацию" else "Моя организация", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6200EE))
                                        Text(if (myOrgName.isEmpty()) "+" else "Подробнее >", fontSize = 14.sp, color = Color.Gray)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (myOrgName.isEmpty()) {
                                        Text("У вас пока нет организации. Нажмите, чтобы создать.", fontSize = 14.sp, color = Color.DarkGray)
                                    } else {
                                        Text(text = myOrgName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                        Text(text = myOrgDesc, fontSize = 14.sp, color = Color.DarkGray, maxLines = 2)
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F5))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("Моя статистика", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(text = hours, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6200EE))
                                            Text(text = "Всего часов", fontSize = 12.sp, color = Color.Gray)
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(text = orgs.toString(), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6200EE))
                                            Text(text = "Организаций", fontSize = 12.sp, color = Color.Gray)
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                        item {
                            Text(
                                text = "Мои мероприятия", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            TabRow(selectedTabIndex = selectedEventTab, containerColor = Color.White, contentColor = Color(0xFF6200EE)) {
                                Tab(selected = selectedEventTab == 0, onClick = { selectedEventTab = 0 }, text = { Text("Предстоящие (${registeredEvents.size})") })
                                Tab(selected = selectedEventTab == 1, onClick = { selectedEventTab = 1 }, text = { Text("Прошедшие (${pastEvents.size})") })
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        val currentEvents = if (selectedEventTab == 0) registeredEvents else pastEvents
                        if (currentEvents.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                    Text("Здесь пока пусто", color = Color.Gray)
                                }
                            }
                        } else {
                            items(currentEvents) { event ->
                                ProfileEventCard(event = event, onClick = { selectedEvent = event })
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Настройки", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Card(modifier = Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                            Column {
                                SettingsRow(text = "Редактировать профиль", onClick = { viewModel.isEditProfileOpen.value = true })
                                HorizontalDivider()
                                if (role == UserRole.VOLUNTEER) {
                                    SettingsRow(text = "Мои подписки", onClick = { showSubscriptionsSheet = true })
                                    HorizontalDivider()
                                }
                                SettingsRow(text = "Уведомления", onClick = {})
                                HorizontalDivider()
                                SettingsRow(
                                    text = "Выйти из аккаунта",
                                    textColor = Color(0xFFD32F2F),
                                    onClick = { showLogoutDialog = true }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    if (!canBeOrganizer) {
                        item {
                            OutlinedButton(
                                onClick = { viewModel.requestOrganizerRole() },
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Стать организатором", fontSize = 16.sp) }
                        }
                    }
                }
            }
            SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    if (showSubscriptionsSheet) {
        MySubscriptionsSheet(
            subscriptions = mySubscriptions,
            onDismiss = { showSubscriptionsSheet = false },
            onOrgClick = { org ->
                showSubscriptionsSheet = false
                selectedSubscription = org
            }
        )
    }

    if (selectedSubscription != null) {
        OrganizationDetailsSheet(
            org = selectedSubscription!!,
            onDismiss = { selectedSubscription = null },
            onSubscribeClick = {
                viewModel.unsubscribe(selectedSubscription!!.id)
                selectedSubscription = null
            },
            onWriteClick = { orgId, orgName ->
                selectedSubscription = null
                onWriteClick(orgId, orgName)
            }
        )
    }

    if (showMyOrgDetails) {
        val org = myOrganization
        val myOrgItem = OrganizationItem(
            id = org?.id ?: 0L,
            name = org?.name.orEmpty(),
            description = org?.description.orEmpty(),
            rating = org?.rating ?: 0f,
            isVerified = org?.isVerified ?: false,
            isSubscribed = true
        )
        OrganizationDetailsSheet(
            org = myOrgItem,
            onDismiss = { showMyOrgDetails = false },
            isOwnOrganization = true,
            onEditClick = {
                showMyOrgDetails = false
                viewModel.isOrgFormOpen.value = true
            }
        )
    }

    if (selectedEvent != null) {
        val isRegisteredTab = selectedEventTab == 0
        EventDetailsSheet(
            event = selectedEvent!!,
            onDismiss = { selectedEvent = null },
            onWriteClick = { orgId, orgName ->
                selectedEvent = null
                onWriteClick(orgId, orgName)
            },
            showActionButtons = isRegisteredTab,
            onActionClick = {},
            onCancelClick = {
                viewModel.cancelApplication(selectedEvent!!.id)
                selectedEvent = null
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            containerColor = Color.White,
            title = { Text("Выйти из аккаунта?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Вы вернётесь к экрану входа. Локальный список заявок на этом устройстве будет очищен.",
                    color = Color.DarkGray
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    onLogoutClick()
                }) {
                    Text("Выйти", color = Color(0xFFD32F2F), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text("Отмена") }
            }
        )
    }
}

@Composable
fun ProfileEventCard(event: EventItem, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onClick() },
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = event.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(text = DateUtils.pretty(event.startTime), fontSize = 12.sp, color = Color(0xFF6200EE))
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = event.descriptionPreview ?: "", fontSize = 13.sp, color = Color.Gray, maxLines = 2)
        }
    }
}

@Composable
fun SettingsRow(text: String, textColor: Color = Color.Unspecified, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, fontSize = 16.sp, color = textColor)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MySubscriptionsSheet(
    subscriptions: List<OrganizationItem>,
    onDismiss: () -> Unit,
    onOrgClick: (OrganizationItem) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 32.dp)) {
            Text("Мои подписки", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            if (subscriptions.isEmpty()) {
                Text("Вы пока ни на кого не подписаны", color = Color.Gray)
            } else {
                subscriptions.forEach { org ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onOrgClick(org) },
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF9F9F9))
                    ) {
                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF6200EE)),
                                contentAlignment = Alignment.Center
                            ) { Text(org.name.take(1), color = Color.White, fontWeight = FontWeight.Bold) }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(org.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFC107), modifier = Modifier.size(12.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(org.rating.toString(), fontSize = 12.sp, color = Color.Gray)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}