package app.minihub.phone.collect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import app.minihub.phone.R
import app.minihub.phone.hands.MiniAccess
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** Which of the four controls a media session offers. */
class MediaCan(val play: Boolean, val pause: Boolean, val next: Boolean, val previous: Boolean)

/** One media session as the PC sees it: [status] is "playing", "paused" or "stopped". Text is cleaned (see [MediaWatcher.clean]). */
class MediaRow(val pkg: String, val app: String, val title: String, val artist: String, val status: String, val can: MediaCan)

/** A plain sentence for the owner, and whether it says the thing happened. */
class Said(val ok: Boolean, val text: String)

/**
 * The phone's music (docs/superpowers/specs/2026-12-10-mini-music-design.md): reads and controls the active media
 * sessions through the notification listener's access, and plays a song by name through the music app's own
 * "play from search". Titles are third-party text: cleaned here, kept in memory only, shown on the owner's screens.
 * Every call here may wait a little: none is made on the main thread.
 */
class MediaWatcher(private val shared: Shared) {
    /** The apps Mini never acts in (null while that list cannot be read: then none is allowed). Set by the phone. */
    @Volatile var never: () -> Set<String>? = { emptySet() }

    /** Stopped on this phone: a wait for a song to start ends. Set by the phone. */
    @Volatile var stopped: () -> Boolean = { false }

    private val context: Context get() = shared.context
    private val component: ComponentName get() = ComponentName(context, NotesListener::class.java)

    /** Whether the owner has given Mini notification access, which is the only way to read the media sessions. */
    fun hasAccess(): Boolean =
        runCatching { context.getSystemService(NotificationManager::class.java)?.isNotificationListenerAccessGranted(component) }
            .getOrNull() == true

    private fun controllers(): List<MediaController> {
        if (!hasAccess()) return emptyList()
        // Apps on the never list are neither read nor controlled; with the list unreadable every app is closed.
        val never = never() ?: return emptyList()
        return try {
            context.getSystemService(MediaSessionManager::class.java)?.getActiveSessions(component).orEmpty().filter { it.packageName !in never }
        } catch (e: RuntimeException) {
            Log.w(TAG, "sessions: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    /** Every active session, the one Android ranks first on top. Empty (never an error) without notification access. */
    fun sessions(): List<MediaRow> = controllers().map(::row)

    private fun row(c: MediaController): MediaRow {
        val md = c.metadata
        val ps = c.playbackState
        val actions = ps?.actions ?: 0L
        fun has(vararg flags: Long) = flags.any { actions and it != 0L }
        val status = when (ps?.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING, PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING,
            PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS, PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> "playing"
            PlaybackState.STATE_PAUSED -> "paused"
            else -> "stopped"
        }
        return MediaRow(
            pkg = c.packageName,
            app = label(c.packageName),
            title = clean(md?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) ?: md?.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_TITLE)),
            artist = clean(
                md?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?: md?.getString(android.media.MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            ),
            status = status,
            can = MediaCan(
                play = has(PlaybackState.ACTION_PLAY, PlaybackState.ACTION_PLAY_PAUSE),
                pause = has(PlaybackState.ACTION_PAUSE, PlaybackState.ACTION_PLAY_PAUSE),
                next = has(PlaybackState.ACTION_SKIP_TO_NEXT),
                previous = has(PlaybackState.ACTION_SKIP_TO_PREVIOUS),
            ),
        )
    }

    /** The app's name as the launcher shows it; its package name when Android will not say. */
    private fun label(pkg: String): String = try {
        val pm = context.packageManager
        clean(pm.getApplicationLabel(pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))).toString(), 60).ifEmpty { pkg }
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }

    // ---- the answers the PC gets ----

    /**
     * `media_now`: the sessions, and a sentence. The playing row (the first one) also carries `art`, a small album picture (see [art]) when
     * the player has one: only here, never in a control or play reply, and with no memory of what was sent before.
     */
    fun now(): String = answer(withArt = true) {
        if (!hasAccess()) return@answer Said(false, NEEDS_ACCESS)
        val rows = sessions()
        val playing = rows.firstOrNull { it.status == "playing" }
        Said(true, if (playing != null) "${describe(playing)} is playing." else if (rows.isEmpty()) "Nothing is playing." else "Nothing is playing; ${describe(rows[0])} is paused.")
    }

    /** `media_control`: [action] is play, pause, next or previous. */
    fun controlAnswer(args: JSONObject): String = answer { control(null, args.optString("action")) }

    /** `media_play`: [args] hold `query` and optionally `app`. */
    fun playAnswer(args: JSONObject): String = answer { play(args.optString("query"), args.optString("app").ifEmpty { null }) }

