package com.github.ljarka.meshpic.core.codec

private const val END = "<end>"
private const val ESCAPE = "<esc>"
private const val MISS = "<miss>"
private const val LETTERS = "etaoinsrhldcumfpgwybvkxjqz0123456789'-"
private const val MAX_WORDS = 80
private const val MAX_WORD_LETTERS = 40
private const val DICTIONARY = "/meshpic/words-1.txt"

/**
 * Captions as a few dozen bytes: a word costs less the more expected it is after the previous one. The dictionary
 * never changes; a new one would need a new packet version. Loading takes a moment, so share one instance.
 */
class CaptionCodec {
    private class Words(line: List<String>) {
        private val symbols = List(line.size / 2) { line[2 * it] }
        private val index = symbols.withIndex().associate { (i, word) -> word to i }
        private val frequencies = Frequencies(IntArray(symbols.size) { line[2 * it + 1].toInt() })

        operator fun contains(word: String) = word in index
        fun encode(encoder: RangeEncoder, word: String) = frequencies.encode(encoder, index.getValue(word))
        fun decode(decoder: RangeDecoder): String = symbols[frequencies.decode(decoder)]
    }

    private val words: Words
    private val followers: Map<String, Words>

    init {
        val lines = checkNotNull(CaptionCodec::class.java.getResourceAsStream(DICTIONARY)) { "no dictionary" }
            .bufferedReader().useLines { lines -> lines.map { it.split(' ') }.toList() }
        words = Words(lines.first())
        followers = lines.drop(1).associate { it.first() to Words(it.drop(1)) }
    }

    fun encode(text: String): ByteArray = encode(normalise(text))

    /** Leaves out words from the end until the caption fits in [limit] bytes. */
    fun encodeWithin(text: String, limit: Int): ByteArray {
        val all = normalise(text)
        // More words can't take fewer bytes than the limit allows for, so a huge text is cut at once.
        for (count in minOf(all.size, MAX_WORDS) downTo 0) {
            val data = encode(all.take(count))
            if (data.size <= limit) return data
        }
        return ByteArray(0)
    }

    /** Never fails: damaged data gives nonsense words. */
    fun decode(data: ByteArray): String {
        val decoder = RangeDecoder(data)
        val result = mutableListOf<String>()
        var previous = END
        while (result.size < MAX_WORDS) {
            var word = followers[previous]?.decode(decoder) ?: MISS
            if (word == MISS) word = words.decode(decoder)
            if (word == ESCAPE) word = spelled(decoder)
            if (word == END) break
            result += word
            previous = word
        }
        return result.joinToString(" ").replace(" ,", ",")
    }

    private fun encode(text: List<String>): ByteArray {
        val encoder = RangeEncoder()
        var previous = END
        for (word in text + END) {
            val expected = followers[previous]
            if (expected != null && word in expected) {
                expected.encode(encoder, word)
            } else {
                expected?.encode(encoder, MISS)
                if (word in words) words.encode(encoder, word) else spell(encoder, word)
            }
            previous = word
        }
        return encoder.finish()
    }

    private fun spell(encoder: RangeEncoder, word: String) {
        words.encode(encoder, ESCAPE)
        for (letter in word) encoder.encode(LETTERS.indexOf(letter) + 1, 1, LETTERS.length + 1)
        encoder.encode(0, 1, LETTERS.length + 1)
    }

    private fun spelled(decoder: RangeDecoder): String = buildString {
        while (length < MAX_WORD_LETTERS) {
            val letter = decoder.uniform(LETTERS.length + 1)
            if (letter == 0) break
            append(LETTERS[letter - 1])
        }
    }

    companion object {
        private val WORD = Regex("[a-z0-9]+(?:['-][a-z0-9]+)*|,")

        /** Lower case words and commas; the only thing encoding loses. */
        internal fun normalise(text: String): List<String> = WORD.findAll(text.lowercase(java.util.Locale.ROOT))
            .map { it.value.take(MAX_WORD_LETTERS - 1) }.toList()
    }
}
