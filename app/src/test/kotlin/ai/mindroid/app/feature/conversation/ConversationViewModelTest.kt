package ai.mindroid.app.feature.conversation

import ai.mindroid.app.testing.FakeConversationRepository
import ai.mindroid.app.testing.FakeSpeechOutput
import ai.mindroid.app.testing.FakeSpeechRecognizer
import ai.mindroid.app.testing.ScriptedChatEngine
import ai.mindroid.core.ai.AgentReply
import ai.mindroid.core.ai.ChatEngine
import ai.mindroid.core.ai.CommandAgent
import ai.mindroid.core.ai.NoCommandAgent
import ai.mindroid.core.ai.ChatFailure
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.ai.NoModelChatEngine
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.voice.VoiceEvent
import ai.mindroid.core.voice.VoiceFailure
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
import kotlin.reflect.KClass

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeConversationRepository()
    private val recognizer = FakeSpeechRecognizer()
    private val speech = FakeSpeechOutput()
    private var speakReplies = false
    private var agent: CommandAgent = NoCommandAgent

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun conversationWith(message: String?, persistent: Boolean = true): Long {
        val id = repository.createConversation("Test", persistent)
        if (message != null) repository.addMessage(id, Role.User, message, MessageState.Complete)
        return id
    }

    private fun viewModel(id: Long, engine: ChatEngine, cleanup: CoroutineScope) = ConversationViewModel(
        conversationId = id,
        repository = repository,
        engine = engine,
        agent = agent,
        aiStatus = MutableStateFlow(LocalAiStatus.NoModelInstalled),
        cleanupScope = cleanup,
        recognizer = recognizer,
        speech = speech,
        speakReplies = { speakReplies },
        voiceAvailable = MutableStateFlow(true),
    )

    private fun TestScope.observe(viewModel: ConversationViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun `an unanswered message is answered honestly when no model is installed`() = runTest(dispatcher) {
        val id = conversationWith("Open YouTube")
        viewModel(id, NoModelChatEngine(), backgroundScope)
        advanceUntilIdle()

        val reply = repository.messagesOf(id).last()
        assertEquals(Role.Assistant, reply.role)
        assertEquals(MessageState.Failed, reply.state)
        assertEquals(ChatFailure.NoModelInstalled, reply.failure)
        assertEquals("", reply.text)
    }

    @Test
    fun `streamed tokens become one complete reply`() = runTest(dispatcher) {
        val id = conversationWith("Hi")
        val engine = ScriptedChatEngine(listOf("Hel", "lo", " the", "re", "!"))
        viewModel(id, engine, backgroundScope)
        advanceUntilIdle()

        val reply = repository.messagesOf(id).last()
        assertEquals("Hello there!", reply.text)
        assertEquals(MessageState.Complete, reply.state)
        // The model saw only the user's message, not the empty placeholder reply.
        assertEquals(listOf("Hi"), engine.lastHistory.map { it.text })
    }

    @Test
    fun `stopping keeps what had arrived`() = runTest(dispatcher) {
        val id = conversationWith("Count")
        val vm = viewModel(id, ScriptedChatEngine(List(10) { "$it " }, delayMillis = 100), backgroundScope)
        runCurrent()
        advanceTimeBy(250)
        vm.stop()
        advanceUntilIdle()

        val reply = repository.messagesOf(id).last()
        assertEquals(MessageState.Stopped, reply.state)
        assertEquals("0 1 ", reply.text)
    }

    @Test
    fun `sending adds the message, clears the prompt and replies`() = runTest(dispatcher) {
        val id = conversationWith(message = null)
        val vm = viewModel(id, ScriptedChatEngine(listOf("Sure.")), backgroundScope)
        advanceUntilIdle()
        vm.prompt.setTextAndPlaceCursorAtEnd("  Open Chrome  ")
        vm.send()
        advanceUntilIdle()

        val messages = repository.messagesOf(id)
        assertEquals(listOf("Open Chrome", "Sure."), messages.map { it.text })
        assertEquals("", vm.prompt.text.toString())
    }

    @Test
    fun `regenerating replaces the reply instead of adding one`() = runTest(dispatcher) {
        val id = conversationWith("Hi")
        val vm = viewModel(id, NoModelChatEngine(), backgroundScope)
        advanceUntilIdle()
        val failed = repository.messagesOf(id).last()
        vm.regenerate(failed.id)
        advanceUntilIdle()

        val assistantReplies = repository.messagesOf(id).filter { it.role == Role.Assistant }
        assertEquals(1, assistantReplies.size)
        assertTrue(assistantReplies.single().id != failed.id)
    }

    @Test
    fun `a conversation kept while history is off is deleted when closed`() = runTest(dispatcher) {
        val id = conversationWith("Private question", persistent = false)
        closeAfterUse(id, this)
        assertTrue(repository.messagesOf(id).isEmpty())
        assertTrue(repository.conversationRows.value[id] == null)
    }

    @Test
    fun `a saved conversation survives being closed`() = runTest(dispatcher) {
        val id = conversationWith("Keep me", persistent = true)
        closeAfterUse(id, this)
        assertEquals(2, repository.messagesOf(id).size)
    }

    @Test
    fun `closing the conversation stops speaking`() = runTest(dispatcher) {
        val id = conversationWith("Hi")
        closeAfterUse(id, this)
        assertEquals(1, speech.stops)
    }

    @Test
    fun `dictation shows what is heard, then sends the final words`() = runTest(dispatcher) {
        val id = conversationWith(message = null)
        recognizer.events = listOf(VoiceEvent.Partial("open the"), VoiceEvent.Final("open the camera"))
        val vm = viewModel(id, ScriptedChatEngine(listOf("Okay.")), backgroundScope)
        observe(vm)
        advanceUntilIdle()

        vm.toggleListening()
        runCurrent()
        assertEquals("", vm.uiState.value.transcript)
        advanceTimeBy(15)
        assertEquals("open the", vm.uiState.value.transcript)
        advanceUntilIdle()

        assertNull(vm.uiState.value.transcript)
        assertEquals(listOf("open the camera", "Okay."), repository.messagesOf(id).map { it.text })
    }

    @Test
    fun `a voice failure is reported until the user tries again`() = runTest(dispatcher) {
        val id = conversationWith(message = null)
        recognizer.events = listOf(VoiceEvent.Failed(VoiceFailure.MicrophoneUnavailable))
        val vm = viewModel(id, ScriptedChatEngine(listOf("unused")), backgroundScope)
        observe(vm)
        vm.toggleListening()
        advanceUntilIdle()
        assertEquals(VoiceFailure.MicrophoneUnavailable, vm.uiState.value.voiceProblem)
        assertNull(vm.uiState.value.transcript)

        vm.toggleListening()
        runCurrent()
        assertNull(vm.uiState.value.voiceProblem)
        assertEquals(2, recognizer.listens)
    }

    @Test
    fun `finished replies are spoken only when the setting is on`() = runTest(dispatcher) {
        val quiet = conversationWith("Hi")
        viewModel(quiet, ScriptedChatEngine(listOf("Hello")), backgroundScope)
        advanceUntilIdle()
        assertTrue(speech.spoken.isEmpty())

        speakReplies = true
        val spoken = conversationWith("Hi again")
        viewModel(spoken, ScriptedChatEngine(listOf("Hel", "lo ", "again")), backgroundScope)
        advanceUntilIdle()
        assertEquals(listOf("Hello again"), speech.spoken)
    }

    @Test
    fun `a phone command is carried out instead of answered`() = runTest(dispatcher) {
        agent = object : CommandAgent {
            override suspend fun handle(request: String) = AgentReply("Flashlight on.", succeeded = true)
        }
        speakReplies = true
        val engine = ScriptedChatEngine(listOf("should not stream"))
        val id = conversationWith("turn on the torch")
        viewModel(id, engine, backgroundScope)
        advanceUntilIdle()

        assertEquals(listOf("turn on the torch", "Flashlight on."), repository.messagesOf(id).map { it.text })
        assertEquals(MessageState.Complete, repository.messagesOf(id).last().state)
        assertTrue(engine.lastHistory.isEmpty())
        assertEquals(listOf("Flashlight on."), speech.spoken)
    }

    @Test
    fun `requests the agent declines are answered by the model`() = runTest(dispatcher) {
        var asked: String? = null
        agent = object : CommandAgent {
            override suspend fun handle(request: String): AgentReply? {
                asked = request
                return null
            }
        }
        val id = conversationWith("What is a torch?")
        viewModel(id, ScriptedChatEngine(listOf("A portable light.")), backgroundScope)
        advanceUntilIdle()

        assertEquals("What is a torch?", asked)
        assertEquals("A portable light.", repository.messagesOf(id).last().text)
    }

    @Test
    fun `failed replies are never spoken`() = runTest(dispatcher) {
        speakReplies = true
        val id = conversationWith("Hi")
        viewModel(id, NoModelChatEngine(), backgroundScope)
        advanceUntilIdle()
        assertTrue(speech.spoken.isEmpty())
    }

    /**
     * Creates the ViewModel through a real ViewModelStore, uses it, then clears the store.
     * Cleanup runs in the test's own scope: work in backgroundScope is ignored by advanceUntilIdle.
     */
    private fun closeAfterUse(id: Long, scope: TestScope) {
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: KClass<T>, extras: CreationExtras): T =
                viewModel(id, NoModelChatEngine(), scope) as T
        }
        ViewModelProvider.create(store, factory)[ConversationViewModel::class]
        scope.advanceUntilIdle()
        store.clear()
        scope.advanceUntilIdle()
    }
}
