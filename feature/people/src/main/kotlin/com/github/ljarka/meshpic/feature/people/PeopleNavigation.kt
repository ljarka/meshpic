package com.github.ljarka.meshpic.feature.people

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [peopleScreen] to its NavHost. */
@Serializable
object PeopleRoute

fun NavGraphBuilder.peopleScreen(onOpen: (conversationId: String, name: String) -> Unit) {
    composable<PeopleRoute> { PeopleScreen(onOpen) }
}
