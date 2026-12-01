package ai.mindroid.core.ai

/** What the on-device inference runtime can do right now. Shown on Home and in the overlay. */
sealed interface LocalAiStatus {

    /** No language model is installed on this device. */
    data object NoModelInstalled : LocalAiStatus

    data class Loading(val modelName: String) : LocalAiStatus

    data class Ready(val modelName: String) : LocalAiStatus

    data class Failed(val reason: String) : LocalAiStatus
}
