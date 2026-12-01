package ai.mindroid.core.ai

import ai.mindroid.core.device.DeviceTier
import ai.mindroid.core.models.AssetKind
import ai.mindroid.core.models.ModelAsset

enum class Capability { Text, Vision, Audio }

/** How well a model suits a given phone. */
enum class ModelFit { Recommended, Supported, TooLarge }

/** A local model MINDROID can run. Sizes are the 4-bit GGUF files, in bytes. */
data class ModelSpec(
    val id: String,
    val name: String,
    val publisher: String,
    val parametersBillions: Float,
    val languageBytes: Long,
    /** Vision projector, loaded only when the screen must be read. 0 if text-only. */
    val visionBytes: Long,
    val capabilities: Set<Capability>,
    val license: String,
    val minimumTier: DeviceTier,
    val recommendedTiers: Set<DeviceTier>,
    /** True when [languageBytes]/[visionBytes] are approximate. */
    val approximateSize: Boolean = false,
    /** The pinned GGUF download, or null while no verified source is available. */
    val languageAsset: ModelAsset? = null,
    /** The pinned vision projector (mmproj), which lets the model read screenshots. Optional. */
    val visionAsset: ModelAsset? = null,
) {
    val totalBytes: Long get() = languageBytes + visionBytes
}

/**
 * Curated models, chosen in the architecture review (docs/ARCHITECTURE.md §5). Qwen3.5 small
 * models read images natively, so one model plans and understands the screen.
 *
 * Language weights are Unsloth's Q4_K_M GGUF builds of the official Qwen releases, pinned to a
 * repository commit, size and SHA-256 (from the Hugging Face API, 2026-12-01). Each embeds Qwen's
 * own chat template, which QwenChatFormat follows. Vision projectors are the smallest published
 * builds for each size: ggml-org's Q8_0 for 0.8B and 4B, Unsloth's F16 for 2B (no Q8_0 exists).
 */
