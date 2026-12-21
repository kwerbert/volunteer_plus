package com.example.myapplication.util

import android.content.Context
import com.example.myapplication.data.repository.RegistrationStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val registrationStore: RegistrationStore
) {
    private val prefs = context.getSharedPreferences("volunteer_session", Context.MODE_PRIVATE)

    private val _isLoggedIn = MutableStateFlow(!prefs.getString(KEY_ACCESS, null).isNullOrBlank())
    val isLoggedInFlow: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    val accessToken: String? get() = prefs.getString(KEY_ACCESS, null)
    val refreshToken: String? get() = prefs.getString(KEY_REFRESH, null)
    val role: String? get() = prefs.getString(KEY_ROLE, null)

    fun saveAuthData(
        accessToken: String, refreshToken: String, userId: Long,
        expiresIn: Int, role: String? = null
    ) {
        prefs.edit()
            .putString(KEY_ACCESS, accessToken)
            .putString(KEY_REFRESH, refreshToken)
            .putLong(KEY_USER_ID, userId)
            .putLong(KEY_EXPIRES_AT, System.currentTimeMillis() + expiresIn * 1000L)
            .apply()
        if (role != null) saveRole(role)
        _isLoggedIn.value = true
    }

    fun updateTokens(accessToken: String, refreshToken: String?) {
        prefs.edit().putString(KEY_ACCESS, accessToken).apply()
        if (refreshToken != null) prefs.edit().putString(KEY_REFRESH, refreshToken).apply()
    }

    fun saveRole(role: String) = prefs.edit().putString(KEY_ROLE, role).apply()

    fun isLoggedIn(): Boolean = !accessToken.isNullOrBlank()

    /** 0 = не авторизован. Никаких fallback на 1L. */
    fun getCurrentUserId(): Long = prefs.getLong(KEY_USER_ID, 0L)

    fun clear() {
        prefs.edit().clear().apply()
        registrationStore.clear()
        _isLoggedIn.value = false
    }

    private companion object {
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_USER_ID = "user_id"
        const val KEY_EXPIRES_AT = "expires_at"
        const val KEY_ROLE = "role"
    }
}