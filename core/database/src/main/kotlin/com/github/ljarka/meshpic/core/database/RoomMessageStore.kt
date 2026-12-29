package com.github.ljarka.meshpic.core.database

import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.MessageStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val MAX_SHOWN = 500

internal class RoomMessageStore(private val dao: MessageDao) : MessageStore {
    private val firstWrite = Mutex()
    private var leftoversClosed = false

    override fun messages(channelId: String): Flow<List<ChatMessage>> =
        dao.newest(channelId, MAX_SHOWN).map { list -> list.asReversed().map { it.toChatMessage() } }

    override suspend fun addIncoming(message: IncomingMessage) {
        dao.insert(
            MessageEntity(
                channelId = message.channelId,
                senderId = message.senderId,
                senderName = message.senderName,
                packetId = message.packetId,
                text = message.text,
                timeEpochSeconds = message.timeEpochSeconds,
                status = MessageStatus.RECEIVED.name,
            ),
        )
    }

    override suspend fun addOutgoing(channelId: String, text: String, timeEpochSeconds: Long): Long {
        closeLeftovers()
        return dao.insert(
            MessageEntity(
                channelId = channelId,
                senderId = null,
                senderName = null,
                packetId = null,
                text = text,
                timeEpochSeconds = timeEpochSeconds,
                status = MessageStatus.SENDING.name,
            ),
        )
    }

    override suspend fun setStatus(key: Long, status: MessageStatus) = dao.setStatus(key, status.name)

    /** Messages still "sending" when the app was killed: their fate is unknown. */
    private suspend fun closeLeftovers() = firstWrite.withLock {
        if (!leftoversClosed) {
            dao.replaceStatus(MessageStatus.SENDING.name, MessageStatus.UNCONFIRMED.name)
            leftoversClosed = true
        }
    }
}

private fun MessageEntity.toChatMessage() =
    ChatMessage(key, text, senderName, timeEpochSeconds, MessageStatus.valueOf(status))
