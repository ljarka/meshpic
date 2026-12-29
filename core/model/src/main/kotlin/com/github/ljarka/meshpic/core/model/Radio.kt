package com.github.ljarka.meshpic.core.model

import kotlinx.coroutines.flow.Flow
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

    /**
     * Sends a text of up to [MAX_TEXT_BYTES] to everybody on the channel and records it, with its fate,
     * in [MessageStore]. Without a connection, or without that channel in the radio, it isn't transmitted.
     */
    suspend fun send(channelId: String, text: String)

    /** Frees the radio, so another app can use it. */
    fun disconnect()
}
