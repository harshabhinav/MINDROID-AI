package ai.mindroid.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class Utf8StreamTest {

    /** Feeds [text] split into one-byte chunks, as a tokenizer may, and collects the output. */
    private fun byteByByte(text: String): List<String> {
        val stream = Utf8Stream()
        val out = text.encodeToByteArray().map { stream.push(byteArrayOf(it)) } + stream.finish()
        return out.filter { it.isNotEmpty() }
    }

    @Test
    fun `ascii passes straight through`() {
        assertEquals(listOf("H", "i"), byteByByte("Hi"))
    }

    @Test
    fun `an emoji split across tokens arrives whole`() {
        assertEquals(listOf("👍"), byteByByte("👍"))
    }

    @Test
    fun `hindi split across tokens arrives as whole characters`() {
        val text = "नमस्ते"
        val pieces = byteByByte(text)
        assertEquals(text, pieces.joinToString(""))
        // Every emitted piece is valid text on its own: no replacement characters.
        pieces.forEach { assertEquals(false, it.contains('�')) }
    }

    @Test
    fun `a character split between two chunks is joined`() {
        val bytes = "é!".encodeToByteArray()
        val stream = Utf8Stream()
        assertEquals("", stream.push(bytes.copyOfRange(0, 1)))
        assertEquals("é!", stream.push(bytes.copyOfRange(1, bytes.size)))
    }

    @Test
    fun `an unfinished character at the end becomes a replacement character`() {
        val stream = Utf8Stream()
        stream.push("€".encodeToByteArray().copyOfRange(0, 2))
        assertEquals("�", stream.finish())
    }
}
