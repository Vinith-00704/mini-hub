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
    private val resumed = CopyOnWriteArrayList<Activity>()
    private val main by lazy { Handler(Looper.getMainLooper()) }

    /** Registers [view] (the root of a window the app added); the returned function takes it away again. */
    fun add(view: View): () -> Unit {
        views.addIfAbsent(view)
        return { views.remove(view) }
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

    private const val WAIT_MS = 500L
    private const val EVERYWHERE = 100_000
}
