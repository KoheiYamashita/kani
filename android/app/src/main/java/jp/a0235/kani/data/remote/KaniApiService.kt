package jp.a0235.kani.data.remote

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.util.concurrent.TimeUnit

sealed class ServerEvent {
    data class Session(val sessionId: String) : ServerEvent()
    data class TextDelta(val text: String) : ServerEvent()
    data class Done(val fullText: String) : ServerEvent()
    data class Error(val message: String) : ServerEvent()
}

@Serializable
private data class SessionData(val sessionId: String)

@Serializable
private data class TextDeltaData(val text: String)

@Serializable
private data class DoneData(val fullText: String)

@Serializable
private data class ErrorData(val message: String)

@Serializable
private data class ChatRequestBody(val message: String, val sessionId: String? = null)

class KaniApiService(
    private val baseUrl: String = "http://127.0.0.1:3000"
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // No read timeout for SSE
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    fun sendMessage(message: String, sessionId: String? = null): Flow<ServerEvent> = callbackFlow {
        val body = json.encodeToString(
            ChatRequestBody.serializer(),
            ChatRequestBody(message, sessionId)
        ).toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url("$baseUrl/api/chat")
            .post(body)
            .header("Accept", "text/event-stream")
            .build()

        val listener = object : EventSourceListener() {
            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                val event = when (type) {
                    "session" -> {
                        val parsed = json.decodeFromString(SessionData.serializer(), data)
                        ServerEvent.Session(parsed.sessionId)
                    }
                    "text_delta" -> {
                        val parsed = json.decodeFromString(TextDeltaData.serializer(), data)
                        ServerEvent.TextDelta(parsed.text)
                    }
                    "done" -> {
                        val parsed = json.decodeFromString(DoneData.serializer(), data)
                        ServerEvent.Done(parsed.fullText)
                    }
                    "error" -> {
                        val parsed = json.decodeFromString(ErrorData.serializer(), data)
                        ServerEvent.Error(parsed.message)
                    }
                    else -> null
                }
                event?.let { trySend(it) }
            }

            override fun onClosed(eventSource: EventSource) {
                channel.close()
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                trySend(ServerEvent.Error(t?.message ?: "Connection failed"))
                channel.close()
            }
        }

        val factory = EventSources.createFactory(client)
        val eventSource = factory.newEventSource(request, listener)

        awaitClose { eventSource.cancel() }
    }
}
