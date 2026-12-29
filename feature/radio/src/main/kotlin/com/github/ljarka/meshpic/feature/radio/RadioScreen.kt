package com.github.ljarka.meshpic.feature.radio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.MeshChannel
import com.github.ljarka.meshpic.core.model.RadioDetails
import com.github.ljarka.meshpic.core.model.RadioFailure
import com.github.ljarka.meshpic.core.ui.component.LoadingState
import com.github.ljarka.meshpic.core.ui.component.MessageState
import com.github.ljarka.meshpic.core.ui.theme.Dimens

private const val MINUTES_IN_HOUR = 60
private const val MINUTES_IN_DAY = 24 * MINUTES_IN_HOUR

@Composable
fun RadioScreen(onChannelClick: (MeshChannel) -> Unit, viewModel: RadioViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.onPermissionResult(context.hasRadioPermissions())
    }
    // Also after a visit to the system settings, where the permission can change.
    LifecycleResumeEffect(Unit) {
        viewModel.onPermissionResult(context.hasRadioPermissions())
        onPauseOrDispose { }
    }
    RadioContent(
        state = state,
        onAllow = { launcher.launch(radioPermissions) },
        onRadioClick = viewModel::onRadioClick,
        onDisconnect = viewModel::onDisconnect,
        onSearchAgain = viewModel::onSearchAgain,
        onChannelClick = onChannelClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioContent(
    state: RadioUiState,
    onAllow: () -> Unit,
    onRadioClick: (address: String) -> Unit,
    onDisconnect: () -> Unit,
    onSearchAgain: () -> Unit,
    onChannelClick: (MeshChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.radio_title)) },
                actions = {
                    if (state is RadioUiState.Connected) {
                        TextButton(onClick = onDisconnect) { Text(stringResource(R.string.radio_disconnect)) }
                    }
                },
            )
        },
    ) { padding ->
        val inner = Modifier.padding(padding)
        when (state) {
            RadioUiState.PermissionNeeded -> MessageState(
                title = stringResource(R.string.radio_permission_title),
                body = stringResource(R.string.radio_permission_body),
                actionLabel = stringResource(R.string.radio_permission_allow),
                onAction = onAllow,
                modifier = inner,
            )

            RadioUiState.SearchFailed -> MessageState(
                title = stringResource(R.string.radio_search_failed_title),
                body = stringResource(R.string.radio_search_failed_body),
                actionLabel = stringResource(R.string.radio_search_again),
                onAction = onSearchAgain,
                modifier = inner,
            )

            RadioUiState.Connecting -> LoadingState(inner)

            is RadioUiState.Searching -> SearchingList(state, onRadioClick, padding)

            is RadioUiState.Connected -> ConnectedList(state, onChannelClick, padding)
        }
    }
}

@Composable
private fun SearchingList(state: RadioUiState.Searching, onRadioClick: (String) -> Unit, padding: PaddingValues) {
    Column(Modifier.fillMaxSize().padding(padding)) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.failure != null) {
            Text(
                stringResource(state.failure.message()),
                modifier = Modifier.padding(Dimens.SpaceM),
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.radios.isEmpty()) {
            MessageState(
                title = stringResource(R.string.radio_searching_title),
                body = stringResource(R.string.radio_searching_body),
            )
        } else {
            LazyColumn {
                items(state.radios, key = { it.address }) { radio -> FoundRadioRow(radio, onRadioClick) }
            }
        }
    }
}

@Composable
private fun FoundRadioRow(radio: FoundRadio, onClick: (String) -> Unit) {
    ListItem(
        headlineContent = { Text(radio.name ?: radio.address) },
        supportingContent = radio.rssi?.let { rssi -> { Text(stringResource(R.string.radio_signal, rssi)) } },
        modifier = Modifier.clickable { onClick(radio.address) },
    )
}

@Composable
private fun ConnectedList(
    state: RadioUiState.Connected,
    onChannelClick: (MeshChannel) -> Unit,
    padding: PaddingValues,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        if (state.reconnecting) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        item { RadioHeader(state.details, state.reconnecting) }
        section(R.string.radio_channels)
        items(state.details.channels, key = { "channel-${it.index}" }) { ChannelRow(it, onChannelClick) }
        section(R.string.radio_nodes, state.nodes.size)
        items(state.nodes, key = { it.node.id }) { NodeItem(it) }
    }
}

private fun LazyListScope.section(title: Int, vararg args: Any) = item {
    Text(
        stringResource(title, *args),
        modifier = Modifier.padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun RadioHeader(details: RadioDetails, reconnecting: Boolean) {
    val battery = if (details.pluggedIn) {
        stringResource(R.string.radio_plugged_in)
    } else {
        details.batteryPercent?.let { stringResource(R.string.radio_battery, it) }
    }
    val firmware = details.firmware?.let { stringResource(R.string.radio_firmware, it) }
    ListItem(
        overlineContent = {
            Text(stringResource(if (reconnecting) R.string.radio_reconnecting else R.string.radio_connected))
        },
        headlineContent = {
            Text(
                details.name ?: stringResource(R.string.radio_unnamed),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        supportingContent = { Text(listOfNotNull(battery, firmware).joinToString(" · ")) },
    )
}

@Composable
private fun ChannelRow(channel: MeshChannel, onClick: (MeshChannel) -> Unit) {
    val security = stringResource(
        when (channel.security) {
            ChannelSecurity.OPEN -> R.string.radio_channel_open
            ChannelSecurity.PUBLIC_KEY -> R.string.radio_channel_public
            ChannelSecurity.PRIVATE -> R.string.radio_channel_private
        },
    )
    val primary = if (channel.isPrimary) stringResource(R.string.radio_channel_primary) else null
    ListItem(
        headlineContent = { Text(channel.name.ifEmpty { stringResource(R.string.radio_channel_unnamed) }) },
        supportingContent = { Text(listOfNotNull(primary, security).joinToString(" · ")) },
        // Names repeat: unnamed channels all show the radio preset.
        leadingContent = { Text("${channel.index}", style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier.clickable { onClick(channel) },
    )
}

@Composable
private fun NodeItem(row: NodeRow) {
    val hops = row.node.hopsAway?.let {
        if (it ==
            0
        ) {
            stringResource(R.string.radio_node_direct)
        } else {
            pluralStringResource(R.plurals.radio_node_hops, it, it)
        }
    }
    ListItem(
        headlineContent = { Text(row.node.name) },
        supportingContent = { Text(listOfNotNull(row.minutesAgo?.let { ago(it) }, hops).joinToString(" · ")) },
    )
}

@Composable
private fun ago(minutes: Long): String = when {
    minutes < 1 -> stringResource(R.string.radio_heard_now)
    minutes < MINUTES_IN_HOUR -> stringResource(R.string.radio_heard_minutes, minutes)
    minutes < MINUTES_IN_DAY -> stringResource(R.string.radio_heard_hours, minutes / MINUTES_IN_HOUR)
    else -> stringResource(R.string.radio_heard_days, minutes / MINUTES_IN_DAY)
}

private fun RadioFailure.message(): Int = when (this) {
    RadioFailure.BLUETOOTH_OFF -> R.string.radio_failed_bluetooth
    RadioFailure.NOT_REACHABLE -> R.string.radio_failed_unreachable
    RadioFailure.UNSUPPORTED_FIRMWARE -> R.string.radio_failed_firmware
}
