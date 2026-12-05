package app.minihub.phone.hands

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.minihub.phone.consent.Approvals
import app.minihub.phone.consent.Prefs
import app.minihub.phone.overlay.ControlEdge
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Who is using the phone: Mini on this phone, or the PC (the owner's own click, or Mini on the PC). */
sealed interface Source {
    data object Mini : Source
    data class Pc(val origin: String /* person | agent */) : Source
}

/** The source's word in the phone's own records: `mini`, `pc-agent`, `pc-person`. */
fun Source.key(): String = when (this) {
    Source.Mini -> "mini"
    is Source.Pc -> "pc-$origin"
}

/**
 * The control task (docs/08 > The hands endpoint > rules; plan Global Constraints "A control task"). It begins with the
 * first look or step of a source and ends on the step or time limit, 60 s with no step, Mini's turn ending, Stop from
 * anywhere, the service going off, or the brain stopping. While it lasts the red edge and the banner are up (they belong
 * to [ControlEdge], not to the bot, so Hide never takes them away) and no step runs without them. Steps of two sources
 * never mix, one step runs at a time, and the owner's touch pauses it.
 *
 * The owner's limits live here ([maxSteps], [maxMinutes], in the app's private preferences). Nothing here logs or keeps
 * what is on the screen.
 */
class Control(
    private val context: Context,
    private val prefs: Prefs,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = ReentrantLock()
    private val woke = lock.newCondition()
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val startHooks = CopyOnWriteArrayList<() -> Unit>()
    private val edge = ControlEdge(context, this)

    /** Steps a task may take (10 to 200, default 60). */
    var maxSteps: Int
        get() = prefs.get("maxSteps")?.toIntOrNull()?.coerceIn(10, 200) ?: 60
        set(value) {
            prefs.put("maxSteps", value.coerceIn(10, 200).toString())
            changed()
        }

    /** Minutes a task may take (1 to 30, default 10). */
    var maxMinutes: Int
        get() = prefs.get("maxMinutes")?.toIntOrNull()?.coerceIn(1, 30) ?: 10
        set(value) {
            prefs.put("maxMinutes", value.coerceIn(1, 30).toString())
            changed()
        }

    /** Who holds the task now, or null. */
    @Volatile var active: Source? = null
        private set

    /** Steps counted in this task. */
    @Volatile var steps: Int = 0
        private set

    /** The owner touched the screen: steps answer `paused` until they tap Go on. */
    @Volatile var paused: Boolean = false
        private set

    /** Whether any step of this task acted (not only read): the banner says "controlling" or "reading". */
    @Volatile var acted: Boolean = false
        private set

    /** A number that changes with every task, so a step in flight can tell its task has ended. */
    @Volatile var taskId: Int = 0
        private set

    /** The words of the step that ran last ("tapping"), for the bot's panel. */
    @Volatile var note: String = ""
        private set

    /** When (uptime) the last gesture Mini dispatched began and ends: [TapGuard] and the touch watcher read them. */
    @Volatile var lastGestureStart: Long = -100_000L
    @Volatile var lastGestureEnd: Long = -100_000L

    // Guarded by [lock].
    private var ready = false
    private var startedAt = 0L
    private var lastStepAt = 0L
    private var pausedAt = 0L
    private var inFlight = false
    private val permits = HashSet<String>()
    private val stoppedAt = HashMap<String, Long>()
    private val limitedAt = HashMap<String, Long>()

    private val tick = object : Runnable {
        override fun run() {
            if (!check()) return
            main.postDelayed(this, TICK_MS)
        }
    }

    init {
        // The service going off, or Android interrupting it, ends the task.
        MiniAccess.goneHooks.add { serviceGone() }
    }

    // ---- beginning, counting, ending ----

    /**
     * The code that would refuse [source] now, or null. Looks only: nothing starts and nothing is shown. `busy` while
     * another source holds the task, a step is running, or a question waits for the owner; `ended` for 10 s after the
     * owner's Stop of this source's task; `limit` past the limits (and, after one ended on a limit, until Mini's turn
     * ends); `paused`; `no-indicator` when the red edge could not be drawn.
     */
    fun peek(source: Source): String? = lock.withLock { refusal(source) }

    private fun refusal(source: Source): String? {
        val cur = active
        if (cur != null && cur != source) return "busy"
        if (Approvals.waitingCount() > 0) return "busy"
        val k = source.key()
        limitedAt[k]?.let { if (now() - it < LIMIT_HOLD_MS) return "limit" else limitedAt.remove(k) }
        if (cur == null) {
            stoppedAt[k]?.let { if (now() - it < ENDED_MS) return "ended" else stoppedAt.remove(k) }
            if (!ControlEdge.canShow(context)) return "no-indicator"
            return null
        }
        if (!ready) return "busy"
        // The edge must still be up (the overlay permission revoked, the service rebound, a window removed): no edge, no step.
        if (!edge.intact(context)) return "no-indicator"
        if (paused) return "paused"
        if (steps >= maxSteps || timeUp()) return "limit"
        return null
    }

    /**
     * Whether the step of [task] may still act, checked immediately before each effect (a click, a gesture, a text, an
     * app start, a setting): null, or `stopped` (the task ended: Stop, the service going, a limit), `paused` (the owner
     * touched the screen), or `no-indicator` (the edge is gone). A step that is told no does nothing.
     */
    fun checkpoint(task: Int): String? {
        val code = lock.withLock {
            when {
                active == null || taskId != task -> "stopped"
                paused -> "paused"
                timeUp() -> "stopped"
                !edge.intact(context) -> "no-indicator"
                else -> null
            }
        }
        return code
    }

    private fun timeUp() = now() - startedAt >= maxMinutes * 60_000L

    /**
     * Starts [source]'s task if it has none (the red edge and the banner are shown first, and the bot's panel is closed so
     * the app below it is what a read sees), or goes on with it. Null, or a refusal code: busy | no-indicator | limit |
     * paused | ended. No step may run unless this answered null.
     */
    fun begin(source: Source): String? {
        var mine = 0
        var refused: String? = null
        var overLimit = false
        var lostEdge = false
        lock.lock()
        try {
            refused = refusal(source)
            when {
                // A task that has used up its steps or minutes ends now; its source waits for Mini's next turn.
                refused == "limit" && active != null -> overLimit = true
                refused == "no-indicator" && active != null -> lostEdge = true
                refused != null -> {}
                active == source -> return null
                else -> {
                    active = source
                    steps = 0
                    paused = false
                    acted = false
                    ready = false
                    note = ""
                    startedAt = now()
                    lastStepAt = startedAt
                    permits.clear()
                    mine = ++taskId
                }
            }
        } finally {
            lock.unlock()
        }
        if (overLimit) finish("limit", true, null)
        if (lostEdge) finish("no edge", false, null)
        if (refused != null) return refused
        // The panel closes and the edge shows on the main thread; nothing runs until both are done.
        val shown = onMain(SHOW_WAIT_MS) {
            startHooks.forEach { runCatching { it() } }
            edge.show()
        } == true
        // Stopped or ended while the edge was going up: nothing may run (its hide is already queued behind the show).
        val outcome = lock.withLock {
            when {
                taskId != mine || active != source -> {
                    // Stopped while the edge went up, and no newer task: the edge that just showed comes down.
                    if (active == null) main.post { edge.hide() }
                    "ended"
                }
                !shown -> "no-indicator"
                else -> {
                    ready = true
                    null
                }
            }
        }
        if (outcome != null) {
            if (outcome == "no-indicator") clear("no edge", false)
            return outcome
        }
        main.removeCallbacks(tick)
        main.postDelayed(tick, TICK_MS)
        changed()
        return null
    }

    /** Whether an "ask" already answered yes for this task covers [scope] for [source]. */
    fun permitted(source: Source, scope: String): Boolean = lock.withLock { active == source && "${source.key()}:$scope" in permits }

    /** The owner said yes to the task question: it covers this task only. */
    fun permit(source: Source, scope: String) {
        lock.withLock { if (active == source) permits.add("${source.key()}:$scope") }
    }

    /**
     * Counts one step before it runs, or says why it may not: ended | busy | paused | limit. [act] says it acts (not only
     * reads) and [words] what it does, for the bot's panel. A step in flight must call [done] when it returns.
     */
    fun step(act: Boolean = false, words: String = ""): String? {
        var limit = false
        var lostEdge = false
        val code: String? = lock.withLock {
            if (active == null) return@withLock "ended"
            if (!ready) return@withLock "busy"
            if (!edge.intact(context)) {
                lostEdge = true
                return@withLock "no-indicator"
            }
            if (paused) return@withLock "paused"
            if (steps >= maxSteps || timeUp()) {
                limit = true
                return@withLock "limit"
            }
            if (inFlight || Approvals.waitingCount() > 0) return@withLock "busy"
            steps++
            lastStepAt = now()
            inFlight = true
            if (act) acted = true
            note = words
            null
        }
        if (limit) finish("limit", true, null) else if (lostEdge) finish("no edge", false, null) else if (code == null) changed()
        return code
    }

    /** The step that [step] counted has returned: the next may start. */
    fun done() {
        lock.withLock {
            inFlight = false
            lastStepAt = now()
        }
    }

    /**
     * The task ends ([reason] is only for the code's own reading: nothing shown or logged carries content). With [only],
     * only that source's task ends: Mini's turn ending does not end the PC's task, and the brain stopping does not either.
     */
    fun end(reason: String, only: Source? = null) = finish(reason, false, only)

    private fun finish(reason: String, limited: Boolean, only: Source?) {
        val ends = lock.withLock {
            // A limit hold lasts until Mini's turn ends.
            if (reason == "turn") limitedAt.remove(Source.Mini.key())
            val src = active
            src != null && (only == null || src == only)
        }
        if (ends) clear(reason, limited)
    }

    /** Stop from anywhere (the banner, the bot, Home, Permissions, the notification, the PC): ends now, wakes every wait. */
    fun stop() {
        lock.withLock {
            active?.let { stoppedAt[it.key()] = now() }
        }
        clear("stopped", false)
    }

    /** The accessibility service went off or was interrupted: the task ends, the edge goes. */
    fun serviceGone() = clear("service gone", false)

    private fun clear(reason: String, limited: Boolean) {
        val had = lock.withLock {
            val src = active
            if (src != null && limited) limitedAt[src.key()] = now()
            active = null
            ready = false
            paused = false
            steps = 0
            note = ""
            permits.clear()
            taskId++
            woke.signalAll()
            src != null
        }
        main.removeCallbacks(tick)
        // Nothing the last read held outlives the task.
        Screen.clear()
        // The edge comes down on the main thread, without waiting for it: Stop is never slow.
        main.post { edge.hide() }
        if (had) changed()
    }

    // ---- the owner's touch ----

    /**
     * The watcher saw a touch (ACTION_OUTSIDE, at [at] on the uptime clock). One that does not fall within a gesture
     * Mini dispatched (from 50 ms before it began to 150 ms after it ended) is the owner's, and pauses the task.
     */
    fun ownerTouched(at: Long) {
        val pause = lock.withLock {
            if (active == null || paused || !ready) return@withLock false
            if (at >= lastGestureStart - 50 && at <= lastGestureEnd + 150) return@withLock false
            // The owner's tap on a question of the app's own (Yes, No), or just after one, is the answer, not an interruption.
            if (Approvals.waitingCount() > 0 || SystemClock.uptimeMillis() - Approvals.lastAnsweredAt < ANSWER_GRACE_MS) return@withLock false
            paused = true
            pausedAt = now()
            true
        }
        if (pause) changed()
    }

    /** Go on, after the owner's own tap on the banner: steps run again. */
    fun resume() {
        val went = lock.withLock {
            if (active == null || !paused) return@withLock false
            paused = false
            lastStepAt = now()
            true
        }
        if (went) changed()
    }

    // ---- waiting ----

    /**
     * Waits until the screen has been quiet for 300 ms (counted from now at the earliest), but at most [maxMs] (never more
     * than 1,500). False when the task ended meanwhile (Stop, the service going, the limit): the step answers `stopped`.
     */
    fun waitSettled(maxMs: Long = SETTLE_MAX_MS): Boolean {
        val task = taskId
        val start = SystemClock.uptimeMillis()
        val cap = maxMs.coerceAtMost(SETTLE_MAX_MS)
        var settled = false
        lock.withLock {
            while (true) {
                if (active == null || taskId != task) break
                val t = SystemClock.uptimeMillis()
                val quiet = t - maxOf(MiniAccess.lastChange, start)
                if (quiet >= SETTLE_QUIET_MS || t - start >= cap) {
                    settled = true
                    break
                }
                val left = minOf(SETTLE_QUIET_MS - quiet, cap - (t - start), 50L).coerceAtLeast(1L)
                woke.await(left, TimeUnit.MILLISECONDS)
            }
        }
        return settled
    }

    /** Waits up to [ms] on [latch], or until the task [task] ends. True when the latch opened. */
    fun await(latch: CountDownLatch, ms: Long, task: Int): Boolean {
        val end = SystemClock.uptimeMillis() + ms
        while (true) {
            if (latch.await(25, TimeUnit.MILLISECONDS)) return true
            if (taskId != task || active == null) return false
            if (SystemClock.uptimeMillis() >= end) return false
        }
    }

    // ---- the clock ----

    /** Once a second while a task lives: the idle end (60 s with no step), the pause end (2 min) and the time limit. */
    private fun check(): Boolean {
        // alive, then why it ends (null: goes on), and whether that is a limit.
        val verdict = lock.withLock {
            if (active == null) return@withLock null
            val t = now()
            // A question waiting for the owner is not idleness.
            if (Approvals.waitingCount() > 0) lastStepAt = t
            when {
                timeUp() -> "limit" to true
                paused && t - pausedAt >= PAUSE_END_MS -> "paused too long" to false
                !inFlight && !paused && t - lastStepAt >= IDLE_MS -> "idle" to false
                else -> "" to false
            }
        } ?: return false
        if (verdict.first.isEmpty()) return true
        clear(verdict.first, verdict.second)
        return false
    }

    // ---- telling others ----

    /** Calls [fn] whenever the task begins, changes (a step, a pause) or ends, from any thread. Returns the way to stop. */
    fun onChange(fn: () -> Unit): () -> Unit {
        listeners.add(fn)
        return { listeners.remove(fn) }
    }

    /** Calls [fn] on the main thread when a task begins, before the edge shows (the bot's panel closes). */
    fun onStart(fn: () -> Unit): () -> Unit {
        startHooks.add(fn)
        return { startHooks.remove(fn) }
    }

    private fun changed() {
        listeners.forEach { runCatching { it() } }
        main.post { edge.refresh() }
    }

    /** Runs [block] on the main thread and waits for it, at most [ms]; null when it failed or did not finish in time. */
    private fun <T> onMain(ms: Long, block: () -> T): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return runCatching(block).getOrNull()
        val out = AtomicReference<T?>()
        val done = CountDownLatch(1)
        main.post {
            out.set(runCatching(block).getOrNull())
            done.countDown()
        }
        return if (done.await(ms, TimeUnit.MILLISECONDS)) out.get() else null
    }

    companion object {
        /** The owner's Stop of a source's task keeps that source out for this long, so a quick retry does not restart it. */
        const val ENDED_MS = 10_000L
        const val IDLE_MS = 60_000L
        const val PAUSE_END_MS = 120_000L
        /** After a task ended on a limit, its source stays refused until Mini's turn ends, or this long. */
        const val LIMIT_HOLD_MS = 300_000L
        /** A touch within this long of the owner answering a question is the answer itself. */
        const val ANSWER_GRACE_MS = 1_500L
        const val SETTLE_QUIET_MS = 300L
        const val SETTLE_MAX_MS = 1_500L
        private const val TICK_MS = 1_000L
        private const val SHOW_WAIT_MS = 2_500L
    }
}
