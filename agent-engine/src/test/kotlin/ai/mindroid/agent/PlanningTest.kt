package ai.mindroid.agent

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanGrammarTest {
    private val grammar = GbnfMatcher(PlanGrammar.build())

    @Test
    fun `valid plans are accepted`() {
        listOf(
            """{"type":"chat"}""",
            """{"type":"actions","steps":[{"action":"open_app","name":"YouTube"}]}""",
            """{"type":"actions","steps":[{"action":"flashlight","on":true}]}""",
            """{"type":"actions","steps":[{"action":"set_alarm","hour":18,"minute":30}]}""",
            """{"type":"actions","steps":[{"action":"open_settings","page":"wifi"},{"action":"set_volume","level":40}]}""",
            """{"type":"actions","steps":[{"action":"dial","number":"+911234567890"}]}""",
            """{"type":"actions","steps":[{"action":"open_camera"}]}""",
        ).forEach { assertTrue(it, grammar.matches(it)) }
    }

    @Test
    fun `anything outside the registry cannot be generated`() {
        listOf(
            """{"type":"actions","steps":[{"action":"delete_files","path":"/"}]}""", // unknown action
            """{"type":"actions","steps":[{"action":"open_app"}]}""", // missing argument
            """{"type":"actions","steps":[{"action":"open_app","name":"Maps","extra":1}]}""", // extra key
            """{"type":"actions","steps":[{"action":"dial","number":"mom"}]}""", // a number must be digits
            """{"type":"actions","steps":[{"action":"open_settings","page":"developer"}]}""", // not a listed page
            """{"type":"actions","steps":[]}""", // no steps
            """{"type":"actions","steps":[{"action":"open_camera"},{"action":"open_camera"},{"action":"open_camera"},{"action":"open_camera"}]}""", // too many
            """{"type":"chat"} and more""",
            """{"type":"actions","steps":[{"action":"open_app","name":"a"b"}]}""", // unescaped quote
        ).forEach { assertFalse(it, grammar.matches(it)) }
    }

    @Test
    fun `every example in the planner prompt fits the grammar`() {
        val prompt = Planner.systemPrompt(ActionRegistry.all)
        val replies = prompt.lines().filter { it.startsWith("Reply: ") }.map { it.removePrefix("Reply: ") }
        assertTrue(replies.size >= 5)
        replies.forEach { assertTrue(it, grammar.matches(it)) }
        replies.forEach { assertTrue(it, PlanParser.parse(it) != null) }
    }
}

class PlanParserTest {
    @Test
    fun `actions parse into typed arguments`() {
        val plan = PlanParser.parse("""{"type":"actions","steps":[{"action":"set_alarm","hour":6,"minute":5},{"action":"flashlight","on":false}]}""")
        plan as Plan.Actions
        assertEquals(ActionRegistry.SetAlarm, plan.steps[0].spec)
        assertEquals(6, plan.steps[0].int("hour"))
        assertEquals(5, plan.steps[0].int("minute"))
        assertEquals(false, plan.steps[1].bool("on"))
    }

    @Test
    fun `chat is recognised`() {
        assertEquals(Plan.Chat, PlanParser.parse("""{"type":"chat"}"""))
    }

    @Test
    fun `out of range or malformed output is rejected`() {
        listOf(
            """{"type":"actions","steps":[{"action":"set_alarm","hour":25,"minute":0}]}""",
            """{"type":"actions","steps":[{"action":"set_volume","level":150}]}""",
            """{"type":"actions","steps":[{"action":"flashlight","on":"yes"}]}""",
            """{"type":"actions","steps":[{"action":"open_app","name":"   "}]}""",
            """{"type":"actions","steps":[{"action":"nope"}]}""",
            """{"type":"maybe"}""",
            "not json",
        ).forEach { assertNull(it, PlanParser.parse(it)) }
    }
}

class CommandGateTest {
    @Test
    fun `commands pass and questions do not`() {
        listOf("Open YouTube", "turn on the torch", "set an alarm for 7", "YouTube kholo", "increase the volume, it's quiet", "can you open the camera")
            .forEach { assertTrue(it, CommandGate.looksLikeCommand(it)) }
        listOf("What is the capital of France?", "Tell me a joke", "", "Explain photosynthesis simply".repeat(10), "How do I turn on wifi?", "What is a camera?")
            .forEach { assertFalse(it, CommandGate.looksLikeCommand(it)) }
    }
}

class AppMatcherTest {
    private val labels = listOf("YouTube", "YouTube Music", "WhatsApp", "Google Maps", "Spotify", "Phone")

    @Test
    fun `names are matched forgivingly`() {
        assertEquals(0, AppMatcher.best("youtube", labels))
        assertEquals(1, AppMatcher.best("YouTube Music", labels))
        assertEquals(2, AppMatcher.best("whatsap", labels))
        assertEquals(3, AppMatcher.best("maps", labels))
        assertEquals(4, AppMatcher.best("Spotfy", labels))
    }

    @Test
    fun `unknown or too vague names match nothing`() {
        assertNull(AppMatcher.best("Instagram", labels))
        assertNull(AppMatcher.best("", labels))
        assertNull(AppMatcher.best("x", labels))
    }
}

class PhoneCommandAgentTest {
    private val executed = mutableListOf<PlannedAction>()
    private val executor = ActionExecutor { action ->
        executed += action
        if (action.spec == ActionRegistry.OpenApp) ActionResult(false, "No such app") else ActionResult(true, "Did ${action.spec.name}")
    }

    private fun agent(output: String, available: Boolean = true) =
        PhoneCommandAgent(Planner({ _, _, _, _ -> output }), executor) { available }

    @Test
    fun `a command runs its steps and reports them`() = runTest {
        val reply = agent("""{"type":"actions","steps":[{"action":"flashlight","on":true},{"action":"set_volume","level":20}]}""")
            .handle("turn on the torch and set volume to 20")
        assertEquals("Did flashlight\nDid set_volume", reply?.text)
        assertEquals(true, reply?.succeeded)
        assertEquals(2, executed.size)
    }

    @Test
    fun `execution stops at the first failure`() = runTest {
        val reply = agent("""{"type":"actions","steps":[{"action":"open_app","name":"Nope"},{"action":"open_camera"}]}""")
            .handle("open nope then the camera")
        assertEquals("No such app", reply?.text)
        assertEquals(false, reply?.succeeded)
        assertEquals(1, executed.size)
    }

    @Test
    fun `questions, chat plans and unusable output are left to chat`() = runTest {
        assertNull(agent("""{"type":"actions","steps":[{"action":"open_camera"}]}""").handle("What is a camera?"))
        assertNull(agent("""{"type":"chat"}""").handle("open your heart to me"))
        assertNull(agent("garbage").handle("open the camera"))
        assertNull(agent("""{"type":"actions","steps":[{"action":"open_camera"}]}""", available = false).handle("open the camera"))
        assertTrue(executed.isEmpty())
    }

    @Test
    fun `a failing model falls back to chat`() = runTest {
        val failing = PhoneCommandAgent(Planner({ _, _, _, _ -> error("model unavailable") }), executor)
        assertNull(failing.handle("open the camera"))
    }
}
