package com.github.ljarka.meshpic.core.codec

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureCodecTest {
    private val codec = PictureCodec()
    private val id = PictureId(sender = -5, number = 65535, minutes = 0xFFFFFF)

    private fun image(width: Int, height: Int, color: (Int, Int) -> Int) =
        PixelImage(width, height, IntArray(width * height) { 0xFF shl 24 or color(it % width, it / width) })

    @Test
    fun `any picture and caption fit in one packet`() {
        val random = Random(1)
        val noise = { _: Int, _: Int -> random.nextInt(0x1000000) }
        val stripes = { x: Int, y: Int -> if ((x + y) / 40 % 2 == 0) 0xFF00FF else 0x00FF00 }
        for ((width, height) in listOf(400 to 300, 90 to 900, 900 to 90, 1 to 1, 33 to 47)) {
            for (color in listOf(noise, stripes, { _, _ -> 0 }, { _, _ -> 0xFFFFFF })) {
                val packet = codec.encode(image(width, height, color), "zażółć jaźń qwertyuiop ".repeat(200), id)
                assertTrue(packet.size <= MAX_PICTURE_BYTES)
                assertEquals(id, codec.decode(packet)?.id)
            }
        }
    }

    @Test
    fun `colours stay in their places`() {
        val photo = image(400, 300) { x, y -> if (x < 200 && y >= 150) 0xDC281E else 0x1E3CC8 }
        val preview = checkNotNull(codec.decode(codec.encode(photo, "a red box", id))).preview
        assertEquals(4.0 / 3, preview.width.toDouble() / preview.height, 0.01)
        fun near(x: Double, y: Double, color: Int): Boolean {
            val pixel = preview.pixels[(y * preview.height).toInt() * preview.width + (x * preview.width).toInt()]
            return listOf(0, 8, 16).all { abs((pixel shr it and 0xFF) - (color shr it and 0xFF)) < 40 }
        }
        assertTrue(near(0.25, 0.75, 0xDC281E))
        assertTrue(near(0.75, 0.25, 0x1E3CC8))
        assertTrue(near(0.25, 0.25, 0x1E3CC8))
    }

    @Test
    fun `the preview is as close as the one from the lab`() {
        val gradient = image(320, 240) { x, y -> (x * 255 / 320 shl 16) or (y * 255 / 240 shl 8) or 0x40 }
        val preview = checkNotNull(codec.decode(codec.encode(gradient, "", id))).preview.shrink(32, 24)
        val original = gradient.shrink(32, 24)
        val error = preview.pixels.indices.sumOf { i ->
            listOf(0, 8, 16).sumOf { abs((preview.pixels[i] shr it and 0xFF) - (original.pixels[i] shr it and 0xFF)) }
        } / (preview.pixels.size * 3.0)
        assertTrue("average error $error", error < 5)
    }

    @Test
    fun `damaged packets never crash`() {
        val random = Random(7)
        repeat(1500) { round ->
            val bytes = random.nextBytes(random.nextInt(MAX_PICTURE_BYTES + 1))
            if (round % 2 == 1 && bytes.size >= 12) {
                bytes[0] = 0x11
                bytes[10] = (random.nextInt(13) shl 4).toByte()
                bytes[11] = random.nextInt(bytes.size - 11).toByte()
            }
            codec.decode(bytes)
        }
        assertNull(codec.decode(ByteArray(0)))
        assertNull(codec.decode(ByteArray(40) { 0x21 }))
    }
}
