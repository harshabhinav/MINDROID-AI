package ai.mindroid.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.app.screen.PendingScreenAction
import ai.mindroid.app.feature.conversation.ScreenSummary
import ai.mindroid.app.overlay.FloatingPanel
import ai.mindroid.app.feature.activity.ActivityScreen
import ai.mindroid.app.feature.activity.ActivityUiState
import ai.mindroid.core.activity.ActivityEntry
import ai.mindroid.core.activity.ActivityKind
import ai.mindroid.app.feature.conversation.ConversationScreen
import ai.mindroid.app.feature.conversation.ConversationUiState
import ai.mindroid.app.feature.history.HistoryScreen
import ai.mindroid.app.feature.home.Daypart
import ai.mindroid.app.feature.home.HomeNotice
import ai.mindroid.app.feature.home.HomeScreen
import ai.mindroid.app.feature.home.HomeUiState
import ai.mindroid.app.feature.home.SuggestionCatalog
import ai.mindroid.app.feature.models.ModelsScreen
import ai.mindroid.app.feature.models.ModelsUiState
import ai.mindroid.app.feature.models.SpeedTestState
import ai.mindroid.llm.SpeedTestResult
import ai.mindroid.app.feature.models.AssetState
import ai.mindroid.app.feature.models.LanguageModelItem
import ai.mindroid.app.feature.models.VoiceModelItem
import ai.mindroid.app.feature.privacy.PrivacyScreen
import ai.mindroid.app.feature.privacy.PrivacySnapshot
import ai.mindroid.app.feature.settings.SettingsScreen
import ai.mindroid.app.navigation.TopLevelDestination
import ai.mindroid.app.system.PermissionReport
import ai.mindroid.app.system.PermissionState
import ai.mindroid.core.ai.ChatFailure
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.conversation.ChatMessage
import ai.mindroid.core.conversation.Conversation
import ai.mindroid.core.conversation.ConversationStats
import ai.mindroid.core.conversation.MessageState
import ai.mindroid.core.conversation.Role
import ai.mindroid.core.ai.ModelCatalog
import ai.mindroid.core.device.DeviceProfile
import ai.mindroid.core.device.DeviceTier
import ai.mindroid.core.models.SpeechModels
import ai.mindroid.core.settings.UserSettings
import ai.mindroid.designsystem.component.AmbientBackground
import ai.mindroid.designsystem.component.FloatingNavigationBar
import ai.mindroid.designsystem.component.NavigationItem
import ai.mindroid.designsystem.orb.OrbState
import ai.mindroid.designsystem.theme.MindroidTheme
import ai.mindroid.models.DownloadFailure
import ai.mindroid.models.DownloadPhase
import ai.mindroid.models.DownloadState
import ai.mindroid.storage.StorageUsage
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.time.LocalDate

// Design-time previews only. Sample values below never reach the running app.

private const val GIB = 1024L * 1024L * 1024L
private const val MB = 1024L * 1024L
private const val SAMPLE_TIME = 1_796_000_000_000L

