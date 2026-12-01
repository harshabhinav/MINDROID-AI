package ai.mindroid.llm

/**
 * Turns UTF-8 byte chunks into text. A token can end partway through a character (emoji,
 * Devanagari), so the unfinished bytes are held back until the rest arrives.
 */
class Utf8Stream {
    private var pending = ByteArray(0)

    fun push(bytes: ByteArray): String {
        val all = if (pending.isEmpty()) bytes else pending + bytes
        val complete = completeLength(all)
        pending = all.copyOfRange(complete, all.size)
        return if (complete == 0) "" else String(all, 0, complete, Charsets.UTF_8)
    }

    /** Releases anything held back; an unfinished character becomes U+FFFD. */
    fun finish(): String {
        val rest = pending
        pending = ByteArray(0)
        return if (rest.isEmpty()) "" else String(rest, Charsets.UTF_8)
    }

    internal companion object {
        /** Length of the prefix of [bytes] that ends on a character boundary. */
        fun completeLength(bytes: ByteArray): Int {
            var index = bytes.size - 1
            var lookedBack = 0
            while (index >= 0 && lookedBack < 4) {
                val value = bytes[index].toInt() and 0xFF
                if (value and 0xC0 != 0x80) {
                    val needed = when {
                        value < 0x80 -> 1
                        value and 0xE0 == 0xC0 -> 2
                        value and 0xF0 == 0xE0 -> 3
                        value and 0xF8 == 0xF0 -> 4
                        else -> 1
                    }
                    return if (bytes.size - index >= needed) bytes.size else index
                }
                index--
                lookedBack++
            }
            // Only continuation bytes: invalid input, pass it through rather than stall.
            return bytes.size
        }
    }
}
