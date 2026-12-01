package ai.mindroid.llm

enum class Speaker { User, Assistant }

data class Turn(val speaker: Speaker, val text: String)

/**
 * A prompt split where its state can be checkpointed: [head] ends with the user's latest message,
 * [tail] opens the assistant's reply. See mindroid_llm.cpp.
 */
data class Prompt(val head: String, val tail: String)

/**
 * Qwen3.5's chat format, matching the `tokenizer.chat_template` embedded in the pinned GGUF files
 * with thinking disabled (the template's default): earlier assistant turns carry no reasoning
 * block, and the reply opens with an empty one so the model answers directly.
 */
object QwenChatFormat {
    const val ASSISTANT_PREFIX = "<|im_start|>assistant\n<think>\n\n</think>\n\n"

    /** mtmd's default media marker; mtmd replaces it with <|vision_start|>…<|vision_end|>. */
    const val IMAGE_MARKER = "<__media__>"

    /**
     * @param imageInLastTurn puts [IMAGE_MARKER] before the last user message's text, where the
     *   template renders an image item followed by a text item.
     */
    fun prompt(system: String?, turns: List<Turn>, imageInLastTurn: Boolean = false): Prompt {
        require(turns.isNotEmpty() && turns.last().speaker == Speaker.User) { "The prompt must end with a user turn." }
        val head = buildString {
            if (system != null) append("<|im_start|>system\n").append(system.trim()).append("<|im_end|>\n")
            turns.forEachIndexed { index, turn ->
                when (turn.speaker) {
                    Speaker.User -> {
                        append("<|im_start|>user\n")
                        if (imageInLastTurn && index == turns.lastIndex) append(IMAGE_MARKER)
                        append(neutralize(turn.text).trim())
                    }
                    Speaker.Assistant -> append("<|im_start|>assistant\n").append(neutralize(stripReasoning(turn.text)).trim())
                }
                append("<|im_end|>\n")
            }
        }
        return Prompt(head, ASSISTANT_PREFIX)
    }

    /** The template keeps only what follows a reasoning block in earlier replies. */
    internal fun stripReasoning(text: String): String =
        if ("</think>" in text) text.substringAfterLast("</think>").trimStart('\n') else text

    /**
     * Control tokens and the image marker are parsed from the prompt, so text that merely looks
     * like one (typed by the user, or read from the screen) is broken up with a zero-width space.
     */
    internal fun neutralize(text: String): String =
        text.replace("<|", "<​|").replace("<__", "<​__")
            .replace("<think>", "<​think>").replace("</think>", "<​/think>")
}
