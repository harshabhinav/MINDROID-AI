package ai.mindroid.core.ai

import ai.mindroid.core.device.DeviceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {

    private fun model(id: String) = ModelCatalog.models.single { it.id == id }

    @Test
    fun `every supported tier has a best-fit model`() {
        listOf(DeviceTier.Lightweight, DeviceTier.Standard, DeviceTier.Performance, DeviceTier.Flagship).forEach { tier ->
            assertTrue("no recommended model for $tier", ModelCatalog.models.any { ModelCatalog.fit(it, tier) == ModelFit.Recommended })
        }
    }

    @Test
    fun `an 8 GB phone gets the 2B model as best fit and cannot take 4B`() {
        assertEquals(ModelFit.Recommended, ModelCatalog.fit(model("qwen3.5-2b"), DeviceTier.Performance))
        assertEquals(ModelFit.Supported, ModelCatalog.fit(model("qwen3.5-0.8b"), DeviceTier.Performance))
        assertEquals(ModelFit.TooLarge, ModelCatalog.fit(model("qwen3.5-4b"), DeviceTier.Performance))
    }

    @Test
    fun `unsupported phones fit nothing`() {
        ModelCatalog.models.forEach { assertEquals(ModelFit.TooLarge, ModelCatalog.fit(it, DeviceTier.Unsupported)) }
    }

    @Test
    fun `catalogue ids are unique and sizes are positive`() {
        assertEquals(ModelCatalog.models.size, ModelCatalog.models.map { it.id }.toSet().size)
        ModelCatalog.models.forEach { assertTrue(it.languageBytes > 0 && it.visionBytes >= 0) }
    }
}
