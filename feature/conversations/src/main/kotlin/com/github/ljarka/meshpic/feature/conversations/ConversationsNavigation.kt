package com.github.ljarka.meshpic.feature.conversations

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [conversationsScreen] to its NavHost. */
@Serializable
object ConversationsRoute

fun NavGraphBuilder.conversationsScreen(onOpen: (conversationId: String, name: String) -> Unit, onAdd: () -> Unit) {
    composable<ConversationsRoute> { ConversationsScreen(onOpen, onAdd) }
}
