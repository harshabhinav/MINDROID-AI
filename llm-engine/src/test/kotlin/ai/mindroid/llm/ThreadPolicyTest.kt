package ai.mindroid.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class ThreadPolicyTest {
    @Test
    fun `two cores are left for the rest of the phone, within 2 to 4 threads`() {
        assertEquals(4, ThreadPolicy.threads(cores = 8, thermalStatus = 0, powerSave = false))
        assertEquals(2, ThreadPolicy.threads(cores = 4, thermalStatus = 0, powerSave = false))
        assertEquals(2, ThreadPolicy.threads(cores = 2, thermalStatus = 0, powerSave = false))
        assertEquals(4, ThreadPolicy.threads(cores = 12, thermalStatus = 1, powerSave = false))
    }

    @Test
    fun `a warm phone or battery saver gets the minimum`() {
        assertEquals(2, ThreadPolicy.threads(cores = 8, thermalStatus = ThreadPolicy.THERMAL_MODERATE, powerSave = false))
        assertEquals(2, ThreadPolicy.threads(cores = 8, thermalStatus = 5, powerSave = false))
        assertEquals(2, ThreadPolicy.threads(cores = 8, thermalStatus = 0, powerSave = true))
    }
}
