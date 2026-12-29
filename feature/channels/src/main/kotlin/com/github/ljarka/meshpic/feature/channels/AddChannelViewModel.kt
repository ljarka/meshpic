package com.github.ljarka.meshpic.feature.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.meshpic.core.model.AddChannelResult
import com.github.ljarka.meshpic.core.model.ChannelManager
import com.github.ljarka.meshpic.core.model.MAX_CHANNEL_NAME_BYTES
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.link
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddChannelUiState(
    val link: RadioLink = RadioLink.CONNECTING,
    val isWorking: Boolean = false,
    val problem: AddChannelProblem? = null,
    val done: Done? = null,
) {
    data class Done(val conversationId: String, val name: String, val isNew: Boolean)
}

enum class AddChannelProblem { NO_ROOM, NOT_CONNECTED, INVALID_INVITE, FAILED }

@HiltViewModel
class AddChannelViewModel @Inject constructor(
    private val channels: ChannelManager,
    private val radio: RadioRepository,
) : ViewModel() {
    private val progress = MutableStateFlow(AddChannelUiState())

    val uiState: StateFlow<AddChannelUiState> =
        combine(progress, radio.state) { progress, state -> progress.copy(link = state.link) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), AddChannelUiState())

    fun invitedTo(invite: String): List<String> = channels.readInvite(invite)

    fun onCreate(name: String) = run(isNew = true) { channels.create(name) }

    fun onJoin(invite: String) = run(isNew = false) { channels.join(invite) }

    fun onConnect() {
        radio.reconnect()
    }

    /** The screen has moved on; coming back must not repeat it. */
    fun onDoneHandled() = progress.update { it.copy(done = null) }

    private fun run(isNew: Boolean, change: suspend () -> AddChannelResult) {
        if (progress.value.isWorking) return
        progress.value = AddChannelUiState(isWorking = true)
        viewModelScope.launch {
            progress.value = when (val result = change()) {
                is AddChannelResult.Added -> done(result.conversationId, result.name, isNew)
                is AddChannelResult.AlreadyThere -> done(result.conversationId, result.name, isNew = false)
                AddChannelResult.NoRoom -> AddChannelUiState(problem = AddChannelProblem.NO_ROOM)
                AddChannelResult.NotConnected -> AddChannelUiState(problem = AddChannelProblem.NOT_CONNECTED)
                AddChannelResult.InvalidInvite -> AddChannelUiState(problem = AddChannelProblem.INVALID_INVITE)
                AddChannelResult.Failed -> AddChannelUiState(problem = AddChannelProblem.FAILED)
            }
        }
    }

    private fun done(id: String, name: String, isNew: Boolean) =
        AddChannelUiState(done = AddChannelUiState.Done(id, name, isNew))

    private companion object {
        const val STOP_AFTER_MS = 5_000L
    }
}

internal fun nameFits(name: String): Boolean = name.trim().encodeToByteArray().size <= MAX_CHANNEL_NAME_BYTES
