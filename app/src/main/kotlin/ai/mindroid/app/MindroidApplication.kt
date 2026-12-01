package ai.mindroid.app

import android.app.Application
import ai.mindroid.accessibility.ScreenAssist
import ai.mindroid.app.overlay.FloatingAssistant
import ai.mindroid.app.diagnostics.ProblemReports
import kotlinx.coroutines.launch

class MindroidApplication : Application() {

    lateinit var container: AppContainer
        private set

    /** Why MINDROID last stopped unexpectedly; kept on the phone for the user to copy. */
    lateinit var problemReports: ProblemReports
        private set

    /** The orb over other apps, shown while the user has it on and screen reading is running. */
    lateinit var floatingAssistant: FloatingAssistant
        private set

    override fun onCreate() {
        super.onCreate()
        // First, so that a crash anywhere after this is recorded.
        val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "unknown"
        problemReports = ProblemReports(this, version).also { it.install() }
        container = AppContainer(this)
        // Conversations held while history was off must not survive a restart.
        container.applicationScope.launch { container.storage.conversations.purgeTemporary() }
        floatingAssistant = FloatingAssistant(this).also { it.start() }
        // The accessibility button captures the screen; open a conversation about it.
        ScreenAssist.listener = ScreenAssist.Listener { screen ->
            container.applicationScope.launch {
                val title = screen.appName?.let { getString(R.string.screen_title_app, it) } ?: getString(R.string.screen_title)
                val id = container.startScreenConversation(screen, getString(R.string.screen_question), title)
                container.openConversation(id)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Give the model's memory back when Android asks and nothing is generating.
        container.languageEngine.onTrimMemory(level)
    }
}
