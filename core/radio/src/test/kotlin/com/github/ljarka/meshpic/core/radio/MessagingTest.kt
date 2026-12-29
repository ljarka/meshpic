package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.MessageStatus
import com.github.ljarka.meshpic.core.model.RadioState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Data
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.MeshPacket
import org.meshtastic.proto.PortNum
import org.meshtastic.proto.Routing
import org.meshtastic.sdk.DefaultPsk
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.NodeId
import org.meshtastic.sdk.TransportIdentity
import org.meshtastic.sdk.asText
import org.meshtastic.sdk.testing.FakeRadioTransport

private const val HOME_SLOT = 3
private const val NOW = 1_800_000_000L

/** The real SDK engine over its own fake transport: nothing here reaches a radio. */
class MessagingTest {
    private val radio = FakeRadioTransport(
        TransportIdentity("fake:chat"),
        frames = listOf(
            channelFrame(0, Channel.Role.PRIMARY, "", DefaultPsk.toByteString()),
            channelFrame(HOME_SLOT, Channel.Role.SECONDARY, "Home", ByteArray(32) { 7 }.toByteString()),
        ),
        autoHandshake = true,
    )
    private val store = InMemoryMessageStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val repository = MeshtasticRadioRepository(scope, store, { NOW }) { radio }

    @After
    fun tearDown() = scope.cancel()

    private fun channelFrame(index: Int, role: Channel.Role, name: String, psk: ByteString): Frame {
        val settings = ChannelSettings.Builder().also {
            it.name = name
            it.psk = psk
        }.build()
        val channel = Channel.Builder().also {
            it.index = index
            it.role = role
            it.settings = settings
        }.build()
        val body = FromRadio.ADAPTER.encode(FromRadio.Builder().also { it.channel = channel }.build())
        // Stream framing: two magic bytes, then the length.
        val header = byteArrayOf(0x94.toByte(), 0xC3.toByte(), (body.size shr 8).toByte(), body.size.toByte())
        return Frame((header + body).toByteString())
    }

    /** Connects and returns the id of the private channel. */
    private suspend fun connectedChannelId(): String {
        repository.connect("fake")
        val state = repository.state.first { it is RadioState.Connected && it.details.channels.size == 2 }
        return (state as RadioState.Connected).details.channels.first { it.name == "Home" }.id
    }

    private fun text(id: Int, text: String, to: Int = NodeId.BROADCAST.raw) = MeshPacket.Builder().also {
        it.id = id
        it.from = 5
        it.to = to
        it.channel = HOME_SLOT
        it.decoded = Data.Builder().also { data ->
            data.portnum = PortNum.TEXT_MESSAGE_APP
            data.payload = text.encodeUtf8()
        }.build()
    }.build()

    private suspend fun sentPacket(): MeshPacket {
        while (true) {
            radio.outboundPackets().firstOrNull { it.asText() != null }?.let { return it }
            delay(10)
        }
    }

    private fun check(block: suspend () -> Unit) = runBlocking { withTimeout(5_000) { block() } }

    @Test
    fun aChannelTextIsStoredAndADirectOneIsNotShownOnTheChannel() = check {
        val channel = connectedChannelId()
        radio.injectPacket(text(1, "direct", to = 77))
        radio.injectPacket(text(2, "hello"))
        val stored = store.incoming.first { it.isNotEmpty() }.single()
        assertEquals("hello", stored.text)
        assertEquals(channel, stored.channelId)
        assertEquals(NOW, stored.timeEpochSeconds)
    }

    @Test
    fun aRelayedTextIsConfirmed() = check {
        repository.send(connectedChannelId(), "hi")
        val packet = sentPacket()
        assertEquals(HOME_SLOT, packet.channel)
        assertEquals(NodeId.BROADCAST.raw, packet.to)
        radio.injectRoutingAck(packet.id)
        store.outgoing.first { it == listOf(MessageStatus.CONFIRMED) }
    }

    @Test
    fun aTextNobodyRelayedIsUnconfirmed() = check {
        repository.send(connectedChannelId(), "hi")
        radio.injectRoutingError(sentPacket().id, Routing.Error.MAX_RETRANSMIT)
        store.outgoing.first { it == listOf(MessageStatus.UNCONFIRMED) }
    }

    @Test
    fun nothingIsSentToAChannelTheRadioDoesNotHave() = check {
        connectedChannelId()
        repository.send("another channel", "secret")
        assertEquals(listOf(MessageStatus.NOT_SENT), store.outgoing.value)
        delay(200)
        assertTrue(radio.outboundPackets().none { it.asText() != null })
    }

    @Test
    fun nothingIsSentWithoutAConnection() = check {
        repository.send("x", "hi")
        assertEquals(listOf(MessageStatus.NOT_SENT), store.outgoing.value)
    }

    @Test
    fun aWrongRadioClockIsReplacedWithThePhoneTime() {
        assertEquals(NOW - 60, receivedAt((NOW - 60).toInt(), NOW))
        assertEquals(NOW, receivedAt(0, NOW))
        assertEquals(NOW, receivedAt((NOW + 3600).toInt(), NOW))
    }
}
