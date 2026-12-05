package app.minihub.phone.hands

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Path
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import app.minihub.phone.Phone
import app.minihub.phone.collect.NotesListener
import app.minihub.phone.consent.MiniGate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject

/** One phone action, planned: what it needs from the judges, the question for the owner, and how to do it. */
sealed interface Step {
    /**
     * An action that can be tried. [scope] is the scope whose switch decides; [risk] is `read`, `act` or `important`;
     * [taskScoped] says it belongs to a control task; [needsService] that it needs the accessibility service;
     * [question] is what the owner is asked when the switch says ask (the task question, or the exact send or buy
     * question for an `important` step); [title] is the `mini_action` title. [run] does it, off the main thread, after the
     * judge has said yes and [Control] has counted the step.
     */
    data class Run(
        val name: String,
        val scope: String,
        val risk: String,
        val taskScoped: Boolean,
        val needsService: Boolean,
        val question: String,
        val title: String,
        val run: () -> Outcome,
    ) : Step

    /** The arguments or the target were not right: [code] is bad-args | closed | not-found | no-service. */
    data class Bad(val code: String, val error: String) : Step
}

/** What a step answered: the words for Mini, a picture (a JPEG) when one was taken, JSON data, and a code when it did not work. */
data class Outcome(val text: String, val image: ByteArray? = null, val json: JSONObject? = null, val code: String? = null)

/**
 * The one implementation of every phone action, for both judges: "Mini on this phone" ([MiniGate], for Mini's `phone_*`
 * tools) and "From my PC" (`link/Commands`). [plan] checks the arguments and works out the risk without reading the
 * screen afresh (a tap looks only at what the task's last look held); [Step.Run.run] does the step, one at a time,
 * under [Control]: it checks the active window and the target's window against [Closed] first, never taps by a gesture
 * where a node can be clicked, never touches the app's own windows, and answers with the screen read back.
 */
class Actions(private val phone: Phone) {
    private val control get() = phone.control
    private val context: Context get() = phone.context
    private val main = Handler(Looper.getMainLooper())

    /** The task and scale of the last picture look: x and y of a tap are in that picture's pixels. */
    @Volatile private var pictureTask = 0
    @Volatile private var pictureScale = 1f

    /** A step that cannot go on: carries what the owner's judge or Mini is told. */
    private class Refusal(val outcome: Outcome) : Exception(null, null, false, false)

    private class BadArgs : Exception(null, null, false, false)

    private fun fail(code: String, text: String): Nothing = throw Refusal(Outcome(text, code = code))

    fun plan(name: String, args: JSONObject, source: Source): Step = try {
        when (name) {
            "screen_read" -> run(name, SCREEN, "read", true, taskQuestion(source), "Read the screen") { look(false) }
            "screenshot" -> run(name, SCREEN, "read", true, taskQuestion(source), "Took a picture of the screen") { look(true) }
            "open_app" -> openApp(args, source)
            "tap" -> tap(args, source)
            "type" -> typeText(args, source)
            "swipe" -> swipe(args, source)
            "key" -> key(args, source)
            "dismiss" -> dismiss(args, source)
            "set" -> set(args, source)
            else -> Step.Bad("bad-args", BAD_ACT)
        }
    } catch (e: BadArgs) {
        Step.Bad("bad-args", if (name == "set") BAD_SET else BAD_ACT)
    }

    private fun run(name: String, scope: String, risk: String, needsService: Boolean, question: String, title: String, body: () -> Outcome) =
        Step.Run(name, scope, risk, true, needsService, question, title, guarded(body))

    /** Runs a step's body; a refusal inside it is its answer, and a step whose task ended meanwhile answers `stopped`. */
    private fun guarded(body: () -> Outcome): () -> Outcome = {
        val task = control.taskId
        stepTask.set(task)
        val out = try {
            body()
        } catch (r: Refusal) {
            r.outcome
        } finally {
            stepTask.remove()
        }
        if (!alive(task)) {
            Screen.clear()
            stopped()
        } else out
    }

    private fun alive(task: Int) = control.active != null && control.taskId == task

    /** The task of the step this thread is running (set by [guarded]). */
    private val stepTask = ThreadLocal<Int>()

