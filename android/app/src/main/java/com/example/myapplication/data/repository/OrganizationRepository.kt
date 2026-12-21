package com.example.myapplication.data.repository

import com.example.myapplication.data.api.OrganizationApi
import com.example.myapplication.data.api.OrganizationCreateRequest
import com.example.myapplication.data.api.OrganizationResponse
import com.example.myapplication.data.api.SubscribeRequest
import com.example.myapplication.data.api.SubscriptionApi
import com.example.myapplication.ui.viewmodels.OrganizationItem
import com.example.myapplication.util.SessionManager
import com.example.myapplication.data.api.OrganizationUpdateRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OrganizationRepository @Inject constructor(
    private val organizationApi: OrganizationApi,
    private val subscriptionApi: SubscriptionApi,
    private val session: SessionManager
) {
    private val _organizations = MutableStateFlow<List<OrganizationItem>>(emptyList())
    val organizations: StateFlow<List<OrganizationItem>> = _organizations.asStateFlow()

    /** orgId → subId: DELETE /subscriptions/{sub_id}, а не по org_id. */
    private val _subscriptionIds = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val subscriptionIds: StateFlow<Map<Long, Long>> = _subscriptionIds.asStateFlow()

    private val _myOrganization = MutableStateFlow<OrganizationResponse?>(null)
    val myOrganization: StateFlow<OrganizationResponse?> = _myOrganization.asStateFlow()

    /** 404 (и 403 для не-организатора) → успех с null: «Создать организацию». */
    suspend fun loadMyOrganization(): Result<OrganizationResponse?> = runCatching {
        val response = organizationApi.getMyOrganization()
        when {
            response.isSuccessful -> {
                val org = response.body()
                _myOrganization.value = org
                org
            }
            response.code() == 404 || response.code() == 403 -> {
                _myOrganization.value = null
                null
            }
            else -> throw Exception(parseError(response.errorBody()?.string(), response.code()))
        }
    }

    suspend fun createOrganization(name: String, description: String): Result<OrganizationResponse> = runCatching {
        val response = organizationApi.createOrganization(
            OrganizationCreateRequest(name = name, description = description)
        )
        if (response.isSuccessful) {
            val org = response.body() ?: throw Exception("Пустой ответ сервера")
            _myOrganization.value = org
            org
        } else {
            throw Exception(parseError(response.errorBody()?.string(), response.code()))
        }
    }

    suspend fun updateOrganization(name: String, description: String): Result<OrganizationResponse> = runCatching {
        val myOrgId = _myOrganization.value?.id
        val response = if (myOrgId != null) {
            organizationApi.updateOrganization(
                orgId = myOrgId,
                request = OrganizationUpdateRequest(name = name, description = description)
            )
        } else {
            organizationApi.createOrganization(
                OrganizationCreateRequest(name = name, description = description)
            )
        }
        if (!response.isSuccessful) {
            throw Exception(parseError(response.errorBody()?.string(), response.code()))
        }
        val org = response.body() ?: throw Exception("Пустой ответ сервера")
        _myOrganization.value = org
        // Обновляем flow организаций: элемент на месте, либо добавляем (после создания).
        val item = OrganizationItem(
            id = org.id,
            name = org.name,
            description = org.description.orEmpty(),
            rating = org.rating,
            isVerified = org.isVerified,
            isSubscribed = _subscriptionIds.value.containsKey(org.id)
        )
        _organizations.value = if (_organizations.value.any { it.id == org.id }) {
            _organizations.value.map { if (it.id == org.id) item else it }
        } else {
            _organizations.value + item
        }
        org
    }

    suspend fun refresh(): Result<Unit> = runCatching {
        val userId = session.getCurrentUserId()
        if (userId == 0L) throw Exception("Сессия не найдена, войдите заново")

        val orgResponse = organizationApi.getOrganizations()
        if (!orgResponse.isSuccessful) {
            throw Exception(parseError(orgResponse.errorBody()?.string(), orgResponse.code()))
        }
        val orgs = orgResponse.body() ?: emptyList()

        val subsResponse = subscriptionApi.getSubscriptions(userId)
        if (!subsResponse.isSuccessful) {
            throw Exception(parseError(subsResponse.errorBody()?.string(), subsResponse.code()))
        }
        val subs = subsResponse.body() ?: emptyList()
        val map = subs.associate { it.orgId to it.id }

        _subscriptionIds.value = map
        _organizations.value = orgs.map { org ->
            OrganizationItem(
                id = org.id,
                name = org.name,
                description = org.description.orEmpty(),
                rating = org.rating,
                isVerified = org.isVerified,
                isSubscribed = map.containsKey(org.id)
            )
        }
    }

    suspend fun toggleSubscription(orgId: Long): Result<Unit> = runCatching {
        val userId = session.getCurrentUserId()
        if (userId == 0L) throw Exception("Сессия не найдена, войдите заново")

        val subId = _subscriptionIds.value[orgId]
        if (subId != null) {
            val response = subscriptionApi.unsubscribe(subId)
            if (!response.isSuccessful) {
                throw Exception(parseError(response.errorBody()?.string(), response.code()))
            }
            _subscriptionIds.value = _subscriptionIds.value - orgId
        } else {
            val response = subscriptionApi.subscribe(
                SubscribeRequest(userId = userId, orgId = orgId, role = "volunteer")
            )
            if (!response.isSuccessful) {
                throw Exception(parseError(response.errorBody()?.string(), response.code()))
            }
            val created = response.body() ?: throw Exception("Пустой ответ сервера")
            _subscriptionIds.value = _subscriptionIds.value + (orgId to created.id)
        }

        val subscribed = _subscriptionIds.value.containsKey(orgId)
        _organizations.value = _organizations.value.map { org ->
            if (org.id == orgId) org.copy(isSubscribed = subscribed) else org
        }
    }

    private fun parseError(errorBody: String?, code: Int): String {
        if (errorBody.isNullOrBlank()) return "Ошибка сервера: $code"
        return try {
            // detail может быть массивом (422) — показываем только строку
            val detail = JSONObject(errorBody).opt("detail")
            if (detail is String && detail.isNotBlank()) detail else "Ошибка сервера: $code"
        } catch (e: Exception) {
            "Ошибка сервера: $code"
        }
    }
}