package ai.mindroid.agent

import ai.mindroid.core.ai.ElementUse
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.ai.ScreenElement
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** The next move in a multi-step task. */
sealed interface TaskDecision {
    data class Act(val action: ScreenAction) : TaskDecision

    /** A phone action from [ActionRegistry]: open an app, set a timer, open a settings page… */
    data class Phone(val action: PlannedAction) : TaskDecision

    data class Done(val summary: String) : TaskDecision

    /** The model cannot see how to continue. */
    data object Stuck : TaskDecision
}

/**
 * Grammar for one step of a task on one screen: a phone action from the registry (open an app,
 * timer, flashlight…), an action on an element that is on this screen (used the right way), done,
 * or stuck.
 */
object TaskGrammar {
    const val MAX_SUMMARY = 160

    fun build(screen: ScreenContext): String = buildString {
        val tappable = screen.elements.filter { ElementUse.Tap in it.uses }.map { it.id }.take(ScreenGrammar.MAX_ELEMENTS)
        val typeable = screen.elements.filter { ElementUse.Type in it.uses }.map { it.id }.take(ScreenGrammar.MAX_ELEMENTS)
        val moves = buildList {
            if (tappable.isNotEmpty()) add("tap")
            if (typeable.isNotEmpty()) add("type")
            addAll(listOf("scroll", "back", "phone"))
        }
        appendLine("""root ::= "{\"step\":" ( done | stuck | ${moves.joinToString(" | ")} ) "}"""")
        appendLine("""done ::= "\"done\",\"summary\":\"" ${Param.ANY_TEXT}{1,$MAX_SUMMARY} "\""""")
        appendLine("""stuck ::= "\"stuck\""""")
        if (tappable.isNotEmpty()) {
            appendLine("""tap ::= "\"tap\",\"target\":" tap-id""")
            appendLine("tap-id ::= " + tappable.joinToString(" | ") { "\"$it\"" })
        }
        if (typeable.isNotEmpty()) {
            appendLine("""type ::= "\"type\",\"target\":" type-id ",\"text\":\"" ${Param.ANY_TEXT}{1,${ScreenGrammar.MAX_TEXT}} "\""""")
            appendLine("type-id ::= " + typeable.joinToString(" | ") { "\"$it\"" })
        }
        appendLine("""scroll ::= "\"scroll\",\"direction\":" ( "\"down\"" | "\"up\"" )""")
        appendLine("""back ::= "\"back\""""")
        appendLine("""phone ::= "\"phone\",\"do\":" step""")
        append(PlanGrammar.stepRules())
    }
}

/** Validates a step against the current screen and the registry; anything unusable is "stuck". */
object TaskPlanParser {
    fun parse(output: String, screen: ScreenContext): TaskDecision {
        val root = runCatching { Json.parseToJsonElement(output.trim()) }.getOrNull() as? JsonObject ?: return TaskDecision.Stuck
        return when (root.string("step")) {
            "done" -> root.string("summary")?.trim()?.takeIf { it.isNotEmpty() && it.length <= TaskGrammar.MAX_SUMMARY }
                ?.let(TaskDecision::Done) ?: TaskDecision.Stuck
            "tap" -> root.target(screen, ElementUse.Tap)?.let { TaskDecision.Act(ScreenAction.Tap(it.id)) } ?: TaskDecision.Stuck
            "type" -> {
                val element = root.target(screen, ElementUse.Type)
                val text = root.string("text")?.takeIf { it.isNotBlank() && it.length <= ScreenGrammar.MAX_TEXT }
                if (element != null && text != null) TaskDecision.Act(ScreenAction.Type(element.id, text)) else TaskDecision.Stuck
            }
            "scroll" -> when (root.string("direction")) {
                "down" -> TaskDecision.Act(ScreenAction.Scroll(down = true))
                "up" -> TaskDecision.Act(ScreenAction.Scroll(down = false))
                else -> TaskDecision.Stuck
            }
            "back" -> TaskDecision.Act(ScreenAction.Back)
            "phone" -> (root["do"] as? JsonObject)?.let { PlanParser.parseStep(it) }?.let(TaskDecision::Phone) ?: TaskDecision.Stuck
            else -> TaskDecision.Stuck
        }
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.target(screen: ScreenContext, use: ElementUse): ScreenElement? {
        val id = (this["target"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return null
        return screen.elements.firstOrNull { it.id == id && use in it.uses }
    }
}

/** Decides one step at a time from the goal, what has been done, and the current screen. */
class TaskPlanner(private val model: ConstrainedCompletion) {

    suspend fun next(goal: String, screen: ScreenContext, done: List<String>): TaskDecision =
        TaskPlanParser.parse(model.complete(systemPrompt(screen), userPrompt(goal, done), TaskGrammar.build(screen), MAX_STEP_TOKENS), screen)

    companion object {
        const val MAX_STEP_TOKENS = 128

        internal fun systemPrompt(screen: ScreenContext): String = buildString {
            appendLine("You complete tasks on an Android phone one step at a time. You see the current screen as numbered elements.")
            appendLine("Current app: ${screen.appName ?: "unknown"}.")
            section("Can tap:", screen.elements.filter { ElementUse.Tap in it.uses })
            section("Can type into:", screen.elements.filter { ElementUse.Type in it.uses })
            appendLine()
            appendLine("Phone actions (used through \"phone\"):")
            ActionRegistry.all.forEach { action ->
                appendLine("- ${action.name}(${action.params.joinToString(", ") { it.name }}): ${action.description}")
            }
            appendLine()
            appendLine("Reply with exactly one next step:")
            appendLine("""{"step":"phone","do":{"action":"open_app","name":"YouTube"}} to open an app or use another phone action""")
            appendLine("""{"step":"tap","target":<number>}""")
            appendLine("""{"step":"type","target":<number>,"text":"<text>"}""")
            appendLine("""{"step":"scroll","direction":"down"} or {"step":"back"}""")
            appendLine("""{"step":"done","summary":"<what was achieved>"} when the task is complete""")
            appendLine("""{"step":"stuck"} if you cannot see how to continue""")
            append("Never repeat a step that already failed. Do only what the task asks.")
        }

        internal fun userPrompt(goal: String, done: List<String>): String = buildString {
            appendLine("Task: ${goal.trim()}")
            if (done.isEmpty()) {
                append("Steps so far: none.")
            } else {
                appendLine("Steps so far:")
                done.takeLast(8).forEachIndexed { index, step -> appendLine("${index + 1}. $step") }
                append("What is the next step?")
            }
        }

        private fun StringBuilder.section(title: String, elements: List<ScreenElement>) {
            if (elements.isEmpty()) return
            appendLine(title)
            elements.take(ScreenGrammar.MAX_ELEMENTS).forEach { element ->
                val label = element.label.replace('\n', ' ').take(60)
                    .replace("<|", "<​|").replace("<__", "<​__")
                    .ifBlank { "(no label)" }
                appendLine("#${element.id} \"$label\"")
            }
        }
    }
}
