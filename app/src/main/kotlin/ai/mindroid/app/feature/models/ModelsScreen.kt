package ai.mindroid.app.feature.models

import ai.mindroid.app.R
import ai.mindroid.app.ui.SectionLabel
import ai.mindroid.app.ui.TabScreen
import ai.mindroid.core.ai.Capability
import ai.mindroid.core.ai.ModelFit
import ai.mindroid.core.device.DeviceProfile
import ai.mindroid.core.device.DeviceTier
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.designsystem.component.PrimaryButton
import ai.mindroid.core.models.ModelAsset
import android.text.format.Formatter
import androidx.compose.ui.platform.LocalContext
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.glassSurface
import ai.mindroid.designsystem.component.rememberGlassFill
import ai.mindroid.designsystem.component.rememberGlassStroke
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.motion.EntranceReveal
import ai.mindroid.designsystem.motion.ScrollReveal
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

private const val BYTES_PER_GB = 1024.0 * 1024.0 * 1024.0

@Composable
fun ModelsRoute(viewModel: ModelsViewModel = viewModel(factory = ModelsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ModelsScreen(
        state = state,
        actions = AssetActions(
            onDownload = viewModel::download,
            onCancel = viewModel::cancel,
            onDelete = viewModel::delete,
            onUse = viewModel::use,
        ),
        onRunSpeedTest = viewModel::runSpeedTest,
    )
}

@Composable
fun ModelsScreen(state: ModelsUiState, actions: AssetActions = AssetActions(), onRunSpeedTest: () -> Unit = {}) {
    TabScreen(
        title = stringResource(R.string.models_title),
        subtitle = stringResource(R.string.models_subtitle),
    ) {
        EntranceReveal(index = 2, modifier = Modifier.padding(horizontal = MindroidSpacing.screen)) {
            DeviceCard(state.device)
        }
        if (state.aiStatus is LocalAiStatus.Ready || state.speedTest !is SpeedTestState.NotRun) {
            Spacer(Modifier.height(12.dp))
            ScrollReveal(modifier = Modifier.padding(horizontal = MindroidSpacing.screen)) {
                SpeedTestCard(state.speedTest, onRunSpeedTest)
            }
        }
        Spacer(Modifier.height(28.dp))
        SectionLabel(stringResource(R.string.models_catalog))
        Column(
            modifier = Modifier.padding(horizontal = MindroidSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.languageModels.forEachIndexed { index, item ->
                ScrollReveal(delayMillis = index * 60) { ModelCard(item, actions) }
            }
            Text(
                text = stringResource(R.string.models_catalog_note),
                style = MindroidTheme.typography.bodySmall,
                color = MindroidTheme.colors.textTertiary,
            )
        }
        Spacer(Modifier.height(28.dp))
        SectionLabel(stringResource(R.string.models_voice))
        Column(
            modifier = Modifier.padding(horizontal = MindroidSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.voiceModels.forEachIndexed { index, item ->
                ScrollReveal(delayMillis = index * 60) {
                    VoiceModelCard(item, actions)
                }
            }
            Text(
                text = stringResource(R.string.models_voice_note),
                style = MindroidTheme.typography.bodySmall,
                color = MindroidTheme.colors.textTertiary,
            )
        }
    }
}

@Composable
private fun DeviceCard(device: DeviceProfile?) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        strong = true,
        contentPadding = PaddingValues(18.dp),
    ) {
        if (device == null) {
            Text(text = stringResource(R.string.models_reading_device), style = typography.body, color = colors.textSecondary)
            return@GlassPanel
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .glassSurface(CircleShape, rememberGlassFill(strong = true), rememberGlassStroke()),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(MindroidIcons.Phone, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.models_this_device).uppercase(),
                        style = typography.overline,
                        color = colors.titanium,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(text = "${device.manufacturer} ${device.model}", style = typography.title, color = colors.textPrimary)
                }
            }
            Spacer(Modifier.height(20.dp))
            Row {
                StatCell(
                    icon = MindroidIcons.Memory,
                    label = stringResource(R.string.models_memory),
                    value = gigabytes(device.totalRamBytes),
                    detail = stringResource(R.string.models_memory_available, gigabytes(device.availableRamBytes)),
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    icon = MindroidIcons.Storage,
                    label = stringResource(R.string.models_storage),
                    value = gigabytes(device.freeStorageBytes),
                    detail = stringResource(R.string.models_storage_total, gigabytes(device.totalStorageBytes)),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row {
                StatCell(
                    icon = MindroidIcons.Chip,
                    label = stringResource(R.string.models_processor),
                    value = device.socModel ?: pluralStringResource(R.plurals.models_cores, device.cpuCores, device.cpuCores),
                    detail = pluralStringResource(R.plurals.models_cores, device.cpuCores, device.cpuCores),
                    modifier = Modifier.weight(1f),
                )
                StatCell(
                    icon = MindroidIcons.Info,
                    label = stringResource(R.string.models_system),
                    value = stringResource(R.string.models_android, device.androidRelease),
                    detail = stringResource(R.string.models_api, device.sdkInt),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.glassStrokeSubtle),
            )
            Spacer(Modifier.height(18.dp))
            TierSummary(device.tier)
        }
    }
}

@Composable
private fun StatCell(icon: ImageVector, label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    Column(modifier.padding(end = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(text = label, style = typography.labelSmall, color = colors.textTertiary)
        }
        Spacer(Modifier.height(6.dp))
        Text(text = value, style = typography.subtitle, color = colors.textPrimary, maxLines = 1)
        Text(text = detail, style = typography.bodySmall, color = colors.textSecondary, maxLines = 1)
    }
}

@Composable
private fun TierSummary(tier: DeviceTier) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val badgeFill = remember(colors) {
        Brush.horizontalGradient(listOf(colors.accent.copy(alpha = 0.2f), colors.accent.copy(alpha = 0.08f)))
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.models_capability).uppercase(),
                style = typography.overline,
                color = colors.titanium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(tier.labelRes()),
                style = typography.label,
                color = colors.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(badgeFill)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(text = stringResource(tier.descriptionRes()), style = typography.bodySmall, color = colors.textSecondary)
    }
}

