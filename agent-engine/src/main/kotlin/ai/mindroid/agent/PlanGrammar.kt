package ai.mindroid.agent

/**
 * Builds the GBNF grammar llama.cpp uses to constrain planning output. The model can only produce
 * compact JSON of the form
 *
 *     {"type":"chat"}
 *     {"type":"actions","steps":[{"action":"flashlight","on":true}, ...]}
 *
 * with actions, keys, value types, choices and lengths taken from the registry, so an unknown
 * action or malformed argument cannot be generated. Integer ranges are checked by [PlanParser].
 */
object PlanGrammar {
    const val MAX_STEPS = 3

    fun build(actions: List<ActionSpec> = ActionRegistry.all, maxSteps: Int = MAX_STEPS): String = buildString {
        appendLine("""root ::= "{\"type\":" ( chat | actions ) "}"""")
        appendLine("""chat ::= "\"chat\""""")
        val more = if (maxSteps > 1) """ ( "," step ){0,${maxSteps - 1}}""" else ""
        appendLine("""actions ::= "\"actions\",\"steps\":[" step$more "]"""")
        append(stepRules(actions))
    }

    /** The `step` rule and one rule per action: reused by the task grammar. */
    internal fun stepRules(actions: List<ActionSpec> = ActionRegistry.all): String = buildString {
        appendLine("step ::= " + actions.joinToString(" | ") { ruleName(it) })
        for (action in actions) {
            val parts = mutableListOf(literal("{\"action\":\"${action.name}\""))
            for (param in action.params) {
                parts += literal(",\"${param.name}\":")
                parts += valueRule(action, param)
            }
            parts += literal("}")
            appendLine("${ruleName(action)} ::= ${parts.joinToString(" ")}")
            for (param in action.params) appendLine("${valueRule(action, param)} ::= ${valueBody(param)}")
        }
    }

    private fun ruleName(action: ActionSpec) = "act-" + action.name.replace('_', '-')

    private fun valueRule(action: ActionSpec, param: Param) = ruleName(action) + "-" + param.name.replace('_', '-')

    private fun valueBody(param: Param): String = when (param) {
        is Param.Text -> """"\"" ${param.charClass}{${param.minLength},${param.maxLength}} "\"""""
        is Param.Integer -> "[0-9]{1,${param.max.toString().length}}"
        is Param.Bool -> """"true" | "false""""
        is Param.Choice -> param.options.joinToString(" | ") { literal("\"$it\"") }
    }

    /** A GBNF string literal. */
    private fun literal(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
