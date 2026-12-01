package ai.mindroid.agent

import ai.mindroid.core.ai.ElementUse
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.ai.ScreenElement
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** What to do with a message about the screen. */
sealed interface ScreenPlan {
    /** A question or conversation: answer it. */
    data object Answer : ScreenPlan

    data class Act(val action: ScreenAction) : ScreenPlan
}

/**
 * Builds the grammar for one screen: the model may only name element numbers that exist on it,
 * tap only what can be tapped and type only into editable fields.
 */
object ScreenGrammar {
    const val MAX_TEXT = 120

    fun build(screen: ScreenContext): String = buildString {
        val tappable = screen.ids(ElementUse.Tap)
        val typeable = screen.ids(ElementUse.Type)
        val actions = buildList {
            if (tappable.isNotEmpty()) add("tap")
            if (typeable.isNotEmpty()) add("type")
            addAll(listOf("scroll", "back", "home"))
        }
        appendLine("""root ::= "{\"type\":" ( answer | act ) "}"""")
        appendLine("""answer ::= "\"answer\""""")
        appendLine("""act ::= "\"act\",\"action\":" ( ${actions.joinToString(" | ")} )""")
        if (tappable.isNotEmpty()) {
            appendLine("""tap ::= "\"tap\",\"target\":" tap-id""")
            appendLine("tap-id ::= " + tappable.joinToString(" | ") { "\"$it\"" })
        }
        if (typeable.isNotEmpty()) {
            appendLine("""type ::= "\"type\",\"target\":" type-id ",\"text\":\"" ${Param.ANY_TEXT}{1,$MAX_TEXT} "\""""")
            appendLine("type-id ::= " + typeable.joinToString(" | ") { "\"$it\"" })
        }
        appendLine("""scroll ::= "\"scroll\",\"direction\":" ( "\"down\"" | "\"up\"" )""")
        appendLine("""back ::= "\"back\""""")
        appendLine("""home ::= "\"home\""""")
    }

    internal fun ScreenContext.ids(use: ElementUse): List<Int> = elements.filter { use in it.uses }.map { it.id }.take(MAX_ELEMENTS)

    internal const val MAX_ELEMENTS = 80
}

/** Validates planner output against the screen; anything unusable means "answer instead". */
object ScreenPlanParser {
    fun parse(output: String, screen: ScreenContext): ScreenPlan? {
        val root = runCatching { Json.parseToJsonElement(output.trim()) }.getOrNull() as? JsonObject ?: return null
        return when (root.string("type")) {
            "answer" -> ScreenPlan.Answer
            "act" -> action(root, screen)?.let(ScreenPlan::Act)
            else -> null
        }
    }

    private fun action(root: JsonObject, screen: ScreenContext): ScreenAction? = when (root.string("action")) {
        "tap" -> root.target(screen, ElementUse.Tap)?.let { ScreenAction.Tap(it.id) }
        "type" -> {
            val element = root.target(screen, ElementUse.Type)
            val text = root.string("text")?.takeIf { it.isNotBlank() && it.length <= ScreenGrammar.MAX_TEXT }
            if (element != null && text != null) ScreenAction.Type(element.id, text) else null
        }
        "scroll" -> when (root.string("direction")) {
            "down" -> ScreenAction.Scroll(down = true)
            "up" -> ScreenAction.Scroll(down = false)
            else -> null
        }
        "back" -> ScreenAction.Back
        "home" -> ScreenAction.Home
        else -> null
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.target(screen: ScreenContext, use: ElementUse): ScreenElement? {
        val id = (this["target"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return null
        return screen.elements.firstOrNull { it.id == id && use in it.uses }
    }
}

/** Turns a message about the screen into one action, using the local model. */
class ScreenActionPlanner(private val model: ConstrainedCompletion) {

    /** Null when the output cannot be used. */
    suspend fun plan(request: String, screen: ScreenContext): ScreenPlan? =
        ScreenPlanParser.parse(model.complete(systemPrompt(screen), request.trim(), ScreenGrammar.build(screen), MAX_PLAN_TOKENS), screen)

    companion object {
        const val MAX_PLAN_TOKENS = 96

        internal fun systemPrompt(screen: ScreenContext): String = buildString {
            val app = screen.appName ?: "an app"
            appendLine("You operate $app on the user's phone. These are the numbered elements on the screen.")
            listSection("Can tap:", screen.elements.filter { ElementUse.Tap in it.uses })
            listSection("Can type into:", screen.elements.filter { ElementUse.Type in it.uses })
            appendLine()
            appendLine("If the message asks you to do one thing on this screen, reply with that action. If it is a question or anything else, reply {\"type\":\"answer\"}.")
            appendLine("Reply formats:")
            appendLine("""{"type":"act","action":"tap","target":<number>}""")
            appendLine("""{"type":"act","action":"type","target":<number>,"text":"<text to type>"}""")
            appendLine("""{"type":"act","action":"scroll","direction":"down"}""")
            appendLine("""{"type":"act","action":"back"}""")
            appendLine("""{"type":"answer"}""")
            append("Choose the element whose label matches what the user named. Never guess a number for something not listed.")
        }

        private fun StringBuilder.listSection(title: String, elements: List<ScreenElement>) {
            if (elements.isEmpty()) return
            appendLine(title)
            elements.take(ScreenGrammar.MAX_ELEMENTS).forEach { element ->
                // Labels are screen text, so they must not be able to pose as control tokens.
                val label = element.label.replace('\n', ' ').take(60)
                    .replace("<|", "<​|").replace("<__", "<​__")
                    .ifBlank { "(no label)" }
                appendLine("#${element.id} \"$label\"")
            }
        }
    }
}