@Composable
private fun ModelCard(item: LanguageModelItem, actions: AssetActions) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val model = item.spec
    val fit = item.fit
    GlassPanel(modifier = Modifier.fillMaxWidth().animateContentSize(), contentPadding = PaddingValues(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(text = model.name, style = typography.title, color = colors.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.models_publisher_license, model.publisher, model.license),
                        style = typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (fit != null) FitBadge(fit)
                    item.state?.let { AssetStatusBadge(it) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                model.capabilities.forEach { capability ->
                    Text(
                        text = stringResource(capability.labelRes()),
                        style = typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colors.glassFillStrong)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(
                    if (model.approximateSize) R.string.models_size_approx else R.string.models_size,
                    gigabytes(model.languageBytes),
                    gigabytes(model.visionBytes),
                ),
                style = typography.bodySmall,
                color = colors.textSecondary,
            )
            val asset = model.languageAsset
            val state = item.state
            if (asset != null && state != null) {
                AssetControls(
                    asset = asset,
                    state = state,
                    actions = actions,
                    downloadLabel = stringResource(R.string.models_download_size, gigabytes(asset.sizeBytes)),
                    blockedReason = if (fit == ModelFit.TooLarge) stringResource(R.string.models_needs_more_memory) else null,
                )
                val vision = model.visionAsset
                val visionState = item.visionState
                if (state.installed && vision != null && visionState != null) VisionAddOn(vision, visionState, actions)
            } else {
                Spacer(Modifier.height(10.dp))
                Text(text = stringResource(R.string.models_not_available), style = typography.bodySmall, color = colors.textTertiary)
            }
        }
    }
}

