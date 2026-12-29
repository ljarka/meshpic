package com.github.ljarka.meshpic.core.radio

import java.io.File
import okio.ByteString.Companion.decodeBase64
import org.meshtastic.proto.Channel

private const val KEPT_COPIES = 10

/** Copies of the radio's channels, made before each change. */
internal fun interface ChannelBackup {
    fun save(channels: List<Channel>)
}

/**
 * One file per change, with every slot. It holds channel keys, so it stays in the app's private folder,
 * which is excluded from cloud backup and device transfer.
 */
internal class FileChannelBackup(private val folder: File, private val now: () -> Long = System::currentTimeMillis) :
    ChannelBackup {
    override fun save(channels: List<Channel>) {
        folder.mkdirs()
        // One slot per line, so a copy can be read back with nothing but this class.
        File(folder, "${now()}.txt").writeText(
            channels.joinToString("\n") {
                Channel.ADAPTER.encodeByteString(it).base64()
            },
        )
        copies().dropLast(KEPT_COPIES).forEach { it.delete() }
    }

    fun newest(): List<Channel>? = copies().lastOrNull()?.readLines()?.map { line ->
        Channel.ADAPTER.decode(requireNotNull(line.decodeBase64()) { "Damaged channel copy" })
    }

    private fun copies(): List<File> = folder.listFiles().orEmpty().sortedBy { it.name }
}
