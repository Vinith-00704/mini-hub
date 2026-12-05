package app.minihub.phone.consent

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The never list (docs/03, docs/08 > The hands endpoint > rules): the apps Mini never reads or acts in, and over which
 * the bot hides itself. It is made the first time it is read, with the banking and payment apps that are installed
 * already ticked; the owner adds and removes apps, and a suggestion only ever closes more. Apps installed later that
 * look like banking or payment apps are ticked once, when the list is next looked at (an app the owner has seen and
 * unticked is not ticked again).
 */
class NeverApps(private val context: Context, private val prefs: Prefs) {
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    @Volatile private var picked: Set<String> = read(LIST)
    @Volatile private var made: Boolean = prefs.get(MADE) == "1"

    private fun read(key: String): Set<String> = prefs.get(key)?.split(',')?.filter { it.isNotBlank() }?.toSet().orEmpty()

    private fun write(key: String, value: Set<String>) = prefs.put(key, value.sorted().joinToString(",").ifEmpty { null })

    /**
     * The packages on the list, for the screens. Made on first use (the apps are looked up once, so call this off the
     * main thread first). While the list could not be made it is only what is stored: whatever judges an app must use
     * [allOrNull], which says so.
     */
    fun all(): Set<String> {
        if (!made) synchronized(this) { if (!made) scan() }
        return picked
    }

    /**
     * The list, or null while it cannot be trusted: it could not be made because the phone's apps could not be read.
     * The hands treat null as "every app is closed" (fail closed).
     */
    fun allOrNull(): Set<String>? {
        if (!made) synchronized(this) { if (!made) scan() }
        return if (made) picked else null
    }

    /** Puts an app on the list or takes it off. */
    fun set(pkg: String, never: Boolean) {
        all()
        synchronized(this) {
            val next = if (never) picked + pkg else picked - pkg
            if (next == picked) return
            picked = next
            write(LIST, next)
        }
        listeners.forEach { it() }
    }

    /** The launchable apps that look like banking or payment apps, installed now (new ones are ticked, once). */
    fun suggested(): Set<String>? {
        all()
        return synchronized(this) { scan() }
    }

    fun onChange(fn: () -> Unit): () -> Unit {
        listeners.add(fn)
        return { listeners.remove(fn) }
    }

    /**
     * Looks at the launchable apps: ticks new suggested ones, remembers every app seen, and returns the suggested ones.
     * When the apps cannot be read nothing changes (the list is not marked made, and no suggestion is lost): null.
     */
    private fun scan(): Set<String>? {
        val apps = installed() ?: return null
        val suggested = apps.filter { (pkg, label) -> isSuggested(pkg, label) }.map { it.first }.toSet()
        val seen = read(SEEN)
        val fresh = suggested.filter { it !in seen || !made }.toSet()
        val next = picked + fresh
        val changed = next != picked
        if (changed) {
            picked = next
            write(LIST, next)
        }
        write(SEEN, seen + apps.map { it.first })
        if (!made) {
            prefs.put(MADE, "1")
            made = true
        }
        if (changed) listeners.forEach { it() }
        return suggested
    }

    /**
     * Package and name of every launchable app except this one (call off the main thread). Null when the phone's apps
     * could not be read (an empty answer counts as that: a phone always has launchable apps).
     */
    fun installed(): List<Pair<String, String>>? {
        val pm = context.packageManager
        return try {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.ResolveInfoFlags.of(0))
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString().trim().ifEmpty { it.activityInfo.packageName } }
                .filter { it.first != context.packageName }
                .distinctBy { it.first }
                .ifEmpty { null }
        } catch (e: RuntimeException) {
            null
        }
    }

    companion object {
        private const val LIST = "never:list"
        private const val SEEN = "never:seen"
        private const val MADE = "never:made"

        /** Banking and payment apps by package. */
        val SUGGESTED: Set<String> = linkedSetOf(
            "com.google.android.apps.nbu.paisa.user",
            "net.one97.paytm",
            "com.phonepe.app",
            "in.org.npci.upiapp",
            "com.sbi.lotusintouch",
            "com.sbi.SBIFreedomPlus",
            "com.snapwork.hdfc",
            "com.csam.icici.bank.imobile",
            "com.axis.mobile",
            "com.msf.kbank.mobile",
            "com.paypal.android.p2pmobile",
            "com.google.android.apps.walletnfcrel",
            "com.samsung.android.spay",
        )

        private val WORDS = Regex(
            "(?<![\\p{L}\\p{N}])(?:bank|banking|pay|wallet|upi|money|finance|credit|loan|invest|trading|stocks|crypto)(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE,
        )

        /** Whether an app looks like a banking or payment app: its package is listed, or its name has one of the words. */
        fun isSuggested(pkg: String, label: String): Boolean = pkg in SUGGESTED || WORDS.containsMatchIn(label)
    }
}
