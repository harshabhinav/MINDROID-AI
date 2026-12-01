package ai.mindroid.app.feature.conversation

import ai.mindroid.agent.ActionExecutor
import ai.mindroid.agent.ActionResult
import ai.mindroid.agent.TaskDecision
import ai.mindroid.agent.TaskRunner
import ai.mindroid.agent.TaskWords
import ai.mindroid.app.screen.TaskControl
import ai.mindroid.app.screen.TaskTexts
import ai.mindroid.app.testing.FakeConversationRepository
import ai.mindroid.app.testing.FakeSpeechOutput
import ai.mindroid.app.testing.FakeSpeechRecognizer
import ai.mindroid.app.testing.ScriptedChatEngine
import ai.mindroid.core.activity.ActivityEntry
import ai.mindroid.core.activity.ActivityKind
import ai.mindroid.core.ai.ElementUse
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.ai.NoCommandAgent
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.ai.ScreenElement
import ai.mindroid.core.ai.TaskEvent
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaskFlowTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeConversationRepository()

    private val whatsapp = ScreenContext(
        appName = "WhatsApp",
        outline = "",
        image = null,
        capturedAtMillis = 0,
        packageName = "com.whatsapp",
        snapshotId = 1,
        elements = listOf(
            ScreenElement(1, "Search", setOf(ElementUse.Tap)),
            ScreenElement(2, "Send", setOf(ElementUse.Tap)),
        ),
    )

    private var available = true
    private val decisions = ArrayDeque<TaskDecision>()
    private val performed = mutableListOf<ScreenAction>()
    private val notified = mutableListOf<String>()
    private val broughtToFront = mutableListOf<Long>()
    private val logged = mutableListOf<ActivityEntry>()
    private var stopHandler: (() -> Boolean)? = null

    private val words = object : TaskWords {
        override fun planned(action: ScreenAction, label: String, appName: String?) = "Tap $label?"
        override fun outcome(action: ScreenAction, label: String, appName: String?, result: ScreenActionResult) = "Tapped $label."
    }

    private val texts = object : TaskTexts {
        override fun starting() = "Working on it…"
        override fun notStarted() = "Not started."
        override fun ending(event: TaskEvent) = when (event) {
            is TaskEvent.Finished -> "Done: ${event.summary}"
            is TaskEvent.Stopped -> "Stopped: ${event.reason}"
            is TaskEvent.Step -> event.description
        }
    }

    private val control = TaskControl(
        looksLikeTask = { " and " in it },
        available = { available },
        newRunner = { confirm ->
            TaskRunner(
                decide = { _, _, _ -> decisions.removeFirstOrNull() ?: TaskDecision.Stuck },
                reader = { whatsapp },
                actor = { _, action ->
                    performed += action
                    ScreenActionResult.Done(changed = true, after = null)
                },
                phone = ActionExecutor { ActionResult(true, "Opened WhatsApp.") },
                confirm = confirm,
                words = words,
            )
        },
        texts = texts,
        notify = { notified += it },
        bringToFront = { broughtToFront += it },
        setStopHandler = { stopHandler = it },
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun TestScope.conversation(message: String, engine: ScriptedChatEngine = ScriptedChatEngine(listOf("Chat reply."))): Pair<Long, ConversationViewModel> {
        val id = repository.createConversation("Task", persistent = true)
        repository.addMessage(id, Role.User, message, MessageState.Complete)
        val vm = ConversationViewModel(
            conversationId = id,
            repository = repository,
            engine = engine,
            agent = NoCommandAgent,
            aiStatus = MutableStateFlow(LocalAiStatus.Ready("Qwen3.5 2B")),
            cleanupScope = backgroundScope,
            recognizer = FakeSpeechRecognizer(),
            speech = FakeSpeechOutput(),
            speakReplies = { false },
            voiceAvailable = MutableStateFlow(false),
            taskControl = control,
            recordActivity = { logged += it },
            clock = { 1_000L },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()
        return id to vm
    }

    @Test
    fun `a task waits for Start, then reports each step and the result`() = runTest(dispatcher) {
        decisions += TaskDecision.Act(ScreenAction.Tap(1))
        decisions += TaskDecision.Done("Searched WhatsApp")
        val (id, vm) = conversation("open whatsapp and search")

        assertEquals("open whatsapp and search", vm.uiState.value.pendingTask)
        assertTrue(performed.isEmpty())

        vm.startTask()
        advanceUntilIdle()

        val reply = repository.messagesOf(id).last()
        assertEquals("✓ Tapped Search.\nDone: Searched WhatsApp", reply.text)
        assertEquals(MessageState.Complete, reply.state)
        assertEquals(listOf("Tapped Search.", "Done: Searched WhatsApp"), notified)
        assertEquals(ActivityEntry(timestampMillis = 1_000L, kind = ActivityKind.Task, title = "open whatsapp and search", detail = reply.text, succeeded = true), logged.single())
        assertNull(stopHandler)
    }

    @Test
    fun `a sensitive step pauses the task and brings MINDROID back to ask`() = runTest(dispatcher) {
        decisions += TaskDecision.Act(ScreenAction.Tap(2))
        decisions += TaskDecision.Done("Sent")
        val (id, vm) = conversation("type hi and send it")
        vm.startTask()
        runCurrent()

        assertEquals("Tap Send?", vm.uiState.value.stepQuestion)
        assertEquals(listOf(id), broughtToFront)
        assertTrue(performed.isEmpty())

        vm.answerStep(true)
        advanceUntilIdle()

        assertEquals(listOf<ScreenAction>(ScreenAction.Tap(2)), performed)
        assertNull(vm.uiState.value.stepQuestion)
        assertTrue(repository.messagesOf(id).last().text.endsWith("Done: Sent"))
    }

    @Test
    fun `declining a sensitive step stops the task without doing it`() = runTest(dispatcher) {
        decisions += TaskDecision.Act(ScreenAction.Tap(2))
        val (id, vm) = conversation("type hi and send it")
        vm.startTask()
        runCurrent()
        vm.answerStep(false)
        advanceUntilIdle()

        assertTrue(performed.isEmpty())
        assertEquals("Stopped: Declined", repository.messagesOf(id).last().text)
        assertEquals(false, logged.single().succeeded)
    }

    @Test
    fun `Stop ends a running task and says so`() = runTest(dispatcher) {
        decisions += TaskDecision.Act(ScreenAction.Tap(2))
        val (id, vm) = conversation("type hi and send it")
        vm.startTask()
        runCurrent()
        // The accessibility button (or Stop in MINDROID) stops the task while it waits.
        assertEquals(true, stopHandler?.invoke())
        advanceUntilIdle()

        assertTrue(performed.isEmpty())
        assertEquals("Stopped: UserStopped", repository.messagesOf(id).last().text)
        assertEquals(MessageState.Complete, repository.messagesOf(id).last().state)
    }

    @Test
    fun `declining to start leaves the phone alone`() = runTest(dispatcher) {
        val (id, vm) = conversation("open whatsapp and search")
        vm.cancelTask()
        advanceUntilIdle()

        assertEquals("Not started.", repository.messagesOf(id).last().text)
        assertNull(vm.uiState.value.pendingTask)
        assertTrue(performed.isEmpty())
    }

    @Test
    fun `without screen control a chained request is answered instead`() = runTest(dispatcher) {
        available = false
        val (id, vm) = conversation("open whatsapp and search")

        assertNull(vm.uiState.value.pendingTask)
        assertEquals("Chat reply.", repository.messagesOf(id).last().text)
    }
}
