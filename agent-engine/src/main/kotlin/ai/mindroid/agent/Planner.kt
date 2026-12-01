package ai.mindroid.agent

/** Runs one grammar-constrained, deterministic completion on the local model. */
fun interface ConstrainedCompletion {
    suspend fun complete(system: String, user: String, grammar: String, maxTokens: Int): String
}

/**
 * Cheap check run before planning, so questions go straight to chat without a planning pass.
 * It only decides whether the model is asked; the model still decides whether it is a command.
 */
object CommandGate {
    private val cues = listOf(
        // English
        "open", "launch", "start", "turn on", "turn off", "switch on", "switch off", "set ", "wake me",
        "alarm", "timer", "flashlight", "torch", "camera", "photo", "selfie", "call ", "dial", "search",
        "google", "look up", "volume", "louder", "quieter", "mute", "wifi", "wi-fi", "bluetooth",
        "settings", "brightness", "battery",
        // Hinglish, as people often speak to their phones in India
        "kholo", "khol do", "chalu", "band karo", "lagao", "laga do",
    )

    /** Questions are answered, never acted on ("how do I turn on wifi?" explains, it does not toggle). */
    private val questionStarts = listOf("what", "why", "how", "who", "when", "where", "which", "explain", "describe", "tell me", "is ", "are ", "does ", "do ")

    fun looksLikeCommand(text: String): Boolean {
        val normalized = text.lowercase().trim()
        if (normalized.isEmpty() || normalized.length > MAX_COMMAND_LENGTH) return false
        if (questionStarts.any { normalized.startsWith(it) }) return false
        return cues.any { normalized.contains(it) }
    }

    /** Words people use when asking for something to be done on the screen in front of them. */
    private val screenCues = listOf(
        "tap", "press", "click", "touch", "select", "choose", "pick", "scroll", "swipe", "type", "write",
        "enter", "fill", "search for", "go back", "back", "home", "play", "pause", "like", "subscribe",
        "send", "turn on", "turn off", "switch", "enable", "disable", "toggle", "check", "open",
        // Hinglish
        "dabao", "daba do", "likho", "likh do", "neeche", "upar", "kholo",
    )

    /** Whether a message about the screen asks for something to be done on it. */
    fun looksLikeScreenAction(text: String): Boolean {
        val normalized = text.lowercase().trim()
        if (normalized.isEmpty() || normalized.length > MAX_COMMAND_LENGTH) return false
        if (questionStarts.any { normalized.startsWith(it) }) return false
        return screenCues.any { Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(normalized) }
    }

    /**
     * Whether a request needs several steps in other apps ("open YouTube and search lofi"):
     * a phone request that chains actions together.
     */
    fun looksLikeTask(text: String): Boolean {
        val normalized = text.lowercase().trim()
        if (!looksLikeCommand(text) && !looksLikeScreenAction(text)) return false
        return taskConnectors.any { Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(normalized) } || ", " in normalized
    }

    private val taskConnectors = listOf("and", "then", "after that", "aur", "phir", "fir")

    private const val MAX_COMMAND_LENGTH = 160
}

/** Turns a request into a [Plan] using the local model, constrained by [PlanGrammar]. */
class Planner(
    private val model: ConstrainedCompletion,
    private val actions: List<ActionSpec> = ActionRegistry.all,
) {
    private val grammar = PlanGrammar.build(actions)
    private val system = systemPrompt(actions)

    /** Null when the model's output cannot be used. */
    suspend fun plan(request: String): Plan? =
        PlanParser.parse(model.complete(system, request.trim(), grammar, MAX_PLAN_TOKENS), actions)

    companion object {
        const val MAX_PLAN_TOKENS = 160

        internal fun systemPrompt(actions: List<ActionSpec>): String = buildString {
            appendLine("You control an Android phone for its owner. Decide whether the message asks the phone to do something.")
            appendLine("If it does, reply with the actions as JSON. If it is a question or conversation, reply {\"type\":\"chat\"}.")
            appendLine()
            appendLine("Actions:")
            for (action in actions) {
                val params = action.params.joinToString(", ") { describe(it) }
                appendLine("- ${action.name}($params): ${action.description}")
            }
            appendLine()
            appendLine("Examples:")
            for ((request, reply) in EXAMPLES) appendLine("Message: $request\nReply: $reply")
            append("Use only these actions. Never invent an app name or number the message does not contain.")
        }

        private fun describe(param: Param): String = when (param) {
            is Param.Text -> "${param.name}: text"
            is Param.Integer -> "${param.name}: ${param.min}-${param.max}"
            is Param.Bool -> "${param.name}: true/false"
            is Param.Choice -> "${param.name}: ${param.options.joinToString("|")}"
        }

        private val EXAMPLES = listOf(
            "open youtube" to """{"type":"actions","steps":[{"action":"open_app","name":"YouTube"}]}""",
            "turn on the torch" to """{"type":"actions","steps":[{"action":"flashlight","on":true}]}""",
            "wake me up at 6:30 pm" to """{"type":"actions","steps":[{"action":"set_alarm","hour":18,"minute":30}]}""",
            "set a timer for 5 minutes" to """{"type":"actions","steps":[{"action":"set_timer","minutes":5,"seconds":0}]}""",
            "open wifi settings" to """{"type":"actions","steps":[{"action":"open_settings","page":"wifi"}]}""",
            "what is the capital of France?" to """{"type":"chat"}""",
        )
    }
}
