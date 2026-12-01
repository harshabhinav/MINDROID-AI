package ai.mindroid.app.feature.conversation

import ai.mindroid.app.screen.PendingScreenAction
import ai.mindroid.app.screen.ScreenActionTexts
import ai.mindroid.app.screen.ScreenControl
import ai.mindroid.app.testing.FakeConversationRepository
import ai.mindroid.app.testing.FakeSpeechOutput
import ai.mindroid.app.testing.FakeSpeechRecognizer
import ai.mindroid.app.testing.ScriptedChatEngine
import ai.mindroid.core.ai.ElementUse
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.ai.NoCommandAgent
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.ai.ScreenElement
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
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenActionsTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeConversationRepository()
    private val engine = ScriptedChatEngine(listOf("It is a video page."))

    private val youtube = ScreenContext(
        appName = "YouTube",
        outline = "- #12 [button] \"Subscribe\"",
        image = null,
        capturedAtMillis = 0,
        packageName = "com.google.android.youtube",
        snapshotId = 1,
        elements = listOf(ScreenElement(12, "Subscribe", setOf(ElementUse.Tap))),
    )
    private val afterTap = youtube.copy(outline = "- #3 [button] \"Subscribed\"", snapshotId = 2)

    private var allowed = true
    private var planned: ScreenAction? = ScreenAction.Tap(12)
    private var plans = 0
    private val performed = mutableListOf<ScreenAction>()
    private val notified = mutableListOf<String>()
    private val remembered = mutableListOf<ScreenContext>()

    private val texts = object : ScreenActionTexts {
        override fun disabled() = "disabled"
        override fun cancelled() = "cancelled"
        override fun result(pending: PendingScreenAction, result: ScreenActionResult) =
            "result:${pending.label}:${(result as? ScreenActionResult.Done)?.changed}"
    }

    private val control = ScreenControl(
        plan = { _, _ ->
            plans++
            planned
        },
        actor = { _, action ->
            performed += action
            ScreenActionResult.Done(changed = true, after = afterTap)
        },
        allowed = { allowed },
        looksLikeAction = { it.startsWith("tap") },
        texts = texts,
        notify = { notified += it },
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun TestScope.screenConversation(message: String): Pair<Long, ConversationViewModel> {
        val id = repository.createConversation("About YouTube", persistent = true)
        repository.addMessage(id, Role.User, message, MessageState.Complete)
        val vm = ConversationViewModel(
            conversationId = id,
            repository = repository,
            engine = engine,
            agent = NoCommandAgent,
            aiStatus = MutableStateFlow(LocalAiStatus.Ready("Qwen3.5 0.8B")),
            cleanupScope = backgroundScope,
            recognizer = FakeSpeechRecognizer(),
            speech = FakeSpeechOutput(),
            speakReplies = { false },
            voiceAvailable = MutableStateFlow(false),
            screen = youtube,
            rememberScreen = { remembered += it },
            screenControl = control,
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()
        return id to vm
    }

    @Test
    fun `nothing happens on screen until the user confirms`() = runTest(dispatcher) {
        val (id, vm) = screenConversation("tap subscribe")

        assertEquals(PendingScreenAction(ScreenAction.Tap(12), "Subscribe", "YouTube", "tap subscribe"), vm.uiState.value.pendingAction)
        assertTrue(performed.isEmpty())
        assertEquals(1, repository.messagesOf(id).size)

        vm.confirmScreenAction()
        advanceUntilIdle()

        assertEquals(listOf<ScreenAction>(ScreenAction.Tap(12)), performed)
        assertEquals("result:Subscribe:true", repository.messagesOf(id).last().text)
        assertEquals(listOf("result:Subscribe:true"), notified)
        assertNull(vm.uiState.value.pendingAction)
        // Later questions see the screen as it is now.
        assertEquals(listOf(afterTap), remembered)
    }

    @Test
    fun `cancelling records that nothing was done`() = runTest(dispatcher) {
        val (id, vm) = screenConversation("tap subscribe")
        vm.cancelScreenAction()
        advanceUntilIdle()

        assertTrue(performed.isEmpty())
        assertEquals("cancelled", repository.messagesOf(id).last().text)
        assertNull(vm.uiState.value.pendingAction)
    }

    @Test
    fun `with acting switched off the user is told how to allow it`() = runTest(dispatcher) {
        allowed = false
        val (id, vm) = screenConversation("tap subscribe")

        assertEquals("disabled", repository.messagesOf(id).last().text)
        assertNull(vm.uiState.value.pendingAction)
        assertEquals(0, plans)
    }

    @Test
    fun `questions about the screen are answered with the screen attached`() = runTest(dispatcher) {
        val (id, _) = screenConversation("what is this page?")

        assertEquals(0, plans)
        assertEquals(youtube, engine.lastScreen)
        assertEquals("It is a video page.", repository.messagesOf(id).last().text)
    }

    @Test
    fun `when the planner finds no action the message is answered instead`() = runTest(dispatcher) {
        planned = null
        val (id, vm) = screenConversation("tap into your knowledge: what is this?")

        assertEquals(1, plans)
        assertNull(vm.uiState.value.pendingAction)
        assertEquals("It is a video page.", repository.messagesOf(id).last().text)
    }
}
