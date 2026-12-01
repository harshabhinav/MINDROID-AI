package ai.mindroid.app

import ai.mindroid.app.system.AppFacts
import ai.mindroid.agent.AndroidActionExecutor
import ai.mindroid.accessibility.ScreenAssist
import ai.mindroid.agent.CommandGate
import ai.mindroid.agent.ScreenActionPlanner
import ai.mindroid.agent.ScreenPlan
import ai.mindroid.agent.TaskPlanner
import ai.mindroid.agent.TaskRunner
import ai.mindroid.app.screen.AndroidTaskTexts
import ai.mindroid.app.screen.TaskControl
import ai.mindroid.core.activity.ActivityEntry
import ai.mindroid.core.ai.ScreenReader
import android.content.Intent
import ai.mindroid.app.screen.AndroidScreenActionTexts
import ai.mindroid.app.screen.ScreenControl
import ai.mindroid.core.ai.ScreenActor
import ai.mindroid.agent.ConstrainedCompletion
import ai.mindroid.agent.PhoneCommandAgent
import ai.mindroid.agent.Planner
import ai.mindroid.core.ai.ChatEngine
import ai.mindroid.core.ai.CommandAgent
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.app.screen.ScreenContexts
import ai.mindroid.core.ai.ModelCatalog
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.ai.ModelSpec
import ai.mindroid.core.device.DeviceProfiler
import ai.mindroid.core.models.ModelAsset
import ai.mindroid.core.models.SpeechModels
import ai.mindroid.core.settings.UserSettings
import ai.mindroid.core.voice.SpeechOutput
import ai.mindroid.core.voice.SpeechRecognizer
import ai.mindroid.llm.LanguageModelFile
import ai.mindroid.llm.LocalLanguageEngine
import ai.mindroid.models.ModelManager
import ai.mindroid.storage.LocalStorage
import ai.mindroid.voice.AndroidSpeechOutput
import ai.mindroid.voice.VoskSpeechRecognizer
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Application-scoped dependencies, wired by hand.
 *
 * Manual wiring keeps the build free of annotation-processed DI and makes every dependency
 * explicit. Services added in later phases (accessibility, overlay) reach it through
 * [MindroidApplication.container]. If the graph outgrows this file, Hilt is the planned step up.
 */
class AppContainer(context: Context) {

    /** Outlives screens; used for work that must finish after a screen closes. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val appContext = context.applicationContext
    private val mainThread = Handler(Looper.getMainLooper())
    private val phoneActions = AndroidActionExecutor(context)
    private val actionTexts = AndroidScreenActionTexts(context)
    private val taskTexts = AndroidTaskTexts(context, actionTexts)

    val deviceProfiler = DeviceProfiler(context)

    val storage = LocalStorage(context)

    val facts = AppFacts(context)

    val settingsState: StateFlow<UserSettings> =
        storage.settings.settings.stateIn(applicationScope, SharingStarted.Eagerly, UserSettings())

    /** Downloads and installs speech and language models. */
    val modelManager = ModelManager(storage.modelsDirectory, applicationScope)

    /** The speech model in use: the preferred one if installed, otherwise the first installed. */
    val activeVoiceModel: StateFlow<ModelAsset?> =
        combine(settingsState, modelManager.installed) { settings, installed ->
            SpeechModels.byId(settings.voiceModelId)?.takeIf { it.id in installed }
                ?: SpeechModels.all.firstOrNull { it.id in installed }
        }.stateIn(applicationScope, SharingStarted.Eagerly, null)

    val voiceAvailable: StateFlow<Boolean> =
        activeVoiceModel.map { it != null }.stateIn(applicationScope, SharingStarted.Eagerly, false)

    val speechRecognizer: SpeechRecognizer =
        VoskSpeechRecognizer(context) { activeVoiceModel.value?.let(modelManager::directoryOf) }

    val speechOutput: SpeechOutput = AndroidSpeechOutput(context)

    /** The language model in use: the preferred one if installed, otherwise the smallest installed. */
    val activeLanguageModel: StateFlow<ModelSpec?> =
        combine(settingsState, modelManager.installed) { settings, installed ->
            val candidates = ModelCatalog.downloadable.filter { it.languageAsset!!.id in installed }
            candidates.firstOrNull { it.languageAsset!!.id == settings.languageModelId } ?: candidates.firstOrNull()
        }.stateIn(applicationScope, SharingStarted.Eagerly, null)

