package com.github.ljarka.meshpic.core.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.github.ljarka.meshpic.core.ui.R
import com.github.ljarka.meshpic.core.ui.theme.Dimens

private const val UNKNOWN_PREFIX = '!'
private const val UNKNOWN_SUFFIX_LENGTH = 4

/** A round picture of a person or channel: their emoji if they have one, else [icon], else the first letter. */
@Composable
fun Avatar(
    id: String,
    name: String,
    modifier: Modifier = Modifier,
    shortName: String? = null,
    icon: ImageVector? = null,
) {
    val colors = MaterialTheme.colorScheme
    // The same person always gets the same color.
    val (background, content) = when (id.hashCode().mod(3)) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Surface(modifier.size(Dimens.Avatar), shape = CircleShape, color = background, contentColor = content) {
        Box(contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null)
            } else {
                Text(avatarText(name, shortName), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

internal fun avatarText(name: String, shortName: String?): String {
    val emoji = shortName?.takeIf { short ->
        short.isNotBlank() && short.none { it.code < 128 || it.isLetterOrDigit() }
    }
    if (emoji != null) return emoji
    val text = name.trim()
    if (text.isEmpty() || text.first() == UNKNOWN_PREFIX) return "?"
    return String(Character.toChars(text.codePointAt(0))).uppercase()
}

/** Radios that haven't introduced themselves only have a number, like "!bf64ef27". */
@Composable
fun personName(name: String): String = if (name.startsWith(UNKNOWN_PREFIX)) {
    stringResource(R.string.ui_unknown_person, name.takeLast(UNKNOWN_SUFFIX_LENGTH))
} else {
    name
}
