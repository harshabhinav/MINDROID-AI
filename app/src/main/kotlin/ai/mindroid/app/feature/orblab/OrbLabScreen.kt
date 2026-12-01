package ai.mindroid.app.feature.orblab

import ai.mindroid.app.R
import ai.mindroid.designsystem.component.GlassIconButton
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.StatusPill
import ai.mindroid.designsystem.component.StatusTone
import ai.mindroid.designsystem.component.glassSurface
import ai.mindroid.designsystem.component.pressScale
import ai.mindroid.designsystem.component.rememberGlassFill
import ai.mindroid.designsystem.component.rememberGlassStroke
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.motion.LocalMotionClock
import ai.mindroid.designsystem.motion.LocalReducedMotion
import ai.mindroid.designsystem.orb.AiOrb
import ai.mindroid.designsystem.orb.OrbRenderer
import ai.mindroid.designsystem.orb.OrbState
import ai.mindroid.designsystem.orb.isOrbShaderSupported
import ai.mindroid.designsystem.theme.MindroidSpacing
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Developer tool, reachable only in debuggable builds: shows every orb state on demand.
 * Input level and progress are lab controls, clearly labelled, not simulated AI activity.
 */
@Composable
fun OrbLabScreen(onBack: () -> Unit) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    var orbState by rememberSaveable { mutableStateOf(OrbState.Idle) }
    var inputLevel by rememberSaveable { mutableFloatStateOf(0.6f) }
    var progress by rememberSaveable { mutableFloatStateOf(0.45f) }
    var indeterminate by rememberSaveable { mutableStateOf(false) }
    var forceCanvas by rememberSaveable { mutableStateOf(false) }
    var previewReducedMotion by rememberSaveable { mutableStateOf(false) }

    // Frame rate of the shared motion clock, sampled once per second.
    val clock = LocalMotionClock.current
    var clockFps by remember { mutableIntStateOf(0) }
    LaunchedEffect(clock) {
        var last = clock.publishedFrames
        while (true) {
            delay(1_000)
            val now = clock.publishedFrames
            clockFps = (now - last).toInt()
            last = now
        }
    }

    val usingShader = isOrbShaderSupported() && !forceCanvas

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(bottom = MindroidSpacing.xl),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                icon = MindroidIcons.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onBack,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.orb_lab_title),
                style = typography.title,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            StatusPill(text = stringResource(R.string.orb_lab_clock_fps, clockFps), tone = StatusTone.Neutral)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(330.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalReducedMotion provides (previewReducedMotion || LocalReducedMotion.current)) {
                AiOrb(
                    state = orbState,
                    modifier = Modifier.size(330.dp),
                    audioLevel = { inputLevel },
                    progress = { if (indeterminate) null else progress },
                    renderer = if (forceCanvas) OrbRenderer.Canvas else OrbRenderer.Auto,
                    onTap = {},
                    onLongPress = {},
                )
            }
        }
        Text(
            text = stringResource(if (usingShader) R.string.orb_lab_renderer_shader else R.string.orb_lab_renderer_canvas),
            style = typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )

        Spacer(Modifier.height(MindroidSpacing.lg))
        GlassPanel(
            modifier = Modifier
                .padding(horizontal = MindroidSpacing.screen)
                .fillMaxWidth(),
            contentPadding = PaddingValues(MindroidSpacing.md),
        ) {
            Column {
                Text(stringResource(R.string.orb_lab_state).uppercase(), style = typography.overline, color = colors.titanium)
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OrbState.entries.forEach { state ->
                        StateChip(label = state.name, selected = state == orbState, onClick = { orbState = state })
                    }
                }
                Spacer(Modifier.height(18.dp))
                LabSlider(stringResource(R.string.orb_lab_input_level), inputLevel) { inputLevel = it }
                LabSlider(stringResource(R.string.orb_lab_progress), progress, enabled = !indeterminate) { progress = it }
                LabSwitch(stringResource(R.string.orb_lab_indeterminate), indeterminate) { indeterminate = it }
                if (isOrbShaderSupported()) {
                    LabSwitch(stringResource(R.string.orb_lab_force_canvas), forceCanvas) { forceCanvas = it }
                }
                LabSwitch(stringResource(R.string.orb_lab_reduced_motion), previewReducedMotion) { previewReducedMotion = it }
            }
        }
    }
}

@Composable
private fun StateChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MindroidTheme.colors
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val base = Modifier
        .pressScale(interaction)
        .then(
            if (selected) {
                Modifier.clip(shape).background(colors.accent.copy(alpha = 0.18f))
            } else {
                Modifier.glassSurface(shape, rememberGlassFill(), rememberGlassStroke()).clip(shape)
            },
        )
    Text(
        text = label,
        style = MindroidTheme.typography.label,
        color = if (selected) colors.textPrimary else colors.textSecondary,
        modifier = base
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = colors.titanium),
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun LabSlider(label: String, value: Float, enabled: Boolean = true, onChange: (Float) -> Unit) {
    val colors = MindroidTheme.colors
    val sliderState = rememberSliderState(value = value)
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(text = label, style = MindroidTheme.typography.bodySmall, color = colors.textSecondary)
        Slider(
            state = sliderState,
            onValueChange = { newValue ->
                sliderState.value = newValue
                onChange(newValue)
            },
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = colors.platinum,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.glassFillStrong,
            ),
        )
    }
}

@Composable
private fun LabSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MindroidTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MindroidTheme.typography.body,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textTertiary,
                uncheckedTrackColor = colors.glassFill,
                uncheckedBorderColor = colors.glassStroke,
            ),
        )
    }
}
