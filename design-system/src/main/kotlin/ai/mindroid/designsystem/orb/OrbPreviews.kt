package ai.mindroid.designsystem.orb

import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@Composable
private fun OrbPreviewFrame(
    state: OrbState,
    renderer: OrbRenderer = OrbRenderer.Auto,
    audio: Float = 0f,
    progress: Float? = null,
) {
    MindroidTheme {
        Box(
            modifier = Modifier.size(280.dp).background(MindroidTheme.colors.background),
            contentAlignment = Alignment.Center,
        ) {
            AiOrb(
                state = state,
                modifier = Modifier.size(280.dp),
                audioLevel = { audio },
                progress = { progress },
                renderer = renderer,
            )
        }
    }
}

@Preview(name = "Orb 1 Idle")
@Composable
private fun OrbIdlePreview() = OrbPreviewFrame(OrbState.Idle)

@Preview(name = "Orb 2 Listening")
@Composable
private fun OrbListeningPreview() = OrbPreviewFrame(OrbState.Listening, audio = 0.75f)

@Preview(name = "Orb 3 Thinking")
@Composable
private fun OrbThinkingPreview() = OrbPreviewFrame(OrbState.Thinking)

@Preview(name = "Orb 4 Observing")
@Composable
private fun OrbObservingPreview() = OrbPreviewFrame(OrbState.Observing)

@Preview(name = "Orb 5 Executing")
@Composable
private fun OrbExecutingPreview() = OrbPreviewFrame(OrbState.Executing, progress = 0.62f)

@Preview(name = "Orb 6 Completed")
@Composable
private fun OrbCompletedPreview() = OrbPreviewFrame(OrbState.Completed)

@Preview(name = "Orb 7 Error")
@Composable
private fun OrbErrorPreview() = OrbPreviewFrame(OrbState.Error)

@Preview(name = "Orb 8 Idle Canvas fallback")
@Composable
private fun OrbFallbackPreview() = OrbPreviewFrame(OrbState.Idle, renderer = OrbRenderer.Canvas)

@Preview(name = "Orb 9 Thinking Canvas fallback")
@Composable
private fun OrbFallbackThinkingPreview() = OrbPreviewFrame(OrbState.Thinking, renderer = OrbRenderer.Canvas)
