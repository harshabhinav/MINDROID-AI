package ai.mindroid.core.device

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceTierTest {

    private fun gib(value: Double): Long = (value * 1024 * 1024 * 1024).toLong()

    @Test
    fun `typical reported RAM maps to the expected tier`() {
        // Values Android commonly reports for 4 / 6 / 8 / 12 GB phones.
        assertEquals(DeviceTier.Lightweight, DeviceTier.classify(gib(3.6), is64Bit = true, isLowRamDevice = false))
        assertEquals(DeviceTier.Standard, DeviceTier.classify(gib(5.5), is64Bit = true, isLowRamDevice = false))
        assertEquals(DeviceTier.Performance, DeviceTier.classify(gib(7.4), is64Bit = true, isLowRamDevice = false))
        assertEquals(DeviceTier.Flagship, DeviceTier.classify(gib(11.2), is64Bit = true, isLowRamDevice = false))
    }

    @Test
    fun `devices that cannot run a local model are unsupported`() {
        assertEquals(DeviceTier.Unsupported, DeviceTier.classify(gib(2.8), is64Bit = true, isLowRamDevice = false))
        assertEquals(DeviceTier.Unsupported, DeviceTier.classify(gib(7.4), is64Bit = false, isLowRamDevice = false))
        assertEquals(DeviceTier.Unsupported, DeviceTier.classify(gib(5.5), is64Bit = true, isLowRamDevice = true))
    }

    @Test
    fun `tier boundaries are inclusive at the lower bound`() {
        assertEquals(DeviceTier.Lightweight, DeviceTier.classify(DeviceTier.LIGHTWEIGHT_MIN_BYTES, true, false))
        assertEquals(DeviceTier.Standard, DeviceTier.classify(DeviceTier.STANDARD_MIN_BYTES, true, false))
        assertEquals(DeviceTier.Performance, DeviceTier.classify(DeviceTier.PERFORMANCE_MIN_BYTES, true, false))
        assertEquals(DeviceTier.Flagship, DeviceTier.classify(DeviceTier.FLAGSHIP_MIN_BYTES, true, false))
    }

    @Test
    fun `larger tiers never recommend smaller models`() {
        val tiers = DeviceTier.entries.drop(1) // skip Unsupported
        tiers.zipWithNext().forEach { (lower, higher) ->
            assert(higher.maxModelBillions >= lower.maxModelBillions) { "$higher < $lower" }
        }
    }
}
