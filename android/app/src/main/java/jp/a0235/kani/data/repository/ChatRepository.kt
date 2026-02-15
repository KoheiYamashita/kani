package jp.a0235.kani.data.repository

import jp.a0235.kani.data.remote.KaniApiService
import jp.a0235.kani.data.remote.ServerEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

sealed class ChatUpdate {
    data class Streaming(val partialText: String) : ChatUpdate()
    data class Complete(val fullText: String) : ChatUpdate()
    data class Error(val message: String) : ChatUpdate()
}

class ChatRepository(
    private val apiService: KaniApiService = KaniApiService()
) {
    private var sessionId: String? = null

    fun sendMessage(text: String): Flow<ChatUpdate> = flow {
        var accumulated = ""

        apiService.sendMessage(text, sessionId).collect { event ->
            when (event) {
                is ServerEvent.Session -> {
                    sessionId = event.sessionId
                }
                is ServerEvent.TextDelta -> {
                    accumulated += event.text
                    emit(ChatUpdate.Streaming(accumulated))
                }
                is ServerEvent.Done -> {
                    emit(ChatUpdate.Complete(event.fullText))
                }
                is ServerEvent.Error -> {
                    emit(ChatUpdate.Error(event.message))
                }
            }
        }
    }

    fun clearSession() {
        sessionId = null
    }
}
