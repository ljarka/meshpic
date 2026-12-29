package com.github.ljarka.meshpic.core.codec

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** Pixels as 0xAARRGGBB, row by row. */
class PixelImage(val width: Int, val height: Int, val pixels: IntArray) {
    init {
        require(width > 0 && height > 0 && pixels.size == width * height)
    }
}

private const val LONG_SIDE = 32
private const val MIN_SIDE = 8
private const val MAX_LEVEL = 40
private const val DC_LEVELS = 64
private const val PLANES = 3
private const val CHROMA_STEP = 1.3
private const val CHROMA_SPREAD = 0.35
private const val CHROMA_WEIGHT = 0.6
private const val HEADER_BITS = 33.0
private const val MIDDLE = 128

// The tables below belong to the packet format: changing any of them needs a new packet version.
private val STEPS = doubleArrayOf(
    6.0, 7.14, 8.5, 10.11, 12.03, 14.32, 17.04, 20.28, 24.13, 28.71, 34.17, 40.66, 48.39, 57.58, 68.52, 81.54,
)
private val SPREADS = doubleArrayOf(20.0, 29.0, 42.0, 61.0, 88.4, 128.2, 185.9, 269.5)
private val LUMA_COUNTS = intArrayOf(24, 40, 60, 90, 130, 180, 240, 320)
private val CHROMA_COUNTS = intArrayOf(3, 6, 10, 15, 21, 28, 36, 45)
private val SETTING_SIZES = intArrayOf(STEPS.size, SPREADS.size, LUMA_COUNTS.size, CHROMA_COUNTS.size)

/** The blurred picture: the strongest waves (DCT) of brightness and two colour channels. */
internal object Preview {
    private class Wave(val y: Int, val x: Int, val damping: Double)

    private class Settings(val step: Int, val spread: Int, val luma: Int, val chroma: Int)

    private val tables = arrayOfNulls<Frequencies>(256)

    fun size(ratio: Double): Pair<Int, Int> = if (ratio >= 1) {
        LONG_SIDE to maxOf(MIN_SIDE, Math.rint(LONG_SIDE / ratio).toInt())
    } else {
        maxOf(MIN_SIDE, Math.rint(LONG_SIDE * ratio).toInt()) to LONG_SIDE
    }

    /** [small] must have the size given by [size]. Tries all settings and keeps the closest picture that fits. */
    fun encode(small: PixelImage, limit: Int): ByteArray {
        val waves = order(small.width, small.height)
        val values = analyse(small)
        val settings = best(waves, values, limit * Byte.SIZE_BITS)
        val encoder = RangeEncoder()
        intArrayOf(settings.step, settings.spread, settings.luma, settings.chroma).forEachIndexed { i, value ->
            encoder.encode(value, 1, SETTING_SIZES[i])
        }
        val dcStep = dcStep(small.width, small.height)
        for (plane in 0 until PLANES) {
            val level = Math.rint(values[plane][0] / dcStep).toInt() + DC_LEVELS / 2
            encoder.encode(level.coerceIn(0, DC_LEVELS - 1), 1, DC_LEVELS)
        }
        for (plane in 0 until PLANES) {
            val step = step(settings.step, plane)
            for (wave in waves.take(count(settings, plane))) {
                val level = level(values[plane][wave.y * small.width + wave.x], step)
                table(settings.spread, plane, wave, step).encode(encoder, symbol(level))
            }
        }
        return encoder.finish().also { check(it.size <= limit) }
    }

    /**
     * Draws the picture [zoom] times larger than it was stored. The waves are smooth, so no enlarging filter is
     * needed. Never fails on damaged data.
     */
    fun decode(data: ByteArray, ratio: Double, zoom: Int): PixelImage {
        val (width, height) = size(ratio)
        val decoder = RangeDecoder(data)
        val picked = SETTING_SIZES.map(decoder::uniform)
        val settings = Settings(picked[0], picked[1], picked[2], picked[3])
        val values = Array(PLANES) { DoubleArray(width * height) }
        for (plane in 0 until PLANES) {
            values[plane][0] = (decoder.uniform(DC_LEVELS) - DC_LEVELS / 2) * dcStep(width, height)
        }
        for (plane in 0 until PLANES) {
            val step = step(settings.step, plane)
            for (wave in order(width, height).take(count(settings, plane))) {
                val symbol = table(settings.spread, plane, wave, step).decode(decoder)
                values[plane][wave.y * width + wave.x] = levelOf(symbol) * step
            }
        }
        return draw(values, width, height, zoom)
    }