    /** The answer as the hub reads it: `{ok, text, sessions}`. Whatever goes wrong here is a plain `ok:false`, never a throw. */
    private fun answer(withArt: Boolean = false, block: () -> Said): String {
        val said = try {
            block()
        } catch (e: RuntimeException) {
            Log.w(TAG, "media: ${e.javaClass.simpleName}")
            Said(false, "The phone could not do that.")
        }
        val rows = try {
            sessions()
        } catch (e: RuntimeException) {
            emptyList()
        }
        // The picture of the playing row, read once for this answer (never kept): the row the sentence is about.
        val playing = if (withArt) rows.firstOrNull { it.status == "playing" } else null
        val picture = if (playing != null) {
            try {
                controllers().firstOrNull { it.packageName == playing.pkg }?.let { art(it.metadata) }
            } catch (e: RuntimeException) {
                null
            }
        } else null
        return JSONObject().put("ok", said.ok).put("text", said.text).put("sessions", JSONArray().apply {
            rows.forEach { r -> put(json(r).also { if (r === playing && picture != null) it.put("art", picture) }) }
        }).toString()
    }

    /**
     * The song's picture as base64 of a 96 x 96 JPEG of at most [ART_MAX_BYTES], from the session's album art, else its art, else its
     * display icon; null when there is none or it will not fit. The picture is cut square from the middle, scaled down (never up past
     * its own size), and its quality stepped down until it fits. Kept nowhere.
     */
    private fun art(md: android.media.MediaMetadata?): String? {
        if (md == null) return null
        val source = listOf(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART, android.media.MediaMetadata.METADATA_KEY_ART, android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            .firstNotNullOfOrNull { key -> md.getBitmap(key)?.takeIf { it.width > 0 && it.height > 0 } } ?: return null
        val side = minOf(source.width, source.height)
        var square: Bitmap? = null
        var small: Bitmap? = null
        try {
            // Hardware bitmaps cannot be read back: copy to software first when needed.
            val readable = if (source.config == Bitmap.Config.HARDWARE) (source.copy(Bitmap.Config.ARGB_8888, false) ?: return null) else source
            square = Bitmap.createBitmap(readable, (readable.width - side) / 2, (readable.height - side) / 2, side, side)
            small = if (side > ART_SIDE) Bitmap.createScaledBitmap(square, ART_SIDE, ART_SIDE, true) else square
            for (quality in ART_QUALITIES) {
                val out = ByteArrayOutputStream()
                small.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (out.size() <= ART_MAX_BYTES) return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }
            return null
        } catch (e: RuntimeException) {
            Log.w(TAG, "art: ${e.javaClass.simpleName}")
            return null
        } catch (e: OutOfMemoryError) {
            return null
        } finally {
            if (small != null && small !== square) small.recycle()
            if (square != null && square !== source) square.recycle()
        }
    }

    private fun json(r: MediaRow) = JSONObject()
        .put("pkg", r.pkg).put("app", r.app).put("title", r.title).put("artist", r.artist).put("status", r.status)
        .put("can", JSONObject().put("play", r.can.play).put("pause", r.can.pause).put("next", r.can.next).put("previous", r.can.previous))

    private fun describe(r: MediaRow): String = when {
        r.title.isEmpty() -> r.app
        r.artist.isEmpty() -> "${r.title} (${r.app})"
        else -> "${r.title} by ${r.artist} (${r.app})"
    }

    // ---- control ----

    /**
     * Plays, pauses, or skips in the named app's session ([pkg]) or in the first one playing (for play: the first one).
     * Reads the state again afterwards and says what it now is; a control the app does not offer is not sent.
     */
    fun control(pkg: String?, action: String): Said {
        val verb = action.trim().lowercase()
        if (verb !in ACTIONS) return Said(false, "I can only play, pause, skip to the next or go back to the previous song.")
        if (!hasAccess()) return Said(false, NEEDS_ACCESS)
        val all = controllers()
        val c = if (!pkg.isNullOrBlank()) all.firstOrNull { it.packageName == pkg }
        else all.firstOrNull { row(it).status == "playing" } ?: if (verb == "play") all.firstOrNull() else null
        if (c == null) return Said(false, if (pkg.isNullOrBlank()) "Nothing is playing." else "Nothing is playing in ${label(pkg)}.")
        val before = row(c)
        val app = before.app
        val offered = when (verb) {
            "play" -> before.can.play
            "pause" -> before.can.pause
            "next" -> before.can.next
            else -> before.can.previous
        }
        if (!offered) return Said(false, "$app can't do $verb.")
        if (verb == "play" && before.status == "playing") return Said(true, "${named(before)} is already playing.")
        if (verb == "pause" && before.status != "playing") return Said(true, "${named(before)} is already paused.")
        if (stopped()) return Said(false, STOPPED)
        val t = c.transportControls
        when (verb) {
            "play" -> t.play()
            "pause" -> t.pause()
            "next" -> t.skipToNext()
            else -> t.skipToPrevious()
        }
        // The app answers a moment later: read again, up to two seconds, until it shows what was asked.
        var after = before
        val until = System.currentTimeMillis() + SETTLE_MS
        while (true) {
            // Stop ends the wait; nothing more is sent (the one control above is already out).
            if (stopped()) return Said(false, STOPPED)
            Thread.sleep(150)
            after = controllers().firstOrNull { it.packageName == before.pkg }?.let(::row) ?: after
            val done = when (verb) {
                "play" -> after.status == "playing"
                "pause" -> after.status != "playing"
                else -> after.title != before.title
            }
            if (done || System.currentTimeMillis() >= until) break
        }
        return when (verb) {
            "play" -> if (after.status == "playing") Said(true, "Playing ${named(after)}.") else Said(false, "I sent play, but $app still shows ${named(after)} ${after.status}.")
            "pause" -> if (after.status != "playing") Said(true, "Paused ${named(before)}.") else Said(false, "I sent pause, but $app still shows ${named(after)} playing.")
            "next" -> if (after.title != before.title) Said(true, "Skipped to ${named(after)}.") else Said(false, "I sent next, but $app still shows ${named(after)}.")
            else -> if (after.title != before.title) Said(true, "Went back to ${named(after)}.") else Said(false, "I sent previous, but $app still shows ${named(after)}.")
        }
    }

    /** The song for a sentence: its title, or the app's name when it gives none. */
    private fun named(r: MediaRow): String = r.title.ifEmpty { r.app }

    // ---- play a song by name ----

    private class Candidate(val label: String, val pkg: String)

    /** The apps that say they can play by search (Android's `MEDIA_PLAY_FROM_SEARCH`), minus the never list and Mini itself. */
    private fun candidates(): List<Candidate> {
        val pm = context.packageManager
        val found = pm.queryIntentActivities(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH), PackageManager.ResolveInfoFlags.of(0))
        val never = never() ?: return emptyList()
        return found.map { Candidate(clean(it.loadLabel(pm).toString(), 60).ifEmpty { it.activityInfo.packageName }, it.activityInfo.packageName) }
            .distinctBy { it.pkg }
            .filter { it.pkg !in never && it.pkg != context.packageName }
    }

