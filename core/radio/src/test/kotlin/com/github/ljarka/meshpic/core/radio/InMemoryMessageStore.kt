package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.ChatMessage
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.MessageStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update

internal class InMemoryMessageStore : MessageStore {
    val incoming = MutableStateFlow<List<IncomingMessage>>(emptyList())
    val outgoing = MutableStateFlow<List<MessageStatus>>(emptyList())

    override fun messages(channelId: String): Flow<List<ChatMessage>> = emptyFlow()

    override suspend fun addIncoming(message: IncomingMessage) = incoming.update { it + message }

    override suspend fun addOutgoing(channelId: String, text: String, timeEpochSeconds: Long): Long {
        outgoing.update { it + MessageStatus.SENDING }
        return outgoing.value.lastIndex.toLong()
    }

    override suspend fun setStatus(key: Long, status: MessageStatus) =
        outgoing.update { list -> list.mapIndexed { i, old -> if (i == key.toInt()) status else old } }
}
