package ai.mindroid.core.models

enum class AssetKind { Speech, Language, VisionProjector }

/**
 * A file MINDROID can download and run on the phone. Every asset is pinned to an exact URL,
 * size and SHA-256, so a download is accepted only if it is byte-for-byte the expected file.
 */
data class ModelAsset(
    val id: String,
    val name: String,
    val kind: AssetKind,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
    /** True for zip archives, which are extracted (with their top folder removed). */
    val archive: Boolean,
    val license: String,
    /** BCP 47 language tag for speech models. */
    val languageTag: String? = null,
) {
    /** Name of the installed file for single-file (non-archive) assets. */
    val fileName: String get() = url.substringAfterLast('/')
}

/** Small offline speech models (Vosk, Apache 2.0), streaming and fast on phone CPUs. */
object SpeechModels {
    val EnglishUs = ModelAsset(
        id = "vosk-small-en-us-0.15",
        name = "English (US)",
        kind = AssetKind.Speech,
        url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
        sizeBytes = 41_205_931L,
        sha256 = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498",
        archive = true,
        license = "Apache 2.0",
        languageTag = "en-US",
    )
    val EnglishIndia = ModelAsset(
        id = "vosk-small-en-in-0.4",
        name = "English (India)",
        kind = AssetKind.Speech,
        url = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip",
        sizeBytes = 37_573_330L,
        sha256 = "20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7",
        archive = true,
        license = "Apache 2.0",
        languageTag = "en-IN",
    )
    val Hindi = ModelAsset(
        id = "vosk-small-hi-0.22",
        name = "Hindi",
        kind = AssetKind.Speech,
        url = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip",
        sizeBytes = 44_458_845L,
        sha256 = "7c50a10866889f0ac21d912c20537a055a597ed09fc1d3e5bcd798f9f0017e48",
        archive = true,
        license = "Apache 2.0",
        languageTag = "hi-IN",
    )

    val all: List<ModelAsset> = listOf(EnglishUs, EnglishIndia, Hindi)

    fun byId(id: String?): ModelAsset? = all.firstOrNull { it.id == id }
}
