package app.minihub.phone.consent

import app.minihub.phone.data.NewEvent
import app.minihub.phone.data.Record
import app.minihub.phone.hands.Control
import app.minihub.phone.hands.MiniAccess
import app.minihub.phone.hands.Plan
import app.minihub.phone.hands.Source
import org.json.JSONArray
import org.json.JSONObject

/** What the judge says about one tool call. */
sealed interface Gate {
    /** Runs now with the `allowed` scopes; `skipped` are left out, each with its code. */
    data class Go(val allowed: List<String>, val skipped: Map<String, String>) : Gate

    /** Not run at all. */
    data class Refuse(val code: String, val error: String) : Gate

    /** One approval for the whole call: the scopes neither allowed nor skipped are the ones asked about. */
    data class Ask(val allowed: List<String>, val skipped: Map<String, String>) : Gate
}

/**
 * The judge of every tool call Mini's session makes on this phone (docs/03 > Mini's own tools on the phone, docs/08 >
 * The hands endpoint). It is the only place that decides: stopped refuses all; for each scope, Collect off leaves it
 * out as `not-collected`, "Mini on this phone" off leaves it out as `not-allowed`, ask asks the owner, on allows.
 * Every finished call is written once to the phone's log and once to the record as a `mini_action`, with counts only.
 *
 * The phone's hands (`phone_look`, `phone_act`, `phone_set`) are steps of a control task ([Control]): a switch on ask is
 * asked once per task, `important` steps (a tap that may send or buy) ask every time, no step runs while a question
 * waits or another source holds the task, and every step is counted and may be refused for its limits (docs/08 > The
 * hands endpoint > rules).
 */
class MiniGate(
    private val switches: Switches,
    private val audit: Audit,
    private val record: Record,
    private val stopped: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
    private val control: Control? = null,
    private val serviceOn: () -> Boolean = { MiniAccess.running },
) {
    fun check(plan: Plan.Run): Gate {
        if (stopped()) return Gate.Refuse("stopped", STOPPED)
        val allowed = ArrayList<String>()
        val skipped = LinkedHashMap<String, String>()
        var asked = false
        val task = plan.taskScoped && control != null
        for (scope in plan.scopes.distinct()) {
            val collect = PhoneScopes.collectScope(scope)
            when {
                collect != null && !switches.collect(collect) -> skipped[scope] = "not-collected"
                else -> when (switches.mini(scope)) {
                    Grant.Off -> skipped[scope] = "not-allowed"
                    // An ask already answered yes for this task counts as on, until the task ends.
                    Grant.Ask -> if (task && control!!.permitted(Source.Mini, scope)) allowed.add(scope) else asked = true
                    Grant.On -> allowed.add(scope)
                }
            }
        }
        if (plan.scopes.isNotEmpty() && skipped.size == plan.scopes.distinct().size) {
            // A switch turned off during a task: this step is refused and the task ends (RF4).
            if (task) control!!.end("switched off", Source.Mini)
            val (scope, code) = skipped.entries.first()
            return Gate.Refuse(code, refusal(scope, code))
        }
        if (plan.needsService && !serviceOn()) return Gate.Refuse("no-service", NO_SERVICE)
        if (task) {
            // Looks only: the task begins, and the edge shows, just before the step runs (see [beforeRun]).
            control!!.peek(Source.Mini)?.let { return Gate.Refuse(it, controlText(it)) }
        }
        // `important` always asks; "Always allow this" is never offered for a read.
        return if (asked || plan.risk == "important") Gate.Ask(allowed, skipped) else Gate.Go(allowed, skipped)
    }

    /**
     * Just before a step runs: the control task begins (the red edge and the banner go up first), what the owner just
     * said yes to for the task is remembered ([permit]: the scopes asked about, never for an `important` step), and the
     * step is counted. A refusal means nothing runs; null means it may, and [afterRun] must follow.
     */
    fun beforeRun(plan: Plan.Run, permit: List<String>): Gate.Refuse? {
        val c = control ?: return null
        if (!plan.taskScoped) return null
        c.begin(Source.Mini)?.let { return Gate.Refuse(it, controlText(it)) }
        if (plan.risk != "important") permit.forEach { c.permit(Source.Mini, it) }
        c.step(plan.act, plan.words)?.let { return Gate.Refuse(it, controlText(it)) }
        return null
    }

    /** The step that [beforeRun] let through has returned: the next may start. */
    fun afterRun(plan: Plan.Run) {
        if (plan.taskScoped) control?.done()
    }

    private fun controlText(code: String): String =
        if (code == "limit") limit(control?.maxSteps ?: 60, control?.maxMinutes ?: 10) else text(code)

    /** A finished call of a known tool: one audit row and one `mini_action`. */
    fun finish(plan: Plan.Run, outcome: String, reason: String?, count: Int, approvalId: String?, title: String) =
        finish(plan.tool, plan.action, plan.scopes, plan.risk, outcome, reason, count, approvalId, title)

    /**
     * A finished call, also one with no plan (`unknown-tool`, `bad-args`). `outcome` is "done", "refused" or "failed";
     * `title` and `action` carry counts and kinds only, never a name, a number or a text from the record.
     */
    fun finish(
        tool: String,
        action: String,
        scopes: List<String>,
        risk: String,
        outcome: String,
        reason: String?,
        count: Int,
        approvalId: String?,
        title: String,
    ) {
        val one = scopes.distinct().singleOrNull()
        val detail = when {
            reason != null -> WORDS[reason] ?: reason
            outcome == "done" && tool == "phone_read" -> countWords(count)
            else -> null
        }
        audit.add("Mini", action, one, outcome, detail)
        val data = JSONObject()
            .put("tool", tool)
            .put("risk", risk)
            .put("outcome", outcome)
            .put("on", "phone")
        if (one != null) data.put("scope", one) else if (scopes.isNotEmpty()) data.put("scopes", JSONArray(scopes.distinct()))
        reason?.let { data.put("reason", it) }
        approvalId?.let { data.put("approvalId", it) }
        if (outcome == "done") data.put("count", count)
        record.add(NewEvent(type = "mini_action", occurredAt = now(), app = "Mini", title = title, data = data.toString()))
    }

    companion object {
        const val STOPPED = "Mini is stopped on this phone. The owner starts it again in the Mini app."
        const val SAID_NO = "The owner said no on the phone."
        const val EXPIRED = "No answer on the phone in 2 minutes, so the answer is no."
        const val UNKNOWN_TOOL = "That is not on this phone yet."
        const val FAILED = "The phone could not read that."

        // The hands codes (docs/08 > The hands endpoint), in the exact words Mini is given.
        const val NO_SERVICE = "Mini's accessibility service is off, so Mini cannot see or use the screen. The owner can turn it on from the Mini app, under Perms."
        const val NO_INDICATOR = "Mini cannot show the red edge on this phone right now, so it does not act. The owner can allow Display over other apps for Mini, under Perms."
        const val PAUSED = "The owner touched the screen, so control is paused. Wait for them to tap Go on, or ask them."
        const val BUSY = "A question is waiting for the owner on the phone, or another task is using the phone. Wait, then look again."
        const val NOT_FOUND = "Nothing on the screen matches that. Look again with phone_look and use a number from it."
        const val ENDED = "The owner stopped control on the phone. Do not start again unless they ask."

        /** "This task reached its limit (60 steps or 10 minutes). Ask the owner before going on." */
        fun limit(steps: Int, minutes: Int) = "This task reached its limit ($steps steps or $minutes minutes). Ask the owner before going on."

        /** The `closed` text: [app] is the app's label, [why] one of [app.minihub.phone.hands.Closed]'s words. */
        fun closedText(app: String, why: String) =
            "Mini never acts in $app: $why. The owner keeps the never list in the Mini app, under Perms."

        /** The reason words of the phone's log and of `mini_action` titles. */
        val WORDS = mapOf(
            "not-allowed" to "switched off",
            "not-collected" to "not recorded",
            "said-no" to "you said no",
            "expired" to "no answer",
            "stopped" to "stopped",
            "unknown-tool" to "not on this phone",
            "bad-args" to "not understood",
            "closed" to "closed place",
            "not-found" to "not found",
            "no-service" to "service off",
            "no-indicator" to "no edge",
            "paused" to "paused",
            "limit" to "limit",
            "busy" to "busy",
            "ended" to "ended",
        )

        private fun label(scope: String) = PhoneScopes.find(scope)?.label ?: scope

        /** The exact refusal text for a scope that is left out. */
        fun refusal(scope: String, code: String): String = when (code) {
            // The Collect switch to turn on may be another scope's (Phone status needs Battery and app use).
            "not-collected" -> "${label(PhoneScopes.collectScope(scope) ?: scope)} is not recorded on this phone (Collect is off), so there is nothing to read. The owner can turn it on in the Mini app, under Perms."
            else -> "That is switched off: Mini on this phone is off for ${label(scope)}. The owner can change it in the Mini app, under Perms."
        }

        /** The text for a code that is not about one scope. */
        fun text(code: String): String = when (code) {
            "stopped" -> STOPPED
            "said-no" -> SAID_NO
            "expired" -> EXPIRED
            "unknown-tool" -> UNKNOWN_TOOL
            "no-service" -> NO_SERVICE
            "no-indicator" -> NO_INDICATOR
            "paused" -> PAUSED
            "busy" -> BUSY
            "not-found" -> NOT_FOUND
            "ended" -> ENDED
            else -> FAILED
        }

        /** "Refused: read call history (switched off)", "Refused: Mini is stopped". */
        fun refusedTitle(action: String, code: String): String = when (code) {
            "stopped" -> "Refused: Mini is stopped"
            "unknown-tool" -> "Refused: a tool this phone does not have"
            else -> "Refused: $action (${WORDS[code] ?: code})"
        }

        fun countWords(n: Int): String = when (n) {
            0 -> "none found"
            1 -> "1 item"
            else -> "$n items"
        }
    }
}
