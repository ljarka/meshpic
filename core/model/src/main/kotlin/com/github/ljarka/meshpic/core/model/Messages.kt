package com.github.ljarka.meshpic.core.model

import kotlinx.coroutines.flow.Flow

/** Longest text in UTF-8 bytes. The radio takes a little more; the rest is a safety margin. */
const val MAX_TEXT_BYTES = 200

enum class MessageStatus {
    /** Written by somebody else. */
    RECEIVED,
    SENDING,

    /** Another radio was heard passing it on. */
    CONFIRMED,

    /** Transmitted, but no other radio was heard passing it on. */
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

data class IncomingMessage(
    val channelId: String,
    val senderId: String,
    val senderName: String,
    /** Given by the sender's radio; together with [senderId] it recognises a repeated delivery. */
    val packetId: Int,
    val text: String,
    val timeEpochSeconds: Long,
)

/** Message history on the phone. Implemented by `:core:database`. */
interface MessageStore {
    /** Oldest first. */
    fun messages(channelId: String): Flow<List<ChatMessage>>

    /** A message already stored is ignored. */
    suspend fun addIncoming(message: IncomingMessage)

    /** Stores the owner's message as [MessageStatus.SENDING] and returns its key. */
    suspend fun addOutgoing(channelId: String, text: String, timeEpochSeconds: Long): Long

    suspend fun setStatus(key: Long, status: MessageStatus)
}
