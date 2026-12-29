package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.AddChannelResult
import com.github.ljarka.meshpic.core.model.ChannelManager
import com.github.ljarka.meshpic.core.model.FoundRadio
import com.github.ljarka.meshpic.core.model.IncomingMessage
import com.github.ljarka.meshpic.core.model.MAX_TEXT_BYTES
import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.MessageStore
import com.github.ljarka.meshpic.core.model.RadioFailure
import com.github.ljarka.meshpic.core.model.RadioRepository
import com.github.ljarka.meshpic.core.model.RadioState
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.ChannelSettings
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
import org.meshtastic.sdk.sendDirectMessageEncrypted
import org.meshtastic.sdk.textMessages
import org.meshtastic.sdk.transport.ble.BleAdapterUnavailableException
import org.meshtastic.sdk.transport.ble.BleScanner

private const val MILLIS_IN_SECOND = 1000
private const val NEW_KEY_BYTES = 32
private const val NEW_MESSAGES_BUFFER = 64
private const val MAX_WAIT_IN_RADIO_SECONDS = 7 * 24 * 3600L

/**
 * One connection to a Meshtastic radio at a time. The SDK's clock sync on connect, which is a
 * write, is switched off; the only change this class makes to the radio is adding a channel.
 */
internal class MeshtasticRadioRepository(
    private val scope: CoroutineScope,
    private val messages: MessageStore,
    private val memory: RadioMemory,
    private val backup: ChannelBackup,
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / MILLIS_IN_SECOND },
    private val openTransport: (address: String) -> RadioTransport,
) : RadioRepository,
    ChannelManager {
    private val mutableState = MutableStateFlow<RadioState>(RadioState.Disconnected)
    override val state: StateFlow<RadioState> = mutableState.asStateFlow()

    private val mutableHasKnownRadio = MutableStateFlow(memory.address != null)
    override val hasKnownRadio: StateFlow<Boolean> = mutableHasKnownRadio.asStateFlow()

    override val isPaused: Boolean get() = memory.paused

    private val mutableNewMessages = MutableSharedFlow<IncomingMessage>(extraBufferCapacity = NEW_MESSAGES_BUFFER)
    override val newMessages: SharedFlow<IncomingMessage> = mutableNewMessages.asSharedFlow()

    private val channelChange = Mutex()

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
        memory.paused = false
        val previous = session
        mutableState.value = RadioState.Connecting
        session = scope.launch {
            previous?.cancelAndJoin()
            mutableState.value = RadioState.Connecting
            run(address)
        }
    }

    override fun reconnect(): Boolean {
        val address = memory.address ?: return false
        connect(address)
        return true
    }

    @Synchronized
    override fun disconnect() {
        memory.paused = true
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
                launch(start = CoroutineStart.UNDISPATCHED) { client.storeTexts() }
                client.connect()
                connected = client
                memory.address = address
                mutableHasKnownRadio.value = true
                launch { client.saveChannels() }
                client.publishState()
            }
        } catch (e: MeshtasticException) {
            mutableState.value = RadioState.Failed(e.toFailure())
        } catch (_: SecurityException) {
            // The Bluetooth permission was taken away in the system settings.
            mutableState.value = RadioState.Failed(RadioFailure.NOT_REACHABLE)
        } finally {
            connected = null
            withContext(NonCancellable) { client?.disconnect() }
        }
    }

    override suspend fun send(conversationId: String, text: String) {
        require(text.encodeToByteArray().size <= MAX_TEXT_BYTES) { "Text too long" }
        val key = messages.addOutgoing(conversationId, text, nowEpochSeconds())
        val handle = try {
            connected?.transmit(conversationId, text)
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

    /** The recipient is looked up at the last moment: a slot may hold another channel by now. */
    private suspend fun RadioClient.transmit(conversationId: String, text: String): MessageHandle? {
        val channel = meshChannels().firstOrNull { it.id == conversationId }
        if (channel != null) return sendText(text, channel = ChannelIndex(channel.index))
        val (nodeId, node) = nodeSnapshot().entries.firstOrNull { it.key.toString() == conversationId }
            ?: return null
        val person = node.toMeshNode()
        // Without the person's key the radio could fall back to a channel anybody reads.
        if (!person.canReceiveDirect) return null
        messages.saveDirect(person.id, person.name)
        return sendDirectMessageEncrypted(nodeId, text)
    }

    override suspend fun create(name: String): AddChannelResult {
        val key = ByteArray(NEW_KEY_BYTES).also { SecureRandom().nextBytes(it) }
        return add(listOf(channelSettings(name.trim(), key.toByteString())))
    }

    override suspend fun join(link: String): AddChannelResult = add(privateChannels(link))

    override fun readInvite(link: String): List<String> = privateChannels(link).map { it.name }

    override fun inviteLink(conversationId: String): String? {
        val client = connected ?: return null
        val channel = client.meshChannels().firstOrNull { it.id == conversationId } ?: return null
        val settings = client.channels.value?.firstOrNull { it.index == channel.index }?.settings
        return settings?.let { inviteLink(it) }
    }

    /** Finishes even when the screen that asked is gone: a half-made change must still be checked. */
    private suspend fun add(channels: List<ChannelSettings>): AddChannelResult = scope.async {
        channelChange.withLock { connected?.addAll(channels) ?: AddChannelResult.NotConnected }
    }.await()

    private suspend fun RadioClient.addAll(channels: List<ChannelSettings>): AddChannelResult {
        if (channels.isEmpty() || channels.any { !it.isValidPrivate() }) return AddChannelResult.InvalidInvite
        val results = channels.map { settings ->
            val id = channelId(settings.name, settings)
            if (meshChannels().any { it.id == id }) return@map AddChannelResult.AlreadyThere(id, settings.name)
            val written = try {
                ChannelWriter(admin, backup).add(settings)
            } catch (_: MeshtasticException) {
                WriteResult.Failed
            }
            when (written) {
                WriteResult.Written -> AddChannelResult.Added(id, settings.name)
                WriteResult.NoRoom -> return AddChannelResult.NoRoom
                WriteResult.Failed -> return AddChannelResult.Failed
            }
        }
        return results.first()
    }

    private suspend fun RadioClient.storeTexts() {
        textMessages.buffer(Channel.UNLIMITED).collect { packet ->
            val text = packet.asText() ?: return@collect
            val own = ownNode.filterNotNull().first().num
            channels.filterNotNull().first()
            val sender = NodeId(packet.from)
            val name = nodeSnapshot()[sender]?.user?.long_name?.takeIf { it.isNotBlank() } ?: sender.toString()
            val conversationId = when (packet.to) {
                own -> sender.toString().also { messages.saveDirect(it, name) }

                NodeId.BROADCAST.raw ->
                    meshChannels().firstOrNull { it.index == packet.channel }?.id ?: return@collect

                else -> return@collect
            }
            val message = IncomingMessage(
                conversationId = conversationId,
                senderId = sender.toString(),
                senderName = name,
                packetId = packet.id,
                text = text,
                timeEpochSeconds = receivedAt(packet.rx_time ?: 0, nowEpochSeconds()),
            )
            if (messages.addIncoming(message)) mutableNewMessages.emit(message)
        }
    }

    private fun RadioClient.meshChannels() =
        meshChannels(channels.value.orEmpty(), configBundle.value?.configs?.firstNotNullOfOrNull { it.lora })

    private suspend fun RadioClient.saveChannels() {
        combine(channels.filterNotNull(), configBundle.filterNotNull()) { _, _ -> meshChannels() }
            .distinctUntilChanged()
            .collect { messages.saveChannels(it) }
    }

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
