package ai.mindroid.app.feature.home

import ai.mindroid.app.R
import ai.mindroid.core.ai.LocalAiStatus
import ai.mindroid.designsystem.component.StatusTone
import ai.mindroid.designsystem.orb.OrbState
import ai.mindroid.designsystem.theme.MindroidColors
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource

/** Short label for the status pill in the top bar. */
@Composable
internal fun aiStatusShort(status: LocalAiStatus): String = when (status) {
    LocalAiStatus.NoModelInstalled -> stringResource(R.string.ai_status_no_model)
    is LocalAiStatus.Loading -> stringResource(R.string.ai_status_loading, status.modelName)
    is LocalAiStatus.Ready -> stringResource(R.string.ai_status_ready, status.modelName)
    is LocalAiStatus.Failed -> stringResource(R.string.ai_status_failed)
}

/** Full sentence for places with room to explain. */
@Composable
internal fun aiStatusLong(status: LocalAiStatus): String = when (status) {
    LocalAiStatus.NoModelInstalled -> stringResource(R.string.ai_status_no_model_long)
    else -> aiStatusShort(status)
}

internal fun LocalAiStatus.tone(): StatusTone = when (this) {
    LocalAiStatus.NoModelInstalled -> StatusTone.Attention
    is LocalAiStatus.Loading -> StatusTone.Neutral
    is LocalAiStatus.Ready -> StatusTone.Positive
    is LocalAiStatus.Failed -> StatusTone.Critical
}

@StringRes
internal fun OrbState.labelRes(): Int = when (this) {
    OrbState.Idle -> R.string.state_idle
    OrbState.Listening -> R.string.state_listening
    OrbState.Thinking -> R.string.state_thinking
    OrbState.Observing -> R.string.state_observing
    OrbState.Executing -> R.string.state_executing
    OrbState.Completed -> R.string.state_completed
    OrbState.Error -> R.string.state_error
}

/** Titanium at rest, arctic cyan while the assistant is working. */
internal fun OrbState.accent(colors: MindroidColors): Color = when (this) {
    OrbState.Idle -> colors.titanium
    OrbState.Listening, OrbState.Thinking, OrbState.Observing, OrbState.Executing -> colors.accent
    OrbState.Completed -> colors.success
    OrbState.Error -> colors.warning
}

@StringRes
internal fun Daypart.greetingRes(): Int = when (this) {
    Daypart.Morning -> R.string.greeting_morning
    Daypart.Afternoon -> R.string.greeting_afternoon
    Daypart.Evening -> R.string.greeting_evening
    Daypart.Night -> R.string.greeting_night
}
