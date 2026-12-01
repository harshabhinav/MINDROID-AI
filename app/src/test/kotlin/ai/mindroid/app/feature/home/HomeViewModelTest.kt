package ai.mindroid.app.feature.home

import ai.mindroid.app.testing.FakeConversationRepository
import ai.mindroid.app.testing.FakeSettingsRepository
import ai.mindroid.app.testing.FakeSpeechRecognizer
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.settings.UserSettings
import ai.mindroid.core.voice.VoiceEvent
import ai.mindroid.core.voice.VoiceFailure
import ai.mindroid.designsystem.orb.OrbState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val eveningClock = Clock.fixed(Instant.parse("2026-11-30T19:30:00Z"), ZoneOffset.UTC)
    private val conversations = FakeConversationRepository()
    private val recognizer = FakeSpeechRecognizer()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(voice: Boolean = false, settings: UserSettings = UserSettings()) = HomeViewModel(
        aiStatus = MutableStateFlow(LocalAiStatus.NoModelInstalled),
        voiceAvailable = MutableStateFlow(voice),
        conversations = conversations,
        settings = FakeSettingsRepository(settings),
        recognizer = recognizer,
        clock = eveningClock,
    )

    private fun TestScope.observe(viewModel: HomeViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun `initial state follows the clock and starts idle`() = runTest(dispatcher) {
        val state = viewModel().uiState.value
        assertEquals(Daypart.Evening, state.daypart)
        assertEquals(LocalDate.of(2026, 11, 30), state.date)
        assertEquals(OrbState.Idle, state.orbState)
        assertEquals(LocalAiStatus.NoModelInstalled, state.aiStatus)
        assertEquals(SuggestionCatalog.VISIBLE_COUNT, state.suggestions.size)
        assertNull(state.notice)
    }

    @Test
    fun `submitting starts a saved conversation and opens it`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.applySuggestion("  Open YouTube  ")
        vm.submit()
        val event = vm.events.first() as HomeEvent.OpenConversation
        advanceUntilIdle()

        val row = conversations.conversationRows.value.getValue(event.id)
        assertTrue(row.persistent)
        assertEquals("Open YouTube", row.title)
        assertEquals(listOf(Role.User to "Open YouTube"), conversations.messagesOf(event.id).map { it.role to it.text })
        assertEquals("", vm.prompt.text.toString())
    }

    @Test
    fun `with history off the conversation is temporary`() = runTest(dispatcher) {
        val vm = viewModel(settings = UserSettings(saveHistory = false))
        vm.applySuggestion("Something private")
        vm.submit()
        val event = vm.events.first() as HomeEvent.OpenConversation
        assertFalse(conversations.conversationRows.value.getValue(event.id).persistent)
    }

    @Test
    fun `blank prompts are ignored`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.applySuggestion("   ")
        vm.submit()
        advanceUntilIdle()
        assertTrue(conversations.conversationRows.value.isEmpty())
    }

    @Test
    fun `recent conversations appear on home`() = runTest(dispatcher) {
        val vm = viewModel()
        observe(vm)
        repeat(4) { conversations.createConversation("Chat $it", persistent = true) }
        runCurrent()
        assertEquals(3, vm.uiState.value.recentConversations.size)
    }

    @Test
    fun `voice without a speech model shows the voice notice and a gentle error pulse`() = runTest(dispatcher) {
        val vm = viewModel(voice = false)
        observe(vm)
        vm.requestVoice()
        runCurrent()
        assertEquals(HomeNotice.VoiceRequired, vm.uiState.value.notice)
        assertEquals(OrbState.Error, vm.uiState.value.orbState)

        advanceTimeBy(HomeViewModel.ERROR_FEEDBACK_MILLIS + 1)
        runCurrent()
        assertEquals(OrbState.Idle, vm.uiState.value.orbState)
    }

    @Test
    fun `voice request does nothing when voice is available`() = runTest(dispatcher) {
        val vm = viewModel(voice = true)
        observe(vm)
        vm.requestVoice()
        runCurrent()
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun `speaking on home listens, then opens a conversation with the words`() = runTest(dispatcher) {
        recognizer.events = listOf(VoiceEvent.Level(0.6f), VoiceEvent.Partial("what is"), VoiceEvent.Final("what is the time"))
        val vm = viewModel(voice = true)
        observe(vm)
        val opened = mutableListOf<HomeEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { opened += it } }

        vm.toggleListening()
        runCurrent()
        assertEquals(OrbState.Listening, vm.uiState.value.orbState)
        advanceTimeBy(15)
        assertEquals(0.6f, vm.voice.level.value)
        advanceTimeBy(10)
        assertEquals("what is", vm.uiState.value.transcript)
        advanceUntilIdle()

        assertEquals(0f, vm.voice.level.value)
        assertNull(vm.uiState.value.transcript)
        val event = opened.single() as HomeEvent.OpenConversation
        assertEquals("what is the time", conversations.messagesOf(event.id).single().text)
    }

    @Test
    fun `tapping again stops listening without sending anything`() = runTest(dispatcher) {
        recognizer.events = listOf(VoiceEvent.Partial("never"), VoiceEvent.Final("never sent"))
        val vm = viewModel(voice = true)
        observe(vm)
        vm.toggleListening()
        runCurrent()
        vm.toggleListening()
        advanceUntilIdle()

        assertFalse(vm.voice.isListening)
        assertNull(vm.uiState.value.transcript)
        assertTrue(conversations.conversationRows.value.isEmpty())
    }

    @Test
    fun `recognition failures become honest notices`() = runTest(dispatcher) {
        val vm = viewModel(voice = true)
        observe(vm)
        val expected = mapOf(
            VoiceFailure.PermissionDenied to HomeNotice.MicrophoneDenied,
            VoiceFailure.MicrophoneUnavailable to HomeNotice.MicrophoneUnavailable,
            VoiceFailure.ModelLoadFailed to HomeNotice.VoiceModelFailed,
            VoiceFailure.NoModel to HomeNotice.VoiceRequired,
        )
        expected.forEach { (failure, notice) ->
            recognizer.events = listOf(VoiceEvent.Failed(failure))
            vm.toggleListening()
            advanceUntilIdle()
            assertEquals(notice, vm.uiState.value.notice)
        }
    }

    @Test
    fun `hearing nothing quietly returns to idle`() = runTest(dispatcher) {
        recognizer.events = listOf(VoiceEvent.Failed(VoiceFailure.NothingHeard))
        val vm = viewModel(voice = true)
        observe(vm)
        vm.toggleListening()
        advanceUntilIdle()
        assertNull(vm.uiState.value.notice)
        assertEquals(OrbState.Idle, vm.uiState.value.orbState)
    }

    @Test
    fun `dismissing clears the notice`() = runTest(dispatcher) {
        val vm = viewModel()
        observe(vm)
        vm.requestVoice()
        runCurrent()
        vm.dismissNotice()
        runCurrent()
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun `templates replace the prompt but an empty template keeps it`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.applyTemplate("Find ")
        assertEquals("Find ", vm.prompt.text.toString())
        vm.applyTemplate("")
        assertEquals("Find ", vm.prompt.text.toString())
    }
}
