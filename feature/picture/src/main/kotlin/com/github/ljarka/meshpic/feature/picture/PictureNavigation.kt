package com.github.ljarka.meshpic.feature.picture

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [pictureScreen] to its NavHost. [name] is the conversation's. */
@Serializable
data class PictureRoute(val name: String)

fun NavGraphBuilder.pictureScreen(onBack: () -> Unit) {
    composable<PictureRoute> { PictureScreen(it.toRoute<PictureRoute>().name, onBack) }
}
