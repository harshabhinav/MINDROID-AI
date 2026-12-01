package ai.mindroid.designsystem.component

import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.motion.MindroidMotion
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The command bar: free text, a microphone and a send action that appears once there is
 * something to send. Focus lights the edge arctic cyan and raises a faint halo.
 *
 * Text lives in [state] (owned by the screen's state holder) so templates and clearing can be
 * applied from outside without fighting the IME.
 */
@Composable
fun PromptField(
    state: TextFieldState,
    onSubmit: () -> Unit,
    onMicClick: () -> Unit,
    placeholder: String,
    micContentDescription: String,
    sendContentDescription: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    showMic: Boolean = true,
) {
    val colors = MindroidTheme.colors
    val typography = MindroidTheme.typography
    var focused by remember { mutableStateOf(false) }
    val focus by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = MindroidMotion.gentle(),
        label = "promptFocus",
    )
    val canSend = state.text.isNotBlank()
    val shape = RoundedCornerShape(29.dp)
    val focusedStroke = remember(colors) {
        Brush.horizontalGradient(listOf(colors.accent, colors.titanium.copy(alpha = 0.55f), colors.accent.copy(alpha = 0.6f)))
    }
    val idleStroke = rememberGlassStroke()
    val textStyle = typography.body.copy(fontSize = 16.sp, color = colors.textPrimary)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .drawBehind {
                if (focus > 0.01f) {
                    val halo = 7.dp.toPx() * focus
                    drawRoundRect(
                        color = colors.accent.copy(alpha = 0.12f * focus),
                        topLeft = Offset(-halo, -halo),
                        size = Size(size.width + halo * 2, size.height + halo * 2),
                        cornerRadius = CornerRadius(29.dp.toPx() + halo),
                    )
                }
            }
            .glassSurface(
                shape = shape,
                fill = rememberGlassFill(strong = true),
                stroke = if (focused) focusedStroke else idleStroke,
                strokeWidth = if (focused) 1.4.dp else 1.dp,
            )
            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(MindroidIcons.Sparkle, contentDescription = null, tint = colors.accent, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).padding(vertical = 9.dp)) {
            if (state.text.isEmpty()) {
                Text(text = placeholder, style = textStyle, color = colors.textTertiary, maxLines = 1)
            }
            BasicTextField(
                state = state,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused },
                textStyle = textStyle,
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send,
                ),
                onKeyboardAction = { if (state.text.isNotBlank()) onSubmit() },
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
            )
        }
        Spacer(Modifier.width(8.dp))
        if (showMic) {
            GlassIconButton(
                icon = MindroidIcons.Mic,
                contentDescription = micContentDescription,
                onClick = onMicClick,
                tint = colors.titanium,
            )
        }
        AnimatedVisibility(
            visible = canSend,
            enter = fadeIn() + scaleIn(initialScale = 0.5f) + expandHorizontally(),
            exit = fadeOut() + scaleOut(targetScale = 0.5f) + shrinkHorizontally(),
        ) {
            Row {
                Spacer(Modifier.width(6.dp))
                AccentIconButton(
                    icon = MindroidIcons.Send,
                    contentDescription = sendContentDescription,
                    onClick = onSubmit,
                )
            }
        }
    }
}
