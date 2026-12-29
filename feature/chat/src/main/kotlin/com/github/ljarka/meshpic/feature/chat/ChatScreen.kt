package com.github.ljarka.meshpic.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.ui.component.LoadingState
import com.github.ljarka.meshpic.core.ui.component.MessageState
import com.github.ljarka.meshpic.core.ui.theme.Dimens
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val BUBBLE_WIDTH = 0.85f
private const val MAX_INPUT_LINES = 4

@Composable
fun ChatScreen(route: ChatRoute, onBack: () -> Unit) {
    val viewModel = hiltViewModel<ChatViewModel, ChatViewModel.Factory> { it.create(route) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ChatContent(state, onBack, viewModel::onSend)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatContent(state: ChatUiState, onBack: () -> Unit, onSend: (String) -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { ChatTitle(state) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.chat_back))
                    }
                },
            )
        },
        bottomBar = { MessageInput(enabled = state.security != null, onSend = onSend) },
    ) { padding ->
        val messages = state.messages
        when {
            messages == null -> LoadingState(Modifier.padding(padding))

            messages.isEmpty() -> MessageState(
                title = stringResource(R.string.chat_empty_title),
                body = stringResource(R.string.chat_empty_body),
                modifier = Modifier.padding(padding),
            )

            else -> MessageList(messages, padding)
        }
    }
}

@Composable
private fun ChatTitle(state: ChatUiState) {
    Column {
        Text(state.channelName, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            stringResource(
                when (state.security) {
                    null -> R.string.chat_not_connected
                    ChannelSecurity.PRIVATE -> R.string.chat_private
                    ChannelSecurity.OPEN, ChannelSecurity.PUBLIC_KEY -> R.string.chat_public
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MessageList(messages: List<ChatMessage>, padding: PaddingValues) {
    val listState = rememberLazyListState()
    val newest = messages.last()
    // Follow new messages, but don't pull the reader away from older ones; an own message always shows.
    LaunchedEffect(newest.key) {
        if (listState.firstVisibleItemIndex <= 1 || newest.senderName == null) listState.scrollToItem(0)
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(Dimens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS, Alignment.Bottom),
    ) {
        items(messages.asReversed(), key = { it.key }) { MessageBubble(it) }
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val mine = message.senderName == null
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier.fillMaxWidth(BUBBLE_WIDTH),
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        ) {
            Surface(
                color = if (mine) colors.primaryContainer else colors.surfaceVariant,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(Modifier.padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS)) {
                    message.senderName?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = colors.primary)
                    }
                    Text(message.text)
                }
            }
            val failed = message.status == MessageStatus.NOT_SENT
            Text(
                listOfNotNull(time(message.timeEpochSeconds), message.status.label()?.let { stringResource(it) })
                    .joinToString(" · "),
                modifier = Modifier.padding(horizontal = Dimens.SpaceS),
                style = MaterialTheme.typography.labelSmall,
                color = if (failed) colors.error else colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MessageInput(enabled: Boolean, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val tooLong = !fits(text)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(Dimens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                enabled = enabled,
                placeholder = { Text(stringResource(R.string.chat_hint)) },
                isError = tooLong,
                supportingText = if (tooLong) {
                    { Text(stringResource(R.string.chat_too_long)) }
                } else {
                    null
                },
                maxLines = MAX_INPUT_LINES,
            )
            IconButton(
                onClick = {
                    onSend(text)
                    text = ""
                },
                enabled = enabled && !tooLong && text.isNotBlank(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.chat_send))
            }
        }
    }
}

private fun time(epochSeconds: Long): String = Instant.ofEpochSecond(epochSeconds)
    .atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT))

private fun MessageStatus.label(): Int? = when (this) {
    MessageStatus.RECEIVED -> null
    MessageStatus.SENDING -> R.string.chat_status_sending
    MessageStatus.CONFIRMED -> R.string.chat_status_confirmed
    MessageStatus.UNCONFIRMED -> R.string.chat_status_unconfirmed
    MessageStatus.NOT_SENT -> R.string.chat_status_not_sent
}
