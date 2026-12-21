package com.example.myapplication.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.myapplication.data.repository.OrganizationRepository
import com.example.myapplication.util.SessionManager
import com.google.gson.annotations.SerializedName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OrganizationItem(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("name") val name: String = "",
    @SerializedName("description") val description: String = "",
    @SerializedName("rating") val rating: Float = 0f,
    @SerializedName("is_verified") val isVerified: Boolean = false,
    @SerializedName("is_subscribed") val isSubscribed: Boolean = false
)

@HiltViewModel
class OrganizationViewModel @Inject constructor(
    private val repository: OrganizationRepository,
    private val session: SessionManager
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _busyOrgIds = MutableStateFlow<Set<Long>>(emptySet())
    val busyOrgIds: StateFlow<Set<Long>> = _busyOrgIds.asStateFlow()

    private val _messages = MutableSharedFlow<String>()
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val filteredOrganizations: StateFlow<List<OrganizationItem>> =
        combine(repository.organizations, _searchQuery) { orgs, query ->
            val q = query.trim().lowercase()
            if (q.isEmpty()) orgs
            else orgs.filter {
                it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refresh()
        viewModelScope.launch {
            session.isLoggedInFlow.drop(1).collect { loggedIn ->
                if (loggedIn) {
                    _searchQuery.value = ""
                    _error.value = null
                    refresh()
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val hasData = repository.organizations.value.isNotEmpty()
            _isLoading.value = !hasData
            _isRefreshing.value = hasData
            _error.value = null
            repository.refresh().onFailure {
                val message = it.message ?: "Неизвестная ошибка"
                if (hasData) _messages.emit(message) else _error.value = message
            }
            _isLoading.value = false
            _isRefreshing.value = false
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun toggleSubscription(orgId: Long) {
        if (_busyOrgIds.value.contains(orgId)) return
        viewModelScope.launch {
            _busyOrgIds.update { it + orgId }
            repository.toggleSubscription(orgId)
                .onFailure { _messages.emit(it.message ?: "Неизвестная ошибка") }
            _busyOrgIds.update { it - orgId }
        }
    }
}