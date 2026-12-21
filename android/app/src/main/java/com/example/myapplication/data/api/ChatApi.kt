package com.example.myapplication.data.api

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class ChatMemberResponse(
    @SerializedName("user_id") val userId: Long = 0L,
    @SerializedName("role") val role: String = "member",
    @SerializedName("joined_at") val joinedAt: String? = null,
    @SerializedName("is_muted") val isMuted: Boolean = false
)

data class ChatResponse(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("chat_type") val chatType: String = "",
    @SerializedName("title") val title: String? = null,
    @SerializedName("event_id") val eventId: Long? = null,
    @SerializedName("organization_id") val organizationId: Long? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    @SerializedName("last_message") val lastMessage: String? = null,
    @SerializedName("unread_count") val unreadCount: Int = 0,
    @SerializedName("members") val members: List<ChatMemberResponse> = emptyList()
)

data class ChatListResponse(
    @SerializedName("chats") val chats: List<ChatResponse> = emptyList(),
    @SerializedName("total") val total: Int = 0,
    @SerializedName("has_more") val hasMore: Boolean = false
)

data class MessageResponse(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("chat_id") val chatId: Long = 0L,
    @SerializedName("sender_id") val senderId: Long = 0L,
    @SerializedName("content") val content: String = "",
    @SerializedName("message_type") val messageType: String = "text",
    @SerializedName("attachment_url") val attachmentUrl: String? = null,
    @SerializedName("is_read") val isRead: Boolean = false,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null
)

data class MessageListResponse(
    @SerializedName("messages") val messages: List<MessageResponse> = emptyList(),
    @SerializedName("total") val total: Int = 0,
    @SerializedName("has_more") val hasMore: Boolean = false,
    @SerializedName("next_offset") val nextOffset: Int? = null
)

data class MessageCreateRequest(
    @SerializedName("content") val content: String = "",
    @SerializedName("message_type") val messageType: String = "text",
    @SerializedName("attachment_url") val attachmentUrl: String? = null
)

interface ChatApi {
    @GET("api/v1/chats")
    suspend fun getChats(): Response<ChatListResponse>

    /** Без тела: creator из JWT, org из path. Идемпотентен — вернёт тот же чат. */
    @POST("api/v1/chats/organizer/{org_id}")
    suspend fun createOrganizerChat(@Path("org_id") orgId: Long): Response<ChatResponse>

    /** Порядок не гарантирован — сортируем по id на клиенте. */
    @GET("api/v1/chats/{chat_id}/messages")
    suspend fun getMessages(
        @Path("chat_id") chatId: Long,
        @Query("page") page: Int = 1,
        @Query("page_size") pageSize: Int = 100
    ): Response<MessageListResponse>

    /** 201 + MessageResponse. */
    @POST("api/v1/chats/{chat_id}/messages")
    suspend fun sendMessage(
        @Path("chat_id") chatId: Long,
        @Body request: MessageCreateRequest
    ): Response<MessageResponse>

    /** Fire-and-forget при открытии чата. */
    @POST("api/v1/chats/{chat_id}/read-all")
    suspend fun readAll(@Path("chat_id") chatId: Long): Response<Unit>
}