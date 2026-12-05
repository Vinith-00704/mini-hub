package app.minihub.phone.hands

import android.app.Activity
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.View
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Every window the app puts on screen (the bot, its panel, the question card, the red edge, the banner, the watcher,
 * the chips, and the app's own screens while they are resumed) registers itself here while it is attached. A gesture
 * whose path crosses any of their rectangles is refused, so Mini can never tap the card that asks the owner for a yes
 * (docs/03 > Approvals).
 */
object OwnWindows {
    private val views = CopyOnWriteArrayList<View>()
    /** Windows that take no touch at all (the red edge): they are the app's own, but a gesture passes through them. */
    private val passThrough = CopyOnWriteArrayList<View>()
    private val resumed = CopyOnWriteArrayList<Activity>()
    private val main by lazy { Handler(Looper.getMainLooper()) }

    /**
     * Registers [view] (the root of a window the app added); the returned function takes it away again. A window that
     * takes no touch ([touchable] false: the full-screen red edge) is kept apart: it is not a place a gesture must keep
     * out of, or every gesture would be refused (Decision, Task 2). Every other window is.
     */
    fun add(view: View, touchable: Boolean = true): () -> Unit {
        if (touchable) views.addIfAbsent(view) else passThrough.addIfAbsent(view)
        return {
            views.remove(view)
            passThrough.remove(view)
        }
    }

    /** Registers an activity of the app while it is resumed (its whole window); the returned function takes it away. */
    fun resumed(activity: Activity): () -> Unit {
        resumed.addIfAbsent(activity)
        val gone = add(activity.window.decorView)
        return {
            resumed.remove(activity)
            gone()
        }
    }

    /** The app's own screen (Home, Talk) is in front: MainActivity or TalkActivity is resumed. */
    fun appOnScreen(): Boolean = resumed.isNotEmpty()

    /**
     * The on-screen rectangles of the attached windows, from where each shows now. Views are measured on the main
     * thread: from another thread this waits for it for half a second, and if it cannot be asked it answers with the
     * whole screen so that nothing can pass (Decision: a gesture is refused rather than risk crossing a card).
     */
    fun rects(): List<Rect> {
        if (Looper.myLooper() == Looper.getMainLooper()) return measure()
        val out = AtomicReference<List<Rect>>()
        val done = CountDownLatch(1)
        main.post {
            out.set(measure())
            done.countDown()
        }
        return if (done.await(WAIT_MS, TimeUnit.MILLISECONDS)) out.get() else listOf(Rect(0, 0, EVERYWHERE, EVERYWHERE))
    }

    /**
     * Whether a gesture from (x1, y1) to (x2, y2) (a tap when they are the same) touches any of the app's own windows
     * on its way: the path is sampled every few pixels. A gesture that does is refused (docs/03 > Approvals).
     */
    fun crosses(x1: Int, y1: Int, x2: Int, y2: Int): Boolean {
        val own = rects()
        if (own.isEmpty()) return false
        val steps = maxOf(2, (Math.hypot((x2 - x1).toDouble(), (y2 - y1).toDouble()) / SAMPLE_PX).toInt())
        for (i in 0..steps) {
            val x = x1 + (x2 - x1) * i / steps
            val y = y1 + (y2 - y1) * i / steps
            if (own.any { it.contains(x, y) }) return true
        }
        return false
    }

    private fun measure(): List<Rect> {
        val where = IntArray(2)
        val found = ArrayList<Rect>()
        for (v in views) {
            if (!v.isAttachedToWindow || v.width <= 0 || v.height <= 0 || v.windowVisibility != View.VISIBLE) continue
            v.getLocationOnScreen(where)
            found.add(Rect(where[0], where[1], where[0] + v.width, where[1] + v.height))
        }
        return found
    }

    private const val SAMPLE_PX = 8
    private const val WAIT_MS = 500L
    private const val EVERYWHERE = 100_000
}
