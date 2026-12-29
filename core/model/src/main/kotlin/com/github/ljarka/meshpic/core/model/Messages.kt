package com.github.ljarka.meshpic.core.model

import kotlinx.coroutines.flow.Flow

/** Longest text in UTF-8 bytes. The radio takes a little more; the rest is a safety margin. */
const val MAX_TEXT_BYTES = 200

enum class MessageStatus {
    /** Written by somebody else. */
    RECEIVED,
    SENDING,

    /** Channel: another radio was heard passing it on. Direct message: the radio reported success. */
    CONFIRMED,

    /** Transmitted, but nothing came back. */
    UNCONFIRMED,

    /** Never transmitted. */
    NOT_SENT,
}

data class ChatMessage(
    val key: Long,
    val text: String,
    /** Null for the owner's own message. */
    val senderName: String?,
    val timeEpochSeconds: Long,
    val status: MessageStatus,
)

/** A channel, or a direct exchange with one person. */
data class Conversation(
    /** [MeshChannel.id], or [MeshNode.id] for a direct exchange. */
    val id: String,
    val name: String,
    val isDirect: Boolean,
    /** Only the people in it can read it. */
    val isPrivate: Boolean,
    /** The radio's main public channel, where everybody around is. */
    val isNearby: Boolean,
    val slot: Int,
    val last: ChatMessage?,
    val unread: Int,
)

data class IncomingMessage(
    val conversationId: String,
    val senderId: String,
    val senderName: String,
    /** Given by the sender's radio; together with [senderId] it recognises a repeated delivery. */
    val packetId: Int,
    val text: String,
    val timeEpochSeconds: Long,
)

/** Conversations and messages on the phone, also without a radio. Implemented by `:core:database`. */
interface MessageStore {
    /** Most recently active first. */
    fun conversations(): Flow<List<Conversation>>

    /** Oldest first. */
    fun messages(conversationId: String): Flow<List<ChatMessage>>

    suspend fun markRead(conversationId: String)

    /** The channels the radio has now. One that is gone stays only if it has messages. */
    suspend fun saveChannels(channels: List<MeshChannel>)

    /** Starts a direct exchange, or updates the person's name in an existing one. */
    suspend fun saveDirect(nodeId: String, name: String)

    /** Returns false for a message already stored. */
    suspend fun addIncoming(message: IncomingMessage): Boolean

    /** Stores the owner's message as [MessageStatus.SENDING] and returns its key. */
    suspend fun addOutgoing(conversationId: String, text: String, timeEpochSeconds: Long): Long

    suspend fun setStatus(key: Long, status: MessageStatus)
}