    private fun several(rows: List<Candidate>): String =
        "Several apps match: ${rows.map { it.label }.distinct().take(8).joinToString(", ")}. Say which."

    private fun playIntent(pkg: String, query: String): Intent =
        Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
            .setPackage(pkg)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
            .putExtra(SearchManager.QUERY, query)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Plays [rawQuery] in [rawApp] (or, with none named, the app that already has a session, or the only one that can).
     * With a session that offers it, the session is asked; otherwise the app is started with the search. Then it waits up
     * to 8 seconds for a session from that app to show playing; if it never does, the owner gets one notification whose
     * tap does the same, and the answer says so. It never says a song played unless a session showed it playing.
     */
    fun play(rawQuery: String, rawApp: String?): Said {
        val query = clean(rawQuery, 100)
        if (query.isEmpty()) return Said(false, "Say what to play.")
        val wanted = clean(rawApp, 60).ifEmpty { null }
        if (!hasAccess()) return Said(false, NEEDS_ACCESS)
        val cands = candidates()
        val chosen: Candidate = if (wanted == null) {
            val live = controllers().map { it.packageName }
            cands.firstOrNull { it.pkg in live } ?: cands.singleOrNull()
                ?: return Said(false, if (cands.isEmpty()) "No music app on this phone can play a song by name yet." else several(cands))
        } else {
            val exact = cands.filter { it.label.equals(wanted, ignoreCase = true) }
            val partial = cands.filter { it.label.contains(wanted, ignoreCase = true) }
            when {
                exact.size == 1 -> exact[0]
                exact.size > 1 -> return Said(false, several(exact))
                partial.size == 1 -> partial[0]
                partial.size > 1 -> return Said(false, several(partial))
                else -> return Said(false, "I can't play in $wanted on the phone yet.")
            }
        }
        val pkg = chosen.pkg
        val before = controllers().firstOrNull { it.packageName == pkg }?.let(::row)
        val session = controllers().firstOrNull { it.packageName == pkg }
        val intent = playIntent(pkg, query)
        if (stopped()) return Said(false, STOPPED)
        var started = false
        if (session != null && ((session.playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0L) {
            session.transportControls.playFromSearch(query, Bundle())
            started = true
        }
        if (!started) {
            // The service may start another app's screen from the background where the app may not.
            val starter: Context = MiniAccess.on ?: context
            try {
                starter.startActivity(Intent(intent))
            } catch (e: ActivityNotFoundException) {
                return Said(false, "I can't play in ${chosen.label} on the phone yet.")
            } catch (e: RuntimeException) {
                Log.w(TAG, "start: ${e.javaClass.simpleName}")
            }
        }
        val until = System.currentTimeMillis() + SEEN_MS
        while (System.currentTimeMillis() < until) {
            if (stopped()) return Said(false, STOPPED)
            Thread.sleep(300)
            val now = controllers().firstOrNull { it.packageName == pkg }?.let(::row)
            // A session already playing something else does not count: it must be playing something new.
            if (now != null && now.status == "playing" && (before == null || before.status != "playing" || before.title != now.title)) {
                return Said(true, "Playing ${if (now.title.isEmpty()) "in ${chosen.label}" else "${now.title}${if (now.artist.isEmpty()) "" else " by ${now.artist}"} in ${chosen.label}"}.")
            }
        }
        return button(chosen, query, intent)
    }

    /** The song did not start by itself: one notification, "Tap to play <query> in <App>", whose tap starts it. */
    private fun button(app: Candidate, query: String, intent: Intent): Said {
        if (stopped()) return Said(false, STOPPED)
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm == null || !nm.areNotificationsEnabled()) {
            return Said(false, "${app.label} did not start playing, and notifications are off for Mini, so I could not put a Play button on your phone.")
        }
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Play buttons", NotificationManager.IMPORTANCE_HIGH))
        val tap = PendingIntent.getActivity(context, NOTE_ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // The words are on the notification (the owner asked for them); a lock screen shows only "a song".
        val hidden = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mini)
            .setContentTitle("Mini")
            .setContentText("Tap to play a song")
            .build()
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_mini)
            .setContentTitle("Tap to play $query in ${app.label}")
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setTimeoutAfter(TIMEOUT_MS)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(hidden)
            .build()
        nm.notify(NOTE_ID, n)
        return Said(false, "I put a Play button on your phone.")
    }

