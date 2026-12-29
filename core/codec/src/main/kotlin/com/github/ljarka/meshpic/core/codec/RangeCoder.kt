package com.github.ljarka.meshpic.core.codec

import java.io.ByteArrayOutputStream

private const val HALF = 1L shl 31
private const val QUARTER = 1L shl 30
private const val CODE_BITS = 32

/** Largest sum of frequencies the coder can handle. */
internal const val MAX_TOTAL = 1 shl 16

/** What to take away from the range before doubling it, or null while it is still wide enough. */
private fun excess(low: Long, high: Long): Long? = when {
    high < HALF -> 0L
    low >= HALF -> HALF
    low >= QUARTER && high < HALF + QUARTER -> QUARTER
    else -> null
}

/** Integer arithmetic coder, the same bit for bit as `lab/meshpic_lab/rangecoder.py`. */
internal class RangeEncoder {
    private var low = 0L
    private var high = 2 * HALF - 1
    private var pending = 0
    private var buffer = 0
    private var bitCount = 0
    private val bytes = ByteArrayOutputStream()

    /** Encodes the symbol that owns [start, start + size) out of [total]. */
    fun encode(start: Int, size: Int, total: Int) {
        require(size > 0 && start + size <= total && total <= MAX_TOTAL)
        val span = high - low + 1
        high = low + span * (start + size) / total - 1
        low += span * start / total
        var offset = excess(low, high)
        while (offset != null) {
            when (offset) {
                0L -> emit(0)
                HALF -> emit(1)
                else -> pending++
            }
            low = (low - offset) * 2
            high = (high - offset) * 2 + 1
            offset = excess(low, high)
        }
    }

    /** The decoder reads zeros past the end, so trailing zero bytes are left out. */
    fun finish(): ByteArray {
        pending++
        emit(if (low < QUARTER) 0 else 1)
        while (bitCount % Byte.SIZE_BITS != 0) write(0)
        val data = bytes.toByteArray()
        return data.copyOf(data.indexOfLast { it != 0.toByte() } + 1)
    }

    private fun emit(bit: Int) {
        write(bit)
        repeat(pending) { write(1 - bit) }
        pending = 0
    }

    private fun write(bit: Int) {
        buffer = buffer shl 1 or bit
        if (++bitCount % Byte.SIZE_BITS == 0) {
            bytes.write(buffer)
            buffer = 0
        }
    }
}

/** Reads what [RangeEncoder] wrote. Any bytes are valid input: damaged data gives wrong symbols, not errors. */
internal class RangeDecoder(private val data: ByteArray) {
    private var position = 0
    private var low = 0L
    private var high = 2 * HALF - 1
    private var code = 0L

    init {
        repeat(CODE_BITS) { code = code * 2 + bit() }
    }

    /** A number inside the next symbol's range. Call [consume] with that range afterwards. */
    fun target(total: Int): Int = (((code - low + 1) * total - 1) / (high - low + 1)).toInt()

    fun consume(start: Int, size: Int, total: Int) {
        val span = high - low + 1
        high = low + span * (start + size) / total - 1
        low += span * start / total
        var offset = excess(low, high)
        while (offset != null) {
            low = (low - offset) * 2
            high = (high - offset) * 2 + 1
            code = (code - offset) * 2 + bit()
            offset = excess(low, high)
        }
    }

    fun uniform(total: Int): Int = target(total).also { consume(it, 1, total) }

    private fun bit(): Int {
        val index = position / Byte.SIZE_BITS
        val shift = Byte.SIZE_BITS - 1 - position % Byte.SIZE_BITS
        position++
        return if (index < data.size) data[index].toInt() shr shift and 1 else 0
    }
}

/** Symbols 0 until [sizes].size with integer frequencies. */
internal class Frequencies(private val sizes: IntArray) {
    private val starts = IntArray(sizes.size + 1).also { for (i in sizes.indices) it[i + 1] = it[i] + sizes[i] }
    val total: Int get() = starts.last()

    fun encode(encoder: RangeEncoder, symbol: Int) = encoder.encode(starts[symbol], sizes[symbol], total)

    fun decode(decoder: RangeDecoder): Int {
        val found = starts.binarySearch(decoder.target(total))
        val symbol = if (found >= 0) found else -found - 2
        decoder.consume(starts[symbol], sizes[symbol], total)
        return symbol
    }

    /** What [symbol] costs, in bits. */
    fun bits(symbol: Int): Double = -kotlin.math.log2(sizes[symbol].toDouble() / total)
}
