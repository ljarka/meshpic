package com.github.ljarka.meshpic

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.github.ljarka.meshpic.feature.chat.ChatRoute
import com.github.ljarka.meshpic.feature.chat.chatScreen
import com.github.ljarka.meshpic.feature.radio.RadioRoute
import com.github.ljarka.meshpic.feature.radio.radioScreen

/**
 * Root navigation graph: the only place that knows every feature. Each feature exposes a route
 * and a `NavGraphBuilder.<feature>Screen(...)` extension; navigation between features happens
 * here through the callbacks those extensions take.
 */
@Composable
fun AppNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = RadioRoute, modifier = modifier) {
        radioScreen(onChannelClick = { navController.navigate(ChatRoute(it.id, it.name)) })
        chatScreen(onBack = navController::popBackStack)
    }
}
