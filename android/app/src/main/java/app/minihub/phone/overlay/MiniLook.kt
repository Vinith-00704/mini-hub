package app.minihub.phone.overlay

import org.json.JSONArray
import org.json.JSONObject

/** A piece worn on Clawd: [art] is rows of palette keys (`.` is nothing), [atX], [atY] the top-left cell, counted from the part it is worn on. */
data class AddonArt(val id: String, val name: String, val slot: String, val palette: Map<Char, Int>, val art: List<String>, val atX: Int, val atY: Int)

/** A bot's own pixel art: [frames] is, per state, one to three pictures, each [height] rows of [width] palette keys. */
data class SpriteArt(val width: Int, val height: Int, val palette: Map<Char, Int>, val frames: Map<String, List<List<String>>>)

/** How the PC's bot looks right now (docs/04 > The look): what the phone draws. [skin] and palette colours are 0xFFrrggbb. */
data class MiniLook(val avatar: String, val skin: Int, val sprite: SpriteArt?, val worn: List<AddonArt>)

/**
 * The check on a look, with the same limits and the same placement rule as the hub's `miniLook`
 * (protocol/src/link.ts) and the plugin's `checkAddon`; the phone's tests run the shared example files through it.
 * [read] gives null when anything fails: a look is taken whole or not at all. Keys it does not know are ignored, as the
 * hub's schema does.
 */
object LookCheck {
    const val COLOURS = 8
    const val ART_WIDTH = 28
    const val ART_HEIGHT = 21
    const val WORN = 5
    const val SPRITE_MIN = 8
    const val SPRITE_MAX = 24
    const val SPRITE_COLOURS = 16
    const val SPRITE_FRAMES = 3

    val SLOTS = listOf("head", "eyes", "neck", "feet", "hand")
    private val STATES = setOf("idle", "blink", "listening", "thinking", "working", "done", "error")

    /**
     * Where an add-on is counted from, per slot: the left, top, right and bottom origin on Clawd's grid. Head, eyes and
     * neck from the body (0, 0); the hand from the right arm (21, 2 raised, 21, 6 lowered); feet from the first and the
     * last leg (4 and 18, row 12). The canvas is columns -2..25, rows -6..14.
     */
    val ORIGIN: Map<String, IntArray> = mapOf(
        "head" to intArrayOf(0, 0, 0, 0),
        "eyes" to intArrayOf(0, 0, 0, 0),
        "neck" to intArrayOf(0, 0, 0, 0),
        "hand" to intArrayOf(21, 2, 21, 6),
        "feet" to intArrayOf(4, 12, 18, 12),
    )

    private val HEX = Regex("^#[0-9a-fA-F]{6}$")
    private val KEY = Regex("^[A-Za-z0-9]$")
    private val ID = Regex("^[a-z0-9-]{1,40}$")

    private class Bad : Exception()

    private fun fail(): Nothing = throw Bad()

    private fun JSONObject.text(k: String, min: Int, max: Int): String {
        val v = opt(k) as? String ?: fail()
        if (v.length < min || v.length > max) fail()
        return v
    }

    private fun JSONObject.obj(k: String): JSONObject = opt(k) as? JSONObject ?: fail()

    private fun JSONObject.list(k: String, min: Int, max: Int): JSONArray {
        val a = opt(k) as? JSONArray ?: fail()
        if (a.length() < min || a.length() > max) fail()
        return a
    }

    private fun whole(v: Any?): Int {
        val n = v as? Number ?: fail()
        val d = n.toDouble()
        if (d != Math.floor(d) || d < Int.MIN_VALUE || d > Int.MAX_VALUE) fail()
        return d.toInt()
    }

    private fun JSONObject.count(k: String, min: Int, max: Int): Int {
        val v = whole(opt(k))
        if (v < min || v > max) fail()
        return v
    }

    private fun colour(v: Any?): Int {
        val s = v as? String ?: fail()
        if (!HEX.matches(s)) fail()
        return 0xFF000000.toInt() or s.substring(1).toInt(16)
    }

    private fun palette(o: JSONObject, max: Int): Map<Char, Int> {
        val out = LinkedHashMap<Char, Int>()
        for (k in o.keys()) {
            if (!KEY.matches(k)) fail()
            out[k[0]] = colour(o.opt(k))
        }
        if (out.isEmpty() || out.size > max) fail()
        return out
    }

    private fun rows(a: JSONArray): List<String> = (0 until a.length()).map { a.opt(it) as? String ?: fail() }

