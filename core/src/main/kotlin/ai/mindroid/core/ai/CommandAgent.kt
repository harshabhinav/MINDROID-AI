package ai.mindroid.core.ai

/** What the agent did with a request, written for the user. */
data class AgentReply(val text: String, val succeeded: Boolean)

/**
 * Carries out phone commands ("turn on the flashlight") by planning them with the local model and
 * running actions from a fixed registry. Anything that is not a command is left to chat.
 */
interface CommandAgent {
    /** Handles [request] if it is a phone command, or returns null so it is answered as chat. */
    suspend fun handle(request: String): AgentReply?
}

/** Used when no agent is available: every request is answered as chat. */
object NoCommandAgent : CommandAgent {
    override suspend fun handle(request: String): AgentReply? = null
}
