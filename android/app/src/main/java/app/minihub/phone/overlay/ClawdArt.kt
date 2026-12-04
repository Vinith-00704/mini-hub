package app.minihub.phone.overlay

import android.graphics.Canvas
import android.graphics.Paint

/**
 * Clawd, Claude Code's mascot, drawn on the phone exactly as the PC bot draws it (runtime/overlay/Clawd.cs in the
 * Mini Bot plugin). Nothing here redraws the crab; this is the one description both sides carry.
 *
 * The grid is 24 cells wide and 15 high, with a shadow row under it (16 rows):
 *
 *   body   cols 3-20, rows 0-11      eyes   1 wide, 3 high, at cols 6 and 17, rows 3-5 (closed: 3 wide, row 4)
 *   arms   3 x 3 cells, cols 0 and 21 (row 6 down, row 2 up)
 *   legs   2 wide, 3 high, from row 12, at cols 4, 7, 15 and 18
 *   shadow row 15, cols 4-19, black at 60/255 (35 while it hops)
 *
 * Poses are parts: eyes open, left, right, closed, wink; arms down, up, one-up (the right arm only); feet both, left
 * (the left pair is down), right; and a hop of one cell. The body is the look's skin (plain Clawd: rgb(215,119,87)),
 * the eyes rgb(18,14,14).
 *
 * An add-on is drawn after the crab, and is placed from the part it is worn on: head, eyes and neck from the body's
 * top-left (0, 0), moving with its lift; the hand from the right arm's top-left (21, 2 up, 21, 6 down), moving with
 * that arm; feet from the top-left of each leg (4, 7, 15, 18; row 12), once on each leg that is down. Its canvas is
 * columns -2..25 and rows -6..14, so the crab needs up to 6 rows of room above it and, for an item at its side, 2
 * cells either side. Several items are drawn in the PC's order, head, eyes, neck, hand, feet, so a later one lies over an earlier one.
 *
 * A bot with its own sprite is drawn from its pictures instead (see [drawSprite]); the other old characters (blob,
 * robot, cat, ghost, bunny) are drawn as Clawd in that bot's colour. Cells are whole device pixels, never scaled.
 */
object ClawdArt {
    data class Pose(val eyes: String, val arms: String, val feet: String, val hop: Boolean)

    /** One tick of the clock the poses run on, in milliseconds. */
    const val TICK_MS = 50L

    /** Plain Clawd before the hub has sent a look: rgb(215,119,87). */
    const val DEFAULT_SKIN = 0xFFD77757.toInt()
    private const val EYE = 0xFF120E0E.toInt()
    private const val SHADE = 0x3C000000
    private const val SHADE_HOP = 0x23000000

    private val REST = Pose("open", "down", "both", false)
    private val AROUND = arrayOf("left", "open", "right", "open")
    private val LEGS = intArrayOf(4, 7, 15, 18)

    /** The pose of [state] at [tick] (one every [TICK_MS]); [still] is the phone's "remove animations": the resting pose. */
    fun pose(state: SpriteView.State, tick: Int, still: Boolean): Pose {
        if (state == SpriteView.State.Asleep) return Pose("closed", "down", "both", false)
        if (still) return REST
        val ms = tick.toLong() * TICK_MS
        return when (state) {
            SpriteView.State.Listening, SpriteView.State.NeedsYou -> Pose("open", "up", "both", false)
            // Looking around while it thinks.
            SpriteView.State.Thinking -> Pose(AROUND[((ms / 500) % 4).toInt()], "down", "both", false)
            // Feet alternate, and the right arm goes up and down, as if typing.
            SpriteView.State.Working -> Pose(
                "open",
                if ((ms / 300) % 2 == 0L) "down" else "one-up",
                if ((ms / 150) % 2 == 0L) "left" else "right",
                false,
            )
            else -> idle(ms % 9000)
        }
    }

    // A slow loop of blinking and glancing about, as on the PC.
    private fun idle(c: Long): Pose {
        val eyes = when {
            c in 2800L..2949L -> "closed"
            c in 4600L..5399L -> "left"
            c in 5400L..6199L -> "right"
            c in 6900L..7049L -> "closed"
            else -> "open"
        }
        return Pose(eyes, "down", "both", false)
    }

    private fun spriteOf(look: MiniLook?): SpriteArt? = if (look != null && look.avatar == "custom") look.sprite else null