@Composable
private fun AppFrame(tab: TopLevelDestination?, darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MindroidTheme(darkTheme = darkTheme) {
        Box(Modifier.fillMaxSize()) {
            AmbientBackground(intensity = { if (tab == TopLevelDestination.Home) 1f else 0.65f })
            content()
            if (tab != null) {
                BottomBarScrim(Modifier.align(Alignment.BottomCenter))
                FloatingNavigationBar(
                    items = TopLevelDestination.entries.map { NavigationItem(stringResource(it.label), it.icon) },
                    selectedIndex = tab.ordinal,
                    onSelect = {},
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }
}

private val sampleConversations = listOf(
    Conversation(1, "Open YouTube and search for C++ tutorials", SAMPLE_TIME, SAMPLE_TIME, "Open YouTube and search for C++ tutorials", 2),
    Conversation(2, "Find my latest downloaded document", SAMPLE_TIME, SAMPLE_TIME, "Find my latest downloaded document", 2),
)

private fun previewHomeState(
    notice: HomeNotice? = null,
    orbState: OrbState = OrbState.Idle,
    recent: List<Conversation> = emptyList(),
) = HomeUiState(
    daypart = Daypart.Evening,
    date = LocalDate.of(2026, 11, 30),
    aiStatus = LocalAiStatus.NoModelInstalled,
    voiceAvailable = false,
    orbState = orbState,
    suggestions = SuggestionCatalog.forDay(Daypart.Evening, 334),
    notice = notice,
    recentConversations = recent,
)

@Composable
private fun HomePreviewContent(state: HomeUiState, darkTheme: Boolean = true) {
    AppFrame(TopLevelDestination.Home, darkTheme) {
        HomeScreen(
            state = state,
            prompt = rememberTextFieldState(),
            onSubmit = {},
            onVoice = {},
            onSuggestion = {},
            onTemplate = {},
            onDismissNotice = {},
            onOpenModels = {},
            onOpenSettings = {},
            onOpenControls = {},
            onOpenConversation = {},
            onOpenHistory = {},
        )
    }
}

@Preview(name = "Home", widthDp = 393, heightDp = 873)
@Composable
private fun HomePreview() = HomePreviewContent(previewHomeState())

@Preview(name = "Home light", widthDp = 393, heightDp = 873)
@Composable
private fun HomeLightPreview() = HomePreviewContent(previewHomeState(), darkTheme = false)

@Preview(name = "Home full scroll", widthDp = 393, heightDp = 1700)
@Composable
private fun HomeFullPreview() = HomePreviewContent(
    previewHomeState(HomeNotice.VoiceRequired, OrbState.Error, sampleConversations),
)

@Preview(name = "Conversation", widthDp = 393, heightDp = 873)
@Composable
private fun ConversationPreview() = AppFrame(tab = null) {
    ConversationScreen(
        state = ConversationUiState(
            title = "Open YouTube and search for C++ tutorials",
            messages = listOf(
                ChatMessage(1, 1, Role.User, "Open YouTube and search for C++ tutorials", SAMPLE_TIME, MessageState.Complete),
                ChatMessage(2, 1, Role.Assistant, "", SAMPLE_TIME, MessageState.Failed, ChatFailure.NoModelInstalled),
            ),
        ),
        prompt = rememberTextFieldState(),
        onBack = {},
        onSend = {},
        onStop = {},
        onRegenerate = {},
        onDelete = {},
        onOpenModels = {},
    )
}

@Preview(name = "History", widthDp = 393, heightDp = 873)
@Composable
private fun HistoryPreview() = AppFrame(tab = null) {
    HistoryScreen(sampleConversations, onBack = {}, onOpenConversation = {}, onDelete = {}, onDeleteAll = {})
}

@Preview(name = "Models", widthDp = 393, heightDp = 2700)
@Composable
private fun ModelsPreview() = AppFrame(TopLevelDestination.Models) {
    ModelsScreen(
        ModelsUiState(
            device = DeviceProfile(
                manufacturer = "Xiaomi",
                model = "Redmi Note 13 5G",
                socModel = "MT6833",
                androidRelease = "15",
                sdkInt = 35,
                totalRamBytes = 7_600_000_000L,
                availableRamBytes = 3 * GIB,
                isLowRamDevice = false,
                cpuCores = 8,
                supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
                freeStorageBytes = 182 * GIB,
                totalStorageBytes = 238 * GIB,
            ),
            aiStatus = LocalAiStatus.Ready("Qwen3.5 0.8B"),
            speedTest = SpeedTestState.Done(
                SpeedTestResult("Qwen3.5 0.8B", 312, 96.4, 64, 14.8, 4, 4096, 1_210_000_000L, 33.5f, 0),
            ),
            languageModels = ModelCatalog.models.map { spec ->
                val asset = spec.languageAsset
                val fit = ModelCatalog.fit(spec, DeviceTier.Performance)
                LanguageModelItem(
                    spec = spec,
                    fit = fit,
                    visionState = if (spec.id == "qwen3.5-0.8b") AssetState(false, null, false) else null,
                    state = asset?.let {
                        when (spec.id) {
                            "qwen3.5-0.8b" -> AssetState(installed = true, download = null, active = true)
                            "qwen3.5-2b" -> AssetState(false, DownloadState.Running(DownloadPhase.Downloading, 412_000_000L, it.sizeBytes), false)
                            else -> AssetState(false, null, false)
                        }
                    },
                )
            },
            voiceModels = listOf(
                VoiceModelItem(SpeechModels.EnglishUs, AssetState(installed = true, download = null, active = true)),
                VoiceModelItem(SpeechModels.EnglishIndia, AssetState(false, DownloadState.Failed(DownloadFailure.Network), false)),
                VoiceModelItem(SpeechModels.Hindi, AssetState(false, null, false)),
            ),
        ),
    )
}

@Preview(name = "Activity", widthDp = 393, heightDp = 1200)
@Composable
private fun ActivityPreview() = AppFrame(TopLevelDestination.Activity) {
    val now = System.currentTimeMillis()
    ActivityScreen(
        ActivityUiState(
            entries = listOf(
                ActivityEntry(
                    3, now - 120_000, ActivityKind.Task, "open YouTube and search lofi music",
                    "✓ Opened YouTube.\n✓ Tapped “Search”. The screen changed.\n✓ Typed “lofi music” into “Search YouTube”.\nDone: Searched YouTube for lofi music",
                    true,
                ),
                ActivityEntry(2, now - 3_600_000, ActivityKind.ScreenAction, "tap subscribe", "Tapped “Subscribe”. The screen changed.", true),
                ActivityEntry(
                    1, now - 7_200_000, ActivityKind.Task, "message Rahul and send hi",
                    "✓ Opened WhatsApp.\nStopped before a step that needed your OK: Tap “Send” in WhatsApp?",
                    false,
                ),
            ),
        ),
    )
}

@Preview(name = "Floating panel", widthDp = 393, heightDp = 700)
@Composable
private fun FloatingPanelPreview() = MindroidTheme(darkTheme = true) {
    // A stand-in for the app underneath the overlay.
    Box(Modifier.fillMaxSize().background(Color(0xFFE9EDF1))) {
        Box(Modifier.padding(top = 40.dp)) {
            FloatingPanel(
                assistant = null,
                viewModel = null,
                state = ConversationUiState(
                    title = "About YouTube",
                    messages = listOf(
                        ChatMessage(1, 1, Role.User, "What's on my screen?", SAMPLE_TIME, MessageState.Complete),
                        ChatMessage(2, 1, Role.Assistant, "A lofi music video is playing. Below it are Like, Share and Subscribe buttons and a list of related videos.", SAMPLE_TIME, MessageState.Complete),
                        ChatMessage(3, 1, Role.User, "tap subscribe", SAMPLE_TIME, MessageState.Complete),
                    ),
                    screen = ScreenSummary("YouTube", hasImage = true, imageUnavailable = null),
                    pendingAction = PendingScreenAction(ScreenAction.Tap(12), "Subscribe", "YouTube"),
                ),
                orbState = OrbState.Idle,
                reading = false,
                problem = null,
            )
        }
    }
}

@Preview(name = "Settings", widthDp = 393, heightDp = 1500)
@Composable
private fun SettingsPreview() = AppFrame(TopLevelDestination.Settings) {
    SettingsScreen(
        settings = UserSettings(),
        aiStatus = LocalAiStatus.NoModelInstalled,
        versionName = "0.7.0-phase7",
        requestsInternet = true,
        debuggable = true,
        onThemeChange = {},
        onReducedMotionChange = {},
        onSaveHistoryChange = {},
        onOpenPrivacy = {},
        onOpenModels = {},
        onOpenOrbLab = {},
        voiceModelName = SpeechModels.EnglishUs.name,
    )
}

@Preview(name = "Privacy", widthDp = 393, heightDp = 1500)
@Composable
private fun PrivacyPreview() = AppFrame(tab = null) {
    PrivacyScreen(
        snapshot = PrivacySnapshot(
            requestsInternet = false,
            networkBytes = 0L,
            usage = StorageUsage(conversationsBytes = 48 * 1024L, modelsBytes = 0L, cacheBytes = 3 * MB, totalBytes = 9 * MB),
            stats = ConversationStats(conversations = 2, messages = 4),
            permissions = PermissionReport(
                microphone = PermissionState.NotRequested,
                screenControl = PermissionState.NotRequested,
                overlay = PermissionState.NotRequested,
                internet = PermissionState.NotRequested,
            ),
        ),
        aiStatus = LocalAiStatus.NoModelInstalled,
        saveHistory = true,
        onBack = {},
        onSaveHistoryChange = {},
        onDeleteConversations = {},
        onClearAll = {},
    )
}
