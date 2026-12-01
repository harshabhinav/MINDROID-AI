package ai.mindroid.app.feature.models

import ai.mindroid.app.R
import ai.mindroid.core.models.ModelAsset
import ai.mindroid.designsystem.component.GhostButton
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.PrimaryButton
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.theme.MindroidTheme
import ai.mindroid.models.DownloadFailure
import ai.mindroid.models.DownloadPhase
import ai.mindroid.models.DownloadState
import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** What the user can do with a downloadable model. */
data class AssetActions(
    val onDownload: (ModelAsset) -> Unit = {},
    val onCancel: (ModelAsset) -> Unit = {},
    val onDelete: (ModelAsset) -> Unit = {},
    val onUse: (ModelAsset) -> Unit = {},
)

/** One offline speech model: what it is, its download state and what can be done with it. */
@Composable
fun VoiceModelCard(item: VoiceModelItem, actions: AssetActions) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    val context = LocalContext.current
    val asset = item.asset
    GlassPanel(modifier = Modifier.fillMaxWidth().animateContentSize(), contentPadding = PaddingValues(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(MindroidIcons.Waveform, contentDescription = null, tint = colors.titanium, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = asset.name, style = typography.subtitle, color = colors.textPrimary)
                    Text(
                        text = stringResource(
                            R.string.voice_model_meta,
                            Formatter.formatShortFileSize(context, asset.sizeBytes),
                            asset.license,
                        ),
                        style = typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
                AssetStatusBadge(item.state)
            }
            AssetControls(asset, item.state, actions, downloadLabel = stringResource(R.string.voice_model_download))
        }
    }
}

/** "In use" or "Installed", or nothing. */
@Composable
fun AssetStatusBadge(state: AssetState) {
    when {
        state.active -> Badge(stringResource(R.string.voice_model_in_use), highlighted = true)
        state.installed -> Badge(stringResource(R.string.voice_model_installed), highlighted = false)
    }
}

/**
 * Progress or failure, then the actions that make sense now: cancel while downloading, use and
 * delete once installed, otherwise download (or try again). [blockedReason] replaces the download
 * button when this phone cannot run the model.
 */
@Composable
fun AssetControls(
    asset: ModelAsset,
    state: AssetState,
    actions: AssetActions,
    downloadLabel: String,
    blockedReason: String? = null,
) {
    val colors = MindroidTheme.colors
    val download = state.download
    if (download is DownloadState.Running) {
        Spacer(Modifier.height(14.dp))
        DownloadProgress(download)
    }
    if (download is DownloadState.Failed) {
        Spacer(Modifier.height(10.dp))
        Text(text = stringResource(download.reason.messageRes()), style = MindroidTheme.typography.bodySmall, color = colors.warning)
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        when {
            download is DownloadState.Running -> GhostButton(stringResource(R.string.action_cancel), { actions.onCancel(asset) })
            state.installed -> {
                if (!state.active) {
                    PrimaryButton(stringResource(R.string.voice_model_use), { actions.onUse(asset) }, compact = true)
                    Spacer(Modifier.width(4.dp))
                }
                GhostButton(stringResource(R.string.action_delete), { actions.onDelete(asset) })
            }
            blockedReason != null -> Text(text = blockedReason, style = MindroidTheme.typography.bodySmall, color = colors.textTertiary)
            else -> PrimaryButton(
                text = if (download is DownloadState.Failed) stringResource(R.string.action_try_again) else downloadLabel,
                onClick = { actions.onDownload(asset) },
                leadingIcon = MindroidIcons.Download,
                compact = true,
            )
        }
    }
}

@Composable
private fun DownloadProgress(state: DownloadState.Running) {
    val colors = MindroidTheme.colors
    val context = LocalContext.current
    val fraction = if (state.totalBytes > 0) state.downloadedBytes.toFloat() / state.totalBytes else 0f
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "downloadProgress")
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.glassFillStrong)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
        ) {
            Box(
                Modifier
                    .fillMaxWidth(shown)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(colors.accent),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = when (state.phase) {
                DownloadPhase.Downloading -> stringResource(
                    R.string.voice_model_downloading,
                    Formatter.formatShortFileSize(context, state.downloadedBytes),
                    Formatter.formatShortFileSize(context, state.totalBytes),
                )
                DownloadPhase.Verifying -> stringResource(R.string.voice_model_verifying)
                DownloadPhase.Installing -> stringResource(R.string.voice_model_installing)
            },
            style = MindroidTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
fun Badge(text: String, highlighted: Boolean) {
    val colors = MindroidTheme.colors
    Text(
        text = text,
        style = MindroidTheme.typography.labelSmall,
        color = if (highlighted) colors.accent else colors.textSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) colors.accent.copy(alpha = 0.14f) else colors.glassFillStrong)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

private fun DownloadFailure.messageRes(): Int = when (this) {
    DownloadFailure.Network -> R.string.download_failed_network
    DownloadFailure.Checksum -> R.string.download_failed_checksum
    DownloadFailure.Storage -> R.string.download_failed_storage
}
