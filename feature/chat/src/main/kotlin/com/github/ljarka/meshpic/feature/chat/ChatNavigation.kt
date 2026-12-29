package com.github.ljarka.meshpic.feature.chat

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [chatScreen] to its NavHost. */
@Serializable
data class ChatRoute(val channelId: String, val channelName: String)

fun NavGraphBuilder.chatScreen(onBack: () -> Unit) {
    composable<ChatRoute> { ChatScreen(it.toRoute<ChatRoute>(), onBack) }
}