object ModelCatalog {
    val models: List<ModelSpec> = listOf(
        ModelSpec(
            id = "qwen3.5-0.8b",
            name = "Qwen3.5 0.8B",
            publisher = "Qwen",
            parametersBillions = 0.87f,
            languageBytes = 532_517_120L,
            visionBytes = 115_923_616L,
            capabilities = setOf(Capability.Text, Capability.Vision),
            license = "Apache 2.0",
            minimumTier = DeviceTier.Lightweight,
            recommendedTiers = setOf(DeviceTier.Lightweight),
            languageAsset = ModelAsset(
                id = "qwen3.5-0.8b-q4km",
                name = "Qwen3.5-0.8B-Q4_K_M.gguf",
                kind = AssetKind.Language,
                url = "https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/resolve/6ab461498e2023f6e3c1baea90a8f0fe38ab64d0/Qwen3.5-0.8B-Q4_K_M.gguf",
                sizeBytes = 532_517_120L,
                sha256 = "bd258782e35f7f458f8aced1adc053e6e92e89bc735ba3be89d38a06121dc517",
                archive = false,
                license = "Apache 2.0",
            ),
            visionAsset = ModelAsset(
                id = "qwen3.5-0.8b-mmproj-q8",
                name = "mmproj-Qwen3.5-0.8B-Q8_0.gguf",
                kind = AssetKind.VisionProjector,
                url = "https://huggingface.co/ggml-org/Qwen3.5-0.8B-GGUF/resolve/1c0b5292de5ccd62235595d1557c0d70d46c3d9d/mmproj-Qwen3.5-0.8B-Q8_0.gguf",
                sizeBytes = 115_923_616L,
                sha256 = "6c956be1be0cedf25f0c0452c0ec3d084608a5207ffca064f28ced88ace4d84d",
                archive = false,
                license = "Apache 2.0",
            ),
        ),
        ModelSpec(
            id = "qwen3.5-2b",
            name = "Qwen3.5 2B",
            publisher = "Qwen",
            parametersBillions = 2.27f,
            languageBytes = 1_280_835_840L,
            visionBytes = 668_227_264L,
            capabilities = setOf(Capability.Text, Capability.Vision),
            license = "Apache 2.0",
            minimumTier = DeviceTier.Standard,
            recommendedTiers = setOf(DeviceTier.Standard, DeviceTier.Performance),
            languageAsset = ModelAsset(
                id = "qwen3.5-2b-q4km",
                name = "Qwen3.5-2B-Q4_K_M.gguf",
                kind = AssetKind.Language,
                url = "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/f6d5376be1edb4d416d56da11e5397a961aca8ae/Qwen3.5-2B-Q4_K_M.gguf",
                sizeBytes = 1_280_835_840L,
                sha256 = "aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223",
                archive = false,
                license = "Apache 2.0",
            ),
            visionAsset = ModelAsset(
                id = "qwen3.5-2b-mmproj-f16",
                name = "mmproj-F16.gguf",
                kind = AssetKind.VisionProjector,
                url = "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/f6d5376be1edb4d416d56da11e5397a961aca8ae/mmproj-F16.gguf",
                sizeBytes = 668_227_264L,
                sha256 = "7035e9cb8d7c6a9681d07eef9a364783e86ea4cd73faab2eabb4f43a101830c7",
                archive = false,
                license = "Apache 2.0",
            ),
        ),
        ModelSpec(
            id = "qwen3.5-4b",
            name = "Qwen3.5 4B",
            publisher = "Qwen",
            parametersBillions = 4.66f,
            languageBytes = 2_740_937_888L,
            visionBytes = 366_894_560L,
            capabilities = setOf(Capability.Text, Capability.Vision),
            license = "Apache 2.0",
            minimumTier = DeviceTier.Flagship,
            recommendedTiers = setOf(DeviceTier.Flagship),
            languageAsset = ModelAsset(
                id = "qwen3.5-4b-q4km",
                name = "Qwen3.5-4B-Q4_K_M.gguf",
                kind = AssetKind.Language,
                url = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/e87f176479d0855a907a41277aca2f8ee7a09523/Qwen3.5-4B-Q4_K_M.gguf",
                sizeBytes = 2_740_937_888L,
                sha256 = "00fe7986ff5f6b463e62455821146049db6f9313603938a70800d1fb69ef11a4",
                archive = false,
                license = "Apache 2.0",
            ),
            visionAsset = ModelAsset(
                id = "qwen3.5-4b-mmproj-q8",
                name = "mmproj-Qwen3.5-4B-Q8_0.gguf",
                kind = AssetKind.VisionProjector,
                url = "https://huggingface.co/ggml-org/Qwen3.5-4B-GGUF/resolve/8d43d974efc48399cb58957ad49c8b26bf5a109c/mmproj-Qwen3.5-4B-Q8_0.gguf",
                sizeBytes = 366_894_560L,
                sha256 = "5a5ba634d46f9888599963bfc52194eadf099e1efdbee46d71957d911cf62654",
                archive = false,
                license = "Apache 2.0",
            ),
        ),
        ModelSpec(
            id = "gemma-4-e2b",
            name = "Gemma 4 E2B",
            publisher = "Google",
            parametersBillions = 5.12f,
            languageBytes = 2_841_000_000L,
            visionBytes = 558_000_000L,
            capabilities = setOf(Capability.Text, Capability.Vision, Capability.Audio),
            license = "Apache 2.0",
            minimumTier = DeviceTier.Flagship,
            recommendedTiers = emptySet(),
            approximateSize = true,
        ),
    )

    /** Models that can be downloaded now. */
    val downloadable: List<ModelSpec> get() = models.filter { it.languageAsset != null }

    fun byLanguageAssetId(id: String): ModelSpec? = models.firstOrNull { it.languageAsset?.id == id }

    fun fit(model: ModelSpec, tier: DeviceTier): ModelFit = when {
        tier == DeviceTier.Unsupported || tier.ordinal < model.minimumTier.ordinal -> ModelFit.TooLarge
        tier in model.recommendedTiers -> ModelFit.Recommended
        else -> ModelFit.Supported
    }
}
