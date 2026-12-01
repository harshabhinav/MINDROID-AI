package ai.mindroid.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Parses and validates planner output. The grammar already fixes the shape; this is the second
 * line of defence, and the only check on integer ranges. Anything invalid returns null, and the
 * request is answered as chat instead of running something unintended.
 */
object PlanParser {

    fun parse(output: String, registry: List<ActionSpec> = ActionRegistry.all): Plan? {
        val root = runCatching { Json.parseToJsonElement(output.trim()) }.getOrNull() as? JsonObject ?: return null
        return when ((root["type"] as? JsonPrimitive)?.takeIf { it.isString }?.content) {
            "chat" -> Plan.Chat
            "actions" -> {
                val steps = root["steps"] as? JsonArray ?: return null
                if (steps.isEmpty() || steps.size > PlanGrammar.MAX_STEPS) return null
                val actions = steps.map { step -> parseStep(step as? JsonObject ?: return null, registry) ?: return null }
                Plan.Actions(actions)
            }
            else -> null
        }
    }

    internal fun parseStep(step: JsonObject, registry: List<ActionSpec> = ActionRegistry.all): PlannedAction? {
        val name = (step["action"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        val spec = registry.firstOrNull { it.name == name } ?: return null
        if (step.keys != setOf("action") + spec.params.map { it.name }) return null
        val args = spec.params.associate { param ->
            val value = step[param.name] as? JsonPrimitive ?: return null
            param.name to (validate(param, value) ?: return null)
        }
        return PlannedAction(spec, args)
    }

    private fun validate(param: Param, value: JsonPrimitive): Any? = when (param) {
        is Param.Text -> value.takeIf { it.isString }?.content?.trim()
            ?.takeIf { it.length in param.minLength..param.maxLength && it.isNotBlank() }
        is Param.Integer -> value.takeIf { !it.isString }?.intOrNull?.takeIf { it in param.min..param.max }
        is Param.Bool -> value.takeIf { !it.isString }?.booleanOrNull
        is Param.Choice -> value.takeIf { it.isString }?.content?.takeIf { it in param.options }
    }
}
