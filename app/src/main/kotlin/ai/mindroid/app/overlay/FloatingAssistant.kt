package ai.mindroid.app.overlay

import ai.mindroid.accessibility.ScreenAssist
import ai.mindroid.app.MindroidApplication
import ai.mindroid.app.R
import ai.mindroid.app.feature.conversation.ConversationViewModel
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.MutableCreationExtras
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** One question-and-answer thread started from the orb, about the screen it was asked on. */
class FloatingSession(val conversationId: Long, val viewModel: ConversationViewModel, internal val store: ViewModelStore)

/**
 * The floating MINDROID orb. Shown over other apps while the user has switched it on and screen
 * reading is running; hosted by the accessibility service as an accessibility overlay, so it
 * needs no extra permission and disappears with the service.
 *
 * Tapping the orb opens a small panel. The first question captures the screen and starts a
 * conversation about it; follow-ups continue it. Actions and tasks go through the same
 * confirmations as in the app, shown in the panel.
 */
class FloatingAssistant(private val app: MindroidApplication) {

    private val scope = MainScope()
    private val density = app.resources.displayMetrics.density

    private val expandedState = MutableStateFlow(false)
    val expanded: StateFlow<Boolean> = expandedState.asStateFlow()

    private val sessionState = MutableStateFlow<FloatingSession?>(null)
    val session: StateFlow<FloatingSession?> = sessionState.asStateFlow()

    private val readingState = MutableStateFlow(false)

    /** True while the screen is being captured for a first question. */
    val reading: StateFlow<Boolean> = readingState.asStateFlow()

    private val problemState = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = problemState.asStateFlow()

    /** What the user is typing in the panel. */
    val prompt = TextFieldState()

    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var orbX = 0
    private var orbY = 0

    fun start() {
        val container = app.container
        scope.launch {
            combine(container.settingsState, ScreenAssist.enabled) { settings, serviceOn -> settings.floatingAssistant && serviceOn }
                .distinctUntilChanged()
                .collect { show -> if (show) show() else hide() }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        if (view != null) return
        val metrics = app.resources.displayMetrics
        val orb = orbSizePx()
        orbX = metrics.widthPixels - orb - marginPx()
        orbY = (metrics.heightPixels * 0.4f).roundToInt()

        val overlayOwner = OverlayOwner()
        val composeView = ComposeView(ContextThemeWrapper(app, R.style.Theme_Mindroid)).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val settings by app.container.settingsState.collectAsState()
                FloatingAssistantContent(this@FloatingAssistant, settings.themeMode)
            }
            // A tap outside the open panel closes it.
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE && expandedState.value) {
                    collapse()
                    true
                } else {
                    false
                }
            }
        }
        overlayOwner.attach(composeView)
        if (ScreenAssist.addOverlay(composeView, orbParams())) {
            view = composeView
            owner = overlayOwner
        } else {
            overlayOwner.destroy()
        }
    }

    private fun hide() {
        endSession()
        view?.let(ScreenAssist::removeOverlay)
        view = null
        owner?.destroy()
        owner = null
        expandedState.value = false
    }

    fun expand() {
        expandedState.value = true
        problemState.value = null
        apply(panelParams(focusable = true))
    }

    fun collapse() {
        expandedState.value = false
        apply(orbParams())
    }

    /** The panel takes keyboard focus only while the user is typing; otherwise the app keeps it. */
    fun setTyping(typing: Boolean) {
        if (expandedState.value) apply(panelParams(focusable = typing))
    }

    fun moveBy(dx: Float, dy: Float) {
        val metrics = app.resources.displayMetrics
        val (x, y) = OrbPlacement.clamp(orbX + dx.roundToInt(), orbY + dy.roundToInt(), orbSizePx(), metrics.widthPixels, metrics.heightPixels)
        orbX = x
        orbY = y
        if (!expandedState.value) apply(orbParams())
    }

    fun settle() {
        val metrics = app.resources.displayMetrics
        val (x, y) = OrbPlacement.snap(orbX, orbY, orbSizePx(), metrics.widthPixels, metrics.heightPixels, marginPx())
        orbX = x
        orbY = y
        if (!expandedState.value) apply(orbParams())
    }

    /** Sends [text]: the first question reads the screen and starts a conversation about it. */
    fun submit(text: String) {
        val question = text.trim()
        if (question.isEmpty() || readingState.value) return
        prompt.clearText()
        // Give focus back to the app so the screen read is of the app, not this panel.
        setTyping(false)
        val current = sessionState.value
        if (current != null) {
            current.viewModel.prompt.setTextAndPlaceCursorAtEnd(question)
            current.viewModel.send()
            return
        }
        scope.launch {
            readingState.value = true
            problemState.value = null
            val screen = ScreenAssist.capture()
            if (screen == null) {
                readingState.value = false
                problemState.value = app.getString(R.string.floating_cant_read)
                return@launch
            }
            val title = screen.appName?.let { app.getString(R.string.screen_title_app, it) } ?: app.getString(R.string.screen_title)
            val id = app.container.startScreenConversation(screen, question, title)
            sessionState.value = newSession(id)
            readingState.value = false
        }
    }

    /** Starts over: the next question reads the screen afresh. */
    fun newQuestion() {
        if (sessionState.value?.viewModel?.uiState?.value?.generating == true) return
        endSession()
        problemState.value = null
    }

    fun openInApp() {
        val id = sessionState.value?.conversationId ?: return
        collapse()
        app.container.openConversation(id)
    }

    private fun newSession(conversationId: Long): FloatingSession {
        val store = ViewModelStore()
        val extras = MutableCreationExtras().apply { set(APPLICATION_KEY, app) }
        // A sensitive task step is asked about in this panel, not by switching to the app.
        val factory = ConversationViewModel.factory(conversationId, bringToFront = { expand() })
        val viewModel = ViewModelProvider.create(store, factory, extras)[ConversationViewModel::class]
        return FloatingSession(conversationId, viewModel, store)
    }

    private fun endSession() {
        sessionState.value?.store?.clear()
        sessionState.value = null
    }

    private fun apply(params: WindowManager.LayoutParams) {
        view?.let { ScreenAssist.updateOverlay(it, params) }
    }

    private fun orbParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = orbX
        y = orbY
    }

    private fun panelParams(focusable: Boolean) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        (if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        // At the top of the screen, so the keyboard never covers it.
        y = (PANEL_TOP_DP * density).roundToInt()
    }

    private fun orbSizePx() = (ORB_DP * density).roundToInt()

    private fun marginPx() = (MARGIN_DP * density).roundToInt()

    private companion object {
        const val ORB_DP = 64
        const val MARGIN_DP = 8
        const val PANEL_TOP_DP = 40
    }
}
