package ai.mindroid.agent

import ai.mindroid.core.ai.AgentReply
import ai.mindroid.core.ai.CommandAgent
import kotlinx.coroutines.CancellationException

data class ActionResult(val succeeded: Boolean, val message: String)

/** Carries out one validated action on the phone. */
fun interface ActionExecutor {
    suspend fun execute(action: PlannedAction): ActionResult
}

/**
 * Plans a request with the local model and runs the steps in order, stopping at the first
 * failure. Requests that are not commands, or whose plan is unusable, are left to chat.
 */
class PhoneCommandAgent(
    private val planner: Planner,
    private val executor: ActionExecutor,
    private val isAvailable: () -> Boolean = { true },
) : CommandAgent {

    override suspend fun handle(request: String): AgentReply? {
        if (!isAvailable() || !CommandGate.looksLikeCommand(request)) return null
        val plan = try {
            planner.plan(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // No usable model or a generation error: answer as chat, which reports the problem.
            null
        }
        if (plan !is Plan.Actions) return null

        val results = mutableListOf<ActionResult>()
        for (step in plan.steps) {
            val result = executor.execute(step)
            results += result
            if (!result.succeeded) break
        }
        return AgentReply(text = results.joinToString("\n") { it.message }, succeeded = results.all { it.succeeded })
    }
}
