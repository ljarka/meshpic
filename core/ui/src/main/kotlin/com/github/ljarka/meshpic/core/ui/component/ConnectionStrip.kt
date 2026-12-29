package com.github.ljarka.meshpic.core.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.ui.R
import com.github.ljarka.meshpic.core.ui.theme.Dimens

/** Says that the radio is away. Takes no space while everything works. */
@Composable
fun ConnectionStrip(link: RadioLink, onConnect: () -> Unit, modifier: Modifier = Modifier) {
    if (link == RadioLink.CONNECTED) return
    val colors = MaterialTheme.colorScheme
    val offline = link == RadioLink.OFFLINE
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS),
        shape = MaterialTheme.shapes.large,
        color = if (offline) colors.tertiaryContainer else colors.secondaryContainer,
    ) {
        Column {
            Row(Modifier.padding(horizontal = Dimens.SpaceM), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (offline) R.string.ui_radio_offline else R.string.ui_radio_connecting),
                    modifier = Modifier.weight(1f).padding(vertical = Dimens.SpaceM),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (offline) TextButton(onClick = onConnect) { Text(stringResource(R.string.ui_radio_connect)) }
            }
            if (!offline) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}
