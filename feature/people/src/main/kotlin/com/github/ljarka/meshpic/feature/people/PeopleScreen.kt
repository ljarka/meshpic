package com.github.ljarka.meshpic.feature.people

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.ui.component.Avatar
import com.github.ljarka.meshpic.core.ui.component.ConnectionStrip
import com.github.ljarka.meshpic.core.ui.component.MessageState
import com.github.ljarka.meshpic.core.ui.component.personName
import com.github.ljarka.meshpic.core.ui.theme.Dimens

@Composable
fun PeopleScreen(onOpen: (String, String) -> Unit, viewModel: PeopleViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PeopleContent(state, onOpen, viewModel::onConnect)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleContent(
    state: PeopleUiState,
    onOpen: (conversationId: String, name: String) -> Unit,
    onConnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.people_title)) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ConnectionStrip(state.link, onConnect)
            if (state.recent.isEmpty() && state.earlier.isEmpty()) {
                if (state.link != RadioLink.CONNECTING) {
                    MessageState(
                        title = stringResource(R.string.people_empty_title),
                        body = stringResource(R.string.people_empty_body),
                    )
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    section(R.string.people_recent, state.recent, onOpen)
                    section(R.string.people_earlier, state.earlier, onOpen)
                }
            }
        }
    }
}

private fun LazyListScope.section(title: Int, rows: List<PersonRow>, onOpen: (String, String) -> Unit) {
    if (rows.isEmpty()) return
    item {
        Text(
            stringResource(title, rows.size),
            modifier = Modifier.padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    items(rows, key = { it.node.id }) { PersonItem(it, onOpen) }
}

@Composable
private fun PersonItem(row: PersonRow, onOpen: (String, String) -> Unit) {
    val node = row.node
    val name = personName(node.name)
    val way = when (val hops = node.hopsAway) {
        null -> null
        0 -> stringResource(R.string.people_direct)
        else -> pluralStringResource(R.plurals.people_through, hops, hops)
    }
    ListItem(
        modifier = if (node.canReceiveDirect) Modifier.clickable { onOpen(node.id, name) } else Modifier,
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
        leadingContent = { Avatar(node.id, node.name, shortName = node.shortName) },
        headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(listOfNotNull(row.minutesAgo?.let { ago(it) }, way).joinToString(" · ")) },
        trailingContent = if (node.canReceiveDirect) {
            { Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.people_write)) }
        } else {
            null
        },
    )
}

@Composable
private fun ago(minutes: Long): String = when {
    minutes < 1 -> stringResource(R.string.people_now)
    minutes < MINUTES_IN_HOUR -> stringResource(R.string.people_minutes, minutes)
    minutes < MINUTES_IN_DAY -> stringResource(R.string.people_hours, minutes / MINUTES_IN_HOUR)
    else -> stringResource(R.string.people_days, minutes / MINUTES_IN_DAY)
}
