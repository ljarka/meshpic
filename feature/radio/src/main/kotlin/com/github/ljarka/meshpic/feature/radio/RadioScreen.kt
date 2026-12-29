package com.github.ljarka.meshpic.feature.radio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

private const val VERY_CLOSE_DBM = -60
private const val CLOSE_DBM = -80

@Composable
fun RadioScreen(viewModel: RadioViewModel = hiltViewModel()) {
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
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.radio_title)) }) },
    ) { padding ->
        val inner = Modifier.padding(padding)
        when (state) {
            RadioUiState.PermissionNeeded -> MessageState(
                title = stringResource(R.string.radio_welcome_title),
                body = stringResource(R.string.radio_welcome_body),
                actionLabel = stringResource(R.string.radio_welcome_action),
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

            is RadioUiState.Connected -> ConnectedList(state, onDisconnect, padding)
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
            LazyColumn(
                contentPadding = PaddingValues(Dimens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
            ) {
                item { Text(stringResource(R.string.radio_choose), style = MaterialTheme.typography.titleMedium) }
                items(state.radios, key = { it.address }) { radio -> FoundRadioCard(radio, onRadioClick) }
            }
        }
    }
}

@Composable
private fun FoundRadioCard(radio: FoundRadio, onClick: (String) -> Unit) {
    Card(
        onClick = { onClick(radio.address) },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(radio.name ?: stringResource(R.string.radio_unnamed)) },
            supportingContent = radio.rssi?.let { rssi -> { Text(stringResource(distance(rssi))) } },
        )
    }
}

private fun distance(rssi: Int): Int = when {
    rssi >= VERY_CLOSE_DBM -> R.string.radio_very_close
    rssi >= CLOSE_DBM -> R.string.radio_close
    else -> R.string.radio_far
}

@Composable
private fun ConnectedList(state: RadioUiState.Connected, onDisconnect: () -> Unit, padding: PaddingValues) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        if (state.reconnecting) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        item { RadioHeader(state.details, state.reconnecting) }
        item {
            Column(Modifier.padding(horizontal = Dimens.SpaceM)) {
                OutlinedButton(onClick = onDisconnect) { Text(stringResource(R.string.radio_disconnect)) }
                Text(
                    stringResource(R.string.radio_disconnect_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            Text(
                stringResource(R.string.radio_channels),
                modifier = Modifier.padding(start = Dimens.SpaceM, end = Dimens.SpaceM, top = Dimens.SpaceL),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        items(state.details.channels, key = { "channel-${it.index}" }) { ChannelRow(it) }
        state.details.firmware?.let { firmware ->
            item {
                Text(
                    stringResource(R.string.radio_firmware, firmware),
                    modifier = Modifier.padding(Dimens.SpaceM),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RadioHeader(details: RadioDetails, reconnecting: Boolean) {
    val battery = if (details.pluggedIn) {
        stringResource(R.string.radio_plugged_in)
    } else {
        details.batteryPercent?.let { stringResource(R.string.radio_battery, it) }
    }
    val link = stringResource(if (reconnecting) R.string.radio_reconnecting else R.string.radio_connected)
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = {
            Text(
                details.name ?: stringResource(R.string.radio_unnamed),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        supportingContent = { Text(listOfNotNull(link, battery).joinToString(" · ")) },
    )
}

@Composable
private fun ChannelRow(channel: MeshChannel) {
    val security = stringResource(
        when (channel.security) {
            ChannelSecurity.OPEN -> R.string.radio_channel_open
            ChannelSecurity.PUBLIC_KEY -> R.string.radio_channel_public
            ChannelSecurity.PRIVATE -> R.string.radio_channel_private
        },
    )
    val primary = if (channel.isPrimary) stringResource(R.string.radio_channel_primary) else null
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(channel.name.ifEmpty { stringResource(R.string.radio_channel_unnamed) }) },
        supportingContent = { Text(listOfNotNull(primary, security).joinToString(" · ")) },
        // Names repeat: unnamed channels all show the radio preset.
        leadingContent = { Text("${channel.index}", style = MaterialTheme.typography.titleMedium) },
    )
}

private fun RadioFailure.message(): Int = when (this) {
    RadioFailure.BLUETOOTH_OFF -> R.string.radio_failed_bluetooth
    RadioFailure.NOT_REACHABLE -> R.string.radio_failed_unreachable
    RadioFailure.UNSUPPORTED_FIRMWARE -> R.string.radio_failed_firmware
}
