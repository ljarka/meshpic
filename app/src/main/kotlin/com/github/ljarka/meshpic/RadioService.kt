package com.github.ljarka.meshpic

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import com.github.ljarka.meshpic.core.model.link
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

internal val RadioState.needsService: Boolean
    get() = this is RadioState.Connected || this is RadioState.Connecting

/**
 * Keeps the connection, and so incoming messages, while the app is in the background. It lives exactly
 * as long as the connection: [RadioRepository] connects, this only keeps the process running.
 */
@AndroidEntryPoint
class RadioService : Service() {
    @Inject
    lateinit var radio: RadioRepository

    @Inject
    lateinit var notifications: AppNotifications

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var isWatching = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DISCONNECT) radio.disconnect()
        if (!enterForeground(notifications.connection(radio.state.value.link))) {
            stopSelf()
            return START_NOT_STICKY
        }
        // No intent: Android restarted the service after killing the app to free memory.
        if (intent == null && radio.state.value == RadioState.Disconnected && !radio.isPaused) radio.reconnect()
        watch()
        return START_STICKY
    }

    private fun watch() {
        if (isWatching) return
        isWatching = true
        scope.launch { notifications.showNewMessages() }
        scope.launch {
            radio.state.takeWhile { it.needsService }.distinctUntilChanged { a, b -> a.link == b.link }
                .collect { notifications.updateConnection(it.link) }
            ServiceCompat.stopForeground(this@RadioService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun enterForeground(notification: Notification): Boolean = try {
        ServiceCompat.startForeground(
            this,
            AppNotifications.CONNECTION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        true
    } catch (e: IllegalStateException) {
        // Android 12+ can refuse it when the app isn't visible. Opening the app connects again.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || e !is ForegroundServiceStartNotAllowedException) throw e
        false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_DISCONNECT = "disconnect"

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, RadioService::class.java))

        fun disconnectIntent(context: Context): Intent =
            Intent(context, RadioService::class.java).setAction(ACTION_DISCONNECT)
    }
}
