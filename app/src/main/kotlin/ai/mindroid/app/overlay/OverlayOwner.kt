package ai.mindroid.app.overlay

import android.view.View
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * What an Activity normally gives Compose (lifecycle, saved state, view models), for a window
 * that lives outside any Activity: the floating orb.
 */
internal class OverlayOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore = ViewModelStore()
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    fun attach(view: View) {
        savedState.performRestore(null)
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

/** Keeps the orb on screen and settles it against the nearer side, like a chat bubble. */
object OrbPlacement {
    /** Keeps the orb's top-left corner inside the screen. */
    fun clamp(x: Int, y: Int, size: Int, screenWidth: Int, screenHeight: Int): Pair<Int, Int> =
        x.coerceIn(0, (screenWidth - size).coerceAtLeast(0)) to y.coerceIn(0, (screenHeight - size).coerceAtLeast(0))

    /** Moves the orb to the nearer left or right edge, [margin] away from it, keeping its height. */
    fun snap(x: Int, y: Int, size: Int, screenWidth: Int, screenHeight: Int, margin: Int): Pair<Int, Int> {
        val (clampedX, clampedY) = clamp(x, y, size, screenWidth, screenHeight)
        val toRight = clampedX + size / 2 > screenWidth / 2
        val snappedX = if (toRight) screenWidth - size - margin else margin
        return snappedX.coerceAtLeast(0) to clampedY.coerceIn(margin, (screenHeight - size - margin).coerceAtLeast(margin))
    }
}
