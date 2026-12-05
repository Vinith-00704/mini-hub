package app.minihub.phone.hands

/** What the closed places and the send and payment checks look at on one node of the screen. */
data class NodeLike(val text: String?, val desc: String?, val viewId: String?, val clickable: Boolean)

/**
 * The closed places (docs/03 > Approvals, docs/08 > The hands endpoint > rules), fixed in code and checked before every
 * read and every step: the accessibility service never reads or acts in them. Also the words that turn a tap into a
 * question: a tap that may send something, and a screen that looks like a payment or a purchase. The lists are easy to
 * extend; a longer list only ever asks or closes more.
 */
object Closed {
    const val THIS_APP = "it is the Mini app"
    const val TERMUX = "Mini's own session runs there"
    const val SETTINGS = "it is Android's settings"
    const val PASSWORDS = "it holds passwords"
    const val SYSTEM = "it is the phone's own system screen"
    const val NEVER = "it is on your never list"

    /** The why when the owner's never list could not be read: nothing can be judged, so every app is closed. */
    const val LIST_LOST = "Mini could not read your never list, so it treats every app as closed"

    /** The words for a password field (a step never reads or types into one). */
    const val PASSWORD_FIELD = "Mini does not read or type passwords."

    /**
     * Package (or, with a trailing dot, a package prefix) to the words that say why it is closed. The Mini app's own
     * windows are closed by package here and, window by window, by [OwnWindows].
     */
    val FIXED: Map<String, String> = linkedMapOf(
        "app.minihub.phone" to THIS_APP,
        "app.minihub.phone.trial" to THIS_APP,
        "com.termux" to TERMUX,
        "com.termux." to TERMUX,
        "com.android.settings" to SETTINGS,
        "com.android.permissioncontroller" to SETTINGS,
        "com.google.android.permissioncontroller" to SETTINGS,
        "com.android.packageinstaller" to SETTINGS,
        "com.google.android.packageinstaller" to SETTINGS,
        "com.android.systemui" to SYSTEM,
        "com.google.android.gms" to SYSTEM,
        // Safer than the plan's list (Decision, Phase 5 Task 1 fix round): the windows where Android itself asks the
        // owner for a grant or pairs something, which only the owner's own touch may answer.
        "android" to SYSTEM,
        "com.android.vpndialogs" to SYSTEM,
        "com.android.intentresolver" to SYSTEM,
        "com.android.managedprovisioning" to SYSTEM,
        "com.android.bluetooth" to SYSTEM,
        "com.x8bit.bitwarden" to PASSWORDS,
        "com.agilebits.onepassword" to PASSWORDS,
        "com.lastpass.lpandroid" to PASSWORDS,
        "com.dashlane" to PASSWORDS,
        "keepass2android.keepass2android" to PASSWORDS,
        "com.kunzisoft.keepass.free" to PASSWORDS,
        "proton.android.pass" to PASSWORDS,
    )

    /** Shopping, food and app-store apps: a tap in one of these may buy something, so the next tap asks. */
    val PAYMENT_APPS: Set<String> = linkedSetOf(
        "com.android.vending",
        "com.amazon.mShop.android.shopping",
        "in.amazon.mShop.android.shopping",
        "com.flipkart.android",
        "com.myntra.android",
        "com.swiggy.android",
        "in.swiggy.android",
        "com.application.zomato",
        "com.zeptoconsumerapp",
        "com.grofers.customerapp",
        "com.bigbasket.mobileapp",
    )

    /** A button with one of these words (a whole word, any case) turns the next tap into a question. */
    val PAY_WORDS: List<String> = listOf(
        "pay", "pay now", "buy", "buy now", "purchase", "place order", "checkout", "check out", "confirm payment",
        "proceed to pay", "complete purchase", "order now", "book now", "subscribe", "upgrade", "donate",
    )

    /** A tap whose target carries one of these words (a whole word, any case) may send something and asks first. */
    val SEND_WORDS: List<String> = listOf("send", "reply", "post", "share", "submit", "call", "dial", "forward")

    /** A package whose name has one of these parts is closed too (vendors move these screens between packages). */
    private val PARTS: List<Pair<String, String>> = listOf(
        "permissioncontroller" to SETTINGS,
        "packageinstaller" to SETTINGS,
        "vpndialogs" to SYSTEM,
    )

    /**
     * Why a place is closed, or null while it is open. [pkg] is the package of the window on screen; [never] is the
     * owner's never list, or null when it could not be read. Decisions: a window whose package is not known is closed
     * too, because nothing can be told about it; and with no never list every app is closed (fail closed). The
     * callers that have no window at all answer before they ask this.
     */
    fun why(pkg: String?, never: Set<String>?): String? {
        if (pkg.isNullOrBlank()) return SYSTEM
        FIXED[pkg]?.let { return it }
        for ((key, why) in FIXED) if (key.endsWith(".") && pkg.startsWith(key)) return why
        for ((part, why) in PARTS) if (pkg.contains(part)) return why
        if (never == null) return LIST_LOST
        if (pkg in never) return NEVER
        return null
    }

    // A word is whole when no letter or digit touches it: "send_button" has the word send, "sender" does not.
    private fun phrase(words: List<String>): Regex {
        val alternatives = words.sortedByDescending { it.length }.joinToString("|") { w -> w.split(' ').joinToString("\\s+") { Regex.escape(it) } }
        return Regex("(?<![\\p{L}\\p{N}])(?:$alternatives)(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
    }

    private val SEND = phrase(SEND_WORDS)
    private val PAY = phrase(PAY_WORDS)
    private val CAMEL = Regex("(?<=[a-z0-9])(?=[A-Z])")
    private val MONEY = Regex("[₹\$€£]\\s?\\d|\\d\\s?[₹\$€£]")

    /** The part of a view id after the last "/" or ":" ("com.chat:id/send_button" is "send_button"), with camel case split. */
    private fun idWords(viewId: String?): String? =
        viewId?.substringAfterLast('/')?.substringAfterLast(':')?.replace(CAMEL, " ")?.takeIf { it.isNotBlank() }

    /** Whether tapping this node may send something: its text, description or id has a send word as a whole word. */
    fun looksLikeSend(n: NodeLike): Boolean =
        listOf(n.text, n.desc, idWords(n.viewId)).any { !it.isNullOrBlank() && SEND.containsMatchIn(it) }

    /**
     * Whether the screen looks like a payment or a purchase: the app is a shopping or store app, or a clickable node
     * has a pay word, or any node's text shows money (a currency sign next to digits). [nodes] are the visible ones.
     * Decision: the money check looks at every visible node, not only clickable ones, because the safer reading of
     * "text with a currency next to digits" is the wider one; it only ever asks one question more.
     */
    fun looksLikePayment(pkg: String, nodes: List<NodeLike>): Boolean {
        if (pkg in PAYMENT_APPS) return true
        for (n in nodes) {
            val labels = listOf(n.text, n.desc, if (n.clickable) idWords(n.viewId) else null)
            if (n.clickable && labels.any { !it.isNullOrBlank() && PAY.containsMatchIn(it) }) return true
            if (labels.take(2).any { !it.isNullOrBlank() && MONEY.containsMatchIn(it) }) return true
        }
        return false
    }
}
