package com.github.ljarka.meshpic.feature.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.meshpic.core.model.MeshNode
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import com.github.ljarka.meshpic.core.model.TimeSource
import com.github.ljarka.meshpic.core.model.link
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class PeopleUiState(
    val link: RadioLink = RadioLink.CONNECTING,
    /** Heard in the last day, most recent first. */
    val recent: List<PersonRow> = emptyList(),
    val earlier: List<PersonRow> = emptyList(),
)

data class PersonRow(val node: MeshNode, val minutesAgo: Long?)

internal const val MINUTES_IN_HOUR = 60
internal const val MINUTES_IN_DAY = 24 * MINUTES_IN_HOUR

@HiltViewModel
class PeopleViewModel @Inject constructor(private val radio: RadioRepository, private val timeSource: TimeSource) :
    ViewModel() {
    val uiState: StateFlow<PeopleUiState> = radio.state.map { state ->
        val nodes = (state as? RadioState.Connected)?.details?.nodes.orEmpty()
        val now = timeSource.now().atZone(ZoneId.systemDefault()).toEpochSecond()
        val (recent, earlier) = nodes
            .map { node -> PersonRow(node, node.lastHeardEpochSeconds?.let { (now - it).coerceAtLeast(0) / SECONDS }) }
            .partition { it.minutesAgo != null && it.minutesAgo < MINUTES_IN_DAY }
        PeopleUiState(state.link, recent, earlier)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), PeopleUiState())

    fun onConnect() {
        radio.reconnect()
    }

    private companion object {
        const val STOP_AFTER_MS = 5_000L
        const val SECONDS = 60
    }
}
