package com.example.myapplication

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.example.myapplication.data.api.AuthApi
import com.example.myapplication.data.api.UserApi
import com.example.myapplication.data.api.RefreshRequest
import com.example.myapplication.data.repository.RegistrationStore
import com.example.myapplication.util.SessionManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ComposeTestActivity : ComponentActivity() {
    // ComposeTestActivity.kt
    @Inject lateinit var session: SessionManager
    @Inject lateinit var authApi: AuthApi
    @Inject lateinit var userApi: UserApi
    @Inject lateinit var registrationStore: RegistrationStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            if (session.isLoggedIn()) {
                val refresh = session.refreshToken
                if (refresh == null) {
                    logout()
                } else {
                    try {
                        val response = authApi.refresh(RefreshRequest(refresh))
                        if (!response.isSuccessful) {
                            logout()
                        } else {
                            response.body()?.let {
                                session.updateTokens(it.access_token, it.refresh_token)
                            }
                            // Контроль: юзер реально существует в БД?
                            val me = userApi.getMe()
                            if (me.code() in listOf(401, 403, 404)) logout()
                        }
                    } catch (e: Exception) {
                        // Бэк недоступен при старте — строгий сценарий: разлогин
                        logout()
                    }
                }
            }
        }
        setContent {
            val isLoggedIn by session.isLoggedInFlow.collectAsState()
            MaterialTheme {
                if (isLoggedIn) MainAppScreen(onLogoutClick = { logout() })
                else LoginScreen()
            }
        }
    }

    private fun logout() {
        registrationStore.clear()
        session.clear()
    }
}