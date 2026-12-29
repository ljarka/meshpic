package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MAX_TEXT_BYTES
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioFailure
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.meshtastic.sdk.ChannelIndex
import org.meshtastic.sdk.ConnectionState
import org.meshtastic.sdk.InMemoryStorageProvider
import org.meshtastic.sdk.MeshtasticException
import org.meshtastic.sdk.MessageHandle
import org.meshtastic.sdk.NodeId
import org.meshtastic.sdk.RadioClient
import org.meshtastic.sdk.RadioTransport
import org.meshtastic.sdk.SendFailure
import org.meshtastic.sdk.SendState
import org.meshtastic.sdk.asText
import org.meshtastic.sdk.nodeMap
import org.meshtastic.sdk.textMessages
import org.meshtastic.sdk.transport.ble.BleAdapterUnavailableException
import org.meshtastic.sdk.transport.ble.BleScanner

private const val MILLIS_IN_SECOND = 1000
private const val MAX_WAIT_IN_RADIO_SECONDS = 7 * 24 * 3600L

/**
 * One connection to a Meshtastic radio at a time. Never changes the radio's settings: the SDK's clock
 * sync on connect, which is a write, is switched off.
 */
internal class MeshtasticRadioRepository(
    private val scope: CoroutineScope,
    private val messages: MessageStore,
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / MILLIS_IN_SECOND },
    private val openTransport: (address: String) -> RadioTransport,
) : RadioRepository {
    private val mutableState = MutableStateFlow<RadioState>(RadioState.Disconnected)
    override val state: StateFlow<RadioState> = mutableState.asStateFlow()

    private var session: Job? = null

    @Volatile
    private var connected: RadioClient? = null

    override fun scan(): Flow<List<FoundRadio>> = BleScanner.scan()
        .runningFold(emptyMap<String, FoundRadio>()) { found, radio ->
            // An advertisement can come without the name; keep the one already seen.
            val name = radio.name ?: found[radio.address]?.name
            found + (radio.address to FoundRadio(radio.address, name, radio.rssi))
        }
        .map { found -> found.values.sortedByDescending { it.rssi ?: Int.MIN_VALUE } }

    @Synchronized
    override fun connect(address: String) {
        val previous = session
        mutableState.value = RadioState.Connecting
        session = scope.launch {
            previous?.cancelAndJoin()
            mutableState.value = RadioState.Connecting
            run(address)
        }
    }

    @Synchronized
    override fun disconnect() {
        val previous = session ?: return
        session = scope.launch {
            previous.cancelAndJoin()
            mutableState.value = RadioState.Disconnected
        }
    }

    private suspend fun run(address: String) {
        var client: RadioClient? = null
        try {
            client = RadioClient.Builder()
                .transport(openTransport(address))
                .storage(InMemoryStorageProvider())
                .autoSyncTimeOnConnect(false)
                .build()
            coroutineScope {
                // Before connecting: the radio hands over waiting messages right away, once.
                val incoming = launch(start = CoroutineStart.UNDISPATCHED) { client.storeTexts() }
                client.connect()
                connected = client
                client.publishState()
                incoming.cancel()
            }
        } catch (e: MeshtasticException) {
            mutableState.value = RadioState.Failed(e.toFailure())
        } finally {
            connected = null
            withContext(NonCancellable) { client?.disconnect() }
        }
    }

    override suspend fun send(channelId: String, text: String) {
        require(text.encodeToByteArray().size <= MAX_TEXT_BYTES) { "Text too long" }
        val key = messages.addOutgoing(channelId, text, nowEpochSeconds())
        // Looked up at the last moment: the slot may hold another channel by now.
        val client = connected
        val channel = client?.meshChannels()?.firstOrNull { it.id == channelId }
        val handle = try {
            channel?.let { client.sendText(text, channel = ChannelIndex(it.index)) }
        } catch (_: MeshtasticException) {
            null
        }
        if (handle == null) {
            messages.setStatus(key, MessageStatus.NOT_SENT)
            return
        }
        // Outlives the screen that sent it. The SDK ends every handle, also when the link drops.
        scope.launch { messages.setStatus(key, handle.finalStatus()) }
    }

    private suspend fun RadioClient.storeTexts() {
        textMessages.buffer(Channel.UNLIMITED).collect { packet ->
            val text = packet.asText()
            // Direct messages have no screen yet, and must not show up on a channel.
            if (text == null || packet.to != NodeId.BROADCAST.raw) return@collect
            channels.filterNotNull().first()
            val channel = meshChannels().firstOrNull { it.index == packet.channel } ?: return@collect
            val sender = NodeId(packet.from)
            val name = nodeMap().first()[sender]?.user?.long_name
            messages.addIncoming(
                IncomingMessage(
                    channelId = channel.id,
                    senderId = sender.toString(),
                    senderName = name?.takeIf { it.isNotBlank() } ?: sender.toString(),
                    packetId = packet.id,
                    text = text,
                    timeEpochSeconds = receivedAt(packet.rx_time ?: 0, nowEpochSeconds()),
                ),
            )
        }
    }

    private fun RadioClient.meshChannels() =
        meshChannels(channels.value.orEmpty(), configBundle.value?.configs?.firstNotNullOfOrNull { it.lora })

    private suspend fun RadioClient.publishState() {
        combine(connection, ownNode, configBundle, channels, nodeMap()) { connection, own, config, channels, nodes ->
            when (connection) {
                is ConnectionState.Failed -> RadioState.Failed(connection.cause.toFailure())

                else -> RadioState.Connected(
                    details = radioDetails(own, config, channels.orEmpty(), nodes),
                    reconnecting = connection !is ConnectionState.Connected &&
                        connection !is ConnectionState.DeviceSleeping,
                )
            }
        }.collect { mutableState.value = it }
    }
}

/** The radio's clock can be unset or wrong; then the phone's time is closer to the truth. */
internal fun receivedAt(radioSeconds: Int, now: Long): Long =
    radioSeconds.toUInt().toLong().takeIf { it in (now - MAX_WAIT_IN_RADIO_SECONDS)..now } ?: now

internal suspend fun MessageHandle.finalStatus(): MessageStatus {
    var transmitted = false
    val end = state.first {
        if (it == SendState.Sent) transmitted = true
        it is SendState.Acked || it is SendState.Delivered || it is SendState.Failed
    }
    return when ((end as? SendState.Failed)?.reason) {
        null -> MessageStatus.CONFIRMED

        SendFailure.MaxRetransmit, SendFailure.AckTimeout, SendFailure.Timeout, SendFailure.NoRoute,
        -> MessageStatus.UNCONFIRMED

        SendFailure.Disconnected -> if (transmitted) MessageStatus.UNCONFIRMED else MessageStatus.NOT_SENT

        else -> MessageStatus.NOT_SENT
    }
}

internal fun Throwable.toFailure(): RadioFailure = when {
    generateSequence(this) { it.cause }.any { it is BleAdapterUnavailableException } -> RadioFailure.BLUETOOTH_OFF
    this is MeshtasticException.FirmwareTooOld -> RadioFailure.UNSUPPORTED_FIRMWARE
    else -> RadioFailure.NOT_REACHABLE
}