    /** The columns the worn items reach: (first, last + 1), at least the crab's own 0..24, counting all four legs. */
    private fun reach(look: MiniLook?): IntArray {
        var first = 0
        var end = 24
        for (a in look?.worn.orEmpty()) {
            val o = LookCheck.ORIGIN[a.slot] ?: continue
            first = minOf(first, o[0] + a.atX)
            end = maxOf(end, o[2] + a.atX + a.art[0].length)
        }
        return intArrayOf(first, end)
    }

    /** How many rows above the crab the worn items need, 0 to 6. A bot with its own sprite has no add-ons. */
    fun rowsAbove(look: MiniLook?): Int {
        if (spriteOf(look) != null) return 0
        var top = 0
        for (a in look?.worn.orEmpty()) {
            val o = LookCheck.ORIGIN[a.slot] ?: continue
            top = minOf(top, o[1] + a.atY)
        }
        return (-top).coerceIn(0, 6)
    }

    /** The largest whole number of pixels per cell that fits [widthPx]: 24 cells, 28 with an item at the crab's side. */
    fun cellFor(widthPx: Int, look: MiniLook?): Int {
        val s = spriteOf(look)
        if (s != null) return minOf(widthPx / s.width, widthPx * 5 / 4 / s.height).coerceAtLeast(1)
        val r = reach(look)
        val cols = if (r[0] < 0 || r[1] > 24) 28 else 24
        return (widthPx / cols).coerceAtLeast(1)
    }

    private fun cells(c: Canvas, p: Paint, left: Int, top: Int, cell: Int, col: Int, row: Int, cols: Int, rows: Int, colour: Int) {
        p.color = colour
        c.drawRect((left + col * cell).toFloat(), (top + row * cell).toFloat(), (left + (col + cols) * cell).toFloat(), (top + (row + rows) * cell).toFloat(), p)
    }

    /** One picture of palette keys with its top-left cell at ([col], [row]) on the grid, a run of one colour at a time. */
    private fun art(c: Canvas, p: Paint, rows: List<String>, palette: Map<Char, Int>, left: Int, top: Int, cell: Int, col: Int, row: Int) {
        for (y in rows.indices) {
            val line = rows[y]
            var x = 0
            while (x < line.length) {
                val key = line[x]
                var run = 1
                while (x + run < line.length && line[x + run] == key) run++
                val colour = if (key == '.') null else palette[key]
                if (colour != null) cells(c, p, left, top, cell, col + x, row + y, run, 1, colour)
                x += run
            }
        }
    }

    /**
     * Draws Clawd in [pose] with the top-left of its grid (col 0, row 0 of the body) at ([left], [top]), each cell
     * [cell] pixels, wearing what [look] holds (plain Clawd for null). [p] should not smooth or filter.
     */
    fun draw(c: Canvas, look: MiniLook?, pose: Pose, left: Int, top: Int, cell: Int, p: Paint) {
        val body = look?.skin ?: DEFAULT_SKIN
        val lift = if (pose.hop) cell else 0
        val up = top - lift
        fun lifted(col: Int, row: Int, cols: Int, rows: Int, colour: Int) = cells(c, p, left, up, cell, col, row, cols, rows, colour)

        cells(c, p, left, top, cell, 4, 15, 16, 1, if (pose.hop) SHADE_HOP else SHADE)

        // Body, then the eyes as dark cells on it.
        lifted(3, 0, 18, 12, body)
        val shift = if (pose.eyes == "left") -1 else if (pose.eyes == "right") 1 else 0
        when (pose.eyes) {
            "closed" -> {
                lifted(5, 4, 3, 1, EYE)
                lifted(16, 4, 3, 1, EYE)
            }
            "wink" -> {
                lifted(6, 3, 1, 3, EYE)
                lifted(16, 4, 3, 1, EYE)
            }
            else -> {
                lifted(6 + shift, 3, 1, 3, EYE)
                lifted(17 + shift, 3, 1, 3, EYE)
            }
        }

        // Arms; the right one is the one that goes up alone.
        val leftArm = if (pose.arms == "up") 2 else 6
        val rightArm = if (pose.arms == "up" || pose.arms == "one-up") 2 else 6
        lifted(0, leftArm, 3, 3, body)
        lifted(21, rightArm, 3, 3, body)

        // Legs: all four, or one pair while it walks.
        val legsDown = LEGS.filter { if (it < 12) pose.feet != "right" else pose.feet != "left" }
        for (x in legsDown) lifted(x, 12, 2, 3, body)

        // Add-ons, from the part each is worn on.
        if (look == null || look.avatar != "clawd") return
        for (slot in WEAR_ORDER) {
            val a = look.worn.firstOrNull { it.slot == slot } ?: continue
            when (slot) {
                "feet" -> for (x in legsDown) art(c, p, a.art, a.palette, left, up, cell, x + a.atX, 12 + a.atY)
                "hand" -> art(c, p, a.art, a.palette, left, up, cell, 21 + a.atX, rightArm + a.atY)
                else -> art(c, p, a.art, a.palette, left, up, cell, a.atX, a.atY)
            }
        }
    }

