package com.github.ljarka.meshpic

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.github.ljarka.meshpic.core.model.Conversation
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioLink
import com.github.ljarka.meshpic.core.model.RadioRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The connection notification and those about new messages in private conversations. */
class AppNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val radio: RadioRepository,
    private val store: MessageStore,
    private val visibility: AppVisibility,
) {
    private val manager = NotificationManagerCompat.from(context)

    init {
        manager.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(CONNECTION_CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                    .setName(context.getString(R.string.notification_connection))
                    .setShowBadge(false)
                    .build(),
                NotificationChannelCompat.Builder(MESSAGE_CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
                    .setName(context.getString(R.string.notification_messages))
                    .build(),
            ),
        )
    }

    fun connection(link: RadioLink): Notification = NotificationCompat.Builder(context, CONNECTION_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(
            context.getString(
                if (link == RadioLink.CONNECTED) R.string.notification_connected else R.string.notification_connecting,
            ),
        )
        .setContentIntent(open(MainActivity.intent(context), CONNECTION_ID))
        .addAction(
            0,
            context.getString(R.string.notification_disconnect),
            PendingIntent.getService(context, 0, RadioService.disconnectIntent(context), PendingIntent.FLAG_IMMUTABLE),
        )
        .setOngoing(true)
        .setSilent(true)
        .build()

    fun updateConnection(link: RadioLink) = show(null, CONNECTION_ID, connection(link))

    /** Runs until cancelled. A conversation that has been read loses its notification. */
    suspend fun showNewMessages() = coroutineScope {
        launch {
            radio.newMessages.collect { message ->
                val conversation = store.conversations().first().firstOrNull { it.id == message.conversationId }
                // Open channels can be busy: they only count unread messages in the app.
                if (conversation?.isPrivate == true && !visibility.isVisible) show(conversation, message)
            }
        }
        launch {
            store.conversations().collect { all ->
                all.filter { it.unread == 0 }.forEach { manager.cancel(it.id, MESSAGE_ID) }
            }
        }
    }

    private fun show(conversation: Conversation, message: IncomingMessage) {
        val title = if (conversation.isDirect) message.senderName else "${message.senderName} · ${conversation.name}"
        val intent = MainActivity.intent(context, conversation.id, conversation.name)
        show(
            conversation.id,
            MESSAGE_ID,
            NotificationCompat.Builder(context, MESSAGE_CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(message.text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message.text))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setContentIntent(open(intent, conversation.id.hashCode()))
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun open(intent: Intent, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun show(tag: String?, id: Int, notification: Notification) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            manager.notify(tag, id, notification)
        }
    }

    companion object {
        const val CONNECTION_ID = 1
        private const val MESSAGE_ID = 2
        private const val CONNECTION_CHANNEL = "connection"
        private const val MESSAGE_CHANNEL = "messages"
    }
}
