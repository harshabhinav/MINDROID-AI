package ai.mindroid.app.screen

import ai.mindroid.core.ai.ScreenContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Screens the user asked about, by conversation. Memory only: a screen is forgotten when its
 * conversation closes or the app stops, and it is never written to the database.
 */
class ScreenContexts {
    private val screens = ConcurrentHashMap<Long, ScreenContext>()

    operator fun get(conversationId: Long): ScreenContext? = screens[conversationId]

    operator fun set(conversationId: Long, screen: ScreenContext) {
        screens[conversationId] = screen
    }

    fun forget(conversationId: Long) {
        screens.remove(conversationId)
    }
}
