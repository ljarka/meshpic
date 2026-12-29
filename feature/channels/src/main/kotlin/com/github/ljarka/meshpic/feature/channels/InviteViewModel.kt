package com.github.ljarka.meshpic.feature.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.meshpic.core.model.ChannelManager
import com.github.ljarka.meshpic.core.model.RadioRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** [link] is null while the radio, which keeps the channel's key, isn't connected. */
data class InviteUiState(val name: String, val link: String? = null)

@HiltViewModel(assistedFactory = InviteViewModel.Factory::class)
class InviteViewModel @AssistedInject constructor(
    @Assisted private val route: InviteRoute,
    channels: ChannelManager,
    radio: RadioRepository,
) : ViewModel() {
    val uiState: StateFlow<InviteUiState> = radio.state
        .map { InviteUiState(route.name, channels.inviteLink(route.conversationId)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), InviteUiState(route.name))

    @AssistedFactory
    interface Factory {
        fun create(route: InviteRoute): InviteViewModel
    }
}