    /**
     * Called immediately before every effect (a click, a gesture, a text, an app start, a setting): when Stop, the owner's
     * touch, the time limit, the service going or the edge going came after the step was counted, nothing is done.
     */
    private fun proceed() {
        val task = stepTask.get() ?: control.taskId
        when (control.checkpoint(task)) {
            null -> {}
            "paused" -> fail("paused", MiniGate.PAUSED)
            "no-indicator" -> fail("no-indicator", MiniGate.NO_INDICATOR)
            else -> fail("stopped", ENDED)
        }
    }

    private fun stopped() = Outcome(ENDED, code = "stopped")

    private fun who(source: Source) = if (source == Source.Mini) "Mini" else "Your PC"

    /** The question that covers a whole task (once per task, at most the limits the owner set). */
    private fun taskQuestion(source: Source) =
        "${who(source)} wants to use this phone for you: read the screen, open apps, tap and type, one step at a time, " +
            "for up to ${control.maxMinutes} minutes or ${control.maxSteps} steps. A red edge shows while it does. Allow?"

    // ---- arguments ----

    private fun int(a: JSONObject, key: String): Int? = when (val v = a.opt(key)) {
        null, JSONObject.NULL -> null
        is Int -> v
        is Long -> v.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt() ?: throw BadArgs()
        is Double -> v.takeIf { it == Math.floor(it) && Math.abs(it) < Int.MAX_VALUE }?.toInt() ?: throw BadArgs()
        else -> throw BadArgs()
    }

    private fun str(a: JSONObject, key: String): String? = when (val v = a.opt(key)) {
        null, JSONObject.NULL -> null
        is String -> v
        else -> throw BadArgs()
    }

    // ---- reading ----

    /** The screen as numbered lines, and with [picture] a JPEG of it too. A closed place is read as nothing. */
    private fun look(picture: Boolean): Outcome {
        val access = MiniAccess.on ?: fail("no-service", MiniGate.NO_SERVICE)
        val never = access.never()
        val scale = if (picture) shotScale(access) else 1f
        val r = Screen.read(access, never, positions = picture, scale = scale)
        unreadable(r)
        if (!picture) return Outcome(r.text)
        val task = control.taskId
        val shot = takePicture(access, task)
        if (shot == null) {
            // Nothing can use the positions without a picture: the text is read again without them.
            val plain = Screen.read(access, never)
            return Outcome((if (plain.error == null && plain.closedWhy == null) plain.text else r.text) + "\n" + NO_PICTURE)
        }
        pictureTask = task
        pictureScale = scale
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            .also { BitmapFactory.decodeByteArray(shot, 0, shot.size, it) }
        return Outcome(r.text + "\n" + "A picture of the screen is attached (${size.outWidth} x ${size.outHeight} pixels). The (x,y) after a line, and the x and y of a tap, are in the picture's pixels.", shot)
    }

    /** Stops a step when a read says nothing can be read or acted on: closed place, service off, or no screen. */
    private fun unreadable(r: ScreenRead) {
        when {
            r.error == Screen.NO_SERVICE -> fail("no-service", MiniGate.NO_SERVICE)
            r.error != null -> fail("failed", NO_SCREEN)
            r.closedWhy != null -> fail("closed", MiniGate.closedText(r.app.ifBlank { "this place" }, r.closedWhy))
        }
    }

    private fun takePicture(access: MiniAccess, task: Int): ByteArray? {
        val latch = CountDownLatch(1)
        val got = AtomicReference<ByteArray?>()
        Screen.picture(access) {
            got.set(it)
            latch.countDown()
        }
        return if (control.await(latch, PICTURE_WAIT_MS, task)) got.get() else null
    }

    /** What a picture's pixels are to the screen's: the picture's long side is at most 1,280 pixels. */
    private fun shotScale(access: MiniAccess): Float {
        val b = access.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        val long = maxOf(b.width(), b.height())
        return if (long > PICTURE_SIDE) PICTURE_SIDE.toFloat() / long else 1f
    }

