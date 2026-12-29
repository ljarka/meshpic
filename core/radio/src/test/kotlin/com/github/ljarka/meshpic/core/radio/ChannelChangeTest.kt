package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.AddChannelResult
import com.github.ljarka.meshpic.core.model.RadioState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.meshtastic.proto.AdminMessage
import org.meshtastic.proto.Channel
import org.meshtastic.proto.FromRadio
import org.meshtastic.proto.PortNum
import org.meshtastic.sdk.DefaultPsk
import org.meshtastic.sdk.Frame
import org.meshtastic.sdk.TransportIdentity
import org.meshtastic.sdk.testing.FakeRadioTransport

/** The real SDK engine against a fake radio that keeps eight channel slots, like the firmware. */
class ChannelChangeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val homeKey = ByteArray(32) { 7 }.toByteString()

    // The slots in use have a gap, like a real radio after a channel was removed.
    private val slots = MutableList(8) { slot(it, Channel.Role.DISABLED, "", ByteString.EMPTY) }.also {
        it[0] = slot(0, Channel.Role.PRIMARY, "", DefaultPsk.toByteString())
        it[1] = slot(1, Channel.Role.SECONDARY, "City", DefaultPsk.toByteString())
        it[7] = slot(7, Channel.Role.SECONDARY, "Home", homeKey)
    }
    private val original = slots.toList()
    private val writes = mutableListOf<Channel>()

    /** What the radio does with a write; tests replace it to misbehave. */
    private var onWrite: (Channel) -> Unit = { slots[it.index] = it }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val radio by lazy {
        FakeRadioTransport(TransportIdentity("fake:channels"), frames = slots.map(::frame), autoHandshake = true)
    }
    private val copies by lazy { FileChannelBackup(File(folder.root, "copies")) }
    private val repository by lazy {
        MeshtasticRadioRepository(scope, InMemoryMessageStore(), InMemoryRadioMemory(), copies) { radio }
    }

    @After
    fun tearDown() = scope.cancel()

    private fun slot(index: Int, role: Channel.Role, name: String, key: ByteString) = Channel.Builder().also {
        it.index = index
        it.role = role
        it.settings = channelSettings(name, key)
    }.build()

    private fun frame(channel: Channel): Frame {
        val body = FromRadio.ADAPTER.encode(FromRadio.Builder().also { it.channel = channel }.build())
        val header = byteArrayOf(0x94.toByte(), 0xC3.toByte(), (body.size shr 8).toByte(), body.size.toByte())
        return Frame((header + body).toByteString())
    }

    private fun answerAdmin() = scope.launch {
        var seen = 0
        while (true) {
            val packets = radio.outboundPackets()
            packets.drop(seen).filter { it.decoded?.portnum == PortNum.ADMIN_APP }.forEach { packet ->
                val message = AdminMessage.ADAPTER.decode(packet.decoded!!.payload)
                message.get_channel_request?.takeIf { it > 0 }?.let { number ->
                    val answer = AdminMessage.Builder().also { it.get_channel_response = slots[number - 1] }.build()
                    radio.injectAdminResponse(packet.id, answer)
                }
                message.set_channel?.let {
                    writes += it
                    onWrite(it)
                    radio.injectRoutingAck(packet.id)
                }
            }
            seen = packets.size
            delay(5)
        }
    }

    private fun check(block: suspend () -> Unit) = runBlocking {
        withTimeout(20_000) {
            repository.connect("fake")
            repository.state.first { it is RadioState.Connected && it.details.channels.size >= 3 }
            answerAdmin()
            block()
        }
    }

    @Test
    fun aNewChannelTakesTheFirstEmptySlotAndLeavesTheOthersAlone() = check {
        val result = repository.create(" Lake ")
        assertTrue("$result", result is AddChannelResult.Added)
        assertEquals("Lake", slots[2].settings?.name)
        assertEquals(32, slots[2].settings?.psk?.size)
        assertEquals(original.filter { it.index != 2 }, slots.filter { it.index != 2 })
        assertEquals(1, writes.size)
        assertEquals("a copy from before the change", original, copies.newest())
    }

    @Test
    fun everyNewChannelGetsItsOwnKey() = check {
        repository.create("One")
        repository.create("Two")
        assertTrue(slots[2].settings?.psk != slots[3].settings?.psk)
    }

    @Test
    fun aFullRadioIsLeftAlone() = check {
        slots.indices.forEach { if (it > 0) slots[it] = slot(it, Channel.Role.SECONDARY, "c$it", homeKey) }
        assertEquals(AddChannelResult.NoRoom, repository.create("Lake"))
        assertTrue(writes.isEmpty())
    }

    @Test
    fun ifAnotherChannelChangesEverythingIsPutBack() = check {
        onWrite = { channel ->
            slots[channel.index] = channel
            if (writes.size == 1) slots[7] = slot(7, Channel.Role.DISABLED, "", ByteString.EMPTY)
        }
        assertEquals(AddChannelResult.Failed, repository.create("Lake"))
        assertEquals(original, slots.toList())
    }

    @Test
    fun aRadioThatIgnoresTheWriteMeansFailure() = check {
        onWrite = { }
        assertEquals(AddChannelResult.Failed, repository.create("Lake"))
        assertEquals(original, slots.toList())
    }

    @Test
    fun namesTheRadioWouldCutAreRefused() = check {
        assertEquals(AddChannelResult.InvalidInvite, repository.create("żółwżółw"))
        assertEquals(AddChannelResult.InvalidInvite, repository.create("  "))
        assertTrue(writes.isEmpty())
    }

    @Test
    fun anInvitationCarriesTheChannelToAnotherRadioOnce() = check {
        val home = (repository.state.value as RadioState.Connected).details.channels.first { it.name == "Home" }
        val link = requireNotNull(repository.inviteLink(home.id))
        assertTrue(link.startsWith("https://meshtastic.org/e/?add=true#"))
        assertEquals(listOf("Home"), repository.readInvite(" $link\n"))
        assertEquals(AddChannelResult.AlreadyThere(home.id, "Home"), repository.join(link))
        assertTrue(writes.isEmpty())

        val other = requireNotNull(inviteLink(channelSettings("Boat", ByteArray(32) { 9 }.toByteString())))
        assertTrue(repository.join(other) is AddChannelResult.Added)
        assertEquals("Boat", slots[2].settings?.name)
    }

    @Test
    fun publicChannelsAndForeignLinksAreNotInvitations() = check {
        val city = (repository.state.value as RadioState.Connected).details.channels.first { it.name == "City" }
        assertNull(repository.inviteLink(city.id))
        assertTrue(repository.readInvite("https://example.com/e/#CgUSAQE").isEmpty())
        assertTrue(repository.readInvite("hello").isEmpty())
        assertEquals(AddChannelResult.InvalidInvite, repository.join("hello"))
    }
}
