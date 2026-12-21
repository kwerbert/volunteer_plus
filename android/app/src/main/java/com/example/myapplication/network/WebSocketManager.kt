package com.example.myapplication.network

import android.util.Log
import com.example.myapplication.BuildConfig
import com.example.myapplication.util.Constants
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WebSocketManager @Inject constructor(
    private val authInterceptor: AuthInterceptor
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY
            else HttpLoggingInterceptor.Level.NONE
        })
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    @Volatile
    private var currentWebSocket: WebSocket? = null

    @Volatile
    private var currentChatId: Long? = null

    private val _incomingMessages = MutableSharedFlow<MessagePayload>(extraBufferCapacity = 64)
    val incomingMessages: SharedFlow<MessagePayload> = _incomingMessages.asSharedFlow()

    /** Сервер шлёт голый MessageResponse, без конверта {type, data}. */
    data class MessagePayload(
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

    fun connect(chatId: Long, token: String) {
        if (currentWebSocket != null && currentChatId == chatId) {
            Log.d("WebSocketManager", "Already connected to chat $chatId")
            return
        }
        // Смена чата — закрываем предыдущий сокет, иначе останемся на старом
        disconnect()
        currentChatId = chatId
        val url = "${Constants.CHAT_WS_BASE_URL}$chatId?token=$token"
        val request = Request.Builder().url(url).build()
        currentWebSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d("WebSocketManager", "Connected to chat $chatId")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== currentWebSocket) return // поздний кадр уже закрытого сокета
                try {
                    val payload = gson.fromJson(text, MessagePayload::class.java)
                    if (payload != null) _incomingMessages.tryEmit(payload)
                } catch (e: Exception) {
                    Log.e("WebSocketManager", "Failed to parse message", e)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                Log.d("WebSocketManager", "Closing connection: $reason")
                webSocket.close(1000, null) // завершаем close-handshake
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (currentWebSocket === webSocket) {
                    currentWebSocket = null
                    currentChatId = null
                }
                Log.d("WebSocketManager", "Closed: $reason")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e("WebSocketManager", "WebSocket error", t)
                if (currentWebSocket === webSocket) {
                    currentWebSocket = null
                    currentChatId = null
                }
                // Не ретраим: доставку страхует поллинг в ChatDetailScreen
            }
        })
    }

    fun disconnect() {
        currentWebSocket?.close(1000, "Normal closure")
        currentWebSocket = null
        currentChatId = null
    }
}