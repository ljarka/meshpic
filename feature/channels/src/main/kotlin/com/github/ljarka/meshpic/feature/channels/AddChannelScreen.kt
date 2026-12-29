package com.github.ljarka.meshpic.feature.channels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.ui.component.ConnectionStrip
import com.github.ljarka.meshpic.core.ui.theme.Dimens

@Composable
fun AddChannelScreen(
    invite: String?,
    onBack: () -> Unit,
    onAdded: (String, String) -> Unit,
    onJoined: (String, String) -> Unit,
    viewModel: AddChannelViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var link by rememberSaveable { mutableStateOf(invite.orEmpty()) }
    LaunchedEffect(state.done) {
        state.done?.let { done ->
            viewModel.onDoneHandled()
            if (done.isNew) onAdded(done.conversationId, done.name) else onJoined(done.conversationId, done.name)
        }
    }
    AddChannelContent(
        state = state,
        link = link,
        invitedTo = viewModel.invitedTo(link),
        onLinkChange = { link = it },
        onBack = onBack,
        onCreate = viewModel::onCreate,
        onJoin = { viewModel.onJoin(link) },
        onConnect = viewModel::onConnect,
    )
}

/** [invitedTo]: the channels [link] leads to; empty when it isn't an invitation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddChannelContent(
    state: AddChannelUiState,
    link: String,
    invitedTo: List<String>,
    onLinkChange: (String) -> Unit,
    onBack: () -> Unit,
    onCreate: (String) -> Unit,
    onJoin: () -> Unit,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val canAct = state.link == RadioLink.CONNECTED && !state.isWorking
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.channels_add_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.channels_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())) {
            if (state.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth())
            ConnectionStrip(state.link, onConnect)
            Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM)) {
                state.problem?.let { Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error) }
                CreateSection(canAct, onCreate)
                HorizontalDivider(Modifier.padding(vertical = Dimens.SpaceS))
                JoinSection(canAct, link, invitedTo, onLinkChange, onJoin)
            }
        }
    }
}

@Composable
private fun ColumnScope.CreateSection(canAct: Boolean, onCreate: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    val fits = nameFits(name)
    Text(stringResource(R.string.channels_create_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.channels_create_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.channels_name)) },
        isError = !fits,
        supportingText = {
            Text(stringResource(if (fits) R.string.channels_name_hint else R.string.channels_name_too_long))
        },
        singleLine = true,
    )
    Button(onClick = { onCreate(name) }, enabled = canAct && fits && name.isNotBlank()) {
        Text(stringResource(R.string.channels_create))
    }
}

@Composable
private fun ColumnScope.JoinSection(
    canAct: Boolean,
    link: String,
    invitedTo: List<String>,
    onLinkChange: (String) -> Unit,
    onJoin: () -> Unit,
) {
    val isWrong = link.isNotBlank() && invitedTo.isEmpty()
    Text(stringResource(R.string.channels_join_title), style = MaterialTheme.typography.titleLarge)
    OutlinedTextField(
        value = link,
        onValueChange = onLinkChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.channels_invite_link)) },
        isError = isWrong,
        supportingText = {
            Text(
                when {
                    isWrong -> stringResource(R.string.channels_invite_wrong)
                    invitedTo.isEmpty() -> stringResource(R.string.channels_invite_hint)
                    else -> stringResource(R.string.channels_invited_to, invitedTo.joinToString())
                },
            )
        },
        singleLine = true,
    )
    OutlinedButton(onClick = onJoin, enabled = canAct && invitedTo.isNotEmpty()) {
        Text(stringResource(R.string.channels_join))
    }
}

private fun AddChannelProblem.message(): Int = when (this) {
    AddChannelProblem.NO_ROOM -> R.string.channels_no_room
    AddChannelProblem.NOT_CONNECTED -> R.string.channels_not_connected
    AddChannelProblem.INVALID_INVITE -> R.string.channels_invite_wrong
    AddChannelProblem.FAILED -> R.string.channels_failed
}
