package com.github.ljarka.meshpic.feature.channels

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.meshpic.core.ui.component.MessageState
import com.github.ljarka.meshpic.core.ui.component.QrCode
import com.github.ljarka.meshpic.core.ui.theme.Dimens

private const val QR_WIDTH = 0.8f

@Composable
fun InviteScreen(route: InviteRoute, onBack: () -> Unit) {
    val viewModel = hiltViewModel<InviteViewModel, InviteViewModel.Factory> { it.create(route) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    InviteContent(state, onBack, onShare = { context.share(it) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InviteContent(state: InviteUiState, onBack: () -> Unit, onShare: (String) -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.channels_invite_title, state.name)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.channels_back))
                    }
                },
            )
        },
    ) { padding ->
        val link = state.link
        if (link == null) {
            MessageState(stringResource(R.string.channels_invite_offline), Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(Dimens.SpaceL),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceL),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.channels_invite_body), textAlign = TextAlign.Center)
            Surface(Modifier.fillMaxWidth(QR_WIDTH), shape = MaterialTheme.shapes.large) {
                QrCode(link, stringResource(R.string.channels_qr_description, state.name))
            }
            Button(onClick = { onShare(link) }) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Text(stringResource(R.string.channels_share), Modifier.padding(start = Dimens.SpaceS))
            }
            Text(
                stringResource(R.string.channels_invite_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun Context.share(link: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
    startActivity(Intent.createChooser(send, null))
}
