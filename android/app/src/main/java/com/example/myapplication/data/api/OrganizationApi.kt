package com.example.myapplication.data.api

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.GET

data class OrganizationResponse(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("name") val name: String = "",
    @SerializedName("description") val description: String? = null,
    @SerializedName("category_id") val categoryId: Long? = null,
    @SerializedName("is_verified") val isVerified: Boolean = false,
    @SerializedName("rating") val rating: Float = 0f,
    @SerializedName("is_active") val isActive: Boolean = true,
    @SerializedName("owner_user_id") val ownerUserId: Long? = null,
    @SerializedName("created_at") val createdAt: String? = null
)

interface OrganizationApi {
    @GET("api/v1/organizations")
    suspend fun getOrganizations(): Response<List<OrganizationResponse>>
}