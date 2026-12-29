package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.MeshChannel
import com.github.ljarka.meshpic.core.model.MeshNode
import com.github.ljarka.meshpic.core.model.RadioDetails
import okio.Buffer
import okio.ByteString.Companion.toByteString
import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.proto.Config
import org.meshtastic.proto.NodeInfo
import org.meshtastic.sdk.ConfigBundle
import org.meshtastic.sdk.DefaultPsk
import org.meshtastic.sdk.LoRaFrequency
import org.meshtastic.sdk.NodeId
import org.meshtastic.sdk.effectivePsk
import org.meshtastic.sdk.toBatteryStatus

private const val PRIVATE_KEY_MIN_BYTES = 16
private const val PUBLIC_KEY_BYTES = 32
private const val CHANNEL_ID_LENGTH = 32

/** Turns SDK types into the app's own. Channel keys stop here: only their strength goes further. */
internal fun radioDetails(
    own: NodeInfo?,
    config: ConfigBundle?,
    channels: List<Channel>,
    nodes: Map<NodeId, NodeInfo>,
): RadioDetails {
    val battery = own?.device_metrics?.toBatteryStatus()
    return RadioDetails(
        name = own?.user?.long_name?.takeIf { it.isNotBlank() },
        firmware = config?.metadata?.firmware_version?.takeIf { it.isNotBlank() },
        batteryPercent = battery?.percent,
        pluggedIn = battery?.pluggedIn ?: false,
        channels = meshChannels(channels, config?.configs?.firstNotNullOfOrNull { it.lora }),
        nodes = nodes.values
            .filter { it.num != own?.num }
            .map { it.toMeshNode() }
            .sortedByDescending { it.lastHeardEpochSeconds ?: 0 },
    )
}

internal fun meshChannels(channels: List<Channel>, lora: Config.LoRaConfig?): List<MeshChannel> {
    val primary = channels.firstOrNull { it.role == Channel.Role.PRIMARY }?.settings
    return channels
        .filter { it.role != Channel.Role.DISABLED }
        .sortedBy { it.index }
        .map { channel ->
            val settings = channel.settings ?: ChannelSettings.Builder().build()
            val isPrimary = channel.role == Channel.Role.PRIMARY
            val name = settings.name.ifEmpty { presetName(lora) }
            // Firmware: a secondary channel without a key uses the primary channel's key.
            val keySource = if (settings.psk.size == 0 && !isPrimary) primary ?: settings else settings
            MeshChannel(
                index = channel.index,
                name = name,
                isPrimary = isPrimary,
                security = keySource.security(),
                id = channelId(name, keySource),
            )
        }
}

/** One-way: the key can't be read back. Kept on the phone only. */
internal fun channelId(name: String, keySource: ChannelSettings): String =
    Buffer().writeUtf8(name).writeByte(0).write(keySource.effectivePsk()).sha256().hex().take(CHANNEL_ID_LENGTH)

/** An unnamed channel shows the radio preset, e.g. "MediumFast", like the official app. */
private fun presetName(lora: Config.LoRaConfig?): String =
    if (lora == null) "" else LoRaFrequency.hashedChannelName("", lora.use_preset, lora.modem_preset)

internal fun ChannelSettings.security(): ChannelSecurity = when {
    effectivePsk().size == 0 -> ChannelSecurity.OPEN
    psk.size < PRIVATE_KEY_MIN_BYTES || effectivePsk() == wellKnownKey -> ChannelSecurity.PUBLIC_KEY
    else -> ChannelSecurity.PRIVATE
}

private val wellKnownKey = ChannelSettings.Builder().also { it.psk = DefaultPsk.toByteString() }.build().effectivePsk()

internal fun NodeInfo.toMeshNode() = MeshNode(
    id = NodeId(num).toString(),
    name = user?.long_name?.takeIf { it.isNotBlank() } ?: NodeId(num).toString(),
    lastHeardEpochSeconds = last_heard.takeIf { it != 0 }?.toUInt()?.toLong(),
    hopsAway = hops_away,
    shortName = user?.short_name?.takeIf { it.isNotBlank() },
    canReceiveDirect = user?.public_key?.size == PUBLIC_KEY_BYTES && user?.is_unmessagable != true,
)
