package com.github.ljarka.meshpic.core.model

/** The radio's limit for a channel name, in UTF-8 bytes. */
const val MAX_CHANNEL_NAME_BYTES = 11

/**
 * Adds private channels to the connected radio: the only thing in the app that changes the radio.
 * It uses an empty slot, keeps a copy of all channels first and checks afterwards that the others are
 * as they were. Implemented by `:core:radio`.
 */
interface ChannelManager {
    /** Adds a channel with a new random key. */
    suspend fun create(name: String): AddChannelResult

    /** Adds the private channels of an invitation; the result is about the first one. */
    suspend fun join(link: String): AddChannelResult

    /** Names of the private channels in an invitation; empty when it isn't one. */
    fun readInvite(link: String): List<String>

    /**
     * An invitation to a private channel of the connected radio, or null. It contains the channel's key:
     * show it only when the owner asks, never log or store it.
     */
    fun inviteLink(conversationId: String): String?
}

sealed interface AddChannelResult {
    data class Added(val conversationId: String, val name: String) : AddChannelResult

    data class AlreadyThere(val conversationId: String, val name: String) : AddChannelResult

    /** All slots are taken. */
    data object NoRoom : AddChannelResult

    data object NotConnected : AddChannelResult

    data object InvalidInvite : AddChannelResult

    /** The radio didn't answer or didn't take it. The channels are as they were, as far as could be checked. */
    data object Failed : AddChannelResult
}
