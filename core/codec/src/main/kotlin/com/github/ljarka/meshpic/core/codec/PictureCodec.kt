package com.github.ljarka.meshpic.core.codec

import kotlin.math.abs

/** Largest packet. It fits in one message of both Meshtastic and MeshCore. */
const val MAX_PICTURE_BYTES = 165

private const val VERSION_AND_KIND = 0x11
private const val HEADER = 12
private const val MAX_CAPTION_BYTES = 50
private const val RATIO_AT = 10
private const val CAPTION_SIZE_AT = 11
private const val MINUTES_AT = 7
private const val MINUTES_BYTES = 3
private const val PREVIEW_ZOOM = 12

/** Shapes a picture can have, width to height. The position in this list is what the packet holds. */
internal val RATIOS =
    doubleArrayOf(
        1.0, 5 / 4.0, 4 / 3.0, 3 / 2.0, 16 / 9.0, 2.0, 21 / 9.0, 4 / 5.0, 3 / 4.0, 2 / 3.0, 9 / 16.0, 0.5,
        9 / 21.0,
    )

/** Who sent a picture and when: [minutes] since 2026-01-01 UTC. */
data class PictureId(val sender: Int, val number: Int, val minutes: Int)

/** What arrives: a caption and a blurred preview. */
class ReceivedPicture(val id: PictureId, val caption: String, val preview: PixelImage)

/** One picture in one radio packet. The layout is described in docs/PACKET.md. */
class PictureCodec {
    private val captions by lazy { CaptionCodec() }

    /** At most [MAX_PICTURE_BYTES] bytes. Words that don't fit are left out of the caption. */
    fun encode(photo: PixelImage, caption: String, id: PictureId): ByteArray {
        val wanted = photo.width.toDouble() / photo.height
        val shape = RATIOS.indices.minBy { abs(RATIOS[it] / wanted - 1) }
        val words = captions.encodeWithin(caption, MAX_CAPTION_BYTES)
        val (width, height) = Preview.size(RATIOS[shape])
        val header = ByteArray(HEADER)
        header[0] = VERSION_AND_KIND.toByte()
        header.putInt(1, id.sender, Int.SIZE_BYTES)
        header.putInt(1 + Int.SIZE_BYTES, id.number, Short.SIZE_BYTES)
        header.putInt(MINUTES_AT, id.minutes, MINUTES_BYTES)
        header[RATIO_AT] = (shape shl 4).toByte()
        header[CAPTION_SIZE_AT] = words.size.toByte()
        return header + words + Preview.encode(photo.shrink(width, height), MAX_PICTURE_BYTES - HEADER - words.size)
    }

    /** [caption] as the other person would read it if there were no size limit. */
    fun readable(caption: String): String = CaptionCodec.normalise(caption).joinToString(" ").replace(" ,", ",")

    /** Null when this isn't a picture this version can read. Packets come from strangers, so nothing is trusted. */
    fun decode(packet: ByteArray): ReceivedPicture? {
        if (packet.size < HEADER || packet[0].toInt() != VERSION_AND_KIND) return null
        val ratio = RATIOS.getOrNull(packet[RATIO_AT].toInt() and 0xFF shr 4) ?: return null
        val end = HEADER + (packet[CAPTION_SIZE_AT].toInt() and 0xFF)
        if (end > packet.size) return null
        return ReceivedPicture(
            PictureId(
                sender = packet.getInt(1, Int.SIZE_BYTES),
                number = packet.getInt(1 + Int.SIZE_BYTES, Short.SIZE_BYTES),
                minutes = packet.getInt(MINUTES_AT, MINUTES_BYTES),
            ),
            captions.decode(packet.copyOfRange(HEADER, end)),
            Preview.decode(packet.copyOfRange(end, packet.size), ratio, PREVIEW_ZOOM),
        )
    }
}

private fun ByteArray.putInt(at: Int, value: Int, size: Int) {
    for (i in 0 until size) this[at + i] = (value shr (Byte.SIZE_BITS * i)).toByte()
}

private fun ByteArray.getInt(at: Int, size: Int): Int =
    (0 until size).fold(0) { sum, i -> sum or (this[at + i].toInt() and 0xFF shl (Byte.SIZE_BITS * i)) }

/** Averages all pixels that fall into each new one; small images are repeated. */
internal fun PixelImage.shrink(newWidth: Int, newHeight: Int): PixelImage {
    val out = IntArray(newWidth * newHeight)
    for (y in 0 until newHeight) {
        val top = y * height / newHeight
        val bottom = maxOf(top + 1, (y + 1) * height / newHeight)
        for (x in 0 until newWidth) {
            val left = x * width / newWidth
            val right = maxOf(left + 1, (x + 1) * width / newWidth)
            val sums = LongArray(3)
            for (row in top until bottom) {
                for (column in left until right) {
                    val pixel = pixels[row * width + column]
                    for (i in sums.indices) sums[i] += (pixel shr (8 * i) and 0xFF).toLong()
                }
            }
            val count = (bottom - top) * (right - left)
            out[y * newWidth + x] = sums.foldIndexed(0xFF shl 24) { i, all, sum ->
                all or (((sum + count / 2) / count).toInt() shl (8 * i))
            }
        }
    }
    return PixelImage(newWidth, newHeight, out)
}
