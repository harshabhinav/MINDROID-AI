package ai.mindroid.agent

import ai.mindroid.core.ai.ElementUse
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.ai.ScreenElement
import ai.mindroid.core.ai.TaskEvent
import ai.mindroid.core.ai.TaskStopReason
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun screen(app: String = "YouTube", pkg: String = "com.google.android.youtube", vararg elements: ScreenElement) = ScreenContext(
    appName = app,
    outline = "",
    image = null,
    capturedAtMillis = 0,
    packageName = pkg,
    snapshotId = 1,
    elements = elements.toList(),
)

private val search = ScreenElement(1, "Search", setOf(ElementUse.Tap))
private val searchBox = ScreenElement(2, "Search YouTube", setOf(ElementUse.Type))
private val send = ScreenElement(3, "Send", setOf(ElementUse.Tap))
private val icon = ScreenElement(4, "", setOf(ElementUse.Tap))
private val next = ScreenElement(5, "Next", setOf(ElementUse.Tap))

class TaskGrammarTest {
    private val youtube = screen("YouTube", "com.google.android.youtube", search, searchBox)
    private val grammar = GbnfMatcher(TaskGrammar.build(youtube))

    @Test
    fun `steps may be phone actions or actions on this screen`() {
        listOf(
            """{"step":"phone","do":{"action":"open_app","name":"YouTube"}}""",
            """{"step":"phone","do":{"action":"set_timer","minutes":5,"seconds":0}}""",
            """{"step":"tap","target":1}""",
            """{"step":"type","target":2,"text":"lofi music"}""",
            """{"step":"scroll","direction":"down"}""",
            """{"step":"back"}""",
            """{"step":"done","summary":"Searched YouTube for lofi music"}""",
            """{"step":"stuck"}""",
        ).forEach { assertTrue(it, grammar.matches(it)) }
        listOf(
            """{"step":"tap","target":2}""", // a text field, not tappable here
            """{"step":"type","target":1,"text":"x"}""",
            """{"step":"phone","do":{"action":"format_phone"}}""",
            """{"step":"done","summary":""}""",
            """{"step":"home"}""",
        ).forEach { assertFalse(it, grammar.matches(it)) }
    }

    @Test
    fun `parsed steps are typed and validated`() {
        val open = TaskPlanParser.parse("""{"step":"phone","do":{"action":"open_app","name":"YouTube"}}""", youtube)
        assertEquals(ActionRegistry.OpenApp, (open as TaskDecision.Phone).action.spec)
        assertEquals(TaskDecision.Act(ScreenAction.Type(2, "lofi")), TaskPlanParser.parse("""{"step":"type","target":2,"text":"lofi"}""", youtube))
        assertEquals(TaskDecision.Done("Done it"), TaskPlanParser.parse("""{"step":"done","summary":"Done it"}""", youtube))
        assertEquals(TaskDecision.Stuck, TaskPlanParser.parse("""{"step":"tap","target":9}""", youtube))
        assertEquals(TaskDecision.Stuck, TaskPlanParser.parse("""{"step":"phone","do":{"action":"set_alarm","hour":30,"minute":0}}""", youtube))
        assertEquals(TaskDecision.Stuck, TaskPlanParser.parse("garbage", youtube))
    }

    @Test
    fun `the prompt carries the goal and the steps so far`() {
        val prompt = TaskPlanner.userPrompt("open YouTube and search lofi", listOf("Opened YouTube.", "Tapped “Search”."))
        assertTrue(prompt.contains("Task: open YouTube and search lofi"))
        assertTrue(prompt.contains("2. Tapped “Search”."))
    }
}

class SafetyPolicyTest {
    @Test
    fun `sending, paying and deleting always ask`() {
        val chat = screen("WhatsApp", "com.whatsapp", send)
        assertTrue(SafetyPolicy.needsConfirmation(chat, ScreenAction.Tap(3), "Send"))
        listOf("Pay ₹500", "Place order", "Delete chat", "Confirm payment", "Call Rahul", "Allow").forEach {
            assertTrue(it, SafetyPolicy.isSensitive(it))
        }
        // Whole words only: "Sender details" is not "send".
        listOf("Search", "Next", "Settings", "Sender details").forEach { assertFalse(it, SafetyPolicy.isSensitive(it)) }
    }

    @Test
    fun `nameless buttons ask, because an icon could be Send`() {
        assertTrue(SafetyPolicy.needsConfirmation(screen(), ScreenAction.Tap(4), ""))
    }

    @Test
    fun `typing, scrolling and going back do not ask`() {
        val any = screen()
        assertFalse(SafetyPolicy.needsConfirmation(any, ScreenAction.Type(2, "hello"), "Message"))
        assertFalse(SafetyPolicy.needsConfirmation(any, ScreenAction.Scroll(true), ""))
        assertFalse(SafetyPolicy.needsConfirmation(any, ScreenAction.Back, ""))
    }

    @Test
    fun `in payment apps every step asks`() {
        val gpay = screen("Google Pay", "com.google.android.apps.nbu.paisa.user", next)
        assertTrue(SafetyPolicy.needsConfirmation(gpay, ScreenAction.Tap(5), "Next"))
        assertTrue(SafetyPolicy.needsConfirmation(gpay, ScreenAction.Type(2, "500"), "Amount"))
        assertFalse(SafetyPolicy.needsConfirmation(gpay, ScreenAction.Back, ""))
    }
}

