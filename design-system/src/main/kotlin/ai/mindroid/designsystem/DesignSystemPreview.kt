package ai.mindroid.designsystem

import ai.mindroid.designsystem.component.AmbientBackground
import ai.mindroid.designsystem.component.FloatingNavigationBar
import ai.mindroid.designsystem.component.GhostButton
import ai.mindroid.designsystem.component.GlassPanel
import ai.mindroid.designsystem.component.MindroidLogoMark
import ai.mindroid.designsystem.component.MindroidWordmark
import ai.mindroid.designsystem.component.NavigationItem
import ai.mindroid.designsystem.component.PrimaryButton
import ai.mindroid.designsystem.component.PromptField
import ai.mindroid.designsystem.component.StatusPill
import ai.mindroid.designsystem.component.StatusTone
import ai.mindroid.designsystem.component.SuggestionChip
import ai.mindroid.designsystem.component.glassSurface
import ai.mindroid.designsystem.component.rememberGlassFill
import ai.mindroid.designsystem.component.rememberGlassStroke
import ai.mindroid.designsystem.icon.MindroidIcons
import ai.mindroid.designsystem.theme.MindroidPalette
import ai.mindroid.designsystem.theme.MindroidTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/** Visual inventory of the design system, for review in previews. */
@Composable
private fun DesignSystemSheet(darkTheme: Boolean) {
    MindroidTheme(darkTheme = darkTheme) {
        val colors = MindroidTheme.colors
        val type = MindroidTheme.typography
        Box {
            AmbientBackground(Modifier.matchParentSize())
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MindroidLogoMark(Modifier.size(34.dp))
                    Spacer(Modifier.size(10.dp))
                    MindroidWordmark()
                }
                Text("Your Android.\nYour Intelligence.", style = type.display, color = colors.textPrimary)
                Text("How can I help you?", style = type.headline, color = colors.textPrimary)
                Text("Section title", style = type.title, color = colors.textPrimary)
                Text(
                    "Body copy in Manrope stays quiet and readable, even at small sizes on dark glass.",
                    style = type.body,
                    color = colors.textSecondary,
                )
                Text("OVERLINE LABEL", style = type.overline, color = colors.titanium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        MindroidPalette.ObsidianBlack, MindroidPalette.DeepGraphite, MindroidPalette.ElevatedGraphite,
                        MindroidPalette.TitaniumSilver, MindroidPalette.PlatinumWhite, MindroidPalette.ArcticCyan,
                        MindroidPalette.MutedSteel,
                    ).forEach {
                        Box(
                            Modifier
                                .size(30.dp)
                                .background(it, CircleShape)
                                .glassSurface(CircleShape, rememberGlassFill(), rememberGlassStroke()),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("No local model", StatusTone.Attention)
                    StatusPill("Ready", StatusTone.Positive)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SuggestionChip("Open YouTube", onClick = {})
                    SuggestionChip("What's on my screen?", onClick = {})
                }
                PromptField(
                    state = rememberTextFieldState(),
                    onSubmit = {},
                    onMicClick = {},
                    placeholder = "Ask MINDROID anything…",
                    micContentDescription = "Speak",
                    sendContentDescription = "Send",
                )
                GlassPanel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(MindroidIcons.Shield, contentDescription = null, tint = colors.titanium)
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Glass panel", style = type.subtitle, color = colors.textPrimary)
                            Text("Lit top edge, translucent fill.", style = type.bodySmall, color = colors.textSecondary)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PrimaryButton("View models", onClick = {}, leadingIcon = MindroidIcons.Models)
                    GhostButton("Dismiss", onClick = {})
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    listOf(
                        MindroidIcons.Home, MindroidIcons.Activity, MindroidIcons.Models, MindroidIcons.Settings,
                        MindroidIcons.Mic, MindroidIcons.OpenApp, MindroidIcons.ScanScreen, MindroidIcons.Search,
                        MindroidIcons.Bolt, MindroidIcons.Sparkle,
                    ).forEach { Icon(it, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(22.dp)) }
                }
                FloatingNavigationBar(
                    items = listOf(
                        NavigationItem("Home", MindroidIcons.Home),
                        NavigationItem("Activity", MindroidIcons.Activity),
                        NavigationItem("Models", MindroidIcons.Models),
                        NavigationItem("Settings", MindroidIcons.Settings),
                    ),
                    selectedIndex = 0,
                    onSelect = {},
                )
            }
        }
    }
}

@Preview(name = "Design system dark", widthDp = 393, heightDp = 1080)
@Composable
private fun DesignSystemDarkPreview() = DesignSystemSheet(darkTheme = true)

@Preview(name = "Design system light", widthDp = 393, heightDp = 1080)
@Composable
private fun DesignSystemLightPreview() = DesignSystemSheet(darkTheme = false)