    /** After a step: waits for the screen to settle, then reads it back. */
    private fun after(words: String): Outcome {
        val task = control.taskId
        if (!control.waitSettled()) return stopped()
        val access = MiniAccess.on ?: return Outcome("Done: $words. The screen cannot be read now: ${MiniGate.NO_SERVICE}")
        val r = access.let { Screen.read(it, it.never()) }
        if (!alive(task)) {
            Screen.clear()
            return stopped()
        }
        val screen = when {
            r.error == Screen.NO_SERVICE -> MiniGate.NO_SERVICE
            r.error != null -> NO_SCREEN
            r.closedWhy != null -> "It is ${r.app.ifBlank { "a place" }} now, a closed place (${r.closedWhy}). Mini does not read or act there."
            else -> r.text
        }
        return Outcome("Done: $words. The screen now:\n$screen")
    }

    // ---- the place a step works in ----

    private class Here(val access: MiniAccess, val never: Set<String>?, val target: MiniAccess.Target)

    /** The service and its active window, checked against the closed places. Refuses when either is not there. */
    private fun here(): Here {
        val access = MiniAccess.on ?: fail("no-service", MiniGate.NO_SERVICE)
        val never = access.never()
        val t = access.target() ?: fail("failed", NO_SCREEN)
        Closed.why(t.pkg, never)?.let { fail("closed", MiniGate.closedText(appLabel(t.pkg), it)) }
        return Here(access, never, t)
    }

    private fun unlocked() {
        if (context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) fail("failed", LOCKED)
    }

    /**
     * A node a step will use is still there, in the active window (not another pane or a heads-up), in an open place, and
     * not a password field. Otherwise the step stops and nothing is done.
     */
    private fun usable(h: Here, node: AccessibilityNodeInfo) {
        if (!node.refresh()) fail("not-found", NOT_FOUND)
        if (node.windowId != h.target.root.windowId) fail("not-found", NOT_FOUND)
        Closed.why(node.packageName?.toString(), h.never)?.let { fail("closed", MiniGate.closedText(appLabel(node.packageName?.toString()), it)) }
        if (Screen.isPassword(node)) fail("closed", Closed.PASSWORD_FIELD)
    }