    /** Whether the item, [w] by [h] cells at ([x], [y]) counted from its part, sits inside Clawd's canvas. */
    fun placedInside(slot: String, w: Int, h: Int, x: Int, y: Int): Boolean {
        val (left, top, right, bottom) = ORIGIN[slot] ?: return false
        return left + x >= -2 && right + x + w <= 26 && top + y >= -6 && bottom + y + h <= 15
    }

    private fun addon(o: JSONObject): AddonArt {
        val id = o.text("id", 1, 40)
        if (!ID.matches(id)) fail()
        val name = o.text("name", 1, 40)
        val slot = o.text("slot", 1, 10)
        if (slot !in SLOTS) fail()
        val palette = palette(o.obj("palette"), COLOURS)
        val art = rows(o.list("art", 1, ART_HEIGHT))
        val w = art[0].length
        if (w < 1 || w > ART_WIDTH || art.any { it.length != w }) fail()
        if (art.any { row -> row.any { it != '.' && it !in palette } }) fail()
        if (art.none { row -> row.any { it != '.' } }) fail()
        val at = o.list("at", 2, 2)
        val x = whole(at.opt(0))
        val y = whole(at.opt(1))
        if (!placedInside(slot, w, art.size, x, y)) fail()
        return AddonArt(id, name, slot, palette, art, x, y)
    }

    private fun sprite(o: JSONObject): SpriteArt {
        val width = o.count("width", SPRITE_MIN, SPRITE_MAX)
        val height = o.count("height", SPRITE_MIN, SPRITE_MAX)
        val palette = palette(o.obj("palette"), SPRITE_COLOURS)
        val raw = o.obj("frames")
        val frames = LinkedHashMap<String, List<List<String>>>()
        for (state in raw.keys()) {
            if (state !in STATES) fail()
            val pictures = raw.list(state, 1, SPRITE_FRAMES)
            frames[state] = (0 until pictures.length()).map { i ->
                val picture = rows(pictures.opt(i) as? JSONArray ?: fail())
                if (picture.isEmpty() || picture.size != height) fail()
                if (picture.any { row -> row.length != width || row.any { it != '.' && it !in palette } }) fail()
                picture
            }
        }
        if ("idle" !in frames) fail()
        return SpriteArt(width, height, palette, frames)
    }

    /** The look in [o], or null when anything in it fails the limits. */
    fun read(o: JSONObject): MiniLook? = try {
        val avatar = o.text("avatar", 1, 20)
        val skin = colour(o.opt("skin"))
        // Absent is fine; a null is not (the hub's schema says the same).
        val sprite = if (o.has("sprite")) sprite(o.obj("sprite")) else null
        val worn = o.list("worn", 0, WORN).let { a -> (0 until a.length()).map { addon(a.opt(it) as? JSONObject ?: fail()) } }
        if (worn.map { it.slot }.toSet().size != worn.size) fail()
        if (avatar != "clawd" && worn.isNotEmpty()) fail()
        if (sprite != null && avatar != "custom") fail()
        MiniLook(avatar, skin, sprite, worn)
    } catch (_: Bad) {
        null
    } catch (_: org.json.JSONException) {
        null
    }

    private fun hex(c: Int): String = "#%06x".format(c and 0xFFFFFF)

    private fun palette(p: Map<Char, Int>): JSONObject = JSONObject().apply { for ((k, v) in p) put(k.toString(), hex(v)) }

    /** The look as the frame carries it: [read] of the result gives the same look back. */
    fun write(l: MiniLook): JSONObject = JSONObject().apply {
        put("avatar", l.avatar)
        put("skin", hex(l.skin))
        l.sprite?.let { s ->
            put(
                "sprite",
                JSONObject()
                    .put("width", s.width)
                    .put("height", s.height)
                    .put("palette", palette(s.palette))
                    .put("frames", JSONObject().apply { for ((state, pictures) in s.frames) put(state, JSONArray().apply { pictures.forEach { p -> put(JSONArray(p)) } }) }),
            )
        }
        put(
            "worn",
            JSONArray().apply {
                l.worn.forEach { a ->
                    put(
                        JSONObject().put("id", a.id).put("name", a.name).put("slot", a.slot).put("palette", palette(a.palette))
                            .put("art", JSONArray(a.art)).put("at", JSONArray().put(a.atX).put(a.atY)),
                    )
                }
            },
        )
    }
}
