package ai.mindroid.app

import ai.mindroid.app.ui.MindroidRoot
import ai.mindroid.core.settings.MotionPreference
import ai.mindroid.core.settings.ThemeMode
import ai.mindroid.core.settings.UserSettings
import ai.mindroid.designsystem.motion.rememberSystemReducedMotion
import ai.mindroid.designsystem.theme.MindroidTheme
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as MindroidApplication).container
        val settingsFlow = (application as MindroidApplication).container.storage.settings.settings
        setContent {
            val settings by settingsFlow.collectAsStateWithLifecycle(initialValue = UserSettings())
            val dark = when (settings.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Dark -> true
                ThemeMode.Light -> false
            }
            // System bar icons follow the app theme, not the system theme.
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            val reducedMotion = rememberSystemReducedMotion() || settings.motion == MotionPreference.Reduced
            MindroidTheme(darkTheme = dark, reducedMotion = reducedMotion) {
                // Only MINDROID itself can ask for a conversation to open (see AppContainer.openConversation).
                val conversation by container.conversationToOpen.collectAsStateWithLifecycle()
                MindroidRoot(openConversation = conversation, onConversationOpened = container::conversationOpened)
            }
        }
    }

}