    /** llama.cpp running the active model on this phone's CPU. */
    val languageEngine = LocalLanguageEngine(
        context = context,
        scope = applicationScope,
        // Re-evaluated when anything is installed, so a newly downloaded vision projector is picked up.
        activeModel = combine(activeLanguageModel, modelManager.installed) { spec, _ ->
            spec?.languageAsset?.let { asset ->
                modelManager.directoryOf(asset)?.let { dir ->
                    LanguageModelFile(
                        id = asset.id,
                        name = spec.name,
                        file = File(dir, asset.fileName),
                        visionFile = spec.visionAsset?.let { vision -> modelManager.directoryOf(vision)?.let { File(it, vision.fileName) } },
                    )
                }
            }
        }.stateIn(applicationScope, SharingStarted.Eagerly, null),
    )

    /** Live: no model, loading, ready or failed. */
    val localAiStatus: StateFlow<LocalAiStatus> = languageEngine.status

    val chatEngine: ChatEngine = languageEngine

    /** Screens the user asked about, held in memory by conversation. */
    val screenContexts = ScreenContexts()

    private val openRequest = MutableStateFlow<Long?>(null)

    /**
     * A conversation MINDROID itself wants shown (from the accessibility button, a paused task or
     * the floating panel). Passed inside the process rather than as an intent extra, so other apps
     * cannot launch MINDROID into a conversation.
     */
    val conversationToOpen: StateFlow<Long?> = openRequest.asStateFlow()

    fun openConversation(conversationId: Long) {
        openRequest.value = conversationId
        appContext.startActivity(
            Intent(appContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }

    fun conversationOpened() {
        openRequest.value = null
    }

    /**
     * Starts a conversation about a captured screen and asks the first question. Returns the
     * conversation to open.
     */
    suspend fun startScreenConversation(screen: ScreenContext, question: String, title: String): Long {
        val conversations = storage.conversations
        val id = conversations.createConversation(title, persistent = settingsState.value.saveHistory)
        screenContexts[id] = screen
        conversations.addMessage(id, Role.User, question, MessageState.Complete)
        return id
    }

    /**
     * Acting on the screen in screen conversations: one planned step at a time, only with
     * "Act on screen" switched on and after the user confirms. The outcome is also shown as a
     * toast, because the user is looking at the other app when it happens.
     */
    val screenControl = ScreenControl(
        plan = { request, screen ->
            (ScreenActionPlanner(ConstrainedCompletion(languageEngine::complete)).plan(request, screen) as? ScreenPlan.Act)?.action
        },
        actor = ScreenActor(ScreenAssist::perform),
        allowed = { settingsState.value.actOnScreen },
        looksLikeAction = CommandGate::looksLikeScreenAction,
        texts = actionTexts,
        notify = ::toast,
    )

    /**
     * Multi-step tasks: agreed once by the user, then planned one step at a time on the live
     * screen, with sensitive steps confirmed in MINDROID and hard limits in [TaskRunner].
     */
    val taskControl = TaskControl(
        looksLikeTask = CommandGate::looksLikeTask,
        available = { settingsState.value.actOnScreen && ScreenAssist.enabled.value },
        newRunner = { confirm ->
            TaskRunner(
                decide = { goal, screen, done -> TaskPlanner(ConstrainedCompletion(languageEngine::complete)).next(goal, screen, done) },
                reader = ScreenReader(ScreenAssist::read),
                actor = ScreenActor(ScreenAssist::perform),
                phone = phoneActions,
                confirm = confirm,
                words = taskTexts,
            )
        },
        texts = taskTexts,
        notify = ::toast,
        bringToFront = ::openConversation,
        setStopHandler = { ScreenAssist.buttonOverride = it },
    )

    /** Adds to the activity log, only while the user keeps conversation history. */
    suspend fun recordActivity(entry: ActivityEntry) {
        if (settingsState.value.saveHistory) storage.activity.add(entry)
    }

    private fun toast(text: String) {
        mainThread.post { Toast.makeText(appContext, text, Toast.LENGTH_LONG).show() }
    }

    /** Plans phone commands with the same model and runs them from the fixed action registry. */
    val commandAgent: CommandAgent = PhoneCommandAgent(
        planner = Planner(ConstrainedCompletion(languageEngine::complete)),
        executor = phoneActions,
        isAvailable = { activeLanguageModel.value != null },
    )
}
