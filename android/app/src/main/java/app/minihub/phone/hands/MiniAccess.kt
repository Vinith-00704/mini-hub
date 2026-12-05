package app.minihub.phone.hands

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.minihub.phone.Phone
import app.minihub.phone.overlay.ControlEdge
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Mini's hands on the screen: Android's accessibility service, turned on by the owner in Android's own settings (nothing
 * here or anywhere in the app turns it on). It reads the screen ([Screen]) and uses it one step at a time, and only for
 * what [Closed] leaves open. Its events only tell which app is in front; nothing from an event is stored or logged.
 */
class MiniAccess : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        on = this
        follow()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Any change on screen moves the settle clock ([Control.waitSettled]); the app's own windows (the edge, the banner)
        // do not, or the banner's step count would keep the screen from ever settling. Only the time is kept.
        if (event != null && event.packageName?.toString() != packageName) lastChange = SystemClock.uptimeMillis()
        when (event?.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, AccessibilityEvent.TYPE_WINDOWS_CHANGED -> follow()
            else -> {}
        }
    }

    /** Android wants the service's feedback to stop: any control task ends. */
    override fun onInterrupt() = endTasks()

    override fun onUnbind(intent: Intent?): Boolean {
        gone()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        gone()
        super.onDestroy()
    }

    /** Any control task ends (Android interrupted the service, or it is going). */
    private fun endTasks() = goneHooks.forEach { runCatching { it() } }

    /**
     * The service is going off: nothing can be read or done any more, a control task ends, and what the last read held
     * is forgotten. An old instance that Android has already replaced does nothing here.
     */
    private fun gone() {
        if (on !== this) return
        on = null
        setForeground(null)
        Screen.clear()
        endTasks()
    }

    /** The window the owner is looking at: the active one, never the keyboard. Null when there is none. */
    private fun activeWindow(): AccessibilityWindowInfo? {
        val list = runCatching { windows }.getOrNull().orEmpty()
        return list.firstOrNull { it.isActive && it.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD }
    }

    /**
     * The window to read and act in: the active one (not the keyboard), or, where the windows are not listed, the
     * active root. Its package is what [Closed] judges.
     */
    internal fun target(): Target? {
        val w = activeWindow()
        // Where the windows are not listed, the active root, unless it is the keyboard's.
        val root = w?.root ?: rootInActiveWindow?.takeIf { it.window?.type != AccessibilityWindowInfo.TYPE_INPUT_METHOD } ?: return null
        val pkg = root.packageName?.toString()
        return Target(root, pkg, w?.title?.toString()?.takeIf { it.isNotBlank() })
    }

    internal class Target(val root: AccessibilityNodeInfo, val pkg: String?, val title: String?)

    /** The root of the active window, or null when there is none or it is a closed place (the Mini app, Termux, ...). */
    fun activeRoot(): AccessibilityNodeInfo? {
        if (on !== this) return null
        val t = target() ?: return null
        return if (Closed.why(t.pkg, never()) == null) t.root else null
    }

    /**
     * The owner's never list, or null when it cannot be read: callers hand null to [Closed.why] (and [Screen]), which
     * then treat every app as closed. A failure here never means "nothing is on the list".
     */
    internal fun never(): Set<String>? = runCatching { Phone.get(this).never.allOrNull() }.getOrNull()

    /** What the judge of a window looks at: its package (null when its root cannot be read), title, kind, place and focus. */
    private fun facts(w: AccessibilityWindowInfo): Closed.WindowFacts {
        val pkg = try {
            w.root?.packageName?.toString()
        } catch (e: RuntimeException) {
            null
        }
        val r = Rect()
        w.getBoundsInScreen(r)
        return Closed.WindowFacts(
            pkg = pkg,
            title = w.title?.toString(),
            accessibilityOverlay = w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY,
            left = r.left, top = r.top, right = r.right, bottom = r.bottom,
            focused = w.isFocused,
            active = w.isActive,
        )
    }

    /**
     * Whether any window on screen makes a picture refuse: a closed place, or one that cannot be judged (an unreadable
     * window list, a window with no readable root, an unreadable never list). The keyboard is not judged. Every visible
     * window counts, not only the active one (a split-screen pane, a picture-in-picture, a heads-up notification, the
     * bot, its panel and the question card), except Mini's own red edge, banner and watcher and the thin system bars
     * (Ruling R-P5a, see [Closed.pictureBlocked]); the notification shade, any larger or focused system window, and
     * anything unknown stay closed.
     */
    internal fun anyClosedWindow(never: Set<String>?): Boolean {
        val list = try {
            windows
        } catch (e: RuntimeException) {
            return true
        }
        if (list.isNullOrEmpty()) return true
        val dm = resources.displayMetrics
        for (w in list) {
            if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue
            val f = try {
                facts(w)
            } catch (e: RuntimeException) {
                return true
            }
            if (Closed.pictureBlocked(f, never, dm.widthPixels, dm.heightPixels, packageName, ControlEdge.marker, ControlEdge.bubbleMarker)) return true
        }
        return false
    }

    /**
     * Why a tap or a swipe by coordinates may not touch (x, y): some window under that point is a closed place or cannot
     * be judged, or it is the keyboard. Null when the point is over open places only. Mini's own indicators do not count
     * (they are not touchable; the banner and the cards are kept out by [OwnWindows]); the system bars do (a tap in the
     * navigation bar is an action, so the thin-bar exemption of a picture does not apply here). Any doubt is a closed answer.
     */
    internal fun closedAt(never: Set<String>?, x: Int, y: Int): String? {
        val list = try {
            windows
        } catch (e: RuntimeException) {
            return Closed.SYSTEM
        }
        if (list.isNullOrEmpty()) return Closed.SYSTEM
        for (w in list) {
            val r = Rect()
            w.getBoundsInScreen(r)
            if (x < r.left || x >= r.right || y < r.top || y >= r.bottom) continue
            if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return Closed.KEYBOARD
            val f = try {
                facts(w)
            } catch (e: RuntimeException) {
                return Closed.SYSTEM
            }
            if (Closed.isOwnIndicator(f, packageName, ControlEdge.marker)) continue
            Closed.why(f.pkg, never)?.let { return it }
        }
        return null
    }

    /** Notes which app is in front (its package, nothing else from the event). */
    private fun follow() {
        val pkg = runCatching { activeWindow()?.root?.packageName?.toString() }.getOrNull() ?: return
        setForeground(pkg)
    }

    private fun setForeground(pkg: String?) {
        if (foreground == pkg) return
        foreground = pkg
        for (fn in listeners) runCatching { fn(pkg) }
    }

    companion object {
        /** The running service, or null while it is off (the owner turned it off, or Android did). */
        @Volatile var on: MiniAccess? = null
            private set

        /** Whether the service is on. */
        val running: Boolean get() = on != null

        /** The package of the active window, while the service runs. */
        @Volatile var foreground: String? = null
            private set

        /** When (uptime) the screen last changed in anything but Mini's own windows: [Control.waitSettled] waits for quiet. */
        @Volatile var lastChange: Long = 0L
            private set

        private val listeners = CopyOnWriteArrayList<(String?) -> Unit>()

        /** What must end when the service goes: [Control] puts `serviceGone()` here. */
        val goneHooks = CopyOnWriteArrayList<() -> Unit>()

        /** Told whenever the app in front changes (a package, or null when the service goes off); returns the way to stop being told. */
        fun onForeground(fn: (String?) -> Unit): () -> Unit {
            listeners.add(fn)
            return { listeners.remove(fn) }
        }
    }
}
