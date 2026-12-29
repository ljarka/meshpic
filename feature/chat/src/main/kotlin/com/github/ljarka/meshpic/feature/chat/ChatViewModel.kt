package com.github.ljarka.meshpic.feature.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.MAX_TEXT_BYTES
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import com.github.ljarka.meshpic.core.model.TimeSource
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatUiState(
    val name: String,
    val today: LocalDate,
    /** Null while the messages load. */
    val messages: List<ChatMessage>? = null,
    val access: ChatAccess = ChatAccess.NOT_CONNECTED,
)

/** Who reads what is written here, or why nothing can be sent now. */
enum class ChatAccess(val canSend: Boolean) {
    ONE_PERSON(true),
    MEMBERS(true),
    EVERYONE(true),
    NOT_CONNECTED(false),

    /** The radio no longer has this channel. */
    CHANNEL_GONE(false),

    /** The radio doesn't know this person's key, so the message couldn't be private. */
    NO_KEY(false),
}

private const val STOP_AFTER_MS = 5_000L

@HiltViewModel(assistedFactory = ChatViewModel.Factory::class)
class ChatViewModel @AssistedInject constructor(
    @Assisted private val route: ChatRoute,
    private val radio: RadioRepository,
    private val store: MessageStore,
    timeSource: TimeSource,
) : ViewModel() {
    val uiState: StateFlow<ChatUiState> =
        combine(store.messages(route.conversationId), radio.state) { messages, state ->
            ChatUiState(route.name, timeSource.now().toLocalDate(), messages, access(state))
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_AFTER_MS),
            ChatUiState(route.name, timeSource.now().toLocalDate()),
        )

    fun onSend(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !fits(trimmed)) return
        viewModelScope.launch { radio.send(route.conversationId, trimmed) }
    }

    /** The newest message is on the screen. */
    fun onSeen() {
        viewModelScope.launch { store.markRead(route.conversationId) }
    }

    private fun access(state: RadioState): ChatAccess {
        val details = (state as? RadioState.Connected)?.takeIf { !it.reconnecting }?.details
            ?: return ChatAccess.NOT_CONNECTED
        if (route.conversationId.startsWith(PERSON_PREFIX)) {
            val person = details.nodes.firstOrNull { it.id == route.conversationId }
            return if (person?.canReceiveDirect == true) ChatAccess.ONE_PERSON else ChatAccess.NO_KEY
        }
        return when (details.channels.firstOrNull { it.id == route.conversationId }?.security) {
            null -> ChatAccess.CHANNEL_GONE
            ChannelSecurity.PRIVATE -> ChatAccess.MEMBERS
            ChannelSecurity.OPEN, ChannelSecurity.PUBLIC_KEY -> ChatAccess.EVERYONE
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(route: ChatRoute): ChatViewModel
    }
}

private const val PERSON_PREFIX = "!"

internal fun fits(text: String): Boolean = text.trim().encodeToByteArray().size <= MAX_TEXT_BYTES
