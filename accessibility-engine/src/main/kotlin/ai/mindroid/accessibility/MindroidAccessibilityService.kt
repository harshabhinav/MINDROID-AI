package ai.mindroid.accessibility

import ai.mindroid.core.ai.ElementUse
import ai.mindroid.core.ai.ImageUnavailableReason
import ai.mindroid.core.ai.ScreenAction
import ai.mindroid.core.ai.ScreenActionResult
import ai.mindroid.core.ai.ScreenContext
import ai.mindroid.core.ai.ScreenElement
import ai.mindroid.core.ai.ScreenImage
import android.accessibilityservice.AccessibilityButtonController
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.TargetApi
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/** How the app learns about screen requests, and whether screen reading is switched on. */
object ScreenAssist {
    /** Receives a fresh capture when the user presses the accessibility button. Main thread. */
    fun interface Listener {
        fun onScreenCaptured(screen: ScreenContext)
    }

    @Volatile
    var listener: Listener? = null

    /**
     * While a task runs, the accessibility button stops it instead of capturing the screen.
     * Returns true when it handled the press.
     */
    @Volatile
    var buttonOverride: (() -> Boolean)? = null

    private val connected = MutableStateFlow(false)

    /** True while the user has MINDROID's accessibility service switched on. */
    val enabled: StateFlow<Boolean> = connected.asStateFlow()

    @Volatile
    internal var service: WeakReference<MindroidAccessibilityService>? = null

    internal fun setConnected(instance: MindroidAccessibilityService?) {
        service = instance?.let(::WeakReference)
        connected.value = instance != null
    }

    /**
     * Reads the screen in front of the user now, waiting briefly if MINDROID itself is in front.
     * Text and controls only (no screenshot), for fast task steps. Null if unavailable.
     */
    suspend fun read(): ScreenContext? {
        val instance = service?.get() ?: return null
        return withContext(Dispatchers.Main) { instance.readCurrent(withImage = false) }
    }

    /** Like [read], with a screenshot when Android allows one: for questions asked from the orb. */
    suspend fun capture(): ScreenContext? {
        val instance = service?.get() ?: return null
        return withContext(Dispatchers.Main) { instance.readCurrent(withImage = true) }
    }

    /**
     * Shows [view] above other apps as an accessibility overlay: no "display over other apps"
     * permission, and it exists only while the user keeps screen reading on. Main thread.
     */
    fun addOverlay(view: View, params: WindowManager.LayoutParams): Boolean =
        service?.get()?.addOverlay(view, params) ?: false

    fun updateOverlay(view: View, params: WindowManager.LayoutParams) {
        service?.get()?.updateOverlay(view, params)
    }

    fun removeOverlay(view: View) {
        service?.get()?.removeOverlay(view)
    }

    /**
     * Performs [action] on the app [screen] was captured from, then reads the screen again to see
     * what happened. Call after MINDROID has left the foreground.
     */
    suspend fun perform(screen: ScreenContext, action: ScreenAction): ScreenActionResult {
        val instance = service?.get() ?: return ScreenActionResult.ServiceOff
        return withContext(Dispatchers.Main) { instance.perform(screen, action) }
    }
}

/**
 * Reads the screen when the user asks, through Android's accessibility button, and, only when the
 * user has allowed it and confirmed each step, taps, types and scrolls. Nothing it reads is
 * written to disk.
 */
class MindroidAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var buttonCallback: AccessibilityButtonController.AccessibilityButtonCallback? = null

    /** The latest capture's actionable nodes, so an action hits exactly what the user saw. */
    private var snapshot: Snapshot? = null

    /** Overlay views shown for the app (the floating orb); hidden while a screenshot is taken. */
    private val overlays = mutableListOf<View>()

    private class Snapshot(val id: Long, val packageName: String?, val nodes: Map<Int, AccessibilityNodeInfo>)

    override fun onServiceConnected() {
        ScreenAssist.setConnected(this)
        val callback = object : AccessibilityButtonController.AccessibilityButtonCallback() {
            override fun onClicked(controller: AccessibilityButtonController) {
                if (ScreenAssist.buttonOverride?.invoke() == true) return
                scope.launch {
                    val screen = capture()
                    ScreenAssist.listener?.onScreenCaptured(screen)
                }
            }
        }
        accessibilityButtonController.registerAccessibilityButtonCallback(callback)
        buttonCallback = callback
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        buttonCallback?.let { accessibilityButtonController.unregisterAccessibilityButtonCallback(it) }
        buttonCallback = null
        snapshot = null
        overlays.toList().forEach(::removeOverlay)
        ScreenAssist.setConnected(null)
        scope.cancel()
        return super.onUnbind(intent)
    }

    internal suspend fun readCurrent(withImage: Boolean): ScreenContext? {
        repeat(FOREGROUND_POLLS) {
            val current = rootInActiveWindow?.packageName?.toString()
            if (current != null && current != packageName) return capture(withImage)
            delay(FOREGROUND_POLL_MILLIS)
        }
        return null
    }

    internal fun addOverlay(view: View, params: WindowManager.LayoutParams): Boolean = try {
        params.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        getSystemService(WindowManager::class.java).addView(view, params)
        overlays += view
        true
    } catch (error: RuntimeException) {
        false
    }

    internal fun updateOverlay(view: View, params: WindowManager.LayoutParams) {
        if (view in overlays) getSystemService(WindowManager::class.java).updateViewLayout(view, params)
    }

    internal fun removeOverlay(view: View) {
        if (overlays.remove(view)) {
            runCatching { getSystemService(WindowManager::class.java).removeView(view) }
        }
    }

    /** The current screen: its outline always, a screenshot when asked and Android allows one. */
    private suspend fun capture(withImage: Boolean = true): ScreenContext {
        val root = rootInActiveWindow
        val packageName = root?.packageName?.toString()
        val reader = NodeReader()
        val outline = withContext(Dispatchers.Default) {
            root?.let { ScreenOutline.format(reader.read(it)) }.orEmpty()
        }
        val id = nextSnapshotId.incrementAndGet()
        snapshot = Snapshot(id, packageName, reader.nodes)
        val (image, reason) = when {
            !withImage -> null to null
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> withOverlaysHidden { screenshot() }
            else -> null to ImageUnavailableReason.AndroidVersion
        }
        return ScreenContext(
            appName = packageName?.let(::appLabel),
            outline = outline,
            image = image,
            imageUnavailableReason = reason,
            capturedAtMillis = System.currentTimeMillis(),
            packageName = packageName,
            snapshotId = id,
            elements = reader.elements,
        )
    }

    internal suspend fun perform(screen: ScreenContext, action: ScreenAction): ScreenActionResult {
        // MINDROID has just stepped aside; wait for the planned app to come back to the front.
        if (!awaitForeground(screen.packageName)) {
            return if (rootInActiveWindow?.packageName == packageName) ScreenActionResult.NotAllowed else ScreenActionResult.WrongApp
        }
        val before = rootInActiveWindow?.let { ScreenOutline.format(NodeReader().read(it)) }.orEmpty()
        val acted = when (action) {
            ScreenAction.Back -> performGlobalAction(GLOBAL_ACTION_BACK)
            ScreenAction.Home -> performGlobalAction(GLOBAL_ACTION_HOME)
            is ScreenAction.Scroll -> scroll(action.down)
            is ScreenAction.Tap -> {
                val node = locate(screen.snapshotId, action.elementId) ?: return ScreenActionResult.ElementGone
                tap(node)
            }
            is ScreenAction.Type -> {
                val node = locate(screen.snapshotId, action.elementId) ?: return ScreenActionResult.ElementGone
                if (node.isPassword) return ScreenActionResult.NotAllowed
                val typed = type(node, action.text)
                delay(SETTLE_MILLIS)
                val confirmed = typed && node.refresh() && node.text?.toString() == action.text
                return ScreenActionResult.Typed(confirmed, capture())
            }
        }
        if (!acted) return ScreenActionResult.Failed
        delay(SETTLE_MILLIS)
        val after = capture()
        return ScreenActionResult.Done(changed = stripIds(after.outline) != stripIds(before), after = after)
    }

    private suspend fun awaitForeground(expected: String?): Boolean {
        repeat(FOREGROUND_POLLS) {
            val current = rootInActiveWindow?.packageName?.toString()
            if (current != null && current != packageName && (expected == null || current == expected)) return true
            delay(FOREGROUND_POLL_MILLIS)
        }
        return false
    }

    /** The node the user saw, if it still exists; otherwise its closest match on the current screen. */
    private fun locate(snapshotId: Long, elementId: Int): AccessibilityNodeInfo? {
        val known = snapshot?.takeIf { it.id == snapshotId }?.nodes?.get(elementId) ?: return null
        if (known.refresh()) return known
        val signature = Signature.of(known)
        val root = rootInActiveWindow ?: return null
        return findMatching(root, signature, 0)
    }

    private fun findMatching(node: AccessibilityNodeInfo, signature: Signature, depth: Int): AccessibilityNodeInfo? {
        if (Signature.of(node) == signature) return node
        if (depth > MAX_SEARCH_DEPTH) return null
        for (index in 0 until node.childCount) {
            node.getChild(index)?.let { child -> findMatching(child, signature, depth + 1)?.let { return it } }
        }
        return null
    }

    /** Clicks the element (or its nearest clickable ancestor); taps its centre if it has no click action. */
    private suspend fun tap(node: AccessibilityNodeInfo): Boolean {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val bounds = Rect().also(node::getBoundsInScreen)
        if (bounds.isEmpty) return false
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        return gesture(GestureDescription.StrokeDescription(path, 0, TAP_MILLIS))
    }

    private fun type(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
    }

    /** Scrolls the largest scrollable area; swipes the middle of the screen if there is none. */
    private suspend fun scroll(down: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        val scrollable = largestScrollable(root)
        val action = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        if (scrollable != null && scrollable.performAction(action)) return true
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels / 2f
        val (from, to) = if (down) 0.7f to 0.3f else 0.3f to 0.7f
        val path = Path().apply {
            moveTo(x, metrics.heightPixels * from)
            lineTo(x, metrics.heightPixels * to)
        }
        return gesture(GestureDescription.StrokeDescription(path, 0, SWIPE_MILLIS))
    }

    private fun largestScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0
        fun visit(current: AccessibilityNodeInfo, depth: Int) {
            if (current.isScrollable && current.isVisibleToUser) {
                val bounds = Rect().also(current::getBoundsInScreen)
                val area = bounds.width() * bounds.height()
                if (area > bestArea) {
                    best = current
                    bestArea = area
                }
            }
            if (depth < MAX_SEARCH_DEPTH) {
                for (index in 0 until current.childCount) current.getChild(index)?.let { visit(it, depth + 1) }
            }
        }
        visit(node, 0)
        return best
    }

    private suspend fun gesture(stroke: GestureDescription.StrokeDescription): Boolean = suspendCancellableCoroutine { continuation ->
        val accepted = dispatchGesture(
            GestureDescription.Builder().addStroke(stroke).build(),
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = continuation.resume(true)
                override fun onCancelled(gestureDescription: GestureDescription?) = continuation.resume(false)
            },
            null,
        )
        if (!accepted) continuation.resume(false)
    }

    @TargetApi(Build.VERSION_CODES.R)
    private suspend fun screenshot(): Pair<ScreenImage?, ImageUnavailableReason?> = suspendCancellableCoroutine { continuation ->
        takeScreenshot(
            Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    val image = try {
                        val hardware = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                        val software = hardware?.copy(Bitmap.Config.ARGB_8888, false)
                        hardware?.recycle()
                        software?.let { ImageReducer.reduce(it).also { _ -> it.recycle() } }
                    } catch (error: RuntimeException) {
                        null
                    } finally {
                        result.hardwareBuffer.close()
                    }
                    continuation.resume(image to (if (image == null) ImageUnavailableReason.Failed else null))
                }

                override fun onFailure(errorCode: Int) {
                    val secure = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                        errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW
                    continuation.resume(null to if (secure) ImageUnavailableReason.SecureWindow else ImageUnavailableReason.Failed)
                }
            },
        )
    }

    /** Keeps MINDROID's own orb out of screenshots. */
    private suspend fun <T> withOverlaysHidden(block: suspend () -> T): T {
        val shown = overlays.filter { it.visibility == View.VISIBLE }
        shown.forEach { it.visibility = View.INVISIBLE }
        if (shown.isNotEmpty()) delay(OVERLAY_HIDE_MILLIS)
        return try {
            block()
        } finally {
            shown.forEach { it.visibility = View.VISIBLE }
        }
    }

    private fun appLabel(packageName: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    } catch (missing: PackageManager.NameNotFoundException) {
        packageName
    }

    private companion object {
        val nextSnapshotId = AtomicLong()
        const val SETTLE_MILLIS = 700L
        const val FOREGROUND_POLLS = 30
        const val FOREGROUND_POLL_MILLIS = 100L
        const val MAX_SEARCH_DEPTH = 40
        const val TAP_MILLIS = 60L
        const val SWIPE_MILLIS = 350L
        const val OVERLAY_HIDE_MILLIS = 120L
    }
}

