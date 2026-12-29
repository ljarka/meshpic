package com.github.ljarka.meshpic.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** A radio seen over Bluetooth and not connected yet. */
data class FoundRadio(val address: String, val name: String?, val rssi: Int?)

/** How well a channel hides its messages. The key itself never leaves `:core:radio`. */
enum class ChannelSecurity {
    /** No encryption. */
    OPEN,

    /** Encrypted with a key everybody knows, so in practice public. */
    PUBLIC_KEY,

    /** Encrypted with the channel's own key. */
    PRIVATE,
}

data class MeshChannel(
    val index: Int,
    val name: String,
    val isPrimary: Boolean,
    val security: ChannelSecurity,
    /** The same for every slot and radio with this name and key, so history follows the channel. */
    val id: String = "$index",
)

data class MeshNode(
    val id: String,
    val name: String,
    val lastHeardEpochSeconds: Long?,
    /** 0 = heard directly, null = unknown. */
    val hopsAway: Int?,
    /** Up to four letters, or an emoji. */
    val shortName: String? = null,
    /** Reads messages, and its key is known, so a direct message to it can be private. */
    val canReceiveDirect: Boolean = false,
)

/** What the connected radio reports. */
data class RadioDetails(
    val name: String?,
    val firmware: String?,
    val batteryPercent: Int?,
    val pluggedIn: Boolean,
    val channels: List<MeshChannel>,
    /** Other nodes, most recently heard first. */
    val nodes: List<MeshNode>,
)

sealed interface RadioState {
    data object Disconnected : RadioState

    data object Connecting : RadioState

    /** [reconnecting]: the link dropped and is being restored; [details] are the last known ones. */
    data class Connected(val details: RadioDetails, val reconnecting: Boolean = false) : RadioState

    data class Failed(val reason: RadioFailure) : RadioState
}

/** What a person needs to know about the connection. */
enum class RadioLink { CONNECTED, CONNECTING, OFFLINE }

val RadioState.link: RadioLink
    get() = when (this) {
        is RadioState.Connected -> if (reconnecting) RadioLink.CONNECTING else RadioLink.CONNECTED
        RadioState.Connecting -> RadioLink.CONNECTING
        RadioState.Disconnected, is RadioState.Failed -> RadioLink.OFFLINE
    }

enum class RadioFailure { BLUETOOTH_OFF, NOT_REACHABLE, UNSUPPORTED_FIRMWARE }

/**
 * The mesh radio. Implemented by `:core:radio`; it never changes the radio's settings.
 * Texts arriving on channels go to [MessageStore] whichever screen is open.
 * The caller holds the Bluetooth permissions before calling [scan] or [connect].
 */
interface RadioRepository {
    val state: StateFlow<RadioState>

    /** Radios in range, strongest first. Scans while collected; fails when Bluetooth is off. */
    fun scan(): Flow<List<FoundRadio>>

    fun connect(address: String)

    /** True once a connection succeeded, also after a restart of the app. */
    val hasKnownRadio: StateFlow<Boolean>

    /** The owner disconnected on purpose, so the app shouldn't connect by itself. */
    val isPaused: Boolean

    /** Connects to the last radio. Returns false when there is none. */
    fun reconnect(): Boolean

    /** Messages as they arrive, each once. Not replayed. */
    val newMessages: SharedFlow<IncomingMessage>

    /**
     * Sends a text of up to [MAX_TEXT_BYTES] to a channel, or to one person when [conversationId] is
     * a [MeshNode.id], and records it with its fate in [MessageStore]. It isn't transmitted without a
     * connection, without that channel in the radio, or when a direct message couldn't be private.
     */
    suspend fun send(conversationId: String, text: String)

    /** Frees the radio, so another app can use it. */
    fun disconnect()
}
