package app.minihub.phone.overlay

import app.minihub.phone.consent.Prefs
import java.util.concurrent.CopyOnWriteArrayList
import org.json.JSONObject

/**
 * The look of the PC's bot, as the hub last sent it, kept in the app's private storage ("mini-look", key "json").
 * What is loaded is checked again and ignored when it fails, so a damaged copy shows plain Clawd. Nothing here
 * leaves the phone.
 */
class LookStore(private val prefs: Prefs) {
    private val listeners = CopyOnWriteArrayList<(MiniLook) -> Unit>()

    /** The saved look, or null before the first sync or when what was saved does not check out. */
    fun load(): MiniLook? = prefs.get(KEY)?.let { text -> runCatching { LookCheck.read(JSONObject(text)) }.getOrNull() }

    /** Keeps [look] and tells the listeners, unless it is what is already kept. Called from the link's thread. */
    fun save(look: MiniLook) {
        if (look == load()) return
        prefs.put(KEY, LookCheck.write(look).toString())
        listeners.forEach { it(look) }
    }

    /** [fn] gets each new look (on the thread that saved it); the result takes it away again. */
    fun onChange(fn: (MiniLook) -> Unit): () -> Unit {
        listeners.add(fn)
        return { listeners.remove(fn) }
    }

    private companion object {
        const val KEY = "json"
    }
}