/** Element numbers differ between captures; compare screens without them. */
internal fun stripIds(outline: String): String = outline.replace(Regex("#\\d+ "), "")

/** Identifies an element across captures when the original node has gone stale. */
internal data class Signature(val viewId: String?, val className: String?, val text: String?, val description: String?) {
    companion object {
        fun of(node: AccessibilityNodeInfo) = Signature(
            node.viewIdResourceName,
            node.className?.toString(),
            node.text?.toString(),
            node.contentDescription?.toString(),
        )
    }
}

/**
 * Copies the accessibility tree into plain [UiNode]s, skipping what the user cannot see, and
 * numbers elements MINDROID could act on, keeping their live nodes for [MindroidAccessibilityService.perform].
 */
internal class NodeReader(private val maxNodes: Int = 800, private val maxDepth: Int = 40) {
    private var count = 0
    private var nextId = 1
    val nodes = mutableMapOf<Int, AccessibilityNodeInfo>()
    val elements = mutableListOf<ScreenElement>()

    fun read(node: AccessibilityNodeInfo, depth: Int = 0): UiNode {
        count++
        val uses = buildSet {
            if (node.isClickable) add(ElementUse.Tap)
            if (node.isEditable && !node.isPassword) add(ElementUse.Type)
            if (node.isScrollable) add(ElementUse.Scroll)
        }
        val id = if (uses.isNotEmpty()) nextId++ else null
        val children = if (depth >= maxDepth) {
            emptyList()
        } else {
            (0 until node.childCount).mapNotNull { index ->
                if (count >= maxNodes) return@mapNotNull null
                node.getChild(index)?.takeIf { it.isVisibleToUser }?.let { read(it, depth + 1) }
            }
        }
        val uiNode = UiNode(
            role = roleOf(node),
            text = if (node.isPassword) null else node.text?.toString(),
            description = node.contentDescription?.toString(),
            hint = node.hintText?.toString(),
            checked = if (node.isCheckable) isChecked(node) else null,
            password = node.isPassword,
            children = children,
            id = id,
        )
        if (id != null) {
            nodes[id] = node
            elements += ScreenElement(id, labelOf(uiNode), uses)
        }
        return uiNode
    }

