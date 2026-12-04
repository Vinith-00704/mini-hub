package app.minihub.phone.overlay

import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import app.minihub.phone.ui.look.Look

/**
 * The floating bot: Clawd, Claude Code's crab, as the PC draws it (see [ClawdArt]), or the PC bot's own pixel art, in
 * the [look] the hub last sent (plain Clawd before the first). No disc and no ring: the crab stands on its own shadow,
 * every cell a whole number of the screen's pixels, centred in what is left of the view. The small [label] sits under
 * it as an outlined tag. The poses are the PC's by state; the phone's "remove animations" stops all motion.
 */
class SpriteView(context: Context) : View(context) {
    enum class State { Idle, Listening, Thinking, Working, NeedsYou, Asleep }

    var state: State = State.Idle
        set(value) {
            field = value
            schedule()
            invalidate()
        }

    /** The small word under the bot ("thinking"); nothing while it rests. */
    var label: String? = null
        set(value) {
            field = value
            invalidate()
        }

    /** How the PC's bot looks; null draws plain Clawd. Its size changes with what is worn: ask [wantedHeight] again. */
    var look: MiniLook? = null
        set(value) {
            field = value
            schedule()
            invalidate()
        }

    /** Whether the tag under the crab is drawn (the approval card says who asks in words, so it has none). */
    var showTag: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val crab = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val tag = Paint()
    private val tagRim = Paint().apply { style = Paint.Style.STROKE }
    private val words = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Look.sans(context, 800)
    }
    private val tagBox = RectF()
    private var startedAt = 0L
    private var still = Look.stillness(context)

    // Follows the phone's "remove animations" while the bot is on screen.
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            still = Look.stillness(context)
            schedule()
            invalidate()
        }
    }

    private val ticker = Runnable {
        invalidate()
        schedule()
    }

    // Redrawn only when the picture changes: one wake-up at the next change, none for a still pose, none while the
    // window is not showing or the screen is off.
    private var screenOn = true

    private fun schedule() {
        removeCallbacks(ticker)
        if (!isAttachedToWindow || still || !screenOn || windowVisibility != VISIBLE) return
        val wait = ClawdArt.nextChange(state, SystemClock.uptimeMillis() - startedAt, look) ?: return
        postDelayed(ticker, wait.coerceAtLeast(1L))
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        schedule()
        invalidate()
    }

    override fun onScreenStateChanged(screenState: Int) {
        super.onScreenStateChanged(screenState)
        screenOn = screenState == SCREEN_STATE_ON
        schedule()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startedAt = SystemClock.uptimeMillis()
        still = Look.stillness(context)
        context.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        schedule()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(ticker)
        context.contentResolver.unregisterContentObserver(observer)
        super.onDetachedFromWindow()
    }

    /** The height of the tag's band under the crab. */
    private fun band(): Int = if (showTag) (18 * density).toInt() else 0

    private fun spriteOf(look: MiniLook?): SpriteArt? = look?.takeIf { it.avatar == "custom" }?.sprite

    /** The rows the crab takes: the grid and its shadow row with room above for what is worn, or the bot's own art and its shadow. */
    private fun rows(look: MiniLook?): Int = spriteOf(look)?.let { it.height + 1 } ?: (ClawdArt.rowsAbove(look) + 16)

    /** The height this view wants when it is [widthPx] wide: the crab at the largest whole-pixel cell that fits, and the tag's band. */
    fun wantedHeight(widthPx: Int): Int = rows(look) * ClawdArt.cellFor(widthPx, look) + band()

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        val look = look
        val sprite = spriteOf(look)
        val rows = rows(look)
        val room = h - band()
        // The largest whole-pixel cell that fits the width (and the height, when the view is shorter than it asked for).
        val cell = minOf(ClawdArt.cellFor(w, look), room / rows).coerceAtLeast(1)
        val across = sprite?.width ?: 24
        val left = (w - across * cell) / 2
        val top = ((room - rows * cell) / 2).coerceAtLeast(0)
        val tick = if (still) 0 else ((SystemClock.uptimeMillis() - startedAt) / ClawdArt.TICK_MS).toInt()

        // Asleep is drawn as one picture at a lower alpha, so cells that overlap do not show through each other.
        val dim = state == State.Asleep
        val saved = if (dim) canvas.saveLayerAlpha(0f, 0f, w.toFloat(), h.toFloat(), 110) else -1
        if (sprite != null) ClawdArt.drawSprite(canvas, sprite, state, tick, still, left, top, cell, crab)
        else ClawdArt.draw(canvas, look, ClawdArt.pose(state, tick, still), left, top + ClawdArt.rowsAbove(look) * cell, cell, crab)
        if (dim) canvas.restoreToCount(saved)

        if (showTag) drawLabel(canvas, w, top + rows * cell, h)
    }

    /** The tag under the crab, outlined: the accent for needs you, red for listening (the microphone is open), else the look's ink. */
    private fun drawLabel(canvas: Canvas, w: Int, from: Int, h: Int) {
        val text = label?.takeIf { it.isNotEmpty() } ?: return
        if (h - from < 10 * density) return
        val p = Look.p
        val rim = when (state) {
            State.NeedsYou -> p.accent
            State.Listening -> p.danger
            else -> p.ink
        }
        val ink = when (state) {
            State.NeedsYou -> p.accentInk
            State.Listening -> p.danger
            else -> p.ink
        }
        // 10 sp, made smaller when the word would not fit under the bot (a large system font).
        var size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, resources.displayMetrics)
        words.textSize = size
        val room = w - 4 * density
        val wide = words.measureText(text)
        if (wide > room) {
            size *= room / wide
            words.textSize = size
        }
        val half = words.measureText(text) / 2 + 3 * density
        tagBox.set(w / 2f - half, from + 1 * density, w / 2f + half, h - 1 * density)
        tag.color = p.card
        canvas.drawRect(tagBox, tag)
        tagRim.color = rim
        tagRim.strokeWidth = (if (state == State.NeedsYou || state == State.Listening) 1.5f else 1f) * density
        canvas.drawRect(tagBox, tagRim)
        words.color = ink
        val metrics = words.fontMetrics
        canvas.drawText(text, w / 2f, tagBox.centerY() - (metrics.ascent + metrics.descent) / 2, words)
    }
}
