package ai.mindroid.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class AudioMathTest {

    private fun tone(amplitude: Double) = ShortArray(1600) { (amplitude * 32767 * sin(2 * PI * 440 * it / 16_000)).toInt().toShort() }

    @Test
    fun `silence is zero and full scale is one`() {
        assertEquals(0f, levelOf(ShortArray(1600), 1600), 0f)
        assertEquals(1f, levelOf(tone(1.0), 1600), 0f)
    }

    @Test
    fun `louder audio gives a higher level`() {
        val quiet = levelOf(tone(0.01), 1600)
        val speech = levelOf(tone(0.1), 1600)
        assertTrue("quiet=$quiet speech=$speech", speech > quiet && quiet > 0f)
    }

    @Test
    fun `vosk results are parsed`() {
        assertEquals("open youtube", voskText("{\n  \"text\" : \"open youtube\"\n}"))
        assertEquals("open you", voskText("{\n  \"partial\" : \"open you\"\n}"))
        assertEquals("", voskText("{\n  \"text\" : \"\"\n}"))
        assertEquals("", voskText("not json"))
    }
}