    private fun appLabel(pkg: String?): String {
        if (pkg.isNullOrBlank()) return "this place"
        val pm = context.packageManager
        return try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))).toString().trim().ifEmpty { pkg }
        } catch (e: PackageManager.NameNotFoundException) {
            pkg
        } catch (e: RuntimeException) {
            pkg
        }
    }

    /** The nodes of the task's last look: nothing else is ever used as a target. Null when there is no look yet. */
    private fun held(): Screen.Held? = Screen.last

    private fun heldNode(index: Int): AccessibilityNodeInfo {
        val h = held() ?: fail("not-found", NOT_FOUND)
        return h.nodes.getOrNull(index - 1) ?: fail("not-found", NOT_FOUND)
    }

    // ---- open_app ----

    private class AppRow(val label: String, val pkg: String, val intent: Intent)

    private fun openApp(args: JSONObject, source: Source): Step {
        val app = str(args, "app")?.trim()
        if (app.isNullOrEmpty() || app.length > 60) throw BadArgs()
        return run("open_app", CONTROL, "act", false, taskQuestion(source), "Opened an app") { open(app) }
    }

    private fun launchables(): List<AppRow> {
        val pm = context.packageManager
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(0)).map { ri ->
            AppRow(ri.loadLabel(pm).toString().trim(), ri.activityInfo.packageName, Intent(query).setClassName(ri.activityInfo.packageName, ri.activityInfo.name))
        }
    }

    private fun open(app: String): Outcome {
        unlocked()
        // Apps on the never list are left out of the matching: they are not named in "Several apps match", and asking for one
        // answers like an app that is not there, so Mini cannot probe which banking apps are installed. (With the list
        // unreadable every app is closed, and the closed answer below says so.)
        val never = phone.never.allOrNull()
        val rows = launchables().filter { never == null || it.pkg !in never }
        val exact = rows.filter { it.label.equals(app, ignoreCase = true) }
        val partial = rows.filter { it.label.contains(app, ignoreCase = true) }
        val chosen: AppRow? = when {
            exact.size == 1 -> exact[0]
            exact.size > 1 -> fail("not-found", several(exact))
            partial.size == 1 -> partial[0]
            partial.size > 1 -> fail("not-found", several(partial))
            else -> null
        }
        val intent: Intent
        val pkg: String
        val label: String
        if (chosen != null) {
            intent = chosen.intent
            pkg = chosen.pkg
            label = chosen.label
        } else if (app.lowercase().removePrefix("the ") == "camera") {
            val camera = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            val found = context.packageManager.resolveActivity(camera, PackageManager.ResolveInfoFlags.of(0))
                ?: fail("not-found", "This phone has no camera app Mini can open.")
            intent = camera.setClassName(found.activityInfo.packageName, found.activityInfo.name)
            pkg = found.activityInfo.packageName
            label = appLabel(pkg)
        } else {
            fail("not-found", "No app on this phone matches \"$app\". Say which app, or look at the screen.")
        }
        Closed.why(pkg, never)?.let { fail("closed", MiniGate.closedText(label, it)) }
        // The edge is on screen, so Android lets the service (or, with it off, the app) start another app's screen.
        val starter: Context = MiniAccess.on ?: context
        proceed()
        try {
            starter.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            fail("failed", "The phone would not open $label. Try again.")
        }
        return after("opened $label")
    }

    private fun several(rows: List<AppRow>): String =
        "Several apps match: ${rows.map { it.label }.distinct().take(8).joinToString(", ")}. Say which."

    // ---- tap ----

    /** The node a tap is for and the nearest clickable one (itself, or an ancestor), found in the task's last look. */
    private class Located(val node: AccessibilityNodeInfo, val click: AccessibilityNodeInfo?)

    private fun clickable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var n: AccessibilityNodeInfo? = node
        var up = 0
        while (n != null && up < 12) {
            if (n.isClickable) return n
            n = n.parent
            up++
        }
        return null
    }

    private fun label(n: AccessibilityNodeInfo): String? =
        n.text?.toString()?.takeIf { it.isNotBlank() } ?: n.contentDescription?.toString()?.takeIf { it.isNotBlank() }
            ?: n.viewIdResourceName?.substringAfterLast('/')?.substringAfterLast(':')?.takeIf { it.isNotBlank() }

    private fun like(n: AccessibilityNodeInfo): NodeLike =
        if (Screen.isPassword(n)) NodeLike(null, null, null, false)
        else NodeLike(n.text?.toString(), n.contentDescription?.toString(), n.viewIdResourceName, n.isClickable)

    private fun tap(args: JSONObject, source: Source): Step {
        val target = int(args, "target")
        val text = str(args, "text")
        val x = int(args, "x")
        val y = int(args, "y")
        val modes = listOf(target != null, text != null, x != null || y != null).count { it }
        if (modes != 1 || (x == null) != (y == null) || (target != null && target < 1)) throw BadArgs()
        if (text != null && (text.isBlank() || text.length > 100)) throw BadArgs()
        if (x != null && y != null) {
            if (x < 0 || y < 0) throw BadArgs()
            if (pictureTask == 0 || pictureTask != control.taskId) return Step.Bad("bad-args", NEEDS_PICTURE)
            // Decision (safer than the spec): a tap by coordinates is always `important`. Mini picks a point from a picture and
            // nothing says what is under it, so it could be a Send or a Pay button; it asks every time instead of guessing.
            val app = appLabel(held()?.pkg ?: MiniAccess.foreground)
            val ask = "${who(source)} wants to tap a point on the screen in $app (x $x, y $y in the picture). " +
                "It cannot tell what is there, so it asks. Allow?"
            return run("tap", CONTROL, "important", true, ask, "Tapped") { tapPoint(x, y) }
        }
        // A tap by number or by words works on what the task's last look held; there is none before the first look.
        val held = held()
        if (control.active != source || held == null) return Step.Bad("not-found", NOT_FOUND)
        val found: Located = try {
            if (target != null) located(held.nodes.getOrNull(target - 1) ?: return Step.Bad("not-found", NOT_FOUND))
            else findByWords(held, text!!.trim()) ?: return Step.Bad("not-found", NOT_FOUND)
        } catch (r: Refusal) {
            return Step.Bad(r.outcome.code ?: "not-found", r.outcome.text)
        }
        val important = classify(source, found, held)
        val risk = if (important != null) "important" else "act"
        return run("tap", CONTROL, risk, true, important ?: taskQuestion(source), "Tapped") { tapNode(found, important != null, source) }
    }

    private fun located(node: AccessibilityNodeInfo): Located {
        if (!node.refresh()) fail("not-found", NOT_FOUND)
        return Located(node, clickable(node))
    }

    /** The one clickable thing whose text or description is [words] (any case), among the nodes of the last look. */
    private fun findByWords(held: Screen.Held, words: String): Located? {
        val matches = ArrayList<Located>()
        for (n in held.nodes) {
            val own = listOf(n.text?.toString(), n.contentDescription?.toString()).any { it != null && it.trim().equals(words, ignoreCase = true) }
            if (!own || Screen.isPassword(n)) continue
            val click = clickable(n) ?: continue
            if (matches.none { it.click == click }) matches.add(Located(n, click))
        }
        if (matches.isEmpty()) return null
        if (matches.size > 1) fail("not-found", "Several things say \"$words\": use target with a number from phone_look.")
        return located(matches[0].node)
    }

    /**
     * The exact question when tapping this may send something, or buy something, else null. A target (the node, or its
     * nearest clickable ancestor) whose text, description or id has a send word asks; so does any tap on a screen that
     * looks like a payment or a purchase.
     */
    private fun classify(source: Source, found: Located, held: Screen.Held): String? {
        val nodes = listOfNotNull(found.node, found.click).distinct()
        val sends = nodes.any { Closed.looksLikeSend(like(it)) }
        val pays = !sends && Closed.looksLikePayment(held.pkg, held.nodes.map { like(it) })
        if (!sends && !pays) return null
        val label = (label(found.click ?: found.node) ?: "this button").take(100)
        val app = appLabel(held.pkg)
        if (pays) return "${who(source)} wants to tap \"$label\" in $app. This screen looks like a payment or a purchase. Allow?"
        val box = boxText(found.node, held).let { if (it.length > MAX_BOX) it.take(MAX_BOX) + "…" else it }
        val chat = MiniAccess.on?.target()?.title?.takeIf { it.isNotBlank() }?.take(100) ?: "(unknown)"
        return "${who(source)} wants to tap \"$label\" in $app, which may send something. The message box says: \"$box\". The chat is: \"$chat\". Allow?"
    }

    /** The text of the focused edit field, else of the nearest one on screen, else "(empty)". Never a password field. */
    private fun boxText(near: AccessibilityNodeInfo, held: Screen.Held): String {
        val focused = runCatching { near.window?.root?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()?.takeIf { it.isEditable }
        val field = focused ?: nearestEditable(near, held)
        if (field == null || Screen.isPassword(field)) return "(empty)"
        val t = if (field.isShowingHintText) "" else field.text?.toString().orEmpty()
        return t.ifBlank { "(empty)" }
    }

    private fun nearestEditable(near: AccessibilityNodeInfo, held: Screen.Held): AccessibilityNodeInfo? {
        val at = android.graphics.Rect().also { near.getBoundsInScreen(it) }
        return held.nodes.filter { it.isEditable }.minByOrNull { n ->
            val r = android.graphics.Rect().also { n.getBoundsInScreen(it) }
            val dx = (r.centerX() - at.centerX()).toLong()
            val dy = (r.centerY() - at.centerY()).toLong()
            dx * dx + dy * dy
        }
    }

    private fun tapNode(found: Located, planned: Boolean, source: Source): Outcome {
        unlocked()
        val h = here()
        usable(h, found.node)
        val click = found.click ?: fail("not-found", NOT_TAPPABLE)
        usable(h, click)
        // The screen may have changed since the step was planned: a tap that now looks like a send or a buy was not
        // asked about, so it does not run.
        if (!planned) {
            val held = held() ?: fail("not-found", NOT_FOUND)
            if (classify(source, Located(found.node, click), held) != null) fail("failed", CHANGED)
        }
        proceed()
        if (!click.performAction(AccessibilityNodeInfo.ACTION_CLICK)) fail("failed", NO_RESPONSE)
        return after("tapped")
    }

    /** A tap by coordinates, after a picture look: refused over any window of the app, a closed place or the keyboard. */
    private fun tapPoint(px: Int, py: Int): Outcome {
        unlocked()
        val h = here()
        if (pictureTask == 0 || pictureTask != control.taskId) fail("bad-args", NEEDS_PICTURE)
        val (sx, sy) = onScreen(h, px, py)
        guard(h, sx, sy, sx, sy)
        if (!gesture(h.access, Path().apply { moveTo(sx.toFloat(), sy.toFloat()) }, TAP_MS)) fail("failed", NO_RESPONSE)
        return after("tapped")
    }

    private fun onScreen(h: Here, px: Int, py: Int): Pair<Int, Int> {
        val b = h.access.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        val scale = pictureScale.takeIf { it > 0f } ?: 1f
        val sx = (px / scale).toInt()
        val sy = (py / scale).toInt()
        if (sx < 0 || sy < 0 || sx >= b.width() || sy >= b.height()) fail("not-found", "That point is not on the screen.")
        return sx to sy
    }

    /** A gesture from (x1, y1) to (x2, y2) must stay clear of the app's own windows and of every closed place. */
    private fun guard(h: Here, x1: Int, y1: Int, x2: Int, y2: Int) {
        if (OwnWindows.crosses(x1, y1, x2, y2)) fail("closed", MiniGate.closedText("the Mini app", Closed.THIS_APP))
        for ((x, y) in listOf(x1 to y1, (x1 + x2) / 2 to (y1 + y2) / 2, x2 to y2)) {
            h.access.closedAt(h.never, x, y)?.let { fail("closed", MiniGate.closedText("that part of the screen", it)) }
        }
    }

    /**
     * Dispatches a gesture and waits for it to end (at most its length and 700 ms; a Stop ends the wait). The time it
     * began and ends is told to [Control] first: a click that comes then is never counted as the owner's finger, and the
     * owner's touch watcher does not take the gesture for a touch.
     */
    private fun gesture(access: AccessibilityService, path: Path, ms: Long): Boolean {
        val task = control.taskId
        val started = SystemClock.uptimeMillis()
        control.lastGestureStart = started
        control.lastGestureEnd = started + ms + GESTURE_SLACK_MS
        proceed()
        val done = CountDownLatch(1)
        val ok = AtomicBoolean(false)
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build()
        val taken = access.dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                ok.set(true)
                done.countDown()
            }

            override fun onCancelled(gestureDescription: GestureDescription?) = done.countDown()
        }, main)
        if (!taken) return false
        control.await(done, ms + GESTURE_WAIT_MS, task)
        // Never earlier than the gesture's own planned end, even when a Stop cut the wait short.
        control.lastGestureEnd = maxOf(SystemClock.uptimeMillis(), started + ms + GESTURE_SLACK_MS)
        return ok.get()
    }

    // ---- type ----

    private fun typeText(args: JSONObject, source: Source): Step {
        val text = str(args, "text")
        if (text.isNullOrEmpty() || text.length > 1_000) throw BadArgs()
        val target = int(args, "target")
        if (target != null && target < 1) throw BadArgs()
        val clear = when (val c = args.opt("clear")) {
            null, JSONObject.NULL -> false
            is Boolean -> c
            else -> throw BadArgs()
        }
        return run("type", CONTROL, "act", true, taskQuestion(source), "Typed") {
            unlocked()
            val h = here()
            val node = (if (target != null) heldNode(target) else h.target.root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT))
                ?: fail("not-found", "No text box is selected. Tap one first, or use target with a number from phone_look.")
            usable(h, node)
            if (!node.isEditable) fail("not-found", "That is not a text box.")
            val old = if (clear || node.isShowingHintText) "" else node.text?.toString().orEmpty()
            val set = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, old + text) }
            proceed()
            if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, set)) fail("failed", NO_RESPONSE)
            after("typed the text")
        }
    }

    // ---- swipe ----

    private fun swipe(args: JSONObject, source: Source): Step {
        val dir = str(args, "direction")?.takeIf { it in setOf("up", "down", "left", "right") } ?: throw BadArgs()
        val target = int(args, "target")
        if (target != null && target < 1) throw BadArgs()
        return run("swipe", CONTROL, "act", true, taskQuestion(source), "Swiped") {
            unlocked()
            val h = here()
            // "up" and "left" are the way a finger goes: the content moves on to what comes next.
            val forward = dir == "up" || dir == "left"
            val node = if (target != null) heldNode(target) else held()?.nodes?.firstOrNull { it.isScrollable }
            if (node != null) {
                usable(h, node)
                if (!node.isScrollable) fail("not-found", "That does not scroll.")
                proceed()
                val moved = node.performAction(if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                return@run after(if (moved) "swiped $dir" else "swiped $dir, but nothing moved")
            }
            val b = h.access.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
            val cx = b.width() / 2
            val cy = b.height() / 2
            val third = b.height() / 6
            val wide = b.width() / 6
            val (x1, y1, x2, y2) = when (dir) {
                "up" -> listOf(cx, cy + third, cx, cy - third)
                "down" -> listOf(cx, cy - third, cx, cy + third)
                "left" -> listOf(cx + wide, cy, cx - wide, cy)
                else -> listOf(cx - wide, cy, cx + wide, cy)
            }
            guard(h, x1, y1, x2, y2)
            val path = Path().apply {
                moveTo(x1.toFloat(), y1.toFloat())
                lineTo(x2.toFloat(), y2.toFloat())
            }
            if (!gesture(h.access, path, SWIPE_MS)) fail("failed", NO_RESPONSE)
            after("swiped $dir")
        }
    }

    // ---- key ----

    private fun key(args: JSONObject, source: Source): Step {
        val k = str(args, "key")
        val (global, title, words) = when (k) {
            "back" -> Triple(AccessibilityService.GLOBAL_ACTION_BACK, "Pressed back", "pressed back")
            "home" -> Triple(AccessibilityService.GLOBAL_ACTION_HOME, "Pressed home", "pressed home")
            "recents" -> Triple(AccessibilityService.GLOBAL_ACTION_RECENTS, "Opened recent apps", "opened recent apps")
            else -> throw BadArgs()
        }
        return run("key", CONTROL, "act", true, taskQuestion(source), title) {
            val h = here()
            proceed()
            if (!h.access.performGlobalAction(global)) fail("failed", NO_RESPONSE)
            after(words)
        }
    }

    // ---- dismiss ----

    private fun dismiss(args: JSONObject, source: Source): Step {
        val ref = int(args, "ref")
        if (ref == null || ref < 1) throw BadArgs()
        return run("dismiss", CONTROL, "act", false, taskQuestion(source), "Dismissed a notification") {
            // Only a notification the record holds, which the phone still shows: its app is judged like any other.
            val row = phone.record.after((ref - 1).toLong(), 1).firstOrNull { it.seq == ref.toLong() && (it.event.type == "notification" || it.event.type == "chat") }
                ?: fail("not-found", NOTIFICATION_GONE)
            val data = runCatching { JSONObject(row.event.data ?: "{}") }.getOrDefault(JSONObject())
            val key = data.optString("notificationKey").takeIf { it.isNotBlank() } ?: fail("not-found", NOTIFICATION_GONE)
            val pkg = data.optString("package").takeIf { it.isNotBlank() }
            Closed.why(pkg, phone.never.allOrNull())?.let { fail("closed", MiniGate.closedText(appLabel(pkg), it)) }
            val listener = NotesListener.current ?: fail("failed", NO_NOTES)
            val live = try {
                listener.activeNotifications.any { it.key == key }
            } catch (e: RuntimeException) {
                fail("failed", NO_NOTES)
            }
            if (!live) fail("not-found", NOTIFICATION_GONE)
            proceed()
            try {
                listener.cancelNotification(key)
            } catch (e: RuntimeException) {
                fail("failed", NO_NOTES)
            }
            Outcome("Done: dismissed the notification.")
        }
    }

    // ---- set ----

    private fun set(args: JSONObject, source: Source): Step {
        fun onOff(key: String): Boolean? = when (val v = str(args, key)) {
            null -> null
            "on" -> true
            "off" -> false
            else -> throw BadArgs()
        }
        val dnd = onOff("dnd")
        val torch = onOff("torch")
        val ringer = str(args, "ringer")?.also { if (it !in setOf("normal", "vibrate", "silent")) throw BadArgs() }
        var auto = false
        var percent: Int? = null
        when (val b = args.opt("brightness")) {
            null, JSONObject.NULL -> {}
            is String -> if (b == "auto") auto = true else throw BadArgs()
            else -> percent = int(args, "brightness")?.also { if (it !in 0..100) throw BadArgs() }
        }
        if (dnd == null && torch == null && ringer == null && !auto && percent == null) throw BadArgs()
        return run("set", CONTROL, "act", false, taskQuestion(source), "Changed a phone setting") {
            val parts = ArrayList<String>()
            val nm = context.getSystemService(NotificationManager::class.java)
            if (dnd != null) {
                if (!nm.isNotificationPolicyAccessGranted) fail("failed", NO_DND)
                // "On" lets alarms and priority callers through; the owner's own Do Not Disturb rules say who.
                proceed()
                nm.setInterruptionFilter(if (dnd) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                parts += "Do Not Disturb is ${if (dnd) "on" else "off"}."
            }
            if (ringer != null) {
                if (ringer == "silent" && !nm.isNotificationPolicyAccessGranted) fail("failed", NO_DND)
                val audio = context.getSystemService(AudioManager::class.java)
                proceed()
                try {
                    audio.ringerMode = when (ringer) {
                        "silent" -> AudioManager.RINGER_MODE_SILENT
                        "vibrate" -> AudioManager.RINGER_MODE_VIBRATE
                        else -> AudioManager.RINGER_MODE_NORMAL
                    }
                } catch (e: SecurityException) {
                    fail("failed", NO_DND)
                }
                parts += "The ringer is on $ringer."
            }
            if (torch != null) {
                val cm = context.getSystemService(CameraManager::class.java)
                try {
                    val id = cm.cameraIdList.firstOrNull { cam ->
                        val c = cm.getCameraCharacteristics(cam)
                        c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK &&
                            c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                    } ?: fail("failed", "This phone has no torch Mini can use.")
                    proceed()
                    cm.setTorchMode(id, torch)
                } catch (e: CameraAccessException) {
                    fail("failed", "The torch could not be changed. Another app may be using the camera.")
                } catch (e: IllegalArgumentException) {
                    fail("failed", "The torch could not be changed. Another app may be using the camera.")
                }
                parts += "The torch is ${if (torch) "on" else "off"}."
            }
            if (auto || percent != null) {
                if (!Settings.System.canWrite(context)) fail("failed", NO_WRITE)
                val cr = context.contentResolver
                proceed()
                try {
                    if (auto) {
                        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                        parts += "Brightness is automatic."
                    } else {
                        val p = percent ?: 0
                        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (p * 255 / 100).coerceIn(1, 255))
                        parts += "Brightness is $p%."
                    }
                } catch (e: SecurityException) {
                    fail("failed", NO_WRITE)
                }
            }
            // A setting answers with its words only: no screen is read.
            Outcome(parts.joinToString(" "))
        }
    }

    companion object {
        const val SCREEN = "phone.screen.read"
        const val CONTROL = "phone.control"

        const val BAD_ACT = "phone_act needs action: open_app, tap, type, swipe, key or dismiss, and what it acts on (target from phone_look, or text)."
        const val BAD_SET = "phone_set needs at least one of dnd (on or off), ringer (normal, vibrate or silent), torch (on or off) and brightness (0 to 100, or auto)."
        const val NOT_FOUND = "Nothing on the screen matches that. Look again with phone_look and use a number from it."
        const val NEEDS_PICTURE = "x and y work only after a phone_look with picture: true in this task. Look with a picture first."
        const val ENDED = "The owner stopped control on the phone. Do not start again unless they ask."
        const val LOCKED = "The phone is locked. The owner unlocks it, then ask again."
        const val NO_SCREEN = "Mini could not see a screen right now. Look again in a moment."
        const val NO_PICTURE = "No picture: a closed place, the bot's panel, a question or a card of Mini's is on screen, or Android would not take one. If the bot's panel is open, close it and look again; the bot itself may stay. The text above is still true."
        const val NOT_TAPPABLE = "That is not a button or a link, so it cannot be tapped. Use the number of one from phone_look."
        const val NO_RESPONSE = "The screen did not take that. Look again and try another way."
        const val CHANGED = "The screen changed before that tap. Look again with phone_look."
        const val NOTIFICATION_GONE = "That notification is gone."
        const val NO_NOTES = "Mini cannot reach the phone's notifications now. The owner can check Notification access in the Mini app, under Perms."
        const val NO_DND = "Mini needs Do Not Disturb access. The owner can allow it in the Mini app, under Perms."
        const val NO_WRITE = "Mini needs Modify system settings access. The owner can allow it in the Mini app, under Perms."

        private const val MAX_BOX = 1_000
        private const val PICTURE_SIDE = 1_280
        private const val PICTURE_WAIT_MS = 4_000L
        private const val TAP_MS = 60L
        private const val SWIPE_MS = 300L
        private const val GESTURE_SLACK_MS = 100L
        private const val GESTURE_WAIT_MS = 700L
    }
}
