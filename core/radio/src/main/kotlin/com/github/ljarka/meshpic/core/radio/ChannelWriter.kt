package com.github.ljarka.meshpic.core.radio

import org.meshtastic.proto.Channel
import org.meshtastic.proto.ChannelSettings
import org.meshtastic.sdk.AdminApi
import org.meshtastic.sdk.AdminResult
import org.meshtastic.sdk.ChannelIndex

private const val SLOTS = 8

internal sealed interface WriteResult {
    data object Written : WriteResult

    data object NoRoom : WriteResult

    data object Failed : WriteResult
}

/**
 * Adds one channel to an empty slot. The order matters: read every slot, keep a copy, write one slot, read
 * every slot again. If anything but that slot changed, everything is put back.
 */
internal class ChannelWriter(private val admin: AdminApi, private val backup: ChannelBackup) {
    suspend fun add(settings: ChannelSettings): WriteResult {
        val before = readAll() ?: return WriteResult.Failed
        val slot = before.firstOrNull { it.index > 0 && it.role == Channel.Role.DISABLED }?.index
            ?: return WriteResult.NoRoom
        backup.save(before)
        val channel = Channel.Builder().also {
            it.index = slot
            it.role = Channel.Role.SECONDARY
            it.settings = settings
        }.build()
        admin.setChannel(channel)
        // The answer can get lost although the radio took the write, so only reading it back counts.
        val after = readAll() ?: return WriteResult.Failed
        val isWritten = after[slot].role == Channel.Role.SECONDARY &&
            after[slot].settings?.name == settings.name &&
            after[slot].settings?.psk == settings.psk
        if (isWritten && others(after, slot) == others(before, slot)) return WriteResult.Written
        before.indices.filter { after[it] != before[it] }.forEach { admin.setChannel(before[it]) }
        return WriteResult.Failed
    }

    private fun others(channels: List<Channel>, slot: Int) = channels.filter { it.index != slot }

    /** Slot by slot: the SDK's own list ends at the first empty slot. Null when any slot can't be read. */
    private suspend fun readAll(): List<Channel>? = (0 until SLOTS).map { index ->
        val channel = (admin.getChannel(ChannelIndex(index)) as? AdminResult.Success)?.value
        channel?.takeIf { it.index == index } ?: return null
    }
}