class TaskRunnerTest {
    private val youtube = screen("YouTube", "com.google.android.youtube", search, searchBox, send, icon)
    private val performed = mutableListOf<ScreenAction>()
    private val phoneActions = mutableListOf<PlannedAction>()
    private val asked = mutableListOf<String>()
    private var approve = true
    private var changes = true

    private val words = object : TaskWords {
        override fun planned(action: ScreenAction, label: String, appName: String?) = "plan $action [$label]"
        override fun outcome(action: ScreenAction, label: String, appName: String?, result: ScreenActionResult) = "did $action [$label]"
    }

    private fun runner(vararg decisions: TaskDecision, maxSteps: Int = 10, screenAvailable: Boolean = true): TaskRunner {
        val queue = ArrayDeque(decisions.toList())
        return TaskRunner(
            decide = { _, _, _ -> queue.removeFirstOrNull() ?: TaskDecision.Act(ScreenAction.Scroll(down = true)) },
            reader = { if (screenAvailable) youtube else null },
            actor = { _, action ->
                performed += action
                ScreenActionResult.Done(changed = changes, after = null)
            },
            phone = ActionExecutor { action ->
                phoneActions += action
                ActionResult(true, "Opened ${action.text("name")}.")
            },
            confirm = { description ->
                asked += description
                approve
            },
            words = words,
            maxSteps = maxSteps,
        )
    }

    private val openYouTube = TaskDecision.Phone(PlannedAction(ActionRegistry.OpenApp, mapOf("name" to "YouTube")))

    @Test
    fun `a task runs step by step until done`() = runTest {
        val events = runner(
            openYouTube,
            TaskDecision.Act(ScreenAction.Tap(1)),
            TaskDecision.Act(ScreenAction.Type(2, "lofi")),
            TaskDecision.Done("Searched YouTube for lofi"),
        ).run("open YouTube and search lofi").toList()

        assertEquals(
            listOf(
                TaskEvent.Step(1, "Opened YouTube.", true),
                TaskEvent.Step(2, "did ${ScreenAction.Tap(1)} [Search]", true),
                TaskEvent.Step(3, "did ${ScreenAction.Type(2, "lofi")} [Search YouTube]", true),
                TaskEvent.Finished("Searched YouTube for lofi"),
            ),
            events,
        )
        assertTrue(asked.isEmpty())
    }

    @Test
    fun `a sensitive step asks first and stops if declined`() = runTest {
        approve = false
        val events = runner(TaskDecision.Act(ScreenAction.Tap(3))).run("send it").toList()

        assertEquals(1, asked.size)
        assertTrue(performed.isEmpty())
        assertEquals(TaskStopReason.Declined, (events.last() as TaskEvent.Stopped).reason)
    }

    @Test
    fun `an approved sensitive step goes ahead`() = runTest {
        val events = runner(TaskDecision.Act(ScreenAction.Tap(3)), TaskDecision.Done("Sent")).run("send it").toList()
        assertEquals(listOf<ScreenAction>(ScreenAction.Tap(3)), performed)
        assertEquals(TaskEvent.Finished("Sent"), events.last())
    }

    @Test
    fun `two steps that change nothing stop the task`() = runTest {
        changes = false
        val events = runner().run("scroll forever").toList()
        assertEquals(2, performed.size)
        assertEquals(TaskStopReason.NoProgress, (events.last() as TaskEvent.Stopped).reason)
    }

    @Test
    fun `the step limit stops the task`() = runTest {
        val events = runner(maxSteps = 3).run("keep scrolling").toList()
        assertEquals(3, performed.size)
        assertEquals(TaskStopReason.StepLimit, (events.last() as TaskEvent.Stopped).reason)
    }

    @Test
    fun `being stuck, an unreadable screen or no model end the task honestly`() = runTest {
        assertEquals(TaskEvent.Stopped(TaskStopReason.Stuck), runner(TaskDecision.Stuck).run("x").toList().single())
        assertEquals(TaskEvent.Stopped(TaskStopReason.ScreenUnavailable), runner(screenAvailable = false).run("x").toList().single())
        val noModel = TaskRunner(
            decide = { _, _, _ -> error("no model") },
            reader = { youtube },
            actor = { _, _ -> ScreenActionResult.Failed },
            phone = ActionExecutor { ActionResult(true, "") },
            confirm = { true },
            words = words,
        )
        assertEquals(TaskEvent.Stopped(TaskStopReason.ModelUnavailable), noModel.run("x").toList().single())
    }

    @Test
    fun `a failed step stops the task`() = runTest {
        val failing = TaskRunner(
            decide = { _, _, _ -> TaskDecision.Act(ScreenAction.Tap(1)) },
            reader = { youtube },
            actor = { _, _ -> ScreenActionResult.ElementGone },
            phone = ActionExecutor { ActionResult(true, "") },
            confirm = { true },
            words = words,
        )
        val events = failing.run("x").toList()
        assertEquals(TaskEvent.Step(1, "did ${ScreenAction.Tap(1)} [Search]", false), events.first())
        assertEquals(TaskStopReason.StepFailed, (events.last() as TaskEvent.Stopped).reason)
    }

    @Test
    fun `chained requests are recognised as tasks`() {
        listOf("open YouTube and search lofi", "open whatsapp then type hi", "turn on the torch and set volume to 20", "YouTube kholo aur lofi search karo")
            .forEach { assertTrue(it, CommandGate.looksLikeTask(it)) }
        listOf("open YouTube", "what is lofi and why is it popular?", "tell me a joke and a story")
            .forEach { assertFalse(it, CommandGate.looksLikeTask(it)) }
    }
}
