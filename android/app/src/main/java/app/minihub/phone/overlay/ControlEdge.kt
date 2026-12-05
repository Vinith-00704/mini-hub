package app.minihub.phone.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import app.minihub.phone.Phone
import app.minihub.phone.consent.Approvals
import app.minihub.phone.hands.Control
import app.minihub.phone.hands.MiniAccess
import app.minihub.phone.hands.OwnWindows
import app.minihub.phone.hands.Source
import app.minihub.phone.ui.look.ButtonKind
import app.minihub.phone.ui.look.Look
import app.minihub.phone.ui.look.Tokens
import app.minihub.phone.ui.look.box
import app.minihub.phone.ui.look.lookButton
import app.minihub.phone.ui.look.lookText
import app.minihub.phone.ui.look.shadowed
import java.util.UUID

/**
 * The red edge and the banner of a control task (docs/08 > The floating bot; plan Global Constraints "Capture is never
 * hidden"), and the 1 x 1 px watcher that tells [Control] when the owner touches the screen. They belong to [Control],
 * not to the bot: Hide never takes them away. With the accessibility service they are accessibility overlays of the
 * service; without it they are ordinary overlays, which need "Display over other apps".
 *
 * - The edge: the whole screen with the system bars, a 4 dp danger-red frame, no touch, no focus.
 * - The banner: below the status bar; the bot, who is in control ("Mini is controlling this phone", from the PC "...,
 *   from your PC", "Your PC is controlling this phone", or "reading this screen" while a task has only read), the step
 *   count and **Stop** (any click: stopping is always safe). Paused: "Paused: you touched the screen." with **Go on**
 *   (a real touch only) and **Stop**.
 * - The watcher: gets ACTION_OUTSIDE for every touch elsewhere.
 *
 * All three register in [OwnWindows]. Everything here runs on the main thread.
 */
class ControlEdge(private val context: Context, private val control: Control) {
    private var manager: WindowManager? = null
    private var edge: View? = null
    private var banner: LinearLayout? = null
    private var watcher: View? = null
    private val unregister = ArrayList<() -> Unit>()
    private var drawn: String? = null
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    /** Whether the edge is up now. */
    val isShown: Boolean get() = edge != null