    private fun best(waves: List<Wave>, values: Array<DoubleArray>, room: Int): Settings {
        val width = waves.maxOf { it.x } + 1
        var best = Settings(STEPS.lastIndex, 0, 0, 0)
        var bestGain = -1.0
        for (step in STEPS.indices) {
            for (spread in SPREADS.indices) {
                // Running cost and gain after each wave, so that every count is one lookup.
                val luma = running(waves, values[0], width, step, spread, 0)
                val chroma = (1 until PLANES).map { running(waves, values[it], width, step, spread, it) }
                for (l in LUMA_COUNTS.indices) {
                    for (c in CHROMA_COUNTS.indices) {
                        val parts = listOf(luma to LUMA_COUNTS[l]) + chroma.map { it to CHROMA_COUNTS[c] }
                        val bits = HEADER_BITS + parts.sumOf { (sums, count) -> sums.first[minOf(count, waves.size)] }
                        val gain = parts.sumOf { (sums, count) -> sums.second[minOf(count, waves.size)] }
                        if (bits <= room && gain > bestGain) {
                            bestGain = gain
                            best = Settings(step, spread, l, c)
                        }
                    }
                }
            }
        }
        return best
    }

    private fun running(
        waves: List<Wave>,
        values: DoubleArray,
        width: Int,
        stepIndex: Int,
        spread: Int,
        plane: Int,
    ): Pair<DoubleArray, DoubleArray> {
        val size = minOf(waves.size, if (plane == 0) LUMA_COUNTS.last() else CHROMA_COUNTS.last())
        val bits = DoubleArray(waves.size + 1)
        val gain = DoubleArray(waves.size + 1)
        val step = step(stepIndex, plane)
        val weight = if (plane == 0) 1.0 else CHROMA_WEIGHT
        for (i in 0 until size) {
            val value = values[waves[i].y * width + waves[i].x]
            val level = level(value, step)
            val rest = value - level * step
            bits[i + 1] = bits[i] + table(spread, plane, waves[i], step).bits(symbol(level))
            gain[i + 1] = gain[i] + weight * (value * value - rest * rest)
        }
        return bits to gain
    }

    private fun count(settings: Settings, plane: Int) =
        if (plane == 0) LUMA_COUNTS[settings.luma] else CHROMA_COUNTS[settings.chroma]

    private fun step(index: Int, plane: Int) = STEPS[index] * if (plane == 0) 1.0 else CHROMA_STEP

    private fun dcStep(width: Int, height: Int) = 256 * sqrt((width * height).toDouble()) / DC_LEVELS

    private fun level(value: Double, step: Double) = Math.rint(value / step).toInt().coerceIn(-MAX_LEVEL, MAX_LEVEL)

    // Symbols go 0, 1, -1, 2, -2...
    private fun symbol(level: Int) = if (level > 0) 2 * level - 1 else -2 * level

    private fun levelOf(symbol: Int) = if (symbol % 2 == 1) (symbol + 1) / 2 else -symbol / 2

    private fun table(spreadIndex: Int, plane: Int, wave: Wave, step: Double): Frequencies {
        val spread = SPREADS[spreadIndex] * if (plane == 0) 1.0 else CHROMA_SPREAD
        return levelTable(scale(spread, wave.damping, step))
    }

    /** Both sides must get exactly the same number, hence only StrictMath here and in [order]. */
    private fun scale(spread: Double, damping: Double, step: Double): Int =
        Math.rint(8 * spread * 4 / damping / step).toInt().coerceIn(1, tables.lastIndex)

    /** Numbers of [scale] for every wave and setting, to compare with the lab. */
    internal fun allScales(ratio: Double): Sequence<Int> {
        val (width, height) = size(ratio)
        return sequence {
            for (step in STEPS.indices) {
                for (spread in SPREADS.indices) {
                    for (plane in 0 until 2) {
                        val used = SPREADS[spread] * if (plane == 0) 1.0 else CHROMA_SPREAD
                        for (wave in order(width, height)) yield(scale(used, wave.damping, step(step, plane)))
                    }
                }
            }
        }
    }

