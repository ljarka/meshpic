package com.github.ljarka.meshpic.feature.chat

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [chatScreen] to its NavHost. */
@Serializable
data class ChatRoute(val conversationId: String, val name: String)

fun NavGraphBuilder.chatScreen(
    onBack: () -> Unit,
    onInvite: (conversationId: String, name: String) -> Unit,
    onPhoto: (name: String) -> Unit,
) {
    composable<ChatRoute> { ChatScreen(it.toRoute<ChatRoute>(), onBack, onInvite, onPhoto) }
}
