package com.github.ljarka.meshpic.feature.radio

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.github.ljarka.meshpic.core.model.MeshChannel
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [radioScreen] to its NavHost. */
@Serializable
object RadioRoute

fun NavGraphBuilder.radioScreen(onChannelClick: (MeshChannel) -> Unit) {
    composable<RadioRoute> { RadioScreen(onChannelClick) }
}
