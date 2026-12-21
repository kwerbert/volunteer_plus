package com.example.myapplication.data.api

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PATCH
import retrofit2.http.Path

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

data class OrganizationCreateRequest(
    @SerializedName("name") val name: String = "",
    @SerializedName("description") val description: String? = null,
    @SerializedName("category_id") val categoryId: Long? = null
)

data class OrganizationUpdateRequest(
    @SerializedName("name") val name: String? = null,
    @SerializedName("description") val description: String? = null
)

interface OrganizationApi {
    @GET("api/v1/organizations")
    suspend fun getOrganizations(): Response<List<OrganizationResponse>>

    /** 404, если у пользователя нет организации. */
    @GET("api/v1/organizations/my")
    suspend fun getMyOrganization(): Response<OrganizationResponse>

    /** 201; 409 «уже есть», 400 «имя занято», 403 не организатор. */
    @POST("api/v1/organizations")
    suspend fun createOrganization(@Body request: OrganizationCreateRequest): Response<OrganizationResponse>

    @PATCH("api/v1/organizations/{org_id}")
    suspend fun updateOrganization(
        @Path("org_id") orgId: Long,
        @Body request: OrganizationUpdateRequest
    ): Response<OrganizationResponse>
}