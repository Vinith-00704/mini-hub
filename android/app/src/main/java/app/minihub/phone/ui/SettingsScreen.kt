package app.minihub.phone.ui

import android.widget.LinearLayout
import app.minihub.phone.MainActivity
import app.minihub.phone.Phone
import app.minihub.phone.ui.look.ChoiceView

/**
 * Settings (docs/08 > The app's own screens), from the menu. For now one card: Control, the limits of a control task.
 * Mini stops a task after the most steps or minutes the owner picks here, and asks before going on.
 */
class SettingsScreen(a: MainActivity, phone: Phone) : Screen(a, phone) {
    override val title = "Settings"

    override fun build(into: LinearLayout) {
        val control = phone.control
        val card = k.card("Control")
        card.addView(k.text("Mini stops a task after", 14f, bold = true))
        card.addView(
            ChoiceView(a, "Steps", STEPS.map { it.toString() to it.toString() }, control.maxSteps.toString(), quiet = null) { v ->
                control.maxSteps = v.toInt()
                a.refresh()
            },
            k.gap(8),
        )
        card.addView(k.muted("steps, or", 13f), k.gap(4))
        card.addView(
            ChoiceView(a, "Minutes", MINUTES.map { it.toString() to it.toString() }, control.maxMinutes.toString(), quiet = null) { v ->
                control.maxMinutes = v.toInt()
                a.refresh()
            },
            k.gap(8),
        )
        card.addView(k.muted("minutes, whichever comes first.", 13f), k.gap(4))
        card.addView(k.muted("Mini asks before going on.", 13f), k.gap(10))
        into.addView(card, k.gap(4))
    }

    private companion object {
        val STEPS = listOf(10, 30, 60, 120, 200)
        val MINUTES = listOf(1, 5, 10, 20, 30)
    }
}