    private val WEAR_ORDER = listOf("head", "eyes", "neck", "hand", "feet")

    private fun spriteKey(state: SpriteView.State): String = when (state) {
        SpriteView.State.Listening -> "listening"
        SpriteView.State.Thinking -> "thinking"
        SpriteView.State.Working -> "working"
        else -> "idle"
    }

    /** The next of [marks] (sorted) after [at], where the list repeats every [loop]: how long to wait for it. */
    private fun until(at: Long, loop: Long, marks: LongArray): Long {
        val c = at % loop
        val next = marks.firstOrNull { it > c } ?: (loop + marks[0])
        return next - c
    }

    /**
     * How many milliseconds after [ms] (since the bot appeared) the picture of [state] next differs from the one at
     * [ms], or null when it never does: the view wakes then and not before. Mirrors [pose] and [drawSprite]; every
     * change falls on a multiple of [TICK_MS].
     */
    fun nextChange(state: SpriteView.State, ms: Long, look: MiniLook?): Long? {
        val s = spriteOf(look)
        if (s == null) return when (state) {
            SpriteView.State.Idle -> until(ms, 9000, IDLE_MARKS)
            SpriteView.State.Thinking -> 500 - ms % 500
            SpriteView.State.Working -> 150 - ms % 150
            else -> null
        }
        // Needs you and asleep show the first resting picture, as it is: nothing to wake for.
        if (state == SpriteView.State.NeedsYou || state == SpriteView.State.Asleep) return null
        val key = spriteKey(state)
        val own = s.frames[key] ?: s.frames["idle"] ?: return null
        var wait: Long? = null
        if (own.size > 1) wait = period(key) - ms % period(key)
        if (state == SpriteView.State.Idle && s.frames.containsKey("blink")) {
            val blink = until(ms, 4200, BLINK_MARKS)
            wait = if (wait == null) blink else minOf(wait, blink)
        }
        return wait
    }

    private val IDLE_MARKS = longArrayOf(2800, 2950, 4600, 5400, 6200, 6900, 7050)
    private val BLINK_MARKS = longArrayOf(150, 4200)

    private fun period(state: String): Long = when (state) {
        "working" -> 250
        "idle" -> 600
        else -> 500
    }

    /**
     * Draws a bot with its own pictures with the top-left of its grid at ([left], [top]): the resting picture, a blink
     * now and then while it rests, the state's own picture while it listens, thinks or works (a few are played in turn),
     * and the resting picture for needs you and asleep. A shadow row under it, as on the PC.
     */
    fun drawSprite(c: Canvas, s: SpriteArt, state: SpriteView.State, tick: Int, still: Boolean, left: Int, top: Int, cell: Int, p: Paint) {
        val idle = s.frames["idle"] ?: return
        val key = spriteKey(state)
        val ms = tick.toLong() * TICK_MS
        val own = s.frames[key] ?: idle
        var picture = own[0]
        // Needs you and asleep use the first resting picture only (no turns, no blink); the tag and the dimming say the rest.
        val resting = state == SpriteView.State.NeedsYou || state == SpriteView.State.Asleep
        if (!still && !resting) {
            if (own.size > 1) picture = own[((ms / period(key)) % own.size).toInt()]
            if (key == "idle" && state == SpriteView.State.Idle) s.frames["blink"]?.let { if (ms % 4200 < 150) picture = it[0] }
        }

        // The shadow spans the columns the resting picture fills, a cell in from each end when it is wide.
        var from = s.width
        var to = -1
        for (row in idle[0]) for (x in 0 until s.width) if (row[x] != '.') {
            from = minOf(from, x)
            to = maxOf(to, x)
        }
        if (to >= 0) {
            if (to - from >= 4) {
                from++
                to--
            }
            cells(c, p, left, top, cell, from, s.height, to - from + 1, 1, SHADE)
        }
        art(c, p, picture, s.palette, left, top, cell, 0, 0)
    }
}
