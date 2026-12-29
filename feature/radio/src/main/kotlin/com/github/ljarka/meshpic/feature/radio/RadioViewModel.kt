package com.github.ljarka.meshpic.feature.radio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.MeshNode
import com.github.ljarka.meshpic.core.model.RadioDetails
import com.github.ljarka.meshpic.core.model.RadioFailure
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import com.github.ljarka.meshpic.core.model.TimeSource
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

sealed interface RadioUiState {
    data object PermissionNeeded : RadioUiState

    /** [failure]: why the last connection attempt ended, if it did. */
    data class Searching(val radios: List<FoundRadio>, val failure: RadioFailure? = null) : RadioUiState

    data object SearchFailed : RadioUiState

    data object Connecting : RadioUiState

    data class Connected(val details: RadioDetails, val nodes: List<NodeRow>, val reconnecting: Boolean) :
        RadioUiState
}

data class NodeRow(val node: MeshNode, val minutesAgo: Long?)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RadioViewModel @Inject constructor(private val repository: RadioRepository, private val timeSource: TimeSource) :
    ViewModel() {
    private val permitted = MutableStateFlow(false)
    private val searchAttempt = MutableStateFlow(0)

    /** Searching stops soon after the screen goes away: it costs battery. */
    val uiState: StateFlow<RadioUiState> =
        combine(permitted, repository.state, searchAttempt) { permitted, radio, _ -> permitted to radio }
            .flatMapLatest { (permitted, radio) ->
                when {
                    !permitted -> flowOf(RadioUiState.PermissionNeeded)
                    radio is RadioState.Connected -> flowOf(radio.toUiState())
                    radio is RadioState.Connecting -> flowOf(RadioUiState.Connecting)
                    else -> search((radio as? RadioState.Failed)?.reason)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), RadioUiState.PermissionNeeded)

    fun onPermissionResult(granted: Boolean) {
        permitted.value = granted
    }

    fun onRadioClick(address: String) = repository.connect(address)

    fun onDisconnect() = repository.disconnect()

    fun onSearchAgain() = searchAttempt.update { it + 1 }

    override fun onCleared() = repository.disconnect()

    private fun search(failure: RadioFailure?): Flow<RadioUiState> = repository.scan()
        .onStart { emit(emptyList()) }
        .map<List<FoundRadio>, RadioUiState> { RadioUiState.Searching(it, failure) }
        .catch { emit(RadioUiState.SearchFailed) }

    private fun RadioState.Connected.toUiState(): RadioUiState {
        val now = timeSource.now().atZone(ZoneId.systemDefault()).toEpochSecond()
        val rows = details.nodes.map { node ->
            NodeRow(node, node.lastHeardEpochSeconds?.let { (now - it).coerceAtLeast(0) / SECONDS_IN_MINUTE })
        }
        return RadioUiState.Connected(details, rows, reconnecting)
    }

    private companion object {
        const val STOP_AFTER_MS = 5_000L
        const val SECONDS_IN_MINUTE = 60
    }
}