    /** What the user would call it: its own text, else the first text inside it (a row's title). */
    private fun labelOf(node: UiNode): String =
        listOfNotNull(node.text, node.description, node.hint).firstOrNull { it.isNotBlank() }?.trim()
            ?: node.children.firstNotNullOfOrNull { child -> labelOf(child).takeIf { it.isNotEmpty() } }
            ?: ""

    /** Android 16 replaced the boolean with a tri-state (on, off, partial). */
    private fun isChecked(node: AccessibilityNodeInfo): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            node.checked == AccessibilityNodeInfo.CHECKED_STATE_TRUE
        } else {
            @Suppress("DEPRECATION")
            node.isChecked
        }

    private fun roleOf(node: AccessibilityNodeInfo): UiRole {
        val type = node.className?.toString().orEmpty()
        return when {
            node.isPassword || node.isEditable || type.endsWith("EditText") -> UiRole.Field
            type.endsWith("Switch") || type.endsWith("SwitchCompat") || type.endsWith("ToggleButton") -> UiRole.Switch
            type.endsWith("CheckBox") -> UiRole.Checkbox
            type.endsWith("RadioButton") -> UiRole.Radio
            type.endsWith("SeekBar") || type.endsWith("Slider") -> UiRole.Slider
            type.endsWith("ImageView") && !node.isClickable -> UiRole.Image
            node.isClickable || type.endsWith("Button") -> UiRole.Button
            node.text != null -> UiRole.Text
            else -> UiRole.Container
        }
    }
}

/** Shrinks a screenshot and packs it as RGB for the vision model. */
internal object ImageReducer {
    /** Longest side after scaling; the model is further limited to a fixed number of image tokens. */
    const val MAX_SIDE = 1024

    fun reduce(bitmap: Bitmap): ScreenImage {
        val (width, height) = targetSize(bitmap.width, bitmap.height)
        val scaled = if (width != bitmap.width) Bitmap.createScaledBitmap(bitmap, width, height, true) else bitmap
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        if (scaled !== bitmap) scaled.recycle()
        return ScreenImage(width, height, toRgb(pixels))
    }

    fun targetSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = minOf(1f, MAX_SIDE.toFloat() / max(width, height))
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }

    /** ARGB ints to packed RGB bytes. */
    fun toRgb(pixels: IntArray): ByteArray {
        val rgb = ByteArray(pixels.size * 3)
        pixels.forEachIndexed { i, argb ->
            rgb[i * 3] = (argb shr 16).toByte()
            rgb[i * 3 + 1] = (argb shr 8).toByte()
            rgb[i * 3 + 2] = argb.toByte()
        }
        return rgb
    }
}
