package com.github.ljarka.meshpic.core.codec

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lab (Python) and the app must read each other's packets. Vectors come from `lab/export.py`. */
@OptIn(ExperimentalStdlibApi::class)
class LabCompatibilityTest {
    private val codec = PictureCodec()

    private fun lines(name: String) = checkNotNull(javaClass.getResourceAsStream("/$name")).bufferedReader().readLines()

    @Test
    fun `captions have the same bytes`() {
        val captions = CaptionCodec()
        lines("captions.txt").forEach { line ->
            val (hex, text) = line.split('|', limit = 2)
            assertArrayEquals(text, hex.hexToByteArray(), captions.encode(text))
            assertEquals(CaptionCodec.normalise(text), CaptionCodec.normalise(captions.decode(hex.hexToByteArray())))
        }
    }

    @Test
    fun `every frequency table is picked the same way`() {
        val ratios = lines("pictures.txt").map { it.substringBefore('|').hexToByteArray()[10].toInt() and 0xFF shr 4 }
        lines("scales.txt").forEachIndexed { i, expected ->
            val sum = Preview.allScales(RATIOS[ratios[i]]).fold(7L) { total, scale ->
                (total * 31 + scale) and
                    0xFFFFFFFFL
            }
            assertEquals("shape $i", expected.toLong(), sum)
        }
    }

    @Test
    fun `pictures from the lab look the same`() {
        lines("pictures.txt").forEachIndexed { i, line ->
            val (packet, caption, width, pixels) = line.split('|')
            val picture = checkNotNull(codec.decode(packet.hexToByteArray()))
            assertEquals(caption, picture.caption)
            assertEquals(PictureId(0xDEADBEEF.toInt() - i, 65535 - i, 1000 * i), picture.id)
            val data = packet.hexToByteArray()
            val small = Preview.decode(data.copyOfRange(12 + data[11], data.size), RATIOS[i], zoom = 1)
            assertEquals(width.toInt(), small.width)
            val rgb = small.pixels.flatMap { listOf(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) }
            val far = rgb.zip(pixels.hexToByteArray().map { it.toInt() and 0xFF }).maxOf { (a, b) -> abs(a - b) }
            assertTrue("shape $i differs by $far", far <= 3)
        }
    }
}
