package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.Conversation
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MeshChannel
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.MessageStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update

internal class InMemoryRadioMemory : RadioMemory {
    override var address: String? = null
    override var paused = false
}

internal class InMemoryMessageStore : MessageStore {
    val incoming = MutableStateFlow<List<IncomingMessage>>(emptyList())
    val outgoing = MutableStateFlow<List<MessageStatus>>(emptyList())
    val direct = MutableStateFlow<Map<String, String>>(emptyMap())

    override fun conversations(): Flow<List<Conversation>> = emptyFlow()

    override fun messages(conversationId: String): Flow<List<ChatMessage>> = emptyFlow()

    override suspend fun markRead(conversationId: String) = Unit

    override suspend fun saveChannels(channels: List<MeshChannel>) = Unit

    override suspend fun saveDirect(nodeId: String, name: String) = direct.update { it + (nodeId to name) }

    override suspend fun addIncoming(message: IncomingMessage): Boolean {
        if (incoming.value.any { it.senderId == message.senderId && it.packetId == message.packetId }) return false
        incoming.update { it + message }
        return true
    }

    override suspend fun addOutgoing(conversationId: String, text: String, timeEpochSeconds: Long): Long {
        outgoing.update { it + MessageStatus.SENDING }
        return outgoing.value.lastIndex.toLong()
    }

    override suspend fun setStatus(key: Long, status: MessageStatus) =
        outgoing.update { list -> list.mapIndexed { i, old -> if (i == key.toInt()) status else old } }
}
