package com.example.myapplication.data.models

import com.google.gson.annotations.SerializedName

data class OrganizationInfo(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("name") val name: String = "",
    @SerializedName("logo_url") val logoUrl: String? = null,
    @SerializedName("rating") val rating: Float = 0f,
    @SerializedName("verified") val verified: Boolean = false,
    @SerializedName("category_id") val categoryId: Int? = null
)

data class EventRole(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("name") val name: String = "",
    @SerializedName("description") val description: String? = null,
    @SerializedName("hours_value") val hoursValue: Float = 4f,
    @SerializedName("max_participants") val maxParticipants: Int? = null,
    @SerializedName("registered_count") val registeredCount: Int = 0
)

data class EventItem(
    @SerializedName("id") val id: Long = 0,
    @SerializedName("title") val title: String = "",
    @SerializedName("organization") val organization: OrganizationInfo = OrganizationInfo(),
    @SerializedName(value = "start_time", alternate = ["start_date"]) val startTime: String = "",
    @SerializedName(value = "end_time", alternate = ["end_date"]) val endTime: String? = null,
    @SerializedName(value = "description_preview", alternate = ["description"]) val descriptionPreview: String? = null,
    @SerializedName("location_lat") val locationLat: Double? = null,
    @SerializedName("location_lon") val locationLon: Double? = null,
    @SerializedName("distance_km") val distanceKm: Double? = null,
    @SerializedName("max_participants") val maxParticipants: Int? = null,
    @SerializedName("registered_count") val registeredCount: Int? = null,
    @SerializedName("image_url") val imageUrl: String? = null,
    @SerializedName("status") val status: String = "active",
    @SerializedName("has_custom_roles") val hasCustomRoles: Boolean = false,
    @SerializedName("roles") val roles: List<EventRole> = emptyList(),

    // Новые поля из events
    @SerializedName("org_id") val orgId: Long? = null,
    @SerializedName("location") val location: String? = null,

    // --- пока локальные поля, бэк может их не присылать ---
    @SerializedName("is_applied") val isApplied: Boolean = false,
    @SerializedName("required_volunteers") val requiredVolunteers: Int? = null,
    @SerializedName("what_to_do") val whatToDo: String? = null,
    @SerializedName("volunteer_requirements") val volunteerRequirements: String? = null,
    @SerializedName("additional_info") val additionalInfo: String? = null,
    @SerializedName("hours_reward") val hoursReward: Int? = null,
    @SerializedName("is_past") val isPast: Boolean = false
)