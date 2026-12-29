package com.github.ljarka.meshpic.core.radio

import com.github.ljarka.meshpic.core.model.ChannelSecurity
import com.github.ljarka.meshpic.core.model.MAX_CHANNEL_NAME_BYTES
import okio.ByteString
import org.meshtastic.proto.ChannelSet
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.sdk.ChannelUrl
import org.meshtastic.sdk.MeshtasticUrl
import org.meshtastic.sdk.MeshtasticUrlResult

/** Name and key only: nothing else from the sender's radio, or in somebody's link, gets through. */
internal fun channelSettings(name: String, key: ByteString): ChannelSettings = ChannelSettings.Builder().also {
    it.name = name
    it.psk = key
}.build()

internal fun ChannelSettings.isValidPrivate(): Boolean = security() == ChannelSecurity.PRIVATE &&
    name.isNotBlank() && name.encodeToByteArray().size <= MAX_CHANNEL_NAME_BYTES

/** The official app understands it too; "add" keeps it from replacing the channels already there. */
internal fun inviteLink(settings: ChannelSettings): String? {
    if (!settings.isValidPrivate()) return null
    val set = ChannelSet.Builder().also { it.settings = listOf(channelSettings(settings.name, settings.psk)) }.build()
    return ChannelUrl.encode(set).replace("/e/#", "/e/?add=true#")
}

internal fun privateChannels(link: String): List<ChannelSettings> {
    val parsed = MeshtasticUrl.parseChannelSet(link.trim()) as? MeshtasticUrlResult.Success ?: return emptyList()
    return parsed.value.settings.filter { it.isValidPrivate() }.map { channelSettings(it.name, it.psk) }
}
