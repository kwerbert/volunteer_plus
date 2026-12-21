package com.example.myapplication

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.myapplication.ui.screens.*
import com.example.myapplication.ui.viewmodels.ChatItem
import com.example.myapplication.ui.viewmodels.ChatViewModel
import com.example.myapplication.ui.viewmodels.HomeViewModel
import com.example.myapplication.ui.viewmodels.OrganizationViewModel
import com.example.myapplication.ui.viewmodels.OrganizerRoute
import com.example.myapplication.ui.viewmodels.ProfileViewModel
import com.example.myapplication.ui.viewmodels.UserRole
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppScreen(
    onLogoutClick: () -> Unit,
    chatViewModel: ChatViewModel = hiltViewModel(),
    profileViewModel: ProfileViewModel = hiltViewModel(),
    homeViewModel: HomeViewModel = hiltViewModel(),
    organizationViewModel: OrganizationViewModel = hiltViewModel()
) {
    val role by profileViewModel.currentRole.collectAsState()
    val organizerRoute by profileViewModel.organizerRoute.collectAsState()
    val isEditProfileOpen by profileViewModel.isEditProfileOpen.collectAsState()
    val isOrgFormOpen by profileViewModel.isOrgFormOpen.collectAsState()
    val myOrgName by profileViewModel.myOrganizationName.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var activeChat by remember { mutableStateOf<ChatItem?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        chatViewModel.toasts.collectLatest { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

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
            profileViewModel.organizerRoute.value = OrganizerRoute.List
            previousRole = role
        }
    }

    // Возврат на вкладку с любого другого экрана = тихое обновление данных.
    var tabRefreshStarted by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab, role) {
        if (!tabRefreshStarted) {
            tabRefreshStarted = true
            return@LaunchedEffect
        }
        if (role == UserRole.ORGANIZER) {
            when (selectedTab) {
                0 -> profileViewModel.loadOrganizerEvents(silent = true)
                1 -> chatViewModel.loadChats()
                2 -> profileViewModel.refreshProfile(showIndicator = false)
            }
        } else {
            when (selectedTab) {
                0 -> homeViewModel.load()
                1 -> organizationViewModel.refresh()
                2 -> chatViewModel.loadChats()
                3 -> profileViewModel.refreshProfile(showIndicator = false)
            }
        }
    }

    val isOrganizerSubScreen = organizerRoute != OrganizerRoute.List
    val isSubScreen = activeChat != null || isEditProfileOpen || isOrgFormOpen || isOrganizerSubScreen

    val goBack: () -> Unit = {
        when {
            activeChat != null -> activeChat = null
            isEditProfileOpen -> profileViewModel.isEditProfileOpen.value = false
            isOrgFormOpen -> profileViewModel.isOrgFormOpen.value = false
            else -> profileViewModel.organizerRoute.value = when (val r = organizerRoute) {
                is OrganizerRoute.Edit -> OrganizerRoute.Details(r.event)
                else -> OrganizerRoute.List
            }
        }
    }

    BackHandler(enabled = isSubScreen, onBack = goBack)

    val topBarTitle = when {
        activeChat != null -> activeChat!!.title
        isEditProfileOpen -> "Редактировать профиль"
        isOrgFormOpen -> if (myOrgName.isEmpty()) "Создание организации" else "Редактирование"
        isOrganizerSubScreen -> when (organizerRoute) {
            is OrganizerRoute.Details -> "Детали"
            is OrganizerRoute.Edit -> "Редактирование"
            OrganizerRoute.Create -> "Создание"
            OrganizerRoute.List -> "Мои события"
        }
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
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(topBarTitle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    if (isSubScreen) {
                        IconButton(onClick = goBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад", tint = Color.White)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF6200EE))
            )
        },
        bottomBar = {
            if (!isSubScreen) {
                NavigationBar {
                    if (role == UserRole.ORGANIZER) {
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_events), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("События", fontSize = 10.sp) },
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 }
                        )
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_chat), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("Чаты", fontSize = 10.sp) },
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 }
                        )
                        NavigationBarItem(
                            icon = { Icon(painterResource(id = R.drawable.ic_profile), contentDescription = null, modifier = Modifier.size(24.dp)) },
                            label = { Text("Профиль", fontSize = 10.sp) },
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 }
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
                        2 -> ProfileScreen(
                            viewModel = profileViewModel,
                            onWriteClick = openChatWithOrg,
                            onLogoutClick = onLogoutClick
                        )
                        else -> OrganizerEventsScreen(viewModel = profileViewModel)
                    }
                } else {
                    when (selectedTab) {
                        0 -> HomeScreen(onWriteClick = openChatWithOrg, viewModel = homeViewModel)
                        1 -> OrganizationsScreen(onWriteClick = openChatWithOrg, viewModel = organizationViewModel)
                        2 -> ChatListScreen(viewModel = chatViewModel, onChatClick = { activeChat = it })
                        3 -> ProfileScreen(
                            viewModel = profileViewModel,
                            onWriteClick = openChatWithOrg,
                            onLogoutClick = onLogoutClick
                        )
                    }
                }
            }
        }
    }
}