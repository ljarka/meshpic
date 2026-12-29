package com.github.ljarka.meshpic.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.MAX_TEXT_BYTES
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatUiState(
    val channelName: String,
    /** Null while the messages load. */
    val messages: List<ChatMessage>? = null,
    /** Null when the radio isn't connected or no longer has this channel: sending is off. */
    val security: ChannelSecurity? = null,
)

private const val STOP_AFTER_MS = 5_000L

@HiltViewModel(assistedFactory = ChatViewModel.Factory::class)
class ChatViewModel @AssistedInject constructor(
    @Assisted private val route: ChatRoute,
    private val radio: RadioRepository,
    store: MessageStore,
) : ViewModel() {
    val uiState: StateFlow<ChatUiState> =
        combine(store.messages(route.channelId), radio.state) { messages, state ->
            val connected = (state as? RadioState.Connected)?.takeIf { !it.reconnecting }
            val channel = connected?.details?.channels?.firstOrNull { it.id == route.channelId }
            ChatUiState(route.channelName, messages, channel?.security)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), ChatUiState(route.channelName))

    fun onSend(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !fits(trimmed)) return
        viewModelScope.launch { radio.send(route.channelId, trimmed) }
    }

    @AssistedFactory
    interface Factory {
        fun create(route: ChatRoute): ChatViewModel
    }
}

internal fun fits(text: String): Boolean = text.trim().encodeToByteArray().size <= MAX_TEXT_BYTES
