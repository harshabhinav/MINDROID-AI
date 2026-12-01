package ai.mindroid.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class OrbPlacementTest {
    private val width = 1080
    private val height = 2400
    private val size = 168
    private val margin = 24

    @Test
    fun `the orb cannot be dragged off screen`() {
        assertEquals(0 to 0, OrbPlacement.clamp(-300, -50, size, width, height))
        assertEquals((width - size) to (height - size), OrbPlacement.clamp(5000, 9000, size, width, height))
    }

    @Test
    fun `letting go settles the orb against the nearer side`() {
        assertEquals(margin to 1000, OrbPlacement.snap(200, 1000, size, width, height, margin))
        assertEquals((width - size - margin) to 1000, OrbPlacement.snap(700, 1000, size, width, height, margin))
    }

    @Test
    fun `the orb keeps clear of the top and bottom edges`() {
        assertEquals(margin to margin, OrbPlacement.snap(10, -400, size, width, height, margin))
        assertEquals(margin to (height - size - margin), OrbPlacement.snap(10, 9000, size, width, height, margin))
    }
}
