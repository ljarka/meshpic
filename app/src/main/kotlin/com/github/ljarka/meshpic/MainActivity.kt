package com.github.ljarka.meshpic

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import com.github.ljarka.meshpic.core.ui.theme.AppTheme
import com.github.ljarka.meshpic.feature.channels.AddChannelRoute
import com.github.ljarka.meshpic.feature.chat.ChatRoute
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var radio: RadioRepository

    @Inject
    lateinit var visibility: AppVisibility

    private var openRoute by mutableStateOf<Any?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            openRoute = intent.route()
            if (radio.state.value == RadioState.Disconnected && !radio.isPaused) radio.reconnect()
        }
        // Started while the app is visible: Android allows a foreground service only then.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                radio.state.collect { if (it.needsService) RadioService.start(this@MainActivity) }
            }
        }
        setContent {
            val hasKnownRadio by radio.hasKnownRadio.collectAsStateWithLifecycle()
            AppTheme {
                AppNavHost(hasKnownRadio, openRoute, onRouteOpened = { openRoute = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.route()?.let { openRoute = it }
    }

    override fun onStart() {
        super.onStart()
        visibility.isVisible = true
    }

    override fun onStop() {
        visibility.isVisible = false
        super.onStop()
    }

    companion object {
        private const val EXTRA_CONVERSATION = "conversation"
        private const val EXTRA_NAME = "name"

        fun intent(context: Context, conversationId: String? = null, name: String? = null): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_CONVERSATION, conversationId)
                .putExtra(EXTRA_NAME, name)

        private fun Intent.route(): Any? {
            if (action == Intent.ACTION_VIEW) return dataString?.let { AddChannelRoute(invite = it) }
            val id = getStringExtra(EXTRA_CONVERSATION) ?: return null
            return ChatRoute(id, getStringExtra(EXTRA_NAME).orEmpty())
        }
    }
}