/** Measures the active model on this phone, so speed, memory and heat can be compared. */
@Composable
private fun SpeedTestCard(state: SpeedTestState, onRun: () -> Unit) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val context = LocalContext.current
    GlassPanel(modifier = Modifier.fillMaxWidth().animateContentSize(), contentPadding = PaddingValues(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(MindroidIcons.Bolt, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = stringResource(R.string.speed_title), style = typography.subtitle, color = colors.textPrimary)
                    Text(text = stringResource(R.string.speed_body), style = typography.bodySmall, color = colors.textSecondary)
                }
            }
            if (state is SpeedTestState.Done) {
                val result = state.result
                Spacer(Modifier.height(14.dp))
                Row {
                    StatCell(MindroidIcons.Download, stringResource(R.string.speed_read), stringResource(R.string.speed_rate, result.readTokensPerSecond), pluralStringResource(R.plurals.speed_tokens, result.promptTokens, result.promptTokens), Modifier.weight(1f))
                    StatCell(MindroidIcons.Sparkle, stringResource(R.string.speed_write), stringResource(R.string.speed_rate, result.writeTokensPerSecond), pluralStringResource(R.plurals.speed_tokens, result.generatedTokens, result.generatedTokens), Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    StatCell(MindroidIcons.Memory, stringResource(R.string.speed_memory), Formatter.formatShortFileSize(context, result.memoryBytes), pluralStringResource(R.plurals.speed_threads, result.threads, result.threads, result.contextSize), Modifier.weight(1f))
                    StatCell(
                        MindroidIcons.Info,
                        stringResource(R.string.speed_heat),
                        stringResource(heatLabel(result.thermalStatus)),
                        result.batteryCelsius?.let { stringResource(R.string.speed_battery, it) } ?: "",
                        Modifier.weight(1f),
                    )
                }
            }
            if (state is SpeedTestState.Failed) {
                Spacer(Modifier.height(10.dp))
                Text(text = stringResource(R.string.speed_failed), style = typography.bodySmall, color = colors.warning)
            }
            Spacer(Modifier.height(12.dp))
            if (state is SpeedTestState.Running) {
                Text(text = stringResource(R.string.speed_running), style = typography.bodySmall, color = colors.textSecondary)
            } else {
                PrimaryButton(
                    text = stringResource(if (state is SpeedTestState.Done) R.string.speed_again else R.string.speed_run),
                    onClick = onRun,
                    leadingIcon = MindroidIcons.Bolt,
                    compact = true,
                )
            }
        }
    }
}

/** Android's thermal status in words. */
@StringRes
private fun heatLabel(status: Int?): Int = when (status) {
    null -> R.string.speed_heat_unknown
    0 -> R.string.speed_heat_normal
    1 -> R.string.speed_heat_light
    2 -> R.string.speed_heat_moderate
    else -> R.string.speed_heat_high
}

/** The optional vision projector, offered once its language model is installed. */
@Composable
private fun VisionAddOn(asset: ModelAsset, state: AssetState, actions: AssetActions) {
    val colors = MindroidTheme.colors
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.glassStrokeSubtle))
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(MindroidIcons.ScanScreen, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text = stringResource(R.string.models_vision_title), style = MindroidTheme.typography.subtitle, color = colors.textPrimary)
            Text(text = stringResource(R.string.models_vision_body), style = MindroidTheme.typography.bodySmall, color = colors.textSecondary)
        }
        AssetStatusBadge(state)
    }
    AssetControls(
        asset = asset,
        state = state,
        actions = actions,
        downloadLabel = stringResource(R.string.models_vision_download, megabytes(asset.sizeBytes)),
    )
}

@Composable
private fun megabytes(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
private fun FitBadge(fit: ModelFit) {
    val colors = MindroidTheme.colors
    val (label, text, fill) = when (fit) {
        ModelFit.Recommended -> Triple(R.string.models_fit_recommended, colors.accent, colors.accent.copy(alpha = 0.14f))
        ModelFit.Supported -> Triple(R.string.models_fit_supported, colors.textSecondary, colors.glassFillStrong)
        ModelFit.TooLarge -> Triple(R.string.models_fit_too_large, colors.textTertiary, colors.glassFill)
    }
    Text(
        text = stringResource(label),
        style = MindroidTheme.typography.labelSmall,
        color = text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(fill)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@StringRes
private fun Capability.labelRes(): Int = when (this) {
    Capability.Text -> R.string.capability_text
    Capability.Vision -> R.string.capability_vision
    Capability.Audio -> R.string.capability_audio
}

@Composable
private fun gigabytes(bytes: Long): String = stringResource(R.string.unit_gb, bytes / BYTES_PER_GB)

@StringRes
private fun DeviceTier.labelRes(): Int = when (this) {
    DeviceTier.Unsupported -> R.string.tier_unsupported
    DeviceTier.Lightweight -> R.string.tier_lightweight
    DeviceTier.Standard -> R.string.tier_standard
    DeviceTier.Performance -> R.string.tier_performance
    DeviceTier.Flagship -> R.string.tier_flagship
}

@StringRes
private fun DeviceTier.descriptionRes(): Int = when (this) {
    DeviceTier.Unsupported -> R.string.tier_unsupported_body
    DeviceTier.Lightweight -> R.string.tier_lightweight_body
    DeviceTier.Standard -> R.string.tier_standard_body
    DeviceTier.Performance -> R.string.tier_performance_body
    DeviceTier.Flagship -> R.string.tier_flagship_body
}
