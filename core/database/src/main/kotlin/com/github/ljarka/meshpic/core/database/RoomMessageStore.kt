package com.github.ljarka.meshpic.core.database

import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.Conversation
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MeshChannel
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

    override fun conversations(): Flow<List<Conversation>> =
        dao.conversations().map { rows -> rows.map { it.toConversation() } }

    override fun messages(conversationId: String): Flow<List<ChatMessage>> =
        dao.newest(conversationId, MAX_SHOWN).map { list -> list.asReversed().map { it.toChatMessage() } }

    override suspend fun markRead(conversationId: String) = dao.markRead(conversationId)

    override suspend fun saveChannels(channels: List<MeshChannel>) = dao.saveChannels(
        // Two slots with the same name and key are one conversation.
        channels.distinctBy { it.id }.map {
            ConversationEntity(
                id = it.id,
                name = it.name,
                isDirect = false,
                isPrivate = it.security == ChannelSecurity.PRIVATE,
                isNearby = it.isPrimary && it.security != ChannelSecurity.PRIVATE,
                slot = it.index,
            )
        },
    )

    override suspend fun saveDirect(nodeId: String, name: String) =
        dao.save(ConversationEntity(nodeId, name, isDirect = true, isPrivate = true, isNearby = false, slot = 0))

    override suspend fun addIncoming(message: IncomingMessage): Boolean = dao.insert(
        MessageEntity(
            conversationId = message.conversationId,
            senderId = message.senderId,
            senderName = message.senderName,
            packetId = message.packetId,
            text = message.text,
            timeEpochSeconds = message.timeEpochSeconds,
            status = MessageStatus.RECEIVED.name,
        ),
    ) != -1L

    override suspend fun addOutgoing(conversationId: String, text: String, timeEpochSeconds: Long): Long {
        closeLeftovers()
        return dao.insert(
            MessageEntity(
                conversationId = conversationId,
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

private fun ConversationRow.toConversation() = Conversation(
    id = conversation.id,
    name = conversation.name,
    isDirect = conversation.isDirect,
    isPrivate = conversation.isPrivate,
    isNearby = conversation.isNearby,
    slot = conversation.slot,
    last = last?.toChatMessage(),
    unread = unread,
)