    // Kept for [intact]: set when all three windows are up, cleared the moment any of them leaves the screen.
    @Volatile private var up = false
    @Volatile private var shownBy: MiniAccess? = null
    private val leaves = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {}
        override fun onViewDetachedFromWindow(v: View) {
            up = false
        }
    }

    /**
     * Whether the edge is still really there, from any thread: all three windows are on screen, they were drawn through the
     * service that is on now (a service Android has rebound took its overlays with the old one), and drawing them is still
     * allowed. Otherwise no step may run (docs/08 > The hands endpoint > rules).
     */
    fun intact(context: Context): Boolean = up && shownBy === MiniAccess.on && canShow(context)

    /**
     * Puts the edge, the banner and the watcher up. False, with nothing left on screen, when Android would not let one
     * of them be drawn: then no step runs (`no-indicator`).
     */
    fun show(): Boolean {
        hide()
        val service = MiniAccess.on
        val type: Int
        val wm: WindowManager
        if (service != null) {
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            wm = service.getSystemService(WindowManager::class.java)
        } else {
            if (!Settings.canDrawOverlays(context)) return false
            type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            wm = context.getSystemService(WindowManager::class.java)
        }
        manager = wm
        shownBy = service
        return try {
            val bounds = wm.currentWindowMetrics.bounds
            val e = View(context).apply {
                background = box(context, Color.TRANSPARENT, Look.p.danger, EDGE_DP)
                accessibilityPaneTitle = marker
            }
            wm.addView(e, mark(WindowManager.LayoutParams(
                bounds.width(), bounds.height(), type,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }))
            edge = e
            // The edge takes no touch, so a gesture passes through it: it is registered, but not as a place to keep out of.
            unregister += OwnWindows.add(e, touchable = false)

            val b = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = shadowed(context, Look.p.card, Tokens.SHADOW_CARD_DP, stroke = Look.p.danger)
                setPadding(dp(12), dp(8), dp(12) + dp(Tokens.SHADOW_CARD_DP), dp(8) + dp(Tokens.SHADOW_CARD_DP))
                accessibilityPaneTitle = marker
            }
            val inset = wm.currentWindowMetrics.windowInsets.getInsets(WindowInsets.Type.statusBars()).top
            wm.addView(b, mark(WindowManager.LayoutParams(
                bounds.width() - 2 * dp(12), WindowManager.LayoutParams.WRAP_CONTENT, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = inset + dp(6)
            }))
            banner = b
            unregister += OwnWindows.add(b)

            val w = View(context).apply { accessibilityPaneTitle = marker }
            watch(w)
            wm.addView(w, mark(WindowManager.LayoutParams(
                1, 1, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.START }))
            watcher = w
            // 1 x 1 px at the corner: it takes no touch and is no place a gesture must keep out of; if it were, a touch
            // elsewhere whose point is given as (0, 0) would look like one on it and never pause control.
            unregister += OwnWindows.add(w, touchable = false)

            for (v in listOf(e, b, w)) v.addOnAttachStateChangeListener(leaves)
            up = true
            drawn = null
            render()
            true
        } catch (e: RuntimeException) {
            hide()
            false
        }
    }

    /** Takes all three down (also when they were never fully up). Safe to call again. */
    fun hide() {
        up = false
        shownBy = null
        unregister.forEach { runCatching { it() } }
        unregister.clear()
        val wm = manager
        for (v in listOf(edge, banner, watcher)) if (v != null && wm != null) runCatching { wm.removeViewImmediate(v) }
        edge = null
        banner = null
        watcher = null
        drawn = null
        manager = null
    }

    /** The task changed (a step, a pause, the end): the banner says so. */
    fun refresh() {
        if (edge == null) return
        render()
    }

    /** The title every window of this edge carries, so a picture can tell them from other windows (see [marker]). */
    private fun mark(p: WindowManager.LayoutParams): WindowManager.LayoutParams {
        p.title = marker
        return p
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun watch(v: View) {
        v.setOnTouchListener { _, e ->
            // Only a touch somewhere else counts. Its time is on the uptime clock, as the gestures' are.
            // A touch on one of the app's own windows (a question's Yes or No, the banner's Stop) is no interruption: the
            // point of a touch from the same app is real, and is looked up among its windows.
            if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                val own = OwnWindows.rects().any { it.contains(e.rawX.toInt(), e.rawY.toInt()) }
                if (!own) control.ownerTouched(e.eventTime)
            }
            false
        }
    }

    // ---- the banner ----

    private fun render() {
        val b = banner ?: return
        val active = control.active
        if (active == null) return
        val state = listOf(active.toString(), control.acted, control.paused, control.steps, control.maxSteps).joinToString("|")
        if (state == drawn) return
        drawn = state
        b.removeAllViews()
        val paused = control.paused
        val words = if (paused) PAUSED else words(active, control.acted)
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(
            SpriteView(context).apply {
                this.state = SpriteView.State.Working
                showTag = false
                look = Phone.get(context).looks.load()
            },
            LinearLayout.LayoutParams(dp(30), dp(30)),
        )
        head.addView(
            lookText(context, words, 14f, 800).apply { contentDescription = words },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(10) },
        )
        b.addView(head)
        val foot = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        foot.addView(
            lookText(context, "Step ${control.steps} of ${control.maxSteps}", 12f, 600, Look.p.ink2, mono = true),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        if (paused) {
            // Go on takes only the owner's real finger: a click made by a service or a gesture does nothing.
            val guard = TapGuard(context, touchOnly = true, armedAt = SystemClock.uptimeMillis())
            val go = lookButton(context, "Go on", ButtonKind.Primary, small = true) { if (guard.accepts()) control.resume() }
            go.filterTouchesWhenObscured = true
            if (Build.VERSION.SDK_INT >= 34) go.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
            guard.addView(go, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
            foot.addView(guard, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        // Stopping is always safe: any click on it counts, whoever makes it.
        foot.addView(lookButton(context, "Stop", ButtonKind.Stop, small = true) {
            // Stop also takes back a question that the one in control has put to the owner: it must not send or buy later.
            val who = if (control.active == Source.Mini) "Mini" else "Your PC"
            control.stop()
            Approvals.pending().filter { it.who == who }.forEach { Approvals.answer(it.id, false, context) }
        })
        b.addView(foot, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
    }

    companion object {
        const val EDGE_DP = 4
        const val PAUSED = "Paused: you touched the screen."

        /**
         * What the accessibility service can tell these windows by when their root cannot be read: a title made for this
         * run of the app. An overlay of another service cannot know it.
         */
        val marker: String = "Mini control " + UUID.randomUUID()

        /** The same for the bot's bubble only (Ruling R-P5b): it lets a picture through; the panel and cards carry no such title. */
        val bubbleMarker: String = "Mini bot " + UUID.randomUUID()

        /** Whether the edge could be drawn now: the service is on, or "Display over other apps" is allowed. */
        fun canShow(context: Context): Boolean = MiniAccess.running || Settings.canDrawOverlays(context)

        /** Who is in control, in the banner's words (docs/08 > The floating bot). */
        fun words(source: Source, acted: Boolean): String {
            val what = if (acted) "controlling this phone" else "reading this screen"
            return when (source) {
                Source.Mini -> "Mini is $what"
                is Source.Pc -> if (source.origin == "agent") "Mini is $what, from your PC" else "Your PC is $what"
            }
        }
    }
}