    /** Laplace-like frequencies of levels, for an expected size of [scale] / 8 steps. */
    internal fun levelTable(scale: Int): Frequencies = tables[scale] ?: run {
        val keep = maxOf(1, 65536 * scale / (scale + 8))
        var chance = 40000L
        var sizes = IntArray(MAX_LEVEL + 1) {
            maxOf(1, (chance / 16).toInt()).also { chance = chance * keep / 65536 }
        }
        val total = 2 * sizes.sum() - sizes[0]
        val room = MAX_TOTAL - 2 * MAX_LEVEL
        if (total > room) sizes = IntArray(sizes.size) { maxOf(1, (sizes[it].toLong() * room / total).toInt()) }
        Frequencies(IntArray(2 * MAX_LEVEL + 1) { sizes[(it + 1) / 2] }).also { tables[scale] = it }
    }

    /** Waves from the longest to the shortest, without the average. */
    private fun order(width: Int, height: Int): List<Wave> = buildList {
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (x == 0 && y == 0) continue
                val dx = x * LONG_SIDE.toDouble() / width
                val dy = y * LONG_SIDE.toDouble() / height
                val distance = Math.rint((dx * dx + dy * dy) * 1e6) / 1e6
                add(distance to (y to x))
            }
        }
    }.sortedWith(compareBy({ it.first }, { it.second.first }, { it.second.second })).map { (distance, place) ->
        Wave(place.first, place.second, StrictMath.pow(StrictMath.sqrt(distance), 1.15) + 1)
    }

    private fun basis(waves: Int, samples: Int) = Array(waves) { k ->
        val size = if (k == 0) sqrt(1.0 / waves) else sqrt(2.0 / waves)
        DoubleArray(samples) { size * cos(PI * (2 * it + 1) * k / (2 * samples)) }
    }

    private fun analyse(small: PixelImage): Array<DoubleArray> {
        val (width, height) = small.width to small.height
        val planes = Array(PLANES) { DoubleArray(width * height) }
        small.pixels.forEachIndexed { i, pixel ->
            val r = pixel shr 16 and 0xFF
            val g = pixel shr 8 and 0xFF
            val b = pixel and 0xFF
            planes[0][i] = 0.299 * r + 0.587 * g + 0.114 * b - MIDDLE
            planes[1][i] = -0.168736 * r - 0.331264 * g + 0.5 * b
            planes[2][i] = 0.5 * r - 0.418688 * g - 0.081312 * b
        }
        val across = basis(width, width)
        val down = basis(height, height)
        return Array(PLANES) { plane ->
            DoubleArray(width * height) { place ->
                val (v, u) = place / width to place % width
                var sum = 0.0
                for (y in 0 until height) {
                    var row = 0.0
                    for (x in 0 until width) row += planes[plane][y * width + x] * across[u][x]
                    sum += row * down[v][y]
                }
                sum
            }
        }
    }

    private fun draw(values: Array<DoubleArray>, width: Int, height: Int, zoom: Int): PixelImage {
        val (wide, high) = width * zoom to height * zoom
        val across = basis(width, wide)
        val down = basis(height, high)
        val planes = Array(PLANES) { plane ->
            val rows = Array(height) { v ->
                DoubleArray(wide).also { row ->
                    for (u in 0 until width) {
                        val value = values[plane][v * width + u]
                        if (value != 0.0) for (x in 0 until wide) row[x] += value * across[u][x]
                    }
                }
            }
            DoubleArray(wide * high).also { out ->
                for (v in 0 until height) {
                    for (y in 0 until high) {
                        for (x in 0 until wide) out[y * wide + x] += rows[v][x] * down[v][y]
                    }
                }
            }
        }
        return PixelImage(
            wide,
            high,
            IntArray(wide * high) { i ->
                val light = planes[0][i].coerceIn(-128.0, 127.0) + MIDDLE
                val blue = planes[1][i].coerceIn(-128.0, 127.0)
                val red = planes[2][i].coerceIn(-128.0, 127.0)
                val r = channel(light + 1.402 * red)
                val g = channel(light - 0.344136 * blue - 0.714136 * red)
                val b = channel(light + 1.772 * blue)
                0xFF shl 24 or (r shl 16) or (g shl 8) or b
            },
        )
    }

    private fun channel(value: Double) = Math.rint(value).toInt().coerceIn(0, 255)
}
