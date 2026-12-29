package com.github.ljarka.meshpic

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.github.ljarka.meshpic.feature.chat.ChatRoute
import com.github.ljarka.meshpic.feature.chat.chatScreen
import com.github.ljarka.meshpic.feature.conversations.ConversationsRoute
import com.github.ljarka.meshpic.feature.conversations.conversationsScreen
import com.github.ljarka.meshpic.feature.people.PeopleRoute
import com.github.ljarka.meshpic.feature.people.peopleScreen
import com.github.ljarka.meshpic.feature.radio.RadioRoute
import com.github.ljarka.meshpic.feature.radio.RadioScreen
import com.github.ljarka.meshpic.feature.radio.radioScreen

private enum class Tab(val route: Any, val icon: ImageVector, @param:StringRes val label: Int) {
    CONVERSATIONS(ConversationsRoute, Icons.Filled.Email, R.string.tab_conversations),
    PEOPLE(PeopleRoute, Icons.Filled.Person, R.string.tab_people),
    RADIO(RadioRoute, Icons.Filled.Settings, R.string.tab_radio),
}

/**
 * Root navigation: the only place that knows every feature. Until the first radio is connected there is
 * only the welcome screen. [openChat] is a conversation to show at once, from a notification.
 */
@Composable
fun AppNavHost(hasKnownRadio: Boolean, openChat: ChatRoute?, onChatOpened: () -> Unit) {
    if (!hasKnownRadio) {
        RadioScreen()
        return
    }
    val navController = rememberNavController()
    val destination = navController.currentBackStackEntryAsState().value?.destination
    val currentTab = Tab.entries.firstOrNull { tab -> destination?.hasRoute(tab.route::class) == true }

    LaunchedEffect(openChat) {
        if (openChat != null) {
            navController.navigate(openChat) {
                popUpTo(ConversationsRoute)
                launchSingleTop = false
            }
            onChatOpened()
        }
    }

    Column {
        val hostInsets = if (currentTab == null) Modifier else Modifier.consumeWindowInsets(WindowInsets.navigationBars)
        NavHost(navController, startDestination = ConversationsRoute, modifier = Modifier.weight(1f).then(hostInsets)) {
            val openConversation = { id: String, name: String -> navController.navigate(ChatRoute(id, name)) }
            conversationsScreen(openConversation)
            peopleScreen(openConversation)
            radioScreen()
            chatScreen(onBack = navController::popBackStack)
        }
        if (currentTab != null) {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = tab == currentTab,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.label)) },
                    )
                }
            }
        }
    }
}
