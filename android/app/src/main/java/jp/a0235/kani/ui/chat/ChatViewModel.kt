package jp.a0235.kani.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import jp.a0235.kani.data.repository.ChatRepository
import jp.a0235.kani.data.repository.ChatUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessage(
    val text: String,
    val isUser: Boolean,
)

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isListening: Boolean = false,
    val isProcessing: Boolean = false,
    val currentStreamingText: String = "",
    val shouldStartListening: Boolean = false,
    val lastResponseText: String = "",
)

class ChatViewModel : ViewModel() {

    private val repository = ChatRepository()

    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    fun sendMessage(text: String) {
        if (text.isBlank()) return

        _uiState.update { state ->
            state.copy(
                messages = state.messages + ChatMessage(text, isUser = true),
                isProcessing = true,
                currentStreamingText = "",
                shouldStartListening = false,
            )
        }

        viewModelScope.launch {
            repository.sendMessage(text).collect { update ->
                when (update) {
                    is ChatUpdate.Streaming -> {
                        _uiState.update { it.copy(currentStreamingText = update.partialText) }
                    }
                    is ChatUpdate.Complete -> {
                        _uiState.update { state ->
                            state.copy(
                                messages = state.messages + ChatMessage(update.fullText, isUser = false),
                                isProcessing = false,
                                currentStreamingText = "",
                                lastResponseText = update.fullText,
                                shouldStartListening = true,
                            )
                        }
                    }
                    is ChatUpdate.Error -> {
                        _uiState.update { state ->
                            state.copy(
                                messages = state.messages + ChatMessage("Error: ${update.message}", isUser = false),
                                isProcessing = false,
                                currentStreamingText = "",
                            )
                        }
                    }
                }
            }
        }
    }

    fun setListening(listening: Boolean) {
        _uiState.update { it.copy(isListening = listening) }
    }

    fun consumeListeningRequest() {
        _uiState.update { it.copy(shouldStartListening = false) }
    }

    fun consumeLastResponse(): String {
        val text = _uiState.value.lastResponseText
        _uiState.update { it.copy(lastResponseText = "") }
        return text
    }

    fun newConversation() {
        repository.clearSession()
        _uiState.update { ChatUiState() }
    }
}
