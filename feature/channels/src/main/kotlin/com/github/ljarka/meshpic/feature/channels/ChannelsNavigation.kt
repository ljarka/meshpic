package com.github.ljarka.meshpic.feature.channels

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** Adding a private channel, or joining one: [invite] is the link of an opened invitation. */
@Serializable
data class AddChannelRoute(val invite: String? = null)

/** The QR code and link that let others into a private channel. */
@Serializable
data class InviteRoute(val conversationId: String, val name: String)

/**
 * Navigation contract of this feature. [onAdded] gets a channel just created, [onJoined] one entered
 * through an invitation (or one that was already there).
 */
fun NavGraphBuilder.channelsScreens(
    onBack: () -> Unit,
    onAdded: (conversationId: String, name: String) -> Unit,
    onJoined: (conversationId: String, name: String) -> Unit,
) {
    composable<AddChannelRoute> { AddChannelScreen(it.toRoute<AddChannelRoute>().invite, onBack, onAdded, onJoined) }
    composable<InviteRoute> { InviteScreen(it.toRoute<InviteRoute>(), onBack) }
}
