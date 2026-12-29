package com.github.ljarka.meshpic.feature.conversations

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.meshpic.core.model.Conversation
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.ui.component.Avatar
import com.github.ljarka.meshpic.core.ui.component.ConnectionStrip
import com.github.ljarka.meshpic.core.ui.component.LoadingState
import com.github.ljarka.meshpic.core.ui.component.friendlyTime
import com.github.ljarka.meshpic.core.ui.component.personName
import com.github.ljarka.meshpic.core.ui.theme.Dimens
import java.time.LocalDate

private const val MAX_BADGE = 99

@Composable
fun ConversationsScreen(
    onOpen: (String, String) -> Unit,
    onAdd: () -> Unit,
    viewModel: ConversationsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var askForNotifications by rememberSaveable {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        askForNotifications = false
    }
    ConversationsContent(
        state = state,
        askForNotifications = askForNotifications && state.link == RadioLink.CONNECTED,
        onOpen = onOpen,
        onAdd = onAdd,
        onConnect = viewModel::onConnect,
        onNotifications = { yes ->
            if (yes && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                askForNotifications = false
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsContent(
    state: ConversationsUiState,
    askForNotifications: Boolean,
    onOpen: (conversationId: String, name: String) -> Unit,
    onAdd: () -> Unit,
    onConnect: () -> Unit,
    onNotifications: (allow: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.conversations_title)) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.conversations_add)) },
                // Screen readers get the description from the icon: this button hides its text from them.
                icon = { Icon(Icons.Filled.Add, stringResource(R.string.conversations_add)) },
                onClick = onAdd,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ConnectionStrip(state.link, onConnect)
            if (state.isLoading) {
                LoadingState()
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = Dimens.FabSpace)) {
                    if (askForNotifications) item { NotificationCard(onNotifications) }
                    item { SectionTitle(R.string.conversations_private, R.string.conversations_private_hint) }
                    if (state.private.isEmpty()) item { Hint(R.string.conversations_private_empty) }
                    items(state.private, key = { it.id }) { ConversationRow(it, state.today, onOpen) }
                    if (state.open.isNotEmpty()) {
                        item { SectionTitle(R.string.conversations_open, R.string.conversations_open_hint) }
                        items(state.open, key = { it.id }) { ConversationRow(it, state.today, onOpen) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: Int, hint: Int) {
    Column(Modifier.padding(start = Dimens.SpaceM, end = Dimens.SpaceM, top = Dimens.SpaceM, bottom = Dimens.SpaceXs)) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Hint(text: Int) = Text(
    stringResource(text),
    modifier = Modifier.padding(Dimens.SpaceM),
    style = MaterialTheme.typography.bodyMedium,
)

@Composable
private fun NotificationCard(onAnswer: (Boolean) -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(Modifier.padding(start = Dimens.SpaceM, end = Dimens.SpaceS, top = Dimens.SpaceM)) {
            Text(stringResource(R.string.conversations_notify), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.conversations_notify_no)) }
                TextButton(onClick = { onAnswer(true) }) { Text(stringResource(R.string.conversations_notify_yes)) }
            }
        }
    }
}

@Composable
private fun ConversationRow(item: Conversation, today: LocalDate, onOpen: (String, String) -> Unit) {
    val name = when {
        item.isNearby -> stringResource(R.string.conversations_nearby)
        item.isDirect -> personName(item.name)
        else -> item.name.ifEmpty { stringResource(R.string.conversations_channel, item.slot) }
    }
    val bold = if (item.unread > 0) FontWeight.Bold else null
    ListItem(
        modifier = Modifier.clickable { onOpen(item.id, name) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
        leadingContent = {
            Avatar(
                id = item.id,
                name = if (item.isDirect) item.name else name,
                icon = when {
                    item.isNearby -> Icons.Filled.Place
                    item.isPrivate && !item.isDirect -> Icons.Filled.Lock
                    else -> null
                },
            )
        },
        headlineContent = { Text(name, fontWeight = bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(preview(item), fontWeight = bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
                item.last?.let { Text(friendlyTime(it.timeEpochSeconds, today)) }
                if (item.unread > 0) {
                    Badge(containerColor = MaterialTheme.colorScheme.tertiary) {
                        Text(if (item.unread > MAX_BADGE) "$MAX_BADGE+" else "${item.unread}")
                    }
                }
            }
        },
    )
}

@Composable
private fun preview(item: Conversation): String {
    val last = item.last ?: return stringResource(R.string.conversations_no_messages)
    val sender = last.senderName ?: return stringResource(R.string.conversations_mine, last.text)
    return if (item.isDirect) last.text else "${personName(sender)}: ${last.text}"
}
