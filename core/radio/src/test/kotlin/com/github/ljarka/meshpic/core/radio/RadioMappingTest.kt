package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.ChannelSecurity
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config
import org.meshtastic.proto.NodeInfo
import org.meshtastic.proto.User
import org.meshtastic.sdk.DefaultPsk
import org.meshtastic.sdk.NodeId
import org.meshtastic.sdk.effectivePsk

class RadioMappingTest {
    private val lora = Config.LoRaConfig.Builder().also {
        it.use_preset = true
        it.modem_preset = Config.LoRaConfig.ModemPreset.MEDIUM_FAST
    }.build()
    private val ownKey = ByteArray(32) { 7 }.toByteString()

    private fun channel(index: Int, role: Channel.Role, name: String, psk: ByteString) = Channel.Builder().also {
        it.index = index
        it.role = role
        it.settings = settings(name, psk)
    }.build()

    private fun settings(name: String, psk: ByteString) = ChannelSettings.Builder().also {
        it.name = name
        it.psk = psk
    }.build()

    private fun node(num: Int, lastHeard: Int = 0, hops: Int? = null, name: String? = null) = NodeInfo.Builder().also {
        it.num = num
        it.last_heard = lastHeard
        it.hops_away = hops
        it.user = name?.let { long -> User.Builder().also { user -> user.long_name = long }.build() }
    }.build()

    private fun securityOf(psk: ByteString) =
        meshChannels(listOf(channel(0, Channel.Role.PRIMARY, "", psk)), lora).single().security

    @Test
    fun unnamedPrimaryShowsThePresetAndDisabledSlotsAreHidden() {
        val channels = meshChannels(
            listOf(
                channel(2, Channel.Role.DISABLED, "", ByteString.EMPTY),
                channel(1, Channel.Role.SECONDARY, "obraz", ownKey),
                channel(0, Channel.Role.PRIMARY, "", DefaultPsk.toByteString()),
            ),
            lora,
        )
        assertEquals(listOf("MediumFast", "obraz"), channels.map { it.name })
        assertEquals(listOf(true, false), channels.map { it.isPrimary })
    }

    @Test
    fun securityTellsAKnownKeyFromAnOwnOne() {
        assertEquals(ChannelSecurity.OPEN, securityOf(ByteString.EMPTY))
        assertEquals(ChannelSecurity.OPEN, securityOf(byteArrayOf(0).toByteString()))
        assertEquals(ChannelSecurity.PUBLIC_KEY, securityOf(DefaultPsk.toByteString()))
        val expanded = settings("", DefaultPsk.toByteString()).effectivePsk()
        assertEquals(ChannelSecurity.PUBLIC_KEY, securityOf(expanded))
        assertEquals(ChannelSecurity.PRIVATE, securityOf(ownKey))
    }

    @Test
    fun secondaryWithoutKeyUsesThePrimaryKey() {
        val channels = meshChannels(
            listOf(
                channel(0, Channel.Role.PRIMARY, "", ownKey),
                channel(1, Channel.Role.SECONDARY, "x", ByteString.EMPTY),
            ),
            lora,
        )
        assertEquals(ChannelSecurity.PRIVATE, channels[1].security)
    }

    @Test
    fun theKeyNeverReachesTheModel() {
        val text = meshChannels(listOf(channel(0, Channel.Role.PRIMARY, "a", ownKey)), lora).toString()
        assertFalse(text.contains(ownKey.hex()) || text.contains(ownKey.base64()))
    }

    @Test
    fun nodesLeaveOutTheOwnRadioAndStartWithTheMostRecent() {
        val own = node(1, name = "Me")
        val nodes = listOf(own, node(2, lastHeard = 10), node(3, lastHeard = 20, hops = 0))
            .associateBy { NodeId(it.num) }
        val details = radioDetails(own, null, emptyList(), nodes)
        assertEquals("Me", details.name)
        assertEquals(listOf("!00000003", "!00000002"), details.nodes.map { it.id })
        assertEquals(0, details.nodes.first().hopsAway)
    }
}
