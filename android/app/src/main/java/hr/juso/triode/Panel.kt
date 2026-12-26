// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.*
import kotlin.math.*

interface Host { fun importFile(); fun exportFile(); fun rename(); fun monitor(on: Boolean); fun record(on: Boolean); fun buzz(); fun busy(): Boolean = false; fun silent(): Boolean = false; fun install() {}; fun clearEmx() {}; fun pickFirmware() {}; fun bundled(): String = ""
    fun kept(): List<String> = emptyList(); fun keep() {}; fun fetch(name: String) {}; fun forget(name: String) {}; fun finish(set: Int = -1): Int = 0 }

/**
 * The instrument's front, one view, many fingers at once. It is worked as a machine of its kind is: a small display with a dial,
 * a printed menu of what the dial turns, keys for the modes, SHIFT for what is printed under the step keys. A tap on the
 * display opens it to the whole upper half, for what needs room: notes, motion, songs.
 */
class Panel(ctx: Context, val link: Link, private val host: Host) : View(ctx) {
    enum class Page(val label: String) { PANEL("PANEL"), PATTERNS("PATTERNS"), SETUP("SETTINGS"), NOTES("NOTES"), MOTION("MOTION"), SONG("SONG"), SOUND("SOUND"), INSTALL("INSTALL") }
    private fun photo(id: Int) = BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inScaled = false }).also { it.setHasMipMap(true) }
    private val d = Draw(resources.getFont(R.font.panel), resources.getFont(R.font.panel_bold), photo(R.drawable.tubes_warm), photo(R.drawable.tubes_hot)); private var u = 1f; private var W = 880f; private var face: Bitmap? = null
    var page = Page.PANEL; set(v) { field = v; popup = null; build() }
    val p get() = link.pat
    var part = 0; private var fxSel = 0; private var keyboard = false; private var patSet = false; private var oct = 3; private var bar = 0; private var follow = true; private var setBank = 0
    private var mute = 0; private var solo = 0; private var tube = 48; private var tubeAt = 0L; private var lastNote = IntArray(16) { 48 }; private var lockBpm = 0; private var lastPat = -1
    private var shown: Prm? = null; private var shownAt = 0L; private var msg = ""; private var msgAt = 0L; private var rib = 0; private var sl = 0; private var dialTurn = 0f
    private var lane = 0; private var song = 0; private var songAt = 0; private var bank = 0; private var shelf = 0; private var step = 0; private val taps = ArrayList<Long>(); private var hit = 0f
    @Volatile var level = 0f; @Volatile var usbIn = false; @Volatile var monitoring = false; @Volatile var recording = false; @Volatile var recSecs = 0; @Volatile var soundNote = ""; val scope = FloatArray(256)
    private fun t() = SystemClock.uptimeMillis()
    private fun st() = link.status
    private val col = -1
    init { d.fin = FINISHES[host.finish().coerceIn(0, FINISHES.size - 1)] }
    fun say(s: String) { msg = s; msgAt = t(); postInvalidate() }

    // ------------------------------------------------------------- widgets
    open inner class Wg(val x: Float, val y: Float, val w: Float, val h: Float) { var down = false; open val glass get() = true; open fun print() {}; open fun draw() {}; open fun press(px: Float, py: Float) {}; open fun drag(px: Float, py: Float, dx: Float, dy: Float) {}; open fun up(px: Float, py: Float, tap: Boolean) {}; open fun hold() = false
        open fun has(px: Float, py: Float) = px >= x && px < x + w && py >= y && py < y + h }
    /** something on the metal, not on the glass */
    open inner class Hw(x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) { override val glass get() = false }
    private val wd = ArrayList<Wg>(); private var popup: Pop? = null
    private fun touch(q: Prm) { shown = q; shownAt = t(); msg = "" }
    private fun set(q: Prm, v: Int) { val k = v.coerceIn(q.lo, q.hi); synchronized(link) { if (q.at in O.Q until O.TRIG && (q.at - O.Q) % 32 == Q.SND) Pattern.sound(p, (q.at - O.Q) / 32, k) else q.put(p, k) }; touch(q); invalidate() }

    // ------------------------------------------------------------- what is touched here is under the FM-1's four knobs at once
    private class Sec(val name: String, val x: Float, val y: Float, val w: Float, val h: Float, val tx: Float, val ty: Float, val of: () -> List<Prm?>)
    private val secs = ArrayList<Sec>(); private var pulled = ""; private var pulledAt = IntArray(4)
    private fun pull(name: String, l: List<Prm?>) { val at = IntArray(4) { l.getOrNull(it)?.at ?: 0x3FFF }; val s = st() ?: return; if (name == pulled && at.contentEquals(pulledAt) && (0..3).all { s.knob(it) == at[it] }) return
        pulled = name; pulledAt = at; val v = IntArray(20); for (i in 0 until 12) v[i] = name.getOrElse(i) { ' ' }.code; for (i in 0..3) { v[12 + 2 * i] = at[i] shr 7; v[13 + 2 * i] = at[i] and 127 }; link.now(0x1A, *v) }
    private val TUBE = Prm(0x3FFE, "TUBE GAIN", 0, 127)
    private fun one(k: Int) = if (part < 14 || k == Q.LEVEL || k == Q.MOT) Params.q(p, part, k) else null
    private fun ofPart() = if (Pattern.synth(part)) listOf(one(Q.SND), one(Q.CUT), one(Q.RES), one(Q.EGT)) else if (part < 9) listOf(one(Q.WAVE), one(Q.PITCH), one(Q.EGT), one(Q.LEVEL)) else listOf(one(Q.LEVEL), one(Q.MOT))
    private fun ofPattern() = listOf(Params.bpm, Params.swing, Params.len, Params.last(p))
    private fun pullPart() = pull(Names.PART[part], ofPart())
    private fun pullAt(px: Float, py: Float, w: Wg?) { if (w is Part) return pullPart(); if (w is Ribbon || w is Slider) return pull("ARPEGGIO", listOf(Params.scale, Params.centre, Params.roll, Params.bpm)); if (w is SoundWin) return pullPart(); if (py > 247f) return
        if (page == Page.PANEL) secs.firstOrNull { px >= it.x && px < it.x + it.w && py >= it.y && py < it.y + it.h }?.let { pull(it.name, it.of()) }
        else when (page) { Page.PATTERNS, Page.SETUP, Page.SONG -> pull("PATTERN", ofPattern()); Page.NOTES, Page.MOTION -> pullPart(); Page.SOUND -> pull("OUTPUT", listOf(TUBE, Params.bpm, Params.swing, Params.lpf)); else -> {} } }
    /** the FM-1's knob that turns this, 1..4, or 0 */
    private fun knobOf(at: Int): Int { val s = st() ?: return 0; for (i in 0..3) if (s.knob(i) == at) return i + 1; return 0 }
    private fun badge(at: Int, x: Float, y: Float) { val k = knobOf(at); if (k > 0) { d.dot(x, y, 5.4f, 0xFF1A0605.toInt()); d.dot(x, y, 4.7f, 0xFFE8361C.toInt()); d.text("$k", x, y - .2f, 7.6f, -1, 1) } }
    inner class Tag(val cx: Float, val cy: Float, val at: () -> Prm?) : Hw(cx, cy, 0f, 0f) { override fun has(px: Float, py: Float) = false; override fun draw() { at()?.let { badge(it.at, cx, cy) } } }
    private fun nth(at: Int) = 0
    /** a moving knob's place now, or -1 */
    private fun moving(q: Prm): Float { val s = st() ?: return -1f; if (!s.playing) return -1f
        val i = if (q.at >= O.Q && q.at < O.TRIG) Pattern.motion(p, (q.at - O.Q) / 32, (q.at - O.Q) % 32) else if (q.at in O.FX until O.FX + 12 && (q.at - O.FX) % 4 in 1..2) Pattern.motion(p, 16 + (q.at - O.FX) / 4, (q.at - O.FX) % 4 - 1) else -1
        if (i < 0) return -1f; return ((Pattern.u(p, O.MOT + i * 128 + s.step) - q.lo) / (q.hi - q.lo).toFloat()).coerceIn(0f, 1f) }

    /** a knob on the metal, the scale and the name printed round it */
    inner class Pot(cx: Float, cy: Float, val rad: Float, val label: String, val inv: Boolean = false, val mid: Boolean = false, val cw: Float = rad * 3.1f, val q: () -> Prm?) : Hw(cx - cw / 2, cy - rad * 1.6f, cw, rad * 3.5f) {
        private val cx = x + w / 2; private val cy = y + rad * 1.6f; private var acc = 0f; private var last = 0L
        override fun print() { d.ticks(cx, cy, rad, mid); if (inv) d.inverse(label, cx, cy + rad * 1.5f + 3.6f, 6.9f) else d.print(label, cx, cy + rad * 1.5f + 3.6f, 7.4f, max = w) }
        override fun draw() { val q = q(); val v = if (q == null) 0f else ((q.get(p) - q.lo) / (q.hi - q.lo).toFloat()).coerceIn(0f, 1f); d.pot(cx, cy, rad, v); val m = if (q == null || down) -1f else moving(q); if (m >= 0) { val a = Math.toRadians(135.0 + 270 * m); d.lamp(cx + cos(a).toFloat() * rad * 1.28f, cy + sin(a).toFloat() * rad * 1.28f, true, rad = 1.5f) }; if (q != null) badge(q.at, cx - rad * 1.32f, cy + rad * 1.12f) }
        override fun press(px: Float, py: Float) { acc = 0f; val q = q() ?: return; val n = t(); if (n - last < 300) { set(q, q.get(link.orig)); host.buzz() }; last = n; touch(q) }
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { val q = q() ?: return; val sp = q.hi - q.lo; acc += (dx * .5f - dy) * (if (sp < 24) sp / 110f else sp / 170f); val n = acc.toInt(); if (n != 0) { acc -= n; val o = q.get(p); var v = (o + n).coerceIn(q.lo, q.hi); if (q.mid >= 0 && (o - q.mid).toLong() * (v - q.mid) < 0) { v = q.mid; acc = 0f; host.buzz() }; if ((v == q.lo || v == q.hi) && v != o) host.buzz(); set(q, v) } } }
    /** the two switches of sixteen places */
    inner class Switch(x: Float, y: Float, w: Float, h: Float, val rad: Float, val names: Array<String>, val get: () -> Prm?, val put: (Int) -> Unit) : Hw(x, y, w, h) { private var acc = 0f; private val cx = x + w / 2; private val cy = y + h * .53f
        private fun an(i: Int) = 112.5 + 21.0 * i
        override fun print() { for (i in 0..15) { val a = Math.toRadians(an(i)); val q = cos(a).toFloat(); val s = sin(a).toFloat(); d.line(cx + q * rad * 1.16f, cy + s * rad * 1.16f, cx + q * rad * 1.32f, cy + s * rad * 1.32f, d.fin.print, 1f); val al = if (q > .1f) 0 else if (q < -.1f) 2 else 1; val k = if (abs(q) < .5f) 1.58f + .1f * abs(s) else 1.46f; val room = if (al == 0) x + w - (cx + q * rad * k) else if (al == 2) cx + q * rad * k - x else 40f; d.print(names[i], cx + q * rad * k, cy + s * rad * (if (abs(q) < .25f && s < 0) 1.98f else if (abs(q) < .5f) 1.68f else 1.52f), 6.5f, al, max = room) } }
        override fun draw() { val v = get()?.get(p) ?: 0; d.pot(cx, cy, rad, v / 15f, true, an(0), 315.0); get()?.let { badge(it.at, cx, cy + rad * 1.34f) } }
        override fun press(px: Float, py: Float) { acc = 0f; get()?.let { touch(it) } }
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { acc += (dx * .7f - dy) / 13f; val n = acc.toInt(); if (n != 0) { acc -= n; val q = get() ?: return; val v = (q.get(p) + n).coerceIn(0, 15); if (v != q.get(p)) { put(v); host.buzz(); touch(get()!!) } } }
        override fun up(px: Float, py: Float, tap: Boolean) { if (tap) get()?.let { q -> val a = (Math.toDegrees(atan2((py - cy).toDouble(), (px - cx).toDouble())) - an(0) + 720 + 10) % 360; val i = (a / 21).toInt(); if (hypot(px - cx, py - cy) > rad && i in 0..15) { put(i); host.buzz(); touch(get()!!) } else pick(q, put) } } }
    /** a small key with its word on it, or printed over it */
    inner class Key(x: Float, y: Float, w: Float, h: Float, val name: String, val over: String? = null, val size: Float = 7.2f, val dark: Boolean = false, val green: Boolean = false, val lit: () -> Boolean = { false }, val sign: ((Float, Float) -> Unit)? = null, val hot: () -> Unit) : Hw(x, y, w, h) { var used = false
        override fun has(px: Float, py: Float) = px >= x - 2 && px < x + w + 2 && py >= y - 4 && py < y + h + 4
        override fun print() { if (over != null) d.print(over, x + w / 2, y - 6f, 6.4f, max = w + 10) }
        override fun draw() { val on = lit(); d.rubber(x, y, w, h, if (on) 1f else 0f, down, green, min(3.4f, h * .3f), dark); val s = sign; if (s != null) s(x + w / 2, y + h / 2 + (if (down) .8f else 0f)) else d.legend(name, x + w / 2, y + h / 2 + (if (down) .8f else 0f), size, dark && !on, w - 4) }
        override fun press(px: Float, py: Float) { used = false; host.buzz(); hot(); invalidate() } }
    /** lamps with their words, one of them on */
    inner class Lamps(x: Float, y: Float, val dy: Float, val names: List<String>, val signs: Boolean = false, val inv: Set<Int> = emptySet(), val on: () -> Int) : Hw(x, y, 40f, dy * names.size) { override fun has(px: Float, py: Float) = false
        override fun print() { for (i in names.indices) { val yy = y + dy * (i + .5f); if (signs) wave(names[i], x + 12, yy) else if (i in inv) { val w = d.width(names[i], 6.6f, true, .035f) + 5; d.inverse(names[i], x + 7 + w / 2, yy, 6.6f, w) } else d.print(names[i], x + 8, yy, 6.9f, 0) } }
        override fun draw() { val v = on(); for (i in names.indices) d.lamp(x, y + dy * (i + .5f), i == v) } }
    private fun wave(k: String, x: Float, y: Float) { d.path.rewind(); val a = 3.2f; val P = d.path; when (k) { "saw" -> { P.moveTo(x - 6, y + a); P.lineTo(x - 6, y - a); P.lineTo(x, y + a); P.lineTo(x, y - a); P.lineTo(x + 6, y + a) }; "squ" -> { P.moveTo(x - 6, y + a); P.lineTo(x - 6, y - a); P.lineTo(x - 2, y - a); P.lineTo(x - 2, y + a); P.lineTo(x + 2, y + a); P.lineTo(x + 2, y - a); P.lineTo(x + 6, y - a); P.lineTo(x + 6, y + a) }; "tri" -> { P.moveTo(x - 6, y + a); P.lineTo(x - 3, y - a); P.lineTo(x, y + a); P.lineTo(x + 3, y - a); P.lineTo(x + 6, y + a) }
        "sh" -> { P.moveTo(x - 6, y); P.lineTo(x - 3, y); P.lineTo(x - 3, y - a); P.lineTo(x, y - a); P.lineTo(x, y + a); P.lineTo(x + 3, y + a); P.lineTo(x + 3, y - 1); P.lineTo(x + 6, y - 1) }; "eg" -> { P.moveTo(x - 6, y + a); P.lineTo(x - 6, y - a); P.quadTo(x - 4.4f, y + a * .8f, x + 6, y + a) }; else -> { P.moveTo(x - 6, y + a); P.lineTo(x - 6, y - a); P.lineTo(x + 3, y - a); P.lineTo(x + 3, y + a) } }; d.stroke(d.fin.print, 1.1f) }
    /** print and nothing else */
    inner class Ink(val f: () -> Unit) : Hw(0f, 0f, 0f, 0f) { override fun print() = f(); override fun has(px: Float, py: Float) = false }

    // ------------------------------------------------------------- on the glass
    inner class Knob(x: Float, y: Float, w: Float, h: Float, val label: String? = null, val c: () -> Int = { C.COPPER }, val dim: () -> Boolean = { false }, val q: () -> Prm) : Wg(x, y, w, h) {
        private val rad = min((w - 6) / 2.95f, (h - 15f) / 2.75f); private var acc = 0f; private var last = 0L
        override fun draw() { val q = q(); val v = q.get(p); val sp = (q.hi - q.lo).toFloat(); val cy = y + rad * 1.5f
            d.knob(x + w / 2, cy, rad, ((v - q.lo) / sp).coerceIn(0f, 1f), ((q.get(link.orig) - q.lo) / sp).coerceIn(0f, 1f), q.mid >= 0, down, c(), if (down) -1f else moving(q), nth(q.at))
            d.text(if (down) q.text(p) else label ?: q.name, x + w / 2, cy + rad * 1.38f + 7.5f, 9.2f, if (down) C.WHITE else if (dim()) C.DIM else C.TEXT, 1, max = w - 1) }
        override fun press(px: Float, py: Float) { acc = 0f; val n = t(); if (n - last < 300) { set(q(), q().get(link.orig)); host.buzz() }; last = n; touch(q()) }
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { val q = q(); val sp = q.hi - q.lo; acc += (dx * .5f - dy) * (if (sp < 24) sp / 110f else if (sp > 1000) sp / 900f else sp / 170f); val n = acc.toInt(); if (n != 0) { acc -= n; val o = q.get(p); var v = (o + n).coerceIn(q.lo, q.hi)
            if (q.mid >= 0 && (o - q.mid).toLong() * (v - q.mid) < 0) { v = q.mid; acc = 0f; host.buzz() }; set(q, v) } } }
    inner class Btn(x: Float, y: Float, w: Float, h: Float, val name: () -> String, val on: () -> Boolean = { false }, val size: Float = 9.4f, val c: () -> Int = { C.COPPER }, val dim: () -> Boolean = { false }, val long: (() -> Unit)? = null, val tap: () -> Unit) : Wg(x, y, w, h) {
        constructor(x: Float, y: Float, w: Float, h: Float, name: String, on: () -> Boolean = { false }, size: Float = 9.4f, c: Int = C.COPPER, tap: () -> Unit) : this(x, y, w, h, { name }, on, size, { c }, tap = tap)
        override fun draw() = d.button(x, y, w, h, name(), on(), down, size, c(), dim())
        override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { this.tap(); invalidate() } }
        override fun hold(): Boolean { val l = long ?: return false; l(); return true } }
    /** a dark window with a value: tap for the list, the ends step */
    inner class Win(x: Float, y: Float, w: Float, h: Float, val title: String?, val c: () -> Int = { C.COPPER }, val q: () -> Prm) : Wg(x, y, w, h) {
        override fun draw() { val q = q(); val ty = if (title != null) { d.text(title, x + w / 2, y + 5, 8.6f, C.TEXT, 1, max = w); y + 11 } else y; val hh = y + h - ty; d.rect(x, ty, w, hh, C.WELL, 4f); d.frame(x, ty, w, hh, if (down) c() else C.EDGE, 1f, 4f); d.text("‹", x + 7, ty + hh / 2 - 1, 15f, C.DIM, 1); d.text("›", x + w - 7, ty + hh / 2 - 1, 15f, C.DIM, 1); d.text(q.text(p), x + w / 2, ty + hh / 2, min(12f, hh * .62f), c(), 1, max = w - 30) }
        override fun press(px: Float, py: Float) { touch(q()) }
        override fun up(px: Float, py: Float, tap: Boolean) { if (!tap) return; val q = q(); if (px < x + w * .24f) set(q, q.get(p) - 1) else if (px > x + w * .76f) set(q, q.get(p) + 1) else if (q.opts != null) pick(q) { set(q(), it) } } }

    /** a list over the panel */
    inner class Pop(val title: String, val items: List<String>, var now: Int, val colour: Int, val groups: List<Pair<String, Int>> = emptyList(), val stay: Boolean = false, val take: (Int) -> Unit) { var y0 = 0f; private val cols = if (items.size > 60) 8 else if (items.size > 24) 6 else if (items.size > 12) 4 else 3; private val cw = (W - 40) / cols; private val ch = 27f; private val top = 40f
        private val cell = IntArray(items.size); private val heads = ArrayList<Pair<Int, String>>(); private var rows = 0          // a cell: row * cols + column; a kind starts a row of its own
        init { if (groups.isEmpty()) { for (i in items.indices) cell[i] = i; rows = (items.size + cols - 1) / cols } else { var i = 0; for ((n, c) in groups) { heads += rows to n; rows++; for (k in 0 until c) if (i < items.size) cell[i++] = rows * cols + k; rows += (c + cols - 1) / cols } } }
        val room = 400f - top - 14
        init { y0 = (cell.getOrElse(now) { 0 } / cols * ch - room / 2).coerceIn(0f, max(0f, rows * ch - room)) }
        fun draw() { d.glass(12f, 10f, W - 24, 380f); d.lcd = true; d.text(title, 24f, 25f, 14f, C.WHITE); d.text("CLOSE", W - 26, 25f, 11f, C.WHITE, 2)
            d.c.save(); d.c.clipRect(14f, top, W - 14, top + room)
            for ((r, n) in heads) { val yy = top + r * ch - y0; if (yy > top - ch && yy < top + room) { d.text(n, 24f, yy + ch * .62f, 11f, C.WHITE); val a = 30f + d.width(n, 11f); d.rect(a, yy + ch * .62f, W - 24 - a, 1f, C.WHITE) } }
            for (i in items.indices) { val xx = 20 + cell[i] % cols * cw; val yy = top + cell[i] / cols * ch - y0; if (yy < top - ch || yy > top + room) continue; d.button(xx + 2, yy + 2, cw - 4, ch - 5, items[i], i == now, false, 10.5f, -1) }
            d.c.restore(); d.lcd = false }
        fun tap(px: Float, py: Float) { if (py < top) { popup = null; return }; val i = cell.indexOf(((py - top + y0) / ch).toInt() * cols + ((px - 20) / cw).toInt()); if (px >= 20 && px < W - 20 && i >= 0) { if (stay) now = i else popup = null; take(i); host.buzz() } }
        fun drag(dy: Float) { y0 = (y0 - dy).coerceIn(0f, max(0f, rows * ch - room)) } }
    private fun pick(q: Prm, put: (Int) -> Unit) { val o = q.opts ?: return; popup = Pop(q.name, o.toList(), q.get(p) - q.lo, col) { put(q.lo + it) }; invalidate() }

    inner class Only(val on: () -> Boolean, val i: Wg, val dy: () -> Float = { 0f }) : Wg(i.x, i.y, i.w, i.h) { override fun has(px: Float, py: Float) = on() && i.has(px, py - dy()); override fun draw() { if (!on()) return; i.down = down; d.c.save(); d.c.translate(0f, dy()); i.draw(); d.c.restore() }; override fun press(px: Float, py: Float) = i.press(px, py - dy()); override fun drag(px: Float, py: Float, dx: Float, dy: Float) = i.drag(px, py, dx, dy); override fun up(px: Float, py: Float, tap: Boolean) = i.up(px, py - dy(), tap); override fun hold() = i.hold() }
    private fun q(k: Int) = { Params.q(p, part.coerceAtMost(15), k) }
    private fun qs(k: Int): () -> Prm? = { if (Pattern.synth(part)) Params.q(p, part, k) else null }
    private fun qp(k: Int): () -> Prm? = { if (part < 14) Params.q(p, part, k) else null }

    // ------------------------------------------------------------- what the dial turns
    private class M(val label: String, val text: () -> String, val orig: () -> Boolean = { true }, val dial: (Int) -> Unit)
    private fun mp(label: String, q: () -> Prm?) = M(label, { q()?.text(p) ?: "---" }, { q()?.let { it.get(p) == it.get(link.orig) } ?: true }) { n -> q()?.let { r -> set(r, r.get(p) + n * (if (r.wide) 10 else 1)) } }
    enum class Mode(val key: String) { PATTERN("PATTERN"), PART("PART EDIT"), STEP("STEP EDIT"), SONG("SONG"), GLOBAL("GLOBAL"), PHONE("PHONE") }
    private var mode = Mode.PATTERN; private val at = IntArray(6)
    private fun songP(i: Int) = (link.songs[song] ?: IntArray(0)).let { if (2 * i + 1 < it.size) it[2 * i] - 1 to it[2 * i + 1] - 64 else null }
    private fun stepN() = step.coerceIn(0, Pattern.steps(p) - 1)
    private fun patDial(n: Int) { val s = st() ?: return; val c = s.fact + s.user; if (s.song != 0) link.song(0); link.select((s.want + n + c) % c) }
    private val menu: Map<Mode, List<M>> = mapOf(
        Mode.PATTERN to listOf(M("PATTERN", { "" }) { patDial(it) }, mp("TEMPO") { Params.bpm }, mp("SWING") { Params.swing }, mp("ROLL TYPE") { Params.roll }, mp("LENGTH") { Params.len }, mp("BEAT") { Params.beat }, mp("ARP SCALE") { Params.scale }),
        Mode.PART to listOf(mp("SOUND") { if (Pattern.synth(part)) Params.q(p, part, Q.SND) else qp(Q.WAVE)() }, mp("OSC WAVE", qs(Q.WAVE)), mp("SYNTH TUNE", qs(Q.TUNE)), mp("SWING SW", qp(Q.SWING)), mp("ACCENT SW", qp(Q.ACC))),
        Mode.STEP to listOf(M("MOTION DEST", { val (a, k) = lanes[lane.coerceIn(0, lanes.size - 1)]; (if (a >= 16) "FX${a - 15} " else "") + Params.mot(p, a, k).name }) { lane = (lane + it).coerceIn(0, lanes.size - 1) },
            M("MOTION VAL", { val (a, k) = lanes[lane.coerceIn(0, lanes.size - 1)]; val i = Pattern.motion(p, a, k); "%d: %s".format(stepN() + 1, if (i < 0) "---" else "${Pattern.u(p, O.MOT + i * 128 + stepN())}") }) { n -> val (a, k) = lanes[lane.coerceIn(0, lanes.size - 1)]; val r = Params.mot(p, a, k); synchronized(link) { var i = Pattern.motion(p, a, k); if (i < 0) i = Pattern.addMotion(p, a, k, r.get(p)); if (i >= 0) { val o = O.MOT + i * 128 + stepN(); p[o] = (Pattern.u(p, o) + n).coerceIn(r.lo, r.hi).toByte() } } },
            M("GATE TIME", { if (Pattern.synth(part) && Pattern.on(p, part, stepN())) "%d: %.2f".format(java.util.Locale.US, stepN() + 1, Pattern.gateSteps(Pattern.gate(p, part, stepN()))) else "${stepN() + 1}: ---" }) { n -> if (Pattern.synth(part)) synchronized(link) { val o = O.GATE + (part - 9) * 128 + stepN(); p[o] = (Pattern.u(p, o) + n).coerceIn(1, 128).toByte() } },
            M("NOTE NO.", { if (Pattern.synth(part) && Pattern.on(p, part, stepN())) "${stepN() + 1}: " + Params.note(Pattern.note(p, part, stepN())) else "${stepN() + 1}: ---" }) { n -> if (Pattern.synth(part)) { synchronized(link) { if (!Pattern.on(p, part, stepN())) Pattern.set(p, part, stepN(), true, lastNote[part]) else { val o = O.NOTE + (part - 9) * 128 + stepN(); p[o] = (Pattern.u(p, o) + n).coerceIn(1, 127).toByte() }; lastNote[part] = Pattern.note(p, part, stepN()) }; hear() } }),
        Mode.SONG to listOf(M("SONG", { "S%02d  %d PAT".format(song + 1, (link.songs[song]?.size ?: 0) / 2) }) { song = (song + it).coerceIn(0, 15); songAt = 0; if (link.songs[song] == null) link.askSong(song) }, mp("TEMPO") { Params.bpm }, M("POSITION", { "%02d".format(songAt + 1) + (if (songP(songAt) == null) " END" else "") }) { songAt = (songAt + it).coerceIn(0, min(63, (link.songs[song]?.size ?: 0) / 2)) },
            M("PATTERN", { "%02d: ".format(songAt + 1) + (songP(songAt)?.let { pname(it.first) } ?: "END") }) { n -> val s = st(); if (s != null) { val a = link.songs[song] ?: IntArray(0); val v = songP(songAt)?.first ?: (s.pat - n); val b = if (2 * songAt < a.size) a.copyOf() else a + intArrayOf(1, 64); b[2 * songAt] = ((v + n + s.fact + s.user) % (s.fact + s.user)) + 1; link.putSong(song, b) } },
            M("NOTE OFFSET", { "%02d: ".format(songAt + 1) + (songP(songAt)?.let { Prm.sgn(it.second) } ?: "---") }) { n -> val a = link.songs[song]?.copyOf(); if (a != null && 2 * songAt + 1 < a.size) { a[2 * songAt + 1] = (a[2 * songAt + 1] + n).coerceIn(40, 88); link.putSong(song, a) } }),
        Mode.GLOBAL to listOf(mp("ARP CENTER") { Params.centre }, mp("LPF SLOPE") { Params.lpf }, M("BODY", { d.fin.name }) { n -> val i = (FINISHES.indexOf(d.fin) + n + FINISHES.size) % FINISHES.size; d.fin = FINISHES[i]; host.finish(i); build() }, M("FM-1 LOAD", { st()?.let { "${it.cpu}%" } ?: "---" }) {}),
        Mode.PHONE to listOf(M("LISTEN", { if (monitoring) "ON" else if (usbIn) "OFF" else "NO SOUND" }) { n -> if ((n > 0) != monitoring) host.monitor(n > 0) }, M("RECORD WAV", { if (recording) "%d:%02d".format(recSecs / 60, recSecs % 60) else "OFF" }) { n -> if ((n > 0) != recording) host.record(n > 0) }))
    private fun item() = menu[mode]!!.let { it[at[mode.ordinal].coerceIn(0, it.size - 1)] }
    private fun modeTo(m: Mode) { op = null; if (mode == m) at[m.ordinal] = (at[m.ordinal] + 1) % menu[m]!!.size else mode = m; if (m == Mode.SONG && link.songs[song] == null) link.askSong(song); shown = null; msg = "" }
    /** something WRITE carries out and STOP lets go */
    private class Op(val title: String, val text: () -> String, val dial: (Int) -> Unit = {}, val go: () -> Unit)
    private var op: Op? = null
    private fun ask(title: String, text: () -> String = { "WRITE = YES" }, dial: (Int) -> Unit = {}, go: () -> Unit) { op = Op(title, text, dial, go); shown = null; msg = "" }
    private fun pname(n: Int): String { val f = st()?.fact ?: 32; return if (n < f) "A%02d".format(n + 1) else "B%02d".format(n - f + 1) }
    private fun write() { val o = op; if (o != null) { op = null; o.go(); return }; val s = st() ?: return say("PLUG IN THE FM-1"); val f = s.fact; var k = if (s.pat >= f) s.pat - f else (0 until s.user).firstOrNull { !link.used[f + it] } ?: 0
        ask("WRITE TO", { pname(f + k) + " " + (if (link.used[f + k]) link.names[f + k] ?: "" else "EMPTY") }, { k = (k + it + s.user) % s.user }) { link.save(k); say("WRITTEN " + pname(f + k)) } }
    private fun dial(n: Int) { val o = op; dialTurn += n * .13f; host.buzz(); if (o != null) o.dial(n) else if (soloK?.down == true) { soloK!!.used = true; trans(n) } else { val q = shown; if (q != null && t() - shownAt < 5000) set(q, q.get(p) + n * (if (q.wide) 10 else 1)) else { item().dial(n); shown = null }; msg = "" }; invalidate() }
    private fun hear() { if (st()?.playing != true && Pattern.synth(part)) { link.on(part, lastNote[part], 100); val pt = part; val nn = lastNote[part]; postDelayed({ link.off(pt, nn) }, 120) } }

    // ------------------------------------------------------------- SHIFT and the words under the step keys
    private val SH = listOf("LAST\nSTEP", "MOVE\nDATA", "SHIFT\nNOTE", "COPY\nPART", "COPY\nSOUND", "CLEAR\nMOTION", "CLEAR\nPART", "CLEAR\nPATTERN", "INSERT\nPATTERN", "DELETE\nPATTERN", "CLEAR\nSONG", "DOUBLE\nLENGTH", "FILE\nIN", "FILE\nOUT", "KEEP ON\nPHONE", "FM-1\nINSTALL")
    private fun edit(f: () -> Unit) = synchronized(link) { f() }
    private fun shiftKey(i: Int) { shift = false; var to = part; val pn = Names.PART[part]
        val part2 = { n: Int -> val lo = if (part < 9) 0 else 9; val hi = if (part < 9) 8 else 13; to = (to + n).coerceIn(lo, hi) }
        when (i) { 0 -> ask("LAST STEP", { Params.last(p).text(p) }, { val r = Params.last(p); set(r, r.get(p) + it); shown = null }) {}
            1 -> { var m = 0; ask("MOVE DATA", { Prm.sgn(m) + " STEPS" }, { m += it; edit { Pattern.move(p, part, it) } }) {} }
            2 -> if (Pattern.synth(part)) { var m = 0; ask("SHIFT NOTE", { Prm.sgn(m) + " SEMI" }, { n -> m += n; edit { for (s in 0 until 128) { val o = O.NOTE + (part - 9) * 128 + s; val v = Pattern.u(p, o); if (v != 0) p[o] = (v + n).coerceIn(1, 127).toByte() } } }) {} } else say("SYNTH PARTS ONLY")
            3 -> if (part < 14) ask("COPY PART TO", { Names.PART[to] }, part2) { edit { for (s in 0 until 128) { Pattern.set(p, to, s, Pattern.on(p, part, s), if (Pattern.synth(part)) Pattern.note(p, part, s) else 0); if (Pattern.synth(part)) p[O.GATE + (to - 9) * 128 + s] = p[O.GATE + (part - 9) * 128 + s] }; for (k in 0 until 32) p[Pattern.q(to, k)] = p[Pattern.q(part, k)] }; say("COPIED") }
            4 -> if (part < 14) ask("COPY SOUND TO", { Names.PART[to] }, part2) { edit { for (k in 0 until 32) p[Pattern.q(to, k)] = p[Pattern.q(part, k)] }; say("COPIED") }
            5 -> ask("CLEAR MOTION", { pn }) { edit { for (m in 0 until 24) if (Pattern.u(p, O.MOTP + m) == part) p[O.MOTP + m] = -1 }; say("CLEARED") }
            6 -> ask("CLEAR PART", { pn }) { edit { Pattern.clearPart(p, part) }; say("CLEARED") }
            7 -> ask("CLEAR PATTERN") { edit { for (a in 0 until 16) Pattern.clearPart(p, a); for (m in 0 until 24) p[O.MOTP + m] = -1 }; say("CLEARED") }
            8 -> { val s = st(); val a = link.songs[song] ?: IntArray(0); if (s != null && a.size < 128) { val b = a.toMutableList(); val o = min(2 * songAt, b.size); b.add(o, 64); b.add(o, s.pat + 1); link.putSong(song, b.toIntArray()); mode = Mode.SONG; at[mode.ordinal] = 3; say("INSERTED " + pname(s.pat)) } }
            9 -> { val a = link.songs[song] ?: IntArray(0); if (2 * songAt < a.size) { val b = a.toMutableList(); b.removeAt(2 * songAt); b.removeAt(2 * songAt); link.putSong(song, b.toIntArray()); say("DELETED") } }
            10 -> ask("CLEAR SONG", { "S%02d".format(song + 1) }) { link.putSong(song, IntArray(0)); songAt = 0; say("CLEARED") }
            11 -> say(if (synchronized(link) { Pattern.double(p) }) "DOUBLED" else "8 BARS IS MAX"); 12 -> host.importFile(); 13 -> host.exportFile(); 14 -> host.keep(); else -> page = Page.INSTALL } }

    // ------------------------------------------------------------- the layout
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { u = h / 400f; W = w / u; build() }
    private var shift = false; private var muteK: Key? = null; private var soloK: Key? = null; private var shiftK: Key? = null; private var eraseK: Key? = null
    fun build() { wd.clear(); secs.clear(); if (W < 10 || width == 0) return
        if (page == Page.PANEL) upper() else { val tw = (W - 28 - 5 * 4) / 7.4f; wd += Btn(14f, 10f, tw * .9f, 21f, "CLOSE", size = 10f) { if (fwRun) say("NOT YET") else page = Page.PANEL }; var x = 14f + tw * .9f + 4; if (page != Page.INSTALL) { wd += Btn(x, 10f, tw * .7f, 21f, { if (st()?.playing == true) "STOP" else "PLAY" }, { st()?.playing == true }, 10f) { play() }; x += tw * .7f + 4 }; val gw = (W - 14 - x - 4 * 5) / 6; if (page != Page.INSTALL) for (g in Page.entries.drop(1).dropLast(1)) { wd += Btn(x, 10f, gw, 21f, g.label, { page == g }, 10f) { page = g }; x += gw + 4 }
            when (page) { Page.PATTERNS -> patterns(); Page.SETUP -> setup(); Page.NOTES -> notes(); Page.MOTION -> motion(); Page.SONG -> songs(); Page.INSTALL -> installer(); else -> sound() } }
        lower()
        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); d.c = Canvas(b); d.c.scale(u, u); d.lcd = false; d.plate(W, u); for (w in wd) if (!w.glass) w.print(); if (page != Page.PANEL) d.glass(9f, 7f, W - 18, 236f); face = b; invalidate() }

    private fun upper() { val x0 = 10f; val aw = W * .352f; val bx = x0 + aw + 8; val bw = W * .155f; val rx = bx + bw + 8; val rw = W - 10 - rx; val cw = rw * .525f; val dx = rx + cw + 6; val dw = W - 8 - dx
        // --- the display and its dial
        val lw = aw * .60f; wd += Lcd(x0 + 6, 13f, lw - 12, 62f)
        wd += Ink { d.print("TRIODE", x0 + aw * .99f, 10f, 13f, 2); d.series(x0 + aw * .99f - d.width("TRIODE", 13f, true, .035f) - 6f, 10f, 11f); val u0 = x0 + 6 + (lw - 12) * .03f; val c = (lw - 12) * .94f / 14; for (i in 0..13) { val s = Names.PARTS[i].removePrefix("S"); if (i < 9) d.print(s, u0 + c * (i + .5f), 85.5f, 6f) }; d.rule(u0 + 1, 90.5f, u0 + c * 9 - 2, 90.5f); d.inverse("S1  -  S5", u0 + c * 11.5f, 86.5f, 6f, c * 4.7f) }
        val kx = x0 + lw + 5; val kw = aw * .155f; wd += Key(kx, 21f, kw, 11.5f, "WRITE", size = 6.6f, lit = { op != null || st()?.dirty == true }) { if (shift) { shift = false; host.rename() } else write() }; wd += Key(kx, 40f, kw, 11.5f, "COMPARE", size = 6.6f) { link.reload(); say("AS WRITTEN") }; wd += Key(kx, 59f, kw, 11.5f, "TEMPO LOCK", size = 6.6f, lit = { lockBpm > 0 }) { lockBpm = if (lockBpm > 0) 0 else Params.bpm.get(p) }; wd += Key(kx, 78f, kw, 11.5f, "DISPLAY", size = 6.6f) { page = Page.NOTES }; wd += Ink { d.print("RENAME", kx + kw / 2, 15.5f, 6f) }
        val wr = min(aw * .105f, 27f); val wx = x0 + aw - wr - 6; wd += Dial(wx, 56f, wr); wd += object : Hw(wx - wr - 1, 24f, 1f, 1f) { override fun has(px: Float, py: Float) = false; override fun print() { d.print("BEAT", x + 5, y - 1, 6f, 0) }; override fun draw() { val s = st(); d.lamp(x, y - 1, s?.playing == true && s.step % 4 < 2, true) } }
        secs += Sec("PATTERN", 0f, 0f, x0 + aw + 3, 248f, -9f, 0f) { when (mode) { Mode.PART, Mode.STEP -> if (part < 14) listOf(ofPart()[0], qs(Q.TUNE)(), one(Q.SWING), one(Q.ACC)) else ofPart(); Mode.GLOBAL -> listOf(Params.centre, Params.lpf, Params.chain, TUBE); else -> ofPattern() } }
        secs += Sec("TUBE", bx - 4, 0f, bw + 4, 74f, -9f, 0f) { listOf(TUBE, one(Q.DRV).takeIf { Pattern.synth(part) }, one(Q.LEVEL), Params.bpm) }; secs += Sec("EFFECT", bx - 4, 74f, bw + 4, 174f, bx + bw / 2 - 25, 82f) { listOf(Params.fx(p, fxSel, 0), Params.fx(p, fxSel, 1), Params.fx(p, fxSel, 2), one(Q.SEND)) }
        secs += Sec("PART COMMON", rx - 4, 0f, cw + 5, 125f, rx + cw / 2 - 37, 14f) { listOf(if (part < 9) one(Q.PITCH) else qs(Q.GLIDE)(), one(Q.EGT), one(Q.PAN), one(Q.LEVEL)) }; secs += Sec("MODULATION", dx - 5, 0f, W - dx + 5, 125f, dx + dw / 2 - 34, 14f) { listOf(one(Q.MSPD), one(Q.MDEP), one(Q.MTYPE), one(Q.MDST)) }
        secs += Sec("OSCILLATOR", rx - 4, 125f, cw + 5, 122f, rx + 7, 134f) { if (Pattern.synth(part)) listOf(one(Q.OSC), one(Q.WAVE), one(Q.ED1), one(Q.ED2)) else ofPart() }; secs += Sec("FILTER", dx - 5, 125f, W - dx + 5, 122f, dx + 7, 134f) { if (Pattern.synth(part)) listOf(one(Q.CUT), one(Q.RES), one(Q.EGI), one(Q.DRV)) else ofPart() }
        // --- the menu, printed; the keys under it
        val my = 98f; val mx = x0 + 25; val mw = (aw - 27) / 6; wd += Key(x0 + 1, my + 3, 17f, 17f, "", sign = { a, b -> tri(a, b, 0f, -1f) }) { cur(-1) }; wd += Key(x0 + 1, my + 29, 17f, 17f, "", sign = { a, b -> tri(a, b, 0f, 1f) }) { cur(1) }
        wd += object : Hw(mx, my, aw - 27, 54f) { override fun print() { for (m in Mode.entries) { val xx = mx + m.ordinal * mw; d.rule(xx, my + .5f, xx, my + 52); menu[m]!!.forEachIndexed { i, a -> d.print(a.label, xx + 7.5f, my + 4 + i * 7.6f, 6.4f, 0, max = mw - 9) } } }
            override fun draw() { val xx = mx + mode.ordinal * mw; d.lamp(xx + 3.7f, my + 4 + at[mode.ordinal] * 7.6f, true, rad = 1.5f); for ((i, a) in listOf(1 to O.BPM, 2 to O.SWING, 4 to O.LEN)) badge(a, mx + mw - 9f, my + 4 + i * 7.6f) }
            override fun press(px: Float, py: Float) = drag(px, py, 0f, 0f); override fun drag(px: Float, py: Float, dx: Float, dy: Float) { val m = Mode.entries[((px - mx) / mw).toInt().coerceIn(0, 5)]; val i = ((py - my) / 7.6f).toInt().coerceIn(0, menu[m]!!.size - 1); if (m != mode || i != at[m.ordinal]) { op = null; mode = m; at[m.ordinal] = i; shown = null; msg = ""; host.buzz(); if (m == Mode.SONG && link.songs[song] == null) link.askSong(song) } } }
        for (m in Mode.entries) wd += Key(mx + m.ordinal * mw + 1, 158f, mw - 5, 12.5f, m.key, size = 6.6f, lit = { mode == m }) { modeTo(m) }
        // --- transport, in its recess
        val ty = 180f; val th = 67f; wd += Ink { d.well(x0, ty, aw, th, 0xFF141518.toInt(), 3f); val s = d.fin; d.fin = FINISHES[2]; d.print("ERASE", x0 + 7 + aw * .055f, ty + 10, 6.4f); d.fin = s }
        val g = 5f; val k = (aw - 12 - 6 * g) / 7.6f; val ky = ty + 17; val kh = 42f; var xx = x0 + 6
        eraseK = Key(xx, ky, k, kh, "", dark = true, sign = { a, b -> d.rect(a - 6.5f, b - 6, 2.4f, 12f, -1); tri(a + 1.5f, b, -1f, 0f, 6.5f, -1) }) { if (!shift) link.play(3) }.also { wd += it }; xx += k + g
        wd += Key(xx, ky, k, kh, "", dark = true, lit = { st()?.rec == true }, sign = { a, b -> d.dot(a, b, 6.4f, -1) }) { link.rec(st()?.rec != true) }; xx += k + g
        wd += Key(xx, ky, k, kh, "", dark = true, sign = { a, b -> d.rect(a - 5.6f, b - 5.6f, 11.2f, 11.2f, -1) }) { if (op != null) { op = null; msg = "" } else link.play(0) }; xx += k + g
        wd += Key(xx, ky, k * 1.6f, kh, "", dark = true, green = true, lit = { st()?.playing == true }, sign = { a, b -> tri(a - 7, b, 1f, 0f, 7f, -1); d.line(a + 3, b + 6, a + 6, b - 6, -1, 1.2f); d.rect(a + 9, b - 6, 2.4f, 12f, -1); d.rect(a + 14, b - 6, 2.4f, 12f, -1) }) { play() }; xx += k * 1.6f + g
        wd += Key(xx, ky, k, kh, "TAP", size = 11f) { tap() }; xx += k + g
        muteK = Key(xx, ky, k, kh, "MUTE", size = 8.6f, lit = { mute != 0 || muteOn }) { }.also { wd += it }; xx += k + g; soloK = Key(xx, ky, k, kh, "SOLO", size = 8.6f, lit = { solo != 0 || soloOn }) { }.also { wd += it }
        wd += Ink { val s = d.fin; d.fin = FINISHES[2]; d.print("PART", muteK!!.x + k / 2, ty + 10, 6.4f); d.inverse("TRANSPOSE", soloK!!.x + k / 2 - 1, ty + 10, 5.8f, k + 4); d.fin = s }
        // --- the tubes, their gain, the effects under them
        val tw = bw * .63f; wd += object : Hw(bx, 10f, tw, 62f) { override fun has(px: Float, py: Float) = false; override fun draw() = d.tubes(x, y, w, h, tube / 127f, hit) }
        wd += object : Hw(bx + tw + 1, 10f, bw - tw - 1, 62f) { private var acc = 0f; private val cx = x + w / 2; override fun print() { d.ticks(cx, y + 25, 13.5f, false); d.print("TUBE GAIN", cx, y + 51, 7.2f, max = w) }; override fun draw() { d.pot(cx, y + 25, 13.5f, tube / 127f); badge(0x3FFE, cx - 13.5f * 1.3f, y + 25 + 13.5f * 1.1f) }
            override fun press(px: Float, py: Float) { say2("TUBE GAIN", "$tube") }; override fun drag(px: Float, py: Float, dx: Float, dy: Float) { acc += (dx * .5f - dy) * .75f; val n = acc.toInt(); if (n != 0) { acc -= n; tube = (tube + n).coerceIn(0, 127); tubeAt = t(); link.tube(tube); say2("TUBE GAIN", "$tube") } } }
        wd += Ink { head("EFFECT", bx, 82f, bw) }
        wd += Switch(bx, 84f, bw, 76f, 16.5f, arrayOf("REVERB", "BPM DLY", "SHORT DLY", "MOD DLY", "GRAIN SFT", "CHO/FLG", "PHASER", "RING MOD", "TALKING", "PITCH SFT", "COMP", "DISTORT", "DECIMATE", "EQ", "LPF", "HPF"), { Params.fx(p, fxSel, 0) }) { set(Params.fx(p, fxSel, 0), it) }
        wd += Pot(bx + bw * .19f, 181f, 11.5f, "FX EDIT 1", cw = bw * .38f) { Params.fx(p, fxSel, 1) }; wd += Pot(bx + bw * .81f, 181f, 11.5f, "FX EDIT 2", cw = bw * .38f) { Params.fx(p, fxSel, 2) }; wd += Lamps(bx + bw * .42f, 167f, 10f, listOf("FX 1", "FX 2", "FX 3")) { fxSel }
        wd += object : Hw(bx, 207f, bw, 16f) { override fun has(px: Float, py: Float) = false; private val c = w / 6; override fun print() { val yy = y + 9; d.rule(x + c, yy, x + 5 * c, yy); for (i in 0..2) d.inverse("FX ${i + 1}", x + c * (1 + 2 * i), yy, 6.4f, c * 1.05f) }; override fun draw() { val v = Pattern.u(p, O.CHAIN); d.lamp(x + 2 * c, y + 9, v and 1 != 0); d.lamp(x + 4 * c, y + 9, v and 2 != 0) } }
        val fk = (bw - 8) / 3; wd += Key(bx, 230f, fk, 14f, "EDIT SEL", size = 6.6f) { fxSel = (fxSel + 1) % 3 }; wd += Key(bx + fk + 4, 230f, fk, 14f, "FX CHAIN", size = 6.6f, lit = { Pattern.u(p, O.CHAIN) != 0 }) { set(Params.chain, (Pattern.u(p, O.CHAIN) + 1) and 3) }; wd += Key(bx + 2 * fk + 8, 230f, fk, 14f, "MOTION", size = 6.6f, lit = { Params.fx(p, fxSel, 3).get(p) != 0 }) { val r = Params.fx(p, fxSel, 3); set(r, 1 - r.get(p)) }
        wd += Ink { d.rule(rx - 4, 12f, rx - 4, 246f); d.rule(dx - 3, 12f, dx - 3, 122f); d.rule(dx - 3, 142f, dx - 3, 246f) }
        // --- part common
        wd += Ink { head("PART COMMON", rx, 14f, cw); head("MODULATION", dx, 14f, dw) }; val pk = cw / 4; val pr = min(13.5f, pk * .31f)
        wd += Pot(rx + pk * .5f, 42f, pr, "PITCH/GLIDE", cw = pk, mid = true) { if (part < 9) Params.q(p, part, Q.PITCH) else qs(Q.GLIDE)() }; wd += Pot(rx + pk * 1.5f, 42f, pr, "EG TIME", cw = pk, q = qp(Q.EGT)); wd += Pot(rx + pk * 2.5f, 42f, pr, "PAN", cw = pk, mid = true, q = qp(Q.PAN)); wd += Pot(rx + pk * 3.5f, 42f, pr, "LEVEL", cw = pk, q = q(Q.LEVEL))
        val pc = (cw - 4 * 4) / 5; val pky = 107f; fun px_(i: Int) = rx + i * (pc + 4)
        wd += Lamps(px_(0) + 6, 82f, 11f, listOf("eg", "gate"), true) { qp(Q.AMPEG)()?.let { 1 - it.get(p) } ?: -1 }; wd += Lamps(px_(1) + pc * .18f, 74f, 10f, listOf("FX 1", "FX 2", "FX 3")) { qp(Q.FX)()?.get(p) ?: -1 }; wd += Lamps(px_(4) - 2, 80f, 11f, listOf("SMOOTH", "TRIG HOLD")) { q(Q.MOT)().get(p) - 1 }
        fun tg(i: Int, n: String, k: Int) { wd += Key(px_(i), pky, pc, 14f, n, size = 6.8f, lit = { k != Q.AMPEG && k != Q.FX && (qp(k)()?.get(p) ?: 0) != 0 }) { qp(k)()?.let { r -> set(r, r.lo + (r.get(p) - r.lo + 1) % (r.hi - r.lo + 1)) } } }
        tg(0, "AMP EG", Q.AMPEG); tg(1, "FX SELECT", Q.FX); tg(2, "FX SEND", Q.SEND); tg(3, "ROLL", Q.ROLL); wd += Key(px_(4), pky, pc, 14f, "MOTION SEQ", size = 6.8f, lit = { q(Q.MOT)().get(p) != 0 }) { val r = q(Q.MOT)(); set(r, (r.get(p) + 1) % 3) }
        // --- modulation
        val mk = dw * .27f; val mr = min(13.5f, mk * .31f); wd += Pot(dx + mk * .5f, 42f, mr, "SPEED", cw = mk, q = qp(Q.MSPD)); wd += Pot(dx + mk * 1.5f, 42f, mr, "DEPTH", cw = mk, mid = true, q = qp(Q.MDEP))
        wd += Lamps(dx + dw * .615f, 26f, 14.5f, listOf("saw", "squ", "tri", "sh", "eg"), true) { qp(Q.MTYPE)()?.get(p) ?: -1 }; wd += Lamps(dx + dw * .79f, 24f, 12.6f, listOf("PITCH", "OSC EDIT 1", "OSC EDIT 2", "CUTOFF", "AMP", "PAN"), inv = setOf(1, 2, 3)) { qp(Q.MDST)()?.get(p) ?: -1 }
        wd += Key(dx + 2, pky, mk * 1.5f, 14f, "BPM SYNC", size = 6.8f, lit = { (qp(Q.MSYNC)()?.get(p) ?: 0) != 0 }) { qp(Q.MSYNC)()?.let { set(it, 1 - it.get(p)) } }; wd += Key(dx + dw * .575f, pky, dw * .18f, 14f, "TYPE", size = 6.8f) { qp(Q.MTYPE)()?.let { set(it, (it.get(p) + 1) % 5) } }
        wd += Key(dx + dw * .78f, pky, dw * .21f, 14f, "DEST", size = 6.8f) { qp(Q.MDST)()?.let { r -> var v = r.get(p); do v = (v + 1) % 6 while (part < 9 && v in 1..3); set(r, v) } }
        wd += Tag(dx + dw * .575f, pky) { one(Q.MTYPE) }; wd += Tag(dx + dw * .78f, pky) { one(Q.MDST) }; wd += Tag(px_(2), pky) { one(Q.SEND) }; wd += Tag(rx + cw * .06f, 236f) { if (Pattern.synth(part)) one(Q.WAVE) else null }
        // --- the synth half
        wd += Ink { d.inverse("SYNTH OSCILLATOR", rx + cw / 2 - 1, 134f, 8.4f, cw); d.inverse("SYNTH FILTER", dx + dw / 2, 134f, 8.4f, dw) }
        wd += Switch(rx, 144f, cw * .68f, 102f, 20f, arrayOf("WAVEFORM", "DUAL OSC", "CHORD", "UNISON", "RING MOD", "OSC SYNC", "CROSS MOD", "VPM", "WS", "ADDITIVE", "COMB", "FORMANT", "NOISE", "PCM+COMB", "PCM+WS", "AUDIO IN"), qs(Q.OSC)) { osc(it) }
        val ox = rx + cw * .845f; wd += Pot(ox, 167f, 13.5f, "OSC EDIT 1", true, cw = cw * .3f, q = qs(Q.ED1)); wd += Pot(ox, 219f, 13.5f, "OSC EDIT 2", true, true, cw * .3f, qs(Q.ED2))
        val fw = dw / 4; val fr = min(13.5f, fw * .31f); for ((i, a) in listOf(Q.CUT to "CUTOFF", Q.RES to "RESO", Q.EGI to "EG INT", Q.DRV to "DRIVE").withIndex()) wd += Pot(dx + fw * (i + .5f), 172f, fr, a.second, true, i == 2, fw, qs(a.first))
        wd += Lamps(dx + dw * .50f, 210f, 13f, listOf("LPF", "BPF")) { qs(Q.FTYPE)()?.get(p)?.let { if (it == 0) 0 else if (it == 2) 1 else -1 } ?: -1 }; wd += Lamps(dx + dw * .74f, 210f, 13f, listOf("HPF", "BPF+")) { qs(Q.FTYPE)()?.get(p)?.let { if (it == 1) 0 else if (it == 3) 1 else -1 } ?: -1 }
        wd += Key(dx + 6, 216f, dw * .36f, 15f, "TYPE", size = 7f) { qs(Q.FTYPE)()?.let { set(it, (it.get(p) + 1) and 3) } } }
    /** the sound in hand, always there: the arrows step, the name opens them all */
    inner class SoundWin(x: Float, y: Float, w: Float, h: Float) : Hw(x, y, w, h) { private fun q() = if (part >= 14) null else Params.q(p, part, if (part < 9) Q.WAVE else Q.SND)
        override fun print() { d.glass(x, y, w, h) }
        override fun draw() { val q = q(); d.lcd = true; d.text("‹", x + 8, y + h / 2 - 1, 15f, -1, 1); d.text("›", x + w - 8, y + h / 2 - 1, 15f, -1, 1); d.text(if (q == null) "ACCENT" else if (part >= 9 && q.get(p) == 0) "OWN SOUND" else q.text(p), x + w / 2, y + h / 2, 10.5f, -1, 1, max = w - 32); d.lcd = false }
        override fun up(px: Float, py: Float, tap: Boolean) { val q = q() ?: return; if (!tap) return; val side = if (px < x + w * .27f) -1 else if (px > x + w * .73f) 1 else 0; if (side == 0) sounds() else { val n = q.hi - q.lo + 1; set(q, q.lo + (q.get(p) - q.lo + side + n) % n); demo() }; host.buzz() } }
    private fun demo() { if (st()?.playing == true) return; val pt = part; if (pt < 9) { link.on(pt, 60, 105); return }; val v = Pattern.u(p, Pattern.q(pt, Q.SND)); val nn = if (v in 1..Names.SOUNDN[0]) 36 else lastNote[pt].coerceIn(48, 72); link.on(pt, nn, 105); postDelayed({ link.off(pt, nn) }, 420) }
    private fun sounds() { if (part >= 14) return; val drum = part < 9; val q = Params.q(p, part, if (drum) Q.WAVE else Q.SND); val g = if (drum) listOf("KICK" to 41, "SNARE" to 40, "RIM, CLAP" to 13, "HI-HAT" to 26, "CYMBAL" to 10, "TOM" to 7, "HAND" to 55, "SYNTH, EFFECT" to 15) else Names.SOUNDCAT.zip(Names.SOUNDN.toList())
        popup = Pop(Names.PART[part] + ": SOUND", q.opts!!.toList(), q.get(p) - q.lo, col, g, true) { set(q, q.lo + it); demo() } }
    private fun head(s: String, x: Float, y: Float, w: Float) { d.print(s, x + w / 2, y, 8.8f); }
    private fun say2(a: String, b: String) { op2 = a to b; op2At = t(); shown = null; msg = ""; invalidate() }
    private var op2: Pair<String, String>? = null; private var op2At = 0L; private var muteOn = false; private var soloOn = false
    private fun tri(x: Float, y: Float, a: Float, b: Float, s: Float = 5f, c: Int = 0xFF1E2023.toInt()) { d.path.rewind(); d.path.moveTo(x + a * s, y + b * s); d.path.lineTo(x - a * s * .8f + b * s, y - b * s * .8f + a * s); d.path.lineTo(x - a * s * .8f - b * s, y - b * s * .8f - a * s); d.path.close(); d.p.style = Paint.Style.FILL; d.p.shader = null; d.p.color = c; d.c.drawPath(d.path, d.p) }
    private fun cur(n: Int) { op = null; val m = menu[mode]!!; at[mode.ordinal] = (at[mode.ordinal] + n + m.size) % m.size; shown = null; msg = "" }
    private fun play() { val s = st(); if (s == null) { say("PLUG IN THE FM-1"); return }; if (!s.playing) { if (mode == Mode.SONG && (link.songs[song]?.size ?: 0) > 0) { if (s.song != song + 1) link.song(song + 1); link.cmd(0x11, 1); return }; if (s.song != 0) link.song(0) }; link.play(2) }
    private fun tap() { val n = t(); if (taps.isNotEmpty() && n - taps.last() > 2000) taps.clear(); taps += n; if (taps.size > 6) taps.removeAt(0); if (taps.size >= 3) set(Params.bpm, (600000f * (taps.size - 1) / (taps.last() - taps.first())).roundToInt()) }
    /** a type just chosen: its knobs where it speaks plainly, as the FM-1 sets them */
    private fun osc(v: Int) { if (!Pattern.synth(part)) return; val E = intArrayOf(0, 64, 64, 68, 40, 64, 48, 64, 100, 85, 0, 40, 50, 64, 50, 3, 40, 64, 3, 7, 90, 31, 30, 64, 0, 64, 0, 0, 0, 0, 80, 0)
        synchronized(link) { p[Pattern.q(part, Q.WAVE)] = 0; p[Pattern.q(part, Q.ED1)] = E[2 * v].toByte(); p[Pattern.q(part, Q.ED2)] = E[2 * v + 1].toByte() }; set(Params.q(p, part, Q.OSC), v) }

    /** a lamp by the name of what the FM-1's knobs have */
    private fun pullLamps() { val s = st(); for (c in secs) if (c.tx > 0) { val l = c.of(); d.lamp(c.tx, c.ty, s != null && (0..3).all { s.knob(it) == (l.getOrNull(it)?.at ?: 0x3FFF) }, rad = 2f) } }
    /** two lines of twelve letters */
    inner class Lcd(x: Float, y: Float, w: Float, h: Float) : Hw(x, y, w, h) { override fun print() = d.glass(x, y, w, h)
        private val px = w * .94f / 71; private val lx = x + w * .03f
        private fun roll(s: String): String { if (s.length <= 12) return s; val q = "$s   "; val o = ((t() - msgAt) / 170).toInt().let { if (it < 5) 0 else it - 5 } % q.length; return (q + q).substring(o, o + 12) }
        override fun draw() { val s = st(); val n = t(); val o = op; val it = item(); val q = shown; var a: String; var b: String; var orig = false
            if (msg.isNotEmpty() && n - msgAt < 2200) { a = roll(msg); b = "" } else if (o != null) { a = o.title; b = o.text() } else if (op2 != null && n - op2At < 1600) { a = op2!!.first; b = op2!!.second } else if (q != null && n - shownAt < 1800) { a = q.name; b = q.text(p); orig = q.get(p) == q.get(link.orig) }
            else if (s == null) { a = if (host.busy()) "FM-1 IS BUSY" else if (host.silent()) "NOT TRIODE" else "PLUG IN THE"; b = if (host.busy()) "CLOSE PAGE" else if (host.silent()) "TAP: INSTALL" else "FM-1 BY USB" }
            else if (s.version < 4) { a = "FM-1 IS OLD"; b = "TAP: UPDATE" }
            else if (mode == Mode.PATTERN && at[0] == 0 || patSet) { a = Pattern.name(p); b = pname(s.want) + (if (s.want != s.pat && n / 200 % 2 == 0L) "  >" else "") + (if (s.dirty) " *" else ""); b = b.padEnd(7) + Params.bpm.text(p).padStart(5) } else { a = it.label; b = it.text(); orig = it.orig() }
            d.dots(a.padEnd(12).take(12), lx, y + h * .07f, px); d.dots(b.padEnd(12).take(12), lx, y + h * .43f, px); d.lcd = true; val yy = y + h * .815f
            for ((i, z) in listOf("PLAY" to (s?.playing == true), "REC" to (s?.rec == true), "SONG" to ((s?.song ?: 0) != 0), "EXT" to (s?.ext == true), "SHIFT" to shift, "ORIGINAL VALUE" to orig).withIndex()) if (z.second) d.text(z.first, lx + px * floatArrayOf(0f, 9f, 17f, 26f, 34f, 71f)[i], yy, 6.2f, -1, if (i == 5) 2 else 0)
            val c = w * .94f / 14; for (i in 0..13) { val m = mute shr i and 1 != 0 || (solo != 0 && solo shr i and 1 == 0); val on = s != null && s.sounding shr i and 1 != 0; d.rect(lx + i * c + 1, y + h * .915f, c - 2.2f, h * .05f, if (on) -1 else if (m) C.WELL else 0xFF505050.toInt()) }; d.lcd = false }
        override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { page = if ((st()?.version ?: 0) < 4) Page.INSTALL else Page.PATTERNS } } }
    inner class Dial(val cx: Float, val cy: Float, val rad: Float) : Hw(cx - rad * 1.2f, cy - rad * 1.2f, rad * 2.4f, rad * 2.4f) { private var a0 = 0f; private var acc = 0f; private var turn = 0f
        override fun draw() = d.wheel(cx, cy, rad, turn + (if (down) 0f else 0f))
        override fun press(px: Float, py: Float) { a0 = atan2(py - cy, px - cx); acc = 0f }
        /** round and round, or simply up and down */
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { val far = hypot(px - cx, py - cy); val a = atan2(py - cy, px - cx); var da = a - a0; if (da > PI) da -= 2 * PI.toFloat(); if (da < -PI) da += 2 * PI.toFloat(); a0 = a; val m = if (far < rad * .45f) (dx - dy) * .03f else if (far > rad * 2.2f) (dx * .6f - dy) * .035f else da; turn += m; acc += m; val n = (acc / .21f).toInt(); if (n != 0) { acc -= n * .21f; dial(n) }; invalidate() }
        override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { val n = if (px < cx) -1 else 1; turn += n * .21f; dial(n) } } }

    // ------------------------------------------------------------- the lower half: always there
    private fun lower() { val y0 = 252f; val ax = 10f; val aw = W * .135f; val x0 = ax + aw + 10; val bw = W - 10 - x0; val kw = bw / 16
        wd += Ink { d.rule(8f, y0, W - 8, y0); d.rule(ax + aw + 4, y0 + 6, ax + aw + 4, 392f); d.print("ARPEGGIATOR", ax + aw / 2, y0 + 9, 7.6f); d.print("DRUM PART", x0 + kw * 5, y0 + 8.5f, 7.6f); d.rule(x0 + 2, y0 + 8.5f, x0 + kw * 5 - 30, y0 + 8.5f); d.rule(x0 + kw * 5 + 30, y0 + 8.5f, x0 + kw * 10 - 4, y0 + 8.5f); d.inverse("SYNTH PART", x0 + kw * 13, y0 + 8.5f, 7.4f, kw * 6 - 4) }
        wd += Ribbon(ax + 2, y0 + 17, aw * .48f, 121f); wd += Slider(ax + aw * .56f, y0 + 17, aw * .42f, 121f)
        for (i in 0 until 16) { val n = Panel.PORD[i]; val ac = n >= 14; wd += Part(n, x0 + i * kw + 2.4f, y0 + (if (ac) 33f else 16f), kw - 4.8f, if (ac) 16f else 33f) }
        val my = y0 + 57; shiftK = Key(x0 + 3, my, kw - 6, 15f, "SHIFT", size = 7.4f, lit = { shift }) { shift = !shift }.also { wd += it }
        wd += Key(x0 + kw + 3, my, kw * 1.25f, 15f, "PATTERN SET", size = 6.8f, lit = { patSet }) { patSet = !patSet; keyboard = false; setBank = (st()?.pat ?: 0) / 16 }; wd += Key(x0 + kw * 2.4f + 3, my, kw * 1.25f, 15f, "KEYBOARD", size = 6.8f, lit = { keyboard }) { keyboard = !keyboard; patSet = false }
        wd += Key(x0 + kw * 3.9f, my, kw * .72f, 15f, "", sign = { a, b -> tri(a, b, -1f, 0f, 4f) }) { sh(-1) }; wd += Key(x0 + kw * 4.75f, my, kw * .72f, 15f, "", sign = { a, b -> tri(a, b, 1f, 0f, 4f) }) { sh(1) }
        wd += object : Hw(x0 + kw * 5.75f, my - 4, kw * 5.6f, 23f) { private val c = w / 8; override fun print() { for (i in 0..7) d.print("${i + 1}", x + c * (i + .5f) - 6.5f, my + 7.5f, 7f) }
            override fun draw() { val n = Pattern.u(p, O.LEN); val s = st(); val here = if (s?.playing == true) s.step / max(1, Pattern.u(p, O.LAST)) else -1; val sel = if (keyboard) oct else if (patSet) setBank else bar; for (i in 0..7) { d.lamp(x + c * (i + .5f), my + 3f, i == here || (here < 0 && !keyboard && !patSet && i < n && false), true); d.lamp(x + c * (i + .5f), my + 12f, i == sel) } }
            override fun press(px: Float, py: Float) { val i = ((px - x) / c).toInt().coerceIn(0, 7); if (keyboard) oct = i else if (patSet) setBank = i.coerceAtMost(5) else if (i < Pattern.u(p, O.LEN)) { bar = i; follow = false }; host.buzz() } }
        wd += Key(x0 + kw * 11.6f, my, kw * .95f, 15f, "FOLLOW", size = 6.8f, lit = { follow }) { follow = !follow }
        wd += SoundWin(x0 + kw * 12.82f, my + 1.2f, kw * 3.04f, 12.6f)
        val sy = y0 + 81; wd += Ink { for (i in 0 until 16) { val a = SH[i].split("\n"); d.print(a[0], x0 + (i + .5f) * kw, sy + 49, 5.9f, max = kw - 1, b = false); d.print(a[1], x0 + (i + .5f) * kw, sy + 55.6f, 5.9f, max = kw - 1, b = false) }; for (i in 0 until 4) d.rule(x0 + i * 4 * kw + 3, sy - 3f, x0 + (i + 1) * 4 * kw - 3, sy - 3f) }
        for (i in 0 until 16) wd += Step(i, x0 + i * kw + 2.4f, sy + 1, kw - 4.8f, 41f) }
    private fun sh(n: Int) { if (keyboard) oct = (oct + n).coerceIn(0, 7) else if (patSet) setBank = (setBank + n).coerceIn(0, 5) else { bar = (bar + n).coerceIn(0, Pattern.u(p, O.LEN) - 1); follow = false } }
    fun choose(n: Int) { part = n; link.part(n); invalidate() }
    inner class Part(val n: Int, x: Float, y: Float, w: Float, h: Float) : Hw(x, y, w, h) { private var note = -1
        override fun draw() { val s = st(); val hitNow = if (n < 14) s != null && s.sounding shr n and 1 != 0 else s?.playing == true && Pattern.on(p, n, s.step); val m = n < 14 && (mute shr n and 1 != 0 || (solo != 0 && solo shr n and 1 == 0)); val held = muteK?.down == true || muteOn
            val lit = if (held && n < 14) (if (m) 0f else .8f) else if (n == part) 1f else if (hitNow && !m) .55f else 0f; d.rubber(x, y, w, h, lit, down); if (n >= 14) d.legend("ACCENT", x + w / 2, y + h / 2, 6.8f, max = w - 4) else { d.legend(Names.PARTS[n].removePrefix("S"), x + w / 2, y + h / 2 + (if (down) .8f else 0f), 14.5f); if (m) d.line(x + 5, y + h - 5, x + w - 5, y + 5, 0xA01E2023.toInt(), 1f) } }
        override fun press(px: Float, py: Float) { host.buzz(); if (n < 14 && (muteK?.down == true || muteOn)) { muteK?.used = true; mute = mute xor (1 shl n); link.mute(mute); return }; if (n < 14 && (soloK?.down == true || soloOn)) { soloK?.used = true; solo = solo xor (1 shl n); link.solo(solo); return }
            choose(n); op = null; if (n < 14) { if (shown != null) shown = null; note = if (n < 9) 60 else lastNote[n]; if (n < 9 || st()?.playing != true) link.on(n, note, (118 - 40 * abs((py - y) / h - .5f)).toInt()) else note = -1 }; say2(Names.PART[n], if (n < 9) Names.DRUM[Params.q(p, n, Q.WAVE).get(p).coerceIn(0, 206)] else if (n < 14) Names.SOUND.getOrNull(Params.q(p, n, Q.SND).get(p) - 1) ?: Names.OSC[Params.q(p, n, Q.OSC).get(p) and 15] else "ACCENT") }
        override fun up(px: Float, py: Float, tap: Boolean) { if (note >= 0) link.off(n, note); note = -1 } }
    inner class Step(val i: Int, x: Float, y: Float, w: Float, h: Float) : Hw(x, y, w, h) { private var note = -1; private var was = false; private var moved = 0f; private val black = i in BLK
        private fun s() = bar * Pattern.u(p, O.LAST) + i
        override fun draw() { val st = st(); val s = s(); val last = Pattern.u(p, O.LAST); var lit = 0f
            if (keyboard) { if (down) lit = 1f } else if (patSet) { val k = setBank * 16 + i; lit = if (st?.pat == k) 1f else if (st?.want == k && t() / 160 % 2 == 0L) .8f else 0f } else if (shift) lit = 0f else if (i < last && s < 128) { val on = Pattern.on(p, part, s); val here = st?.playing == true && st.step == s; lit = if (on != here) 1f else if (here) .25f else 0f; if (mode == Mode.STEP && s == stepN() && t() / 260 % 2 == 0L) lit = .55f }
            d.rubber(x, y, w, h, lit, down); val o = if (down) .8f else 0f; val off = !keyboard && !patSet && !shift && i >= last
            if (black) { d.rect(x + 3.4f, y + 3.4f + o, w - 6.8f, h * .40f, if (off) 0x601E2023 else 0xE01E2023.toInt(), 1.6f); d.text("${i + 1}", x + w / 2, y + 3.4f + h * .20f + o, 11.5f, 0xFFDFE1DD.toInt(), 1) } else d.text("${i + 1}", x + w / 2, y + 3.4f + h * .20f + o, 11.5f, if (off) 0x601E2023 else 0xFF1E2023.toInt(), 1) }
        override fun press(px: Float, py: Float) { moved = 0f; host.buzz(); was = false; if (shift) { note = -2; shiftKey(i); return }
            if (patSet) { val k = setBank * 16 + i; if (st()?.let { k < it.fact + it.user } == true) { if (st()!!.song != 0) link.song(0); link.select(k) }; note = -2; return }
            if (keyboard) { if (part < 9 || part >= 14) { if (i < 9) { link.on(i, 60, 105); note = 60 } } else { note = key(i); lastNote[part] = note; link.on(part, note, 105); say2(Names.PART[part], Params.note(note)) }; return }
            val s = s(); if (i >= Pattern.u(p, O.LAST) || s >= 128) { note = -2; return }; step = s; if (mode == Mode.STEP) { shown = null; op2 = null; note = -2; return }; was = Pattern.on(p, part, s); if (!was) { synchronized(link) { Pattern.set(p, part, s, true, lastNote[part]) }; if (Pattern.synth(part)) say2("STEP ${s + 1}", Params.note(lastNote[part])) } }
        /** a synth's step: dragged, its note */
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { if (note != -1 || keyboard || !Pattern.synth(part)) return; moved -= dy; val n = (moved / 9).toInt(); if (n != 0) { moved -= n * 9; synchronized(link) { val v = (Pattern.note(p, part, s()) + n).coerceIn(1, 127); p[O.NOTE + (part - 9) * 128 + s()] = v.toByte(); lastNote[part] = v }; host.buzz(); hear(); say2("STEP ${s() + 1}", Params.note(lastNote[part])) } }
        override fun up(px: Float, py: Float, tap: Boolean) { if (note == -2) { note = -1; return }; if (keyboard) { if (note >= 0) link.off(if (part < 9 || part >= 14) i else part, note); note = -1; return }; if (tap && was) synchronized(link) { Pattern.set(p, part, s(), false) } } }
    private fun key(i: Int) = (9 + 12 * oct + i).coerceIn(1, 127)
    inner class Ribbon(x: Float, y: Float, w: Float, h: Float) : Hw(x, y, w, h) {
        override fun print() { d.well(x, y, w, h, 0xFF0C0C0D.toInt(), 4f); d.grad(x + 2.5f, y + 2.5f, w - 5, h - 5, 0xFF2B2D30.toInt(), 0xFF1A1B1D.toInt(), 3f); d.rect(x + 3, y + 3, w - 6, .8f, 0x30FFFFFF) }
        override fun draw() { if (rib > 0) { val yy = y + h - 8 - (h - 16) * rib / 127f; d.grad(x + 4, yy - 9, w - 8, 9f, 0x00FFFFFF, 0x30FFFFFF); d.grad(x + 4, yy, w - 8, 9f, 0x30FFFFFF, 0x00FFFFFF) } }
        private fun go(py: Float) { rib = (127 * (1 - (py - y - 6) / (h - 12))).toInt().coerceIn(1, 127); if (part < 14) link.arp(part, rib, sl); invalidate() }
        override fun press(px: Float, py: Float) { host.buzz(); go(py) }; override fun drag(px: Float, py: Float, dx: Float, dy: Float) = go(py); override fun up(px: Float, py: Float, tap: Boolean) { rib = 0; if (part < 14) link.arp(part, 0, sl) } }
    inner class Slider(x: Float, y: Float, w: Float, h: Float) : Hw(x, y, w, h) { private val cx = x + w / 2
        override fun print() { for (i in 0..12) { val yy = y + 10 + (h - 20) * i / 12; val l = if (i == 6) w * .5f else if (i % 3 == 0) w * .42f else w * .32f; d.rule(cx - l, yy, cx + l, yy) }; d.well(cx - 2.4f, y + 3, 4.8f, h - 6, 0xFF08080A.toInt(), 2.4f) }
        override fun draw() { val yy = y + 10 + (h - 20) * (.5f - sl / 126f); val cw = w * .74f; val x0 = cx - cw / 2; d.rect(x0 + 1.5f, yy - 5, cw, 16f, 0x70000000, 2f); d.grad(x0, yy - 8, cw, 16f, 0xFF4B4E52.toInt(), 0xFF141517.toInt(), 1.6f); d.grad(x0 + 1, yy - 7, cw - 2, 5.4f, 0xFF7A7D81.toInt(), 0xFF35373A.toInt(), 1f); d.grad(x0 + 1, yy + 1.8f, cw - 2, 5f, 0xFF232527.toInt(), 0xFF3E4144.toInt(), 1f); d.rect(x0 + 1, yy - .9f, cw - 2, 1.8f, 0xFFF4F4F0.toInt()) }
        private fun go(py: Float) { sl = (126 * (.5f - (py - y - 10) / (h - 20))).toInt().coerceIn(-63, 63); if (rib > 0 && part < 14) link.arp(part, rib, sl); invalidate() }
        private var last = 0L; override fun press(px: Float, py: Float) { val n = t(); if (n - last < 300) { sl = 0; host.buzz() } else go(py); last = n }; override fun drag(px: Float, py: Float, dx: Float, dy: Float) = go(py) }

    // ------------------------------------------------------------- the display opened: more room than twelve letters
    private val py0 = 36f; private val ph = 202f; private val GX = 14f; private val GW get() = W - 28
    private fun patterns() { val s = st(); val f = s?.fact ?: 32; val n = 32; val cols = 8; val cw = (GW - 92) / cols; val ch = ph / 4.6f
        val B = listOf("A 1-32", "B 1-32") + (if ((s?.user ?: 32) > 32) listOf("B 33-64") else emptyList()) + "PHONE"; if (bank >= B.size) bank = B.size - 1; val phone = bank == B.size - 1; for (i in B.indices) wd += Btn(GX, py0 + i * 28, 84f, 25f, B[i], { bank == i }) { bank = i; build() }
        wd += Btn(GX, py0 + 118, 84f, 22f, "RENAME") { host.rename() }; wd += Btn(GX, py0 + 146, 41f, 22f, "IN", size = 8.6f) { host.importFile() }; wd += Btn(GX + 43, py0 + 146, 41f, 22f, "OUT", size = 8.6f) { host.exportFile() }
        if (!phone) for (i in 0 until n) { val k = if (bank == 0) i else f + i + 32 * (bank - 1); if (bank == 0 && i >= f) continue
            wd += object : Wg(GX + 92 + i % cols * cw, py0 + i / cols * (ch + 5), cw - 4, ch) { override fun draw() { val on = st()?.pat == k; val w8 = st()?.want == k; val us = link.used[k] || bank == 0; d.pad(x, y, w, h, if (on) .8f else 0f, C.COPPER, w8, false, down, !us); d.text(pname(k), x + 7, y + 12, 9f, if (on) C.BG else C.COPPER); d.text(link.names[k]?.takeIf { us } ?: if (bank == 0) "" else "EMPTY", x + w / 2, y + h / 2 + 8, 13f, if (on) C.BG else if (us) C.CREAM else C.EDGE, 1, max = w - 8) }
                override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { link.select(k); if (st()?.playing == true) say("${pname(k)} AT THE PATTERN'S END") } } } }
        else { val l = host.kept(); val per = 40; val pages = max(1, (l.size + per - 1) / per); shelf = shelf.coerceIn(0, pages - 1); wd += Btn(GX + 92, py0, 130f, 25f, "KEEP THIS ONE HERE") { host.keep(); build() }
            if (l.any { it.startsWith("EMX ") }) wd += Btn(GX + 226, py0, 150f, 25f, { "HOLD: DELETE ALL EMX" }, size = 8.6f, long = { host.clearEmx(); build() }) { say("HOLD IT TO DELETE EVERY EMX PATTERN FROM THE PHONE") }
            if (pages > 1) { wd += Btn(GX + GW - 132, py0, 40f, 25f, "<") { shelf = (shelf + pages - 1) % pages; build() }; wd += object : Wg(GX + GW - 90, py0, 44f, 25f) { override fun has(px: Float, py: Float) = false; override fun draw() { d.text("${shelf + 1}/$pages", x + w / 2, y + 16.5f, 11f, C.CREAM, 1) } }; wd += Btn(GX + GW - 44, py0, 40f, 25f, ">") { shelf = (shelf + 1) % pages; build() } }
            if (l.isEmpty()) { wd += note(GX + 92, py0 + 45, "PATTERNS KEPT ON THE PHONE, AS MANY AS YOU LIKE. HOLD ONE TO DELETE IT."); wd += note(GX + 92, py0 + 62, "IN ALSO READS PATTERNS OF A KORG EMX-1: A MIDI DUMP (.SYX) OR ITS CARD FILE (.EMX).") }
            l.drop(shelf * per).take(per).forEachIndexed { i, a -> wd += Btn(GX + 92 + i % cols * cw, py0 + 31 + i / cols * 34f, cw - 4, 30f, { a.removePrefix("EMX ") }, long = { host.forget(a); build(); say("DELETED $a") }) { host.fetch(a) } } } }
    /** patterns have come in: show them */
    fun shelf() { page = Page.PATTERNS; bank = 9; shelf = max(0, host.kept().indexOfFirst { it.startsWith("EMX ") }) / 40; build() }
    private fun note(nx: Float, ny: Float, s: String) = object : Wg(nx, ny, 10f, 10f) { override fun has(px: Float, py: Float) = false; override fun draw() { d.text(s, x, y, 10.5f, C.TEXT, max = W - x - 12) } }
    private fun setup() { val L = listOf<() -> Prm>({ Params.beat }, { Params.last(p) }, { Params.len }, { Params.swing }, { Params.roll }, { Params.scale }, { Params.centre }, { Params.lpf }); val cw = (GW) / 8f
        wd += Box(GX, py0, GW, 92f, "PATTERN"); for ((i, q) in L.withIndex()) if (q().opts != null) wd += Win(GX + 4 + i * cw, py0 + 36, cw - 8, 38f, q().name, q = q) else wd += Knob(GX + 2 + i * cw, py0 + 20, cw - 6, 68f, q = q)
        val y = py0 + 98; val w = GW; wd += Box(GX, y, w, 104f, "PARTS: SWING, ACCENT, TUNE, WAVE"); val kw = (w - 78) / 14
        for ((r, a) in listOf(Q.SWING to "SWING", Q.ACC to "ACCENT").withIndex()) { wd += note(GX + 8, y + 32 + r * 24, a.second); for (i in 0 until 14) wd += Btn(GX + 72 + i * kw, y + 21 + r * 24, kw - 4, 20f, { Names.PARTS[i] }, { Pattern.u(p, Pattern.q(i, a.first)) != 0 }, 9f, { if (i < 9) C.COPPER else C.TEAL }) { val q = Params.q(p, i, a.first); set(q, 1 - q.get(p)) } }
        wd += Win(GX + 72, y + 68, 150f, 34f, "WAVE OF THIS PART", { col }) { Params.q(p, part.coerceAtMost(13), Q.WAVE) }; wd += Only({ Pattern.synth(part) }, Win(GX + 230, y + 68, 130f, 34f, "TUNE", { C.TEAL }, q(Q.TUNE)))
        wd += Btn(GX + 374f, y + 78, 52f, 24f, "− SEMI") { trans(-1) }; wd += Btn(GX + 430f, y + 78, 52f, 24f, "+ SEMI") { trans(1) }; wd += Btn(GX + 486f, y + 78, 52f, 24f, "− OCT") { trans(-12) }; wd += Btn(GX + 542f, y + 78, 52f, 24f, "+ OCT") { trans(12) }; wd += note(GX + 374, y + 72, "TRANSPOSE ALL SYNTHS") }
    private fun trans(n: Int) { synchronized(link) { for (i in 0 until 5 * 128) { val v = Pattern.u(p, O.NOTE + i); if (v != 0) p[O.NOTE + i] = (v + n).coerceIn(1, 127).toByte() } }; say("TRANSPOSED " + Prm.sgn(n)) }
    inner class Box(x: Float, y: Float, w: Float, h: Float, val a: String) : Wg(x, y, w, h) { override fun has(px: Float, py: Float) = false; override fun draw() = d.section(x, y, w, h, a) }

    /** a synth part's notes over time, or all nine drums; the whole pattern wide */
    private fun notes() { wd += object : Wg(GX, py0, GW, ph) { private var base = 36; private var s0 = -1; private var mode = 0; private var add = true; private var n0 = 0; private var acc = 0f
        private fun rows() = if (Pattern.synth(part)) 25 else 11; private val lx = x + 46
        init { center() }
        private fun center() { if (Pattern.synth(part)) { val v = (0 until Pattern.steps(p)).map { Pattern.note(p, part, it) }.filter { it > 0 }; base = if (v.isNotEmpty()) ((v.min() + v.max()) / 2 - 12).coerceIn(0, 102) else if (Pattern.u(p, Pattern.q(part, Q.SND)) in 1..Names.SOUNDN[0]) 24 else 48 } }      // nothing there yet: a bass from C1, the others from C3
        private fun cw() = (x + w - 4 - lx) / Pattern.steps(p); private fun rh() = (h - 6) / rows(); private fun row(py: Float) = ((py - y - 3) / rh()).toInt().coerceIn(0, rows() - 1); private fun st(px: Float) = ((px - lx) / cw()).toInt().coerceIn(0, Pattern.steps(p) - 1)
        override fun draw() { val syn = Pattern.synth(part); val n = Pattern.steps(p); val cw = cw(); val rh = rh(); val last = Pattern.u(p, O.LAST); d.rect(x, y, w, h, C.WELL, 5f); val beat = if (Pattern.u(p, O.BEAT) >= 2) 3 else 4
            for (r in 0 until rows()) { val yy = y + 3 + r * rh; if (syn) { val k = base + 24 - r; val b = k % 12 in intArrayOf(1, 3, 6, 8, 10); d.rect(lx, yy, w - 50, rh - .6f, if (b) 0xFF14171D.toInt() else 0xFF1E222B.toInt()); d.rect(x + 3, yy, 40f, rh - .6f, if (b) 0xFF2A2E38.toInt() else 0xFFDCD0B8.toInt(), 1f); if (k % 12 == 0) d.text(Params.note(k), x + 40, yy + rh / 2, 7.6f, C.BG, 2) }
                else { val a = if (r < 9) r else if (r == 9) 14 else 15; val c = a == part; d.rect(lx, yy, w - 50, rh - .8f, if (c) 0xFF2C303A.toInt() else 0xFF1A1D24.toInt()); d.text(if (a == 14) "D.ACC" else if (a == 15) "S.ACC" else Names.PARTS[a], x + 40, yy + rh / 2, 9.4f, if (c) C.COPPER else C.TEXT, 2) } }
            for (s in 0..n) if (s % beat == 0 || s % last == 0) d.rect(lx + s * cw, y + 2, if (s % last == 0) 1.4f else .6f, h - 4, if (s % last == 0) C.DIM else C.EDGE)
            val cur = st()?.takeIf { it.playing }?.step ?: -1; if (cur >= 0) d.rect(lx + cur * cw, y + 2, cw, h - 4, 0x30FFFFFF)
            if (syn) { for (s in 0 until n) { val k = Pattern.note(p, part, s); if (k == 0) continue; val r = base + 24 - k; if (r !in 0..24) { d.dot(lx + (s + .5f) * cw, if (r < 0) y + 4 else y + h - 4, 2f, C.TEAL); continue }; val g = Pattern.gateSteps(Pattern.gate(p, part, s)); val ww = min(g * cw, (n - s) * cw); val e = if (s == cur) 1.9f else 0f; d.rect(lx + s * cw + .8f - e, y + 3 + r * rh + .5f - e, max(3f, ww - 1.2f) + 2 * e, rh - 1.4f + 2 * e, if (s == cur) C.WHITE else C.TEAL, 1.6f); if (ww > 24) d.text(Params.note(k), lx + s * cw + 4, y + 3 + r * rh + rh / 2 - .5f, if (e > 0) 7.6f else 6.4f, C.BG) } }      // the one that sounds stands out
            else for (r in 0 until 11) { val a = if (r < 9) r else r + 5; for (s in 0 until n) if (Pattern.on(p, a, s)) d.rect(lx + s * cw + 1, y + 3 + r * rh + 1.4f, cw - 2, rh - 3.4f, if (s == cur) C.WHITE else if (r >= 9) C.CREAM else if (a == part) C.HOT else C.COPPER, 2f) } }
        override fun press(px: Float, py: Float) { acc = 0f; val r = row(py); if (Pattern.synth(part)) { if (px < lx) { mode = 3; return }; val s = st(px); val k = base + 24 - r; n0 = k
                // a note may lie over later steps: take the one that sounds here at this height
                var h0 = -1; for (b in s downTo max(0, s - 32)) { val v = Pattern.note(p, part, b); if (v != 0) { if (v == k && b + Pattern.gateSteps(Pattern.gate(p, part, b)) > (px - lx) / cw()) h0 = b; break } }
                if (h0 >= 0) { s0 = h0; mode = 2 } else { s0 = s; mode = 1; synchronized(link) { Pattern.set(p, part, s, true, k) }; lastNote[part] = k; if (st()?.playing != true) { link.on(part, k, 100); link.off(part, k) } } }
            else { val a = if (r < 9) r else r + 5; if (px < lx) { choose(a); if (a < 9) { link.on(a, 60, 100); link.off(a, 60) }; mode = 0; return }; val s = st(px); if (a != part) choose(a); add = !Pattern.on(p, a, s); mode = 4; synchronized(link) { Pattern.set(p, a, s, add) }; s0 = s } }
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { when (mode) { 1, 2 -> { val g = (px - lx) / cw() - s0; if (abs(dx) + acc > 0) { acc += abs(dx); if (acc > 6) { synchronized(link) { p[O.GATE + (part - 9) * 128 + s0] = Pattern.gateOf(max(.25f, g)).toByte() }; mode = if (mode == 2) 5 else 6 } } }
                5, 6 -> synchronized(link) { p[O.GATE + (part - 9) * 128 + s0] = Pattern.gateOf(max(.25f, (px - lx) / cw() - s0)).toByte() }
                3 -> { acc += dy; val n = (acc / rh()).toInt(); if (n != 0) { acc -= n * rh(); base = (base + n).coerceIn(0, 102) } }
                4 -> { val s = st(px); if (s != s0) { s0 = s; synchronized(link) { Pattern.set(p, part, s, add) } } } } }
        override fun up(px: Float, py: Float, tap: Boolean) { if (mode == 2) synchronized(link) { Pattern.set(p, part, s0, false) }; mode = 0 } } }

    private val lanes get() = listOf(part, 16, 17, 18).flatMap { a -> Params.movable(a).map { a to it } }
    private fun motion() { val l = lanes; lane = lane.coerceIn(0, l.size - 1); val lw = 176f
        wd += object : Wg(GX, py0, lw, ph) { private var off = 0f; private val rh = 20f
            override fun draw() { d.section(x, y, w, h, "MOTION  ${Pattern.motions(p)} OF 24"); d.c.save(); d.c.clipRect(x + 2, y + 18, x + w - 2, y + h - 3); lanes.forEachIndexed { i, (a, k) -> val yy = y + 20 + i * rh - off; if (yy > y - rh && yy < y + h) { val on = Pattern.motion(p, a, k) >= 0; val c = if (a >= 16) C.COPPER else col; if (i == lane) d.rect(x + 4, yy, w - 8, rh - 2, d.alpha(c, .28f), 3f); d.led(x + 12, yy + rh / 2 - 1, on, c); d.text((if (a >= 16) "FX${a - 15} " else "") + Params.mot(p, a, k).name, x + 20, yy + rh / 2 - 1, 9.8f, if (i == lane) C.WHITE else if (on) C.CREAM else C.DIM, max = w - 28) } }; d.c.restore() }
            private var m = 0f; override fun press(px: Float, py: Float) { m = 0f }; override fun drag(px: Float, py: Float, dx: Float, dy: Float) { m += abs(dy); off = (off - dy).coerceIn(0f, max(0f, lanes.size * rh - h + 24)) }
            override fun up(px: Float, py: Float, tap: Boolean) { if (tap && py > y + 18) { val i = ((py - y - 20 + off) / rh).toInt(); if (i in lanes.indices) lane = i } } }
        wd += object : Wg(GX + lw + 6, py0, GW - lw - 6, ph - 26) { private var ls = -1; private var lv = 0
            private fun cur() = lanes[lane.coerceIn(0, lanes.size - 1)]
            override fun draw() { val (a, k) = cur(); val q = Params.mot(p, a, k); val i = Pattern.motion(p, a, k); val n = Pattern.steps(p); val cw = (w - 8) / n; val c = if (a >= 16) C.COPPER else col; d.rect(x, y, w, h, C.WELL, 5f); val last = Pattern.u(p, O.LAST); for (s in 0..n) if (s % 4 == 0 || s % last == 0) d.rect(x + 4 + s * cw, y + 3, if (s % last == 0) 1.4f else .6f, h - 6, if (s % last == 0) C.DIM else C.EDGE)
                val cs = st()?.takeIf { it.playing }?.step ?: -1; val b = q.get(p); val yb = yo(q, b); d.rect(x + 4, yb, w - 8, .9f, C.CREAM)
                if (i >= 0) for (s in 0 until n) { val v = Pattern.u(p, O.MOT + i * 128 + s); val yy = yo(q, v); val z = if (q.mid >= 0) yo(q, q.mid) else y + h - 4; d.rect(x + 4 + s * cw + .7f, min(yy, z), max(1f, cw - 1.4f), max(1.6f, abs(z - yy)), if (s == cs) C.WHITE else c, 1f) }
                else d.text("DRAW HERE TO MAKE ${q.name} MOVE", x + w / 2, y + h / 2 - 12, 13f, C.DIM, 1)
                d.text(q.name, x + 10, y + 12, 11f, C.WHITE); if (down && i >= 0) d.text(txt(q, lv), x + w - 10, y + 12, 13f, C.WHITE, 2) }
            private fun txt(q: Prm, v: Int) = q.fmt?.invoke(v) ?: q.opts?.getOrNull(v - q.lo) ?: if (q.mid >= 0) Prm.sgn(v - q.mid) else "$v"
            private fun yo(q: Prm, v: Int) = y + 4 + (h - 8) * (1 - (v - q.lo) / (q.hi - q.lo).toFloat())
            private fun put(px: Float, py: Float) { val (a, k) = cur(); val q = Params.mot(p, a, k); val n = Pattern.steps(p); val s = ((px - x - 4) / ((w - 8) / n)).toInt().coerceIn(0, n - 1); val v = (q.lo + (1 - (py - y - 4) / (h - 8)) * (q.hi - q.lo)).roundToInt().coerceIn(q.lo, q.hi)
                synchronized(link) { var i = Pattern.motion(p, a, k); if (i < 0) { i = Pattern.addMotion(p, a, k, q.get(p)); if (i < 0) { say("ALL 24 MOTIONS ARE USED"); return } }; val f = if (ls < 0) s else ls; val f0 = if (ls < 0) v else lv; for (z in min(f, s)..max(f, s)) p[O.MOT + i * 128 + z] = (if (f == s) v else (f0 + (v - f0) * (z - f) / (s - f).toFloat()).roundToInt()).toByte() }; ls = s; lv = v }
            override fun press(px: Float, py: Float) { ls = -1; put(px, py) }; override fun drag(px: Float, py: Float, dx: Float, dy: Float) = put(px, py) }
        val y = py0 + ph - 22; val x = GX + lw + 6; wd += Btn(x, y, 96f, 21f, { "PLAY: " + (if (lanes[lane].first >= 16) (if (Params.fx(p, lanes[lane].first - 16, 3).get(p) != 0) "ON" else "OFF") else Params.MOT[q(Q.MOT)().get(p).coerceIn(0, 2)]) }, size = 8.8f) { val a = lanes[lane].first; if (a >= 16) { val r = Params.fx(p, a - 16, 3); set(r, 1 - r.get(p)) } else { val r = q(Q.MOT)(); set(r, (r.get(p) + 1) % 3) } }
        wd += Btn(x + 100, y, 70f, 21f, "ERASE", size = 8.8f) { val (a, k) = lanes[lane]; val i = Pattern.motion(p, a, k); if (i >= 0) synchronized(link) { p[O.MOTP + i] = -1 } }
        for ((j, s) in listOf("RISE", "FALL", "ARCH", "WAVE", "RANDOM").withIndex()) wd += Btn(x + 178 + j * 62, y, 58f, 21f, s, size = 8.6f) { val (a, k) = lanes[lane]; val q = Params.mot(p, a, k); val n = Pattern.steps(p); synchronized(link) { var i = Pattern.motion(p, a, k); if (i < 0) i = Pattern.addMotion(p, a, k, q.get(p)); if (i < 0) say("ALL 24 MOTIONS ARE USED") else for (z in 0 until n) { val t = z / max(1f, n - 1f); val v = when (j) { 0 -> t; 1 -> 1 - t; 2 -> sin(PI.toFloat() * t); 3 -> .5f - .5f * cos(4 * PI.toFloat() * z / n); else -> Math.random().toFloat() }; p[O.MOT + i * 128 + z] = (q.lo + v * (q.hi - q.lo)).roundToInt().toByte() } } } }

    private fun songs() { if (link.songs[song] == null && link.connected) link.askSong(song); val s = { link.songs[song] ?: IntArray(0) }; val put = { a: IntArray -> link.putSong(song, a); build() }
        for (i in 0 until 16) wd += Btn(GX + i % 2 * 44, py0 + i / 2 * 26f, 41f, 23f, "${i + 1}", { song == i }) { song = i; if (link.songs[i] == null) link.askSong(i); build() }
        val sx = GX + 94; wd += Btn(sx, py0, 110f, 24f, { if (st()?.song == song + 1) "SONG IS ON" else "PLAY AS A SONG" }, { st()?.song == song + 1 }) { if (st()?.song == song + 1) link.song(0) else if (s().isEmpty()) say("ADD A PATTERN FIRST") else { link.song(song + 1); link.play(1) } }
        wd += Btn(sx + 115, py0, 120f, 24f, { "ADD " + pname(st()?.pat ?: 0) }) { val a = s(); if (a.size < 128 && st() != null) put(a + intArrayOf(st()!!.pat + 1, 64)) }; wd += Btn(sx + 240, py0, 100f, 24f, "REMOVE LAST") { val a = s(); if (a.isNotEmpty()) put(a.copyOf(a.size - 2)) }; wd += note(sx + 352, py0 + 12, "TAP A PLACE: ITS TRANSPOSE UP. HOLD: TAKE IT OUT.")
        val cols = 12; val cw = (GX + GW - sx) / cols
        for (i in 0 until 64) { val r = i / cols; if (py0 + 30 + r * 30 > py0 + ph) break; wd += object : Wg(sx + i % cols * cw, py0 + 30 + r * 30f, cw - 3, 27f) { override fun has(px: Float, py: Float) = 2 * i < s().size && super.has(px, py)
            override fun draw() { val a = s(); if (2 * i + 1 >= a.size) { d.frame(x + 1, y + 1, w - 2, h - 2, C.EDGE, .8f, 4f); return }; val on = st()?.let { it.song == song + 1 && it.songPos == i } == true; d.pad(x, y, w, h, if (on) .8f else 0f, C.COPPER, false, on, down); val tr = a[2 * i + 1] - 64; d.text(pname(a[2 * i] - 1), x + w / 2, y + h / 2 - (if (tr != 0) 5 else 0), 11f, if (on) C.BG else C.CREAM, 1); if (tr != 0) d.text(Prm.sgn(tr), x + w / 2, y + h / 2 + 7, 8.6f, if (on) C.BG else C.TEAL, 1) }
            override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { val a = s().copyOf(); var v = a[2 * i + 1] - 64 + 1; if (v > 12) v = -12; a[2 * i + 1] = v + 64; put(a) } }
            override fun hold(): Boolean { val a = s().toMutableList(); a.removeAt(2 * i); a.removeAt(2 * i); put(a.toIntArray()); return true } } } }

    private fun sound() { val lw = 330f; wd += Box(GX, py0, lw, ph, "THE FM-1'S SOUND ON THIS PHONE")
        wd += Btn(GX + 10, py0 + 28, lw - 20, 34f, { if (monitoring) "HEARD THROUGH THE PHONE" else "HEAR IT THROUGH THE PHONE" }, { monitoring }, 11.5f, dim = { !usbIn }) { host.monitor(!monitoring) }
        wd += Btn(GX + 10, py0 + 68, lw - 20, 34f, { if (recording) "RECORDING  %d:%02d".format(recSecs / 60, recSecs % 60) else "RECORD TO A WAV FILE" }, { recording }, 11.5f, { C.RED }, { !usbIn }) { host.record(!recording) }
        wd += object : Wg(GX + 10, py0 + 110, lw - 20, 62f) { override fun has(px: Float, py: Float) = false; override fun draw() { d.rect(x, y, w, h, C.WELL, 4f); d.path.rewind(); for (i in 0 until 128) { val xx = x + 3 + i * (w - 6) / 127; val yy = y + h / 2 - (scope[2 * i] + scope[2 * i + 1]) * .5f * h * .46f; if (i == 0) d.path.moveTo(xx, yy) else d.path.lineTo(xx, yy) }; d.stroke(C.HOT, 1.4f) } }
        wd += object : Wg(GX + 10, py0 + 176, 10f, 10f) { override fun has(px: Float, py: Float) = false; override fun draw() { d.text(if (soundNote.isNotEmpty()) soundNote else if (usbIn) "THE FM-1'S SOUND IS ON THE CABLE" else "NO SOUND ON THE CABLE YET", x, y + 10, 9.6f, C.TEXT, max = lw - 20) } }
        val x = GX + lw + 6; val s = st(); wd += Box(x, py0, GX + GW - x, ph, "THE FM-1"); wd += object : Wg(x, py0, 10f, 10f) { override fun has(px: Float, py: Float) = false; override fun draw() { val s = st(); val l = if (s == null) listOf("Not connected.", "Plug it in by USB with TRIODE on it.") else listOf("Connected, working at ${s.cpu} %", if (s.quiet) "Its own speaker rests while the phone listens" else "Playing from its own output", "Clock: " + (if (s.ext) "from outside" else "its own"), "Both hold the same pattern: " + (if (s.synced) "yes" else "sending"))
            l.forEachIndexed { i, a -> d.text(a, x + 14, y + 34 + i * 20, 12f, C.CREAM, b = false, max = W - x - 34) } } }
        wd += Btn(x + 12, py0 + ph - 34, 180f, 26f, "FIRMWARE OF THE FM-1") { page = Page.INSTALL } }

    // ------------------------------------------------------------- the FM-1's firmware, put on from here
    @Volatile var fwRun = false; @Volatile var fwPct = 0; @Volatile var fwLine = ""; @Volatile var fwBad = false; @Volatile var fwName = ""
    fun firmware(line: String, pct: Int, run: Boolean, bad: Boolean = false) { fwLine = line; fwPct = pct; fwRun = run; fwBad = bad; postInvalidate() }
    private fun installer() { val lw = GW * .46f; val x1 = GX + lw + 6; val rw = GX + GW - x1
        wd += Box(GX, py0, lw, ph, "PUT THE FIRMWARE ON THE FM-1"); wd += Box(x1, py0, rw, ph, "NOW")
        wd += object : Wg(GX, py0, 10f, 10f) { override fun has(px: Float, py: Float) = false; override fun draw() { val l = listOf("1", "Plug the FM-1 into this phone, switch it on", "2", "Close other music apps, press INSTALL", "3", "Leave the cable in until it says DONE", "", "Its screen shows UPDATING or stays dark", "", "Your own patterns are kept on this phone too")
            for (i in l.indices step 2) { if (l[i].isNotEmpty()) { d.rect(x + 14, y + 27 + i * 14.5f, 17f, 17f, C.WHITE); d.text(l[i], x + 22.5f, y + 35.7f + i * 14.5f, 12f, C.BG, 1) }; d.text(l[i + 1], x + 40, y + 36 + i * 14.5f, 12.5f, C.CREAM, max = lw - 52) } } }
        wd += object : Wg(x1, py0, 10f, 10f) { override fun has(px: Float, py: Float) = false; override fun draw() { d.text(fwName.ifEmpty { host.bundled() }, x + 14, y + 34, 17f, C.WHITE, max = rw - 28)
            val a = fwLine.ifEmpty { if (host.bundled().isEmpty() && fwName.isEmpty()) "NO FIRMWARE IN THIS APP: CHOOSE A FILE" else if (st() != null) (if (st()!!.version < 4) "AN OLDER TRIODE IS ON THE FM-1: INSTALL THIS ONE" else "TRIODE IS ON THE FM-1 NOW") else if (host.silent()) "ANOTHER FIRMWARE IS ON THE FM-1 NOW" else "READY" }
            val w = ArrayList<String>(); var s = ""; for (t in a.split(" ")) { if (s.isNotEmpty() && d.width("$s $t", 12f) > rw - 30) { w += s; s = t } else s = if (s.isEmpty()) t else "$s $t" }; w += s; w.take(3).forEachIndexed { i, t -> d.text(t, x + 14, y + 56 + i * 15f, 12f, C.CREAM) }
            val by = y + 101; d.frame(x + 14, by, rw - 28, 18f, C.WHITE, 1.2f); val n = 40; val c = (rw - 34) / n; for (i in 0 until n) if (fwPct * n > i * 100) d.rect(x + 17 + i * c, by + 3, c - 1.6f, 12f, C.WHITE); d.text("$fwPct %", x + rw - 14, y + 34, 15f, C.WHITE, 2) } }
        wd += Btn(x1 + 14, py0 + ph - 72, rw - 28, 34f, { if (fwRun) "LEAVE THE CABLE IN" else if (fwPct == 100) "INSTALL AGAIN" else "INSTALL" }, { fwRun }, 16f, dim = { !fwRun && host.bundled().isEmpty() && fwName.isEmpty() }) { if (!fwRun) host.install() }
        wd += Btn(x1 + 14, py0 + ph - 32, rw - 28, 24f, { if (fwName.isEmpty()) "ANOTHER FIRMWARE, FROM A .FWSC FILE" else "BACK TO " + host.bundled() }, { false }, 10f, dim = { fwRun }) { if (!fwRun) host.pickFirmware() } }


    // ------------------------------------------------------------- drawing and fingers
    override fun onDraw(cv: Canvas) { val s = st(); face?.let { cv.drawBitmap(it, 0f, 0f, null) }; d.c = cv; cv.save(); cv.scale(u, u); d.lcd = false
        if (s != null) { if (s.part != part && t() - partAt > 400) { part = s.part; if (page == Page.NOTES) build() }; mute = s.mute; solo = s.solo; if (t() - tubeAt > 700) tube = s.tube; val n = Integer.bitCount(s.sounding); hit = max(hit * .86f, if (s.playing) min(1f, n / 5f) else 0f)
            if (s.pat != lastPat && s.synced) { if (lockBpm > 0 && lastPat >= 0) synchronized(link) { Params.bpm.put(p, lockBpm) }; lastPat = s.pat }; if (lockBpm > 0 && s.pat == lastPat && shown?.wide == true) lockBpm = Params.bpm.get(p)
            if (eraseK?.down == true && shift && s.playing && page == Page.PANEL) synchronized(link) { Pattern.set(p, part, s.step, false) }
            if (follow && s.playing && !keyboard) bar = (s.step / max(1, Pattern.u(p, O.LAST))).coerceAtMost(7) } else hit *= .9f
        if (bar >= Pattern.u(p, O.LEN)) bar = max(0, Pattern.u(p, O.LEN) - 1)
        for (i in wd.indices) { val w = wd.getOrNull(i) ?: continue; d.lcd = w.glass; w.draw() }; d.lcd = false; if (page == Page.PANEL) pullLamps(); popup?.draw(); d.lcd = false; cv.restore(); if (hit > .02f || t() - msgAt < 9000 || t() - shownAt < 2000 || t() - op2At < 2000 || mode == Mode.STEP || s != null && s.want != s.pat) postInvalidateDelayed(33) }
    private var partAt = 0L
    private class F(val w: Wg?, var x: Float, var y: Float, val t: Long) { var moved = 0f; var held = false }
    private val fs = HashMap<Int, F>()
    private val holder = object : Runnable { override fun run() { val n = t(); for (f in fs.values) if (!f.held && f.moved < 9 && f.w != null && n - f.t > 480) { f.held = true; if (f.w.hold()) { host.buzz(); f.moved = 999f } }; invalidate(); if (fs.values.any { !it.held }) postDelayed(this, 60) } }
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { val i = e.actionIndex; val id = e.getPointerId(i)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> { val x = e.getX(i) / u; val y = e.getY(i) / u; val w = if (popup != null) null else wd.lastOrNull { it.has(x, y) }; val hadPop = popup != null; fs[id] = F(w, x, y, t()); if (w != null) { w.down = true; if (w is Part) partAt = t(); w.press(x, y); removeCallbacks(holder); postDelayed(holder, 60) }; if (!hadPop && !shift && w !is Step) pullAt(x, y, w) }
            MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) { val f = fs[e.getPointerId(k)] ?: continue; val x = e.getX(k) / u; val y = e.getY(k) / u; val dx = x - f.x; val dy = y - f.y; if (dx == 0f && dy == 0f) continue; f.moved += abs(dx) + abs(dy); f.x = x; f.y = y; if (f.w == null) popup?.drag(dy) else f.w.drag(x, y, dx, dy) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> { val f = fs.remove(id); if (f != null) { val tap = f.moved < 9; if (f.w != null) { f.w.down = false; f.w.up(f.x, f.y, tap); latch(f.w) } else if (tap) popup?.tap(f.x, f.y) } }
            MotionEvent.ACTION_CANCEL -> { for (f in fs.values) { f.w?.down = false; f.w?.up(f.x, f.y, false) }; fs.clear() } }
        invalidate(); return true }
    /** MUTE and SOLO: held while part keys are pressed, or tapped, and then they stay until tapped again */
    private fun latch(w: Wg) { if (w === muteK && !muteK!!.used) { if (shift) { shift = false; mute = 0; link.mute(0) } else { muteOn = !muteOn; soloOn = false; say2("PART MUTE", if (muteOn) "PRESS PARTS" else "OFF") } }; if (w === soloK && !soloK!!.used) { if (solo != 0) { solo = 0; link.solo(0); soloOn = false } else { soloOn = !soloOn; muteOn = false }; say2("SOLO", if (soloOn) "PRESS PARTS" else "OFF") } }
    fun back(): Boolean { if (fwRun) { say("NOT YET"); return true }; if (popup != null) { popup = null; invalidate(); return true }; if (op != null) { op = null; invalidate(); return true }; if (page != Page.PANEL) { page = Page.PANEL; return true }; return false }
    /** for the tests: a widget's middle, by what it says */
    fun find(name: String): Pair<Float, Float>? = (wd.filterIsInstance<Btn>().firstOrNull { it.name() == name } ?: wd.filterIsInstance<Key>().firstOrNull { it.name == name })?.let { (it.x + it.w / 2) * u to (it.y + it.h / 2) * u }
    fun stepAt(i: Int) = wd.filterIsInstance<Step>()[i].let { (it.x + it.w / 2) * u to (it.y + it.h / 2) * u }; fun partKey(n: Int) = wd.filterIsInstance<Part>().first { it.n == n }.let { (it.x + it.w / 2) * u to (it.y + it.h / 2) * u }
    fun itemName() = item().label
    fun playKey() = wd.filterIsInstance<Key>().first { it.green }.let { (it.x + it.w / 2) * u to (it.y + it.h / 2) * u }
    companion object { val PORD = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 14, 9, 10, 11, 12, 13, 15); val BLK = setOf(1, 4, 6, 9, 11, 13) }
}
