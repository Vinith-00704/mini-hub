package app.minihub.phone.ui

import android.text.Editable
import android.text.TextWatcher
import android.widget.LinearLayout
import app.minihub.phone.MainActivity
import app.minihub.phone.Phone
import app.minihub.phone.hands.Closed
import app.minihub.phone.ui.look.LookSwitch
import app.minihub.phone.ui.look.MunchView
import app.minihub.phone.ui.look.TagTone
import app.minihub.phone.ui.look.lookTag

/**
 * Apps Mini never uses (docs/08 > The hands endpoint > rules): the apps Mini never reads or acts in and over which the
 * bot hides. Banking and payment apps are ticked at first and marked "suggested". The places that are always closed are
 * shown first and cannot be changed. Opened from "Apps Mini never uses" on the Permissions screen; Back returns there.
 */
class NeverScreen(a: MainActivity, phone: Phone) : Screen(a, phone) {
    override val title = "Apps Mini never uses"

    /** A launchable app: its package and the name the launcher shows. */
    private class Entry(val pkg: String, val name: String)

    private var apps: List<Entry>? = null
    private var suggested: Set<String> = emptySet()
    private var loading = false
    private var failed = false
    private var query = ""
    private lateinit var list: LinearLayout

    override fun left() {
        apps = null
        failed = false
        query = ""
    }

    override fun build(into: LinearLayout) {
        into.addView(k.button("Back", small = true) { a.open("permissions") }, k.wrap())
        into.addView(k.muted("Mini never reads or acts in these apps, and the bot hides over them. Banking and payment apps are suggested.", 14f), k.gap(12))
        into.addView(k.muted("The bot can hide over these apps only while Mini's accessibility service is on.", 12.5f), k.gap(6))

        // Always closed, whatever the list says.
        val fixed = k.card("Always closed")
        FIXED_ROWS.forEachIndexed { i, name ->
            fixed.addView(k.text(name, 14f, color = Tone.INK2), k.gap(if (i == 0) 0 else 6))
        }
        into.addView(fixed, k.gap(12))

        if (failed) {
            into.addView(k.text("Could not read your apps, so Mini treats every app as closed for now. Try again.", 14f, color = Tone.WARN), k.gap(12))
            into.addView(k.button("Try again", small = true) {
                failed = false
                a.refresh()
            }, k.wrap(top = 10))
            return
        }
        val loaded = apps
        if (loaded == null) {
            load()
            into.addView(MunchView(a), k.gap(16))
            return
        }
        val search = field("Search apps").apply {
            setText(query)
            setSelection(query.length)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, aft: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    query = s?.toString() ?: ""
                    list.removeAllViews()
                    fill(loaded)
                }
            })
        }
        into.addView(search, k.gap(12))
        list = k.column()
        into.addView(list, k.gap(12))
        fill(loaded)
    }

    private fun fill(all: List<Entry>) {
        val shown = all.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
        if (shown.isEmpty()) {
            list.addView(k.muted("No apps found.", 14f))
            return
        }
        val never = phone.never.all()
        val card = k.card()
        shown.forEachIndexed { i, app ->
            if (i > 0) card.addView(k.divider(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply { topMargin = k.dp(8) })
            val row = k.row()
            val words = k.column()
            words.addView(k.text(app.name, 14f, lines = 2))
            if (app.pkg in suggested) words.addView(lookTag(a, "suggested", TagTone.Muted), k.wrap(top = 4))
            row.addView(words, k.fill())
            row.addView(LookSwitch(a, "Never use ${app.name}", app.pkg in never) { on -> phone.never.set(app.pkg, on) })
            card.addView(row, k.gap(8))
        }
        list.addView(card)
    }

    /**
     * Reads the launchable apps off the main thread (the list is made here the first time), then builds the screen again.
     * Apps that are always closed are not offered a switch, and an app that was uninstalled is not in the list.
     */
    private fun load() {
        if (loading) return
        loading = true
        Thread {
            // Null when the phone's apps could not be read: an error, not an empty list.
            val found: Pair<List<Entry>, Set<String>>? = try {
                val sug = phone.never.suggested()
                val installed = phone.never.installed()
                if (sug == null || installed == null) null
                else Pair(
                    installed.filter { Closed.why(it.first, emptySet()) == null }.map { Entry(it.first, it.second) }.sortedBy { it.name.lowercase() },
                    sug,
                )
            } catch (e: RuntimeException) {
                null
            }
            a.runOnUiThread {
                loading = false
                failed = found == null
                apps = found?.first
                suggested = found?.second ?: emptySet()
                if (!a.isFinishing && !a.isDestroyed) a.refresh()
            }
        }.start()
    }

    private companion object {
        val FIXED_ROWS = listOf("The Mini app", "Termux", "Android's settings", "The system's own screens", "Google Play services", "Password managers")
    }
}
