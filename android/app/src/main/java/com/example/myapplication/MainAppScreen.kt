package com.example.myapplication

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.myapplication.ui.screens.*
import com.example.myapplication.ui.viewmodels.ChatItem
import com.example.myapplication.ui.viewmodels.ChatViewModel
import com.example.myapplication.ui.viewmodels.ProfileViewModel
import com.example.myapplication.ui.viewmodels.UserRole
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen(
    onLogoutClick: () -> Unit,
    chatViewModel: ChatViewModel = hiltViewModel(),
    profileViewModel: ProfileViewModel = hiltViewModel()
) {
    val role by profileViewModel.currentRole.collectAsState()
    val isSubScreenOpen by profileViewModel.isOrganizerSubScreenOpen.collectAsState()
    val isEditProfileOpen by profileViewModel.isEditProfileOpen.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeChat by remember { mutableStateOf<ChatItem?>(null) }

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        chatViewModel.toasts.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Запоминаем предыдущую роль, чтобы корректно обработать смену
    var previousRole by remember { mutableStateOf(role) }
    LaunchedEffect(role) {
        if (previousRole != role) {
            val wasOnProfile = (previousRole == UserRole.VOLUNTEER && selectedTab == 3) ||
                    (previousRole == UserRole.ORGANIZER && selectedTab == 2)
            selectedTab = if (wasOnProfile) {
                if (role == UserRole.VOLUNTEER) 3 else 2
            } else {
                0
            }
            profileViewModel.isOrganizerSubScreenOpen.value = false
            previousRole = role
        }
    }

    // Освежаем список чатов при переходе на вкладку «Чаты»
    LaunchedEffect(selectedTab, role) {
        val chatTab = if (role == UserRole.ORGANIZER) 1 else 2
        if (selectedTab == chatTab) chatViewModel.loadChats()
    }

    val topBarTitle = when {
        activeChat != null -> activeChat!!.title
        selectedTab == 0 -> if (role == UserRole.ORGANIZER) "Мои события" else "Главная"
        selectedTab == 1 -> if (role == UserRole.ORGANIZER) "Чаты" else "Организации"
        selectedTab == 2 -> if (role == UserRole.ORGANIZER) "Профиль" else "Чаты"
        selectedTab == 3 -> "Профиль"
        else -> "Волонтер+"
    }

    val openChatWithOrg: (Long, String) -> Unit = { orgId, orgName ->
        coroutineScope.launch {
            if (orgId == 0L) {
                snackbarHostState.showSnackbar("Не удалось определить организацию")
            } else {
                val chat = chatViewModel.openOrganizerChat(orgId, orgName)
                if (chat != null) {
                    activeChat = chat
                    selectedTab = if (role == UserRole.ORGANIZER) 1 else 2
                }
                // при null тост уже отправлен из ChatViewModel
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (activeChat != null) {
                TopAppBar(
                    title = { Text(topBarTitle, color = Color.White) },
                    navigationIcon = {
                        IconButton(onClick = { activeChat = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF6200EE))
                )
            } else if (!isSubScreenOpen && !isEditProfileOpen) {
                TopAppBar(
                    title = { Text(topBarTitle, color = Color.White) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF6200EE)),
                    actions = {
                        IconButton(onClick = onLogoutClick) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Выйти", tint = Color.White)
                        }
                    }
                )
            }
        },
        bottomBar = {
            if (activeChat == null && !isSubScreenOpen && !isEditProfileOpen) {
                NavigationBar {
                    if (role == UserRole.ORGANIZER) {
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_events), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("События", fontSize = 10.sp) },
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                profileViewModel.isOrganizerSubScreenOpen.value = false
                            }
                        )
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_chat), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("Чаты", fontSize = 10.sp) },
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                profileViewModel.isOrganizerSubScreenOpen.value = false
                            }
                        )
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_profile), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("Профиль", fontSize = 10.sp) },
                            selected = selectedTab == 2,
                            onClick = {
                                selectedTab = 2
                                profileViewModel.isOrganizerSubScreenOpen.value = false
                            }
                        )
                    } else {
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_home), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("Главная", fontSize = 10.sp) },
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 }
                        )
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_organizations), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("Организации", fontSize = 10.sp) },
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 }
                        )
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_chat), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("Чаты", fontSize = 10.sp) },
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 }
                        )
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_profile), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("Профиль", fontSize = 10.sp) },
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 }
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            if (activeChat != null) {
                ChatDetailScreen(chatId = activeChat!!.id, viewModel = chatViewModel)
            } else {
                if (role == UserRole.ORGANIZER) {
                    when (selectedTab) {
                        0 -> OrganizerEventsScreen(viewModel = profileViewModel)
                        1 -> ChatListScreen(viewModel = chatViewModel, onChatClick = { activeChat = it })
                        2 -> ProfileScreen(viewModel = profileViewModel, onWriteClick = openChatWithOrg)
                        else -> OrganizerEventsScreen(viewModel = profileViewModel)
                    }
                } else {
                    when (selectedTab) {
                        0 -> HomeScreen(onWriteClick = openChatWithOrg)
                        1 -> OrganizationsScreen(onWriteClick = openChatWithOrg)
                        2 -> ChatListScreen(viewModel = chatViewModel, onChatClick = { activeChat = it })
                        3 -> ProfileScreen(viewModel = profileViewModel, onWriteClick = openChatWithOrg)
                    }
                }
            }
        }
    }
}