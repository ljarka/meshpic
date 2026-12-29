package com.github.ljarka.meshpic.feature.conversations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.meshpic.core.model.Conversation
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.TimeSource
import com.github.ljarka.meshpic.core.model.link
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ConversationsUiState(
    val today: LocalDate,
    val link: RadioLink = RadioLink.CONNECTING,
    val isLoading: Boolean = true,
    /** Read only by the people in them. */
    val private: List<Conversation> = emptyList(),
    /** Read by anybody around. */
    val open: List<Conversation> = emptyList(),
)

@HiltViewModel
class ConversationsViewModel @Inject constructor(
    store: MessageStore,
    private val radio: RadioRepository,
    timeSource: TimeSource,
) : ViewModel() {
    val uiState: StateFlow<ConversationsUiState> = combine(store.conversations(), radio.state) { all, state ->
        val (private, open) = all.partition { it.isPrivate }
        ConversationsUiState(timeSource.now().toLocalDate(), state.link, isLoading = false, private, open)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MS),
        ConversationsUiState(timeSource.now().toLocalDate()),
    )

    fun onConnect() {
        radio.reconnect()
    }

    private companion object {
        const val STOP_AFTER_MS = 5_000L
    }
}