    companion object {
        private const val TAG = "MiniMedia"
        private const val STOPPED = "Mini was stopped."
        private const val CHANNEL = "mini-play"
        private const val NOTE_ID = 7301
        private const val SETTLE_MS = 2_000L
        private const val SEEN_MS = 8_000L
        private const val TIMEOUT_MS = 10 * 60_000L
        private const val ART_SIDE = 96
        private const val ART_MAX_BYTES = 12 * 1024
        private val ART_QUALITIES = intArrayOf(80, 65, 50, 35, 20)
        private val ACTIONS = setOf("play", "pause", "next", "previous")
        const val NEEDS_ACCESS = "Needs notification access: allow Mini in Android's notification access settings to see or control music."

        /**
         * Third-party text made safe to show: control, format (invisible), separator, private-use and unassigned characters
         * are dropped (a tab or a line break becomes a space), blank-looking letters count as spaces, runs of spaces become
         * one, and at most [max] characters are kept (never half a surrogate pair).
         */
        fun clean(s: String?, max: Int = 200): String {
            if (s == null) return ""
            val out = StringBuilder()
            var i = 0
            while (i < s.length) {
                val cp = s.codePointAt(i)
                i += Character.charCount(cp)
                val type = Character.getType(cp)
                when {
                    cp == '\t'.code || cp == '\n'.code || cp == '\r'.code || type == Character.SPACE_SEPARATOR.toInt() || cp in BLANKS -> {
                        if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
                    }
                    type == Character.CONTROL.toInt() || type == Character.FORMAT.toInt() || type == Character.LINE_SEPARATOR.toInt() ||
                        type == Character.PARAGRAPH_SEPARATOR.toInt() || type == Character.PRIVATE_USE.toInt() ||
                        type == Character.UNASSIGNED.toInt() || type == Character.SURROGATE.toInt() -> {}
                    else -> out.appendCodePoint(cp)
                }
            }
            var text = out.toString().trim()
            if (text.length > max) {
                text = text.substring(0, max)
                if (text.isNotEmpty() && Character.isHighSurrogate(text.last())) text = text.dropLast(1)
                text = text.trim()
            }
            return text
        }

        /** Letters and symbols that draw nothing (braille blank, hangul fillers): spaces for our purposes. */
        private val BLANKS = setOf(0x2800, 0x3164, 0x115F, 0x1160, 0xFFA0)
    }
}
