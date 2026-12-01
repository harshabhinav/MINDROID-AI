package ai.mindroid.app.feature.models

import ai.mindroid.app.MindroidApplication
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.core.ai.ModelCatalog
import ai.mindroid.core.ai.ModelFit
import ai.mindroid.core.ai.ModelSpec
import ai.mindroid.core.device.DeviceProfile
import ai.mindroid.core.device.DeviceProfiler
import ai.mindroid.core.models.AssetKind
import ai.mindroid.core.models.ModelAsset
import ai.mindroid.core.models.SpeechModels
import ai.mindroid.core.settings.SettingsRepository
import ai.mindroid.models.DownloadState
import ai.mindroid.models.ModelManager
import ai.mindroid.llm.SpeedTestResult
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a downloadable asset stands on this phone. */
data class AssetState(
    val installed: Boolean,
    val download: DownloadState?,
    /** The asset currently in use for its purpose. */
    val active: Boolean,
)

data class VoiceModelItem(val asset: ModelAsset, val state: AssetState)

data class LanguageModelItem(
    val spec: ModelSpec,
    /** Null until the device is profiled. */
    val fit: ModelFit?,
    /** Null when no verified download source exists yet. */
    val state: AssetState?,
    /** The optional vision projector; null when the model has none to download. */
    val visionState: AssetState? = null,
)

/** The on-phone speed test of the active model. */
sealed interface SpeedTestState {
    data object NotRun : SpeedTestState
    data object Running : SpeedTestState
    data class Done(val result: SpeedTestResult) : SpeedTestState
    data object Failed : SpeedTestState
}

data class ModelsUiState(
    /** Null while the device is being profiled. */
    val device: DeviceProfile?,
    val aiStatus: LocalAiStatus,
    val languageModels: List<LanguageModelItem> = emptyList(),
    val voiceModels: List<VoiceModelItem> = emptyList(),
    val speedTest: SpeedTestState = SpeedTestState.NotRun,
)

class ModelsViewModel(
    profiler: DeviceProfiler,
    aiStatus: StateFlow<LocalAiStatus>,
    private val modelManager: ModelManager,
    activeVoiceModel: StateFlow<ModelAsset?>,
    activeLanguageModel: StateFlow<ModelSpec?>,
    private val settings: SettingsRepository,
    private val measureSpeed: suspend () -> SpeedTestResult = { error("No engine") },
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val device = MutableStateFlow<DeviceProfile?>(null)
    private val speedTest = MutableStateFlow<SpeedTestState>(SpeedTestState.NotRun)

    private val active = combine(activeVoiceModel, activeLanguageModel) { voice, language ->
        setOfNotNull(voice?.id, language?.languageAsset?.id)
    }

    val uiState: StateFlow<ModelsUiState> =
        combine(combine(device, speedTest, ::Pair), aiStatus, modelManager.installed, modelManager.downloads, active) { (profile, test), status, installed, downloads, activeIds ->
            fun stateOf(asset: ModelAsset) = AssetState(asset.id in installed, downloads[asset.id], asset.id in activeIds)
            ModelsUiState(
                device = profile,
                aiStatus = status,
                languageModels = ModelCatalog.models.map { spec ->
                    LanguageModelItem(
                        spec = spec,
                        fit = profile?.let { ModelCatalog.fit(spec, it.tier) },
                        state = spec.languageAsset?.let(::stateOf),
                        // A projector has no separate selection: installed means in use with its model.
                        visionState = spec.visionAsset?.let { stateOf(it).let { state -> state.copy(active = state.installed) } },
                    )
                },
                voiceModels = SpeechModels.all.map { VoiceModelItem(it, stateOf(it)) },
                speedTest = test,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ModelsUiState(null, aiStatus.value))

    init {
        viewModelScope.launch {
            device.value = withContext(ioDispatcher) { profiler.profile() }
        }
    }

    fun runSpeedTest() {
        if (speedTest.value == SpeedTestState.Running) return
        speedTest.value = SpeedTestState.Running
        viewModelScope.launch {
            speedTest.value = try {
                SpeedTestState.Done(measureSpeed())
            } catch (cancelled: CancellationException) {
                speedTest.value = SpeedTestState.NotRun
                throw cancelled
            } catch (error: Exception) {
                SpeedTestState.Failed
            }
        }
    }

    fun download(asset: ModelAsset) = modelManager.download(asset)

    fun cancel(asset: ModelAsset) = modelManager.cancel(asset)

    /** Deleting a language model also removes its vision projector, which is useless without it. */
    fun delete(asset: ModelAsset) {
        viewModelScope.launch {
            modelManager.delete(asset)
            ModelCatalog.byLanguageAssetId(asset.id)?.visionAsset?.let { modelManager.delete(it) }
        }
    }

    fun use(asset: ModelAsset) {
        viewModelScope.launch {
            if (asset.kind == AssetKind.Language) settings.setLanguageModel(asset.id) else settings.setVoiceModel(asset.id)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as MindroidApplication).container
                ModelsViewModel(
                    profiler = container.deviceProfiler,
                    aiStatus = container.localAiStatus,
                    modelManager = container.modelManager,
                    activeVoiceModel = container.activeVoiceModel,
                    activeLanguageModel = container.activeLanguageModel,
                    settings = container.storage.settings,
                    measureSpeed = container.languageEngine::speedTest,
                )
            }
        }
    }
}
