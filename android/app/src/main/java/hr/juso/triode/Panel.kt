// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

import android.content.Context
import android.graphics.Canvas
import android.os.SystemClock
import android.view.*
import kotlin.math.*

interface Host { fun importFile(); fun exportFile(); fun rename(); fun monitor(on: Boolean); fun record(on: Boolean); fun buzz(); fun busy(): Boolean = false; fun silent(): Boolean = false; fun install() {}
    fun kept(): List<String> = emptyList(); fun keep() {}; fun fetch(name: String) {}; fun forget(name: String) {} }

/** The instrument's front: one view, drawn by hand, many fingers at once. */
class Panel(ctx: Context, val link: Link, private val host: Host) : View(ctx) {
    enum class Page(val label: String) { PANEL("PANEL"), PATTERNS("PATTERNS"), SETUP("SETTINGS"), NOTES("NOTES"), MOTION("MOTION"), SONG("SONG"), SOUND("SOUND") }
    private val d = Draw(); private var u = 1f; private var W = 880f
    var page = Page.PANEL; set(v) { field = v; popup = null; build() }
    val p get() = link.pat
    var part = 0; private var fxSel = 0; private var keyboard = false; private var oct = 3; private var bar = 0; private var follow = true
    private var muteMode = false; private var soloMode = false; private var mute = 0; private var solo = 0; private var tube = 48; private var tubeAt = 0L; private var lastNote = IntArray(16) { 48 }
    private var shown: Prm? = null; private var shownAt = 0L; private var msg = ""; private var msgAt = 0L; private var rib = 0; private var sl = 0
    private var lane = 0; private var song = 0; private var bank = 0; private val taps = ArrayList<Long>(); private var hit = 0f
    @Volatile var level = 0f; @Volatile var usbIn = false; @Volatile var monitoring = false; @Volatile var recording = false; @Volatile var recSecs = 0; @Volatile var soundNote = ""; val scope = FloatArray(256)
    private fun t() = SystemClock.uptimeMillis()
    private fun st() = link.status
    private val col get() = if (Pattern.synth(part)) C.TEAL else C.COPPER
    fun say(s: String) { msg = s; msgAt = t(); postInvalidate() }

    // ------------------------------------------------------------- widgets
    open inner class Wg(val x: Float, val y: Float, val w: Float, val h: Float) { var down = false; open fun draw() {}; open fun press(px: Float, py: Float) {}; open fun drag(px: Float, py: Float, dx: Float, dy: Float) {}; open fun up(px: Float, py: Float, tap: Boolean) {}; open fun hold() = false
        open fun has(px: Float, py: Float) = px >= x && px < x + w && py >= y && py < y + h }
    private val wd = ArrayList<Wg>(); private var popup: Pop? = null
    private fun touch(q: Prm) { shown = q; shownAt = t() }
    private fun set(q: Prm, v: Int) { synchronized(link) { q.put(p, v.coerceIn(q.lo, q.hi)) }; touch(q); invalidate() }
    /** which of the FM-1's four knobs turns this now, 1..4, or 0 */
    private fun nth(at: Int) = st()?.let { s -> (0..3).firstOrNull { s.knob(it) == at }?.plus(1) } ?: 0
    /** a moving knob's place now, or -1 */
    private fun moving(q: Prm): Float { val s = st() ?: return -1f; if (!s.playing) return -1f
        val i = if (q.at >= O.Q && q.at < O.TRIG) Pattern.motion(p, (q.at - O.Q) / 32, (q.at - O.Q) % 32) else if (q.at in O.FX until O.FX + 12 && (q.at - O.FX) % 4 in 1..2) Pattern.motion(p, 16 + (q.at - O.FX) / 4, (q.at - O.FX) % 4 - 1) else -1
        if (i < 0) return -1f; return ((Pattern.u(p, O.MOT + i * 128 + s.step) - q.lo) / (q.hi - q.lo).toFloat()).coerceIn(0f, 1f) }

    inner class Knob(x: Float, y: Float, w: Float, h: Float, val label: String? = null, val c: () -> Int = { C.COPPER }, val dim: () -> Boolean = { false }, val q: () -> Prm) : Wg(x, y, w, h) {
        private val rad = min((w - 6) / 2.95f, (h - 15f) / 2.75f); private var acc = 0f; private var last = 0L
        override fun draw() { val q = q(); val v = q.get(p); val sp = (q.hi - q.lo).toFloat(); val cy = y + rad * 1.5f
            d.knob(x + w / 2, cy, rad, ((v - q.lo) / sp).coerceIn(0f, 1f), ((q.get(link.orig) - q.lo) / sp).coerceIn(0f, 1f), q.mid >= 0, down, c(), if (down) -1f else moving(q), nth(q.at))
            d.text(if (down) q.text(p) else label ?: q.name, x + w / 2, cy + rad * 1.38f + 7.5f, 9.2f, if (down) C.WHITE else if (dim()) C.DIM else C.TEXT, 1, max = w - 1) }
        override fun press(px: Float, py: Float) { acc = 0f; val n = t(); if (n - last < 300) { set(q(), q().get(link.orig)); host.buzz() }; last = n; touch(q()) }
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { val q = q(); val sp = q.hi - q.lo; acc += (dx * .5f - dy) * (if (sp < 24) sp / 110f else if (sp > 1000) sp / 900f else sp / 170f); val n = acc.toInt(); if (n != 0) { acc -= n; val o = q.get(p); var v = (o + n).coerceIn(q.lo, q.hi)
            if (q.mid >= 0 && (o - q.mid).toLong() * (v - q.mid) < 0) { v = q.mid; acc = 0f; host.buzz() }; set(q, v) } } }
    /** a big rotary with its choices named around it, as the two on the original */
    inner class Rotary(x: Float, y: Float, w: Float, h: Float, val c: Int, val get: () -> Prm, val put: (Int) -> Unit) : Wg(x, y, w, h) {
        private var acc = 0f
        override fun draw() { val q = get(); val v = q.get(p); val rad = h * .205f; val cx = x + w / 2; val cy = y + h * .47f
            for (i in 0..15) { val a = Math.toRadians(116.0 + 20.5 * i * 308 / 307.5); val s = sin(a).toFloat(); val k = cos(a).toFloat(); val on = i == v; d.dot(cx + k * rad * 1.36f, cy + s * rad * 1.36f, if (on) 2.4f else 1.3f, if (on) c else C.DIM); if (on) d.glow(cx + k * rad * 1.36f, cy + s * rad * 1.36f, 9f, c, .6f)
                val tx = cx + k * rad * 1.62f; val ty = cy + s * rad * 1.9f; if (w > 110) d.text(short(q.opts!![i]), tx, ty, 6.6f, if (on) C.WHITE else C.DIM, if (k > 0) 0 else 2, on, max = if (abs(k) > .25f) max(16f, w / 2 - abs(k) * rad * 1.62f - 2) else 34f) }
            d.knob(cx, cy, rad, 0f, -1f, false, false, C.EDGE); val a = Math.toRadians(116.0 + 20.55 * v); d.dot(cx, cy, rad * .84f, 0xFFDCD0B8.toInt()); d.line(cx + cos(a).toFloat() * rad * .2f, cy + sin(a).toFloat() * rad * .2f, cx + cos(a).toFloat() * rad * .8f, cy + sin(a).toFloat() * rad * .8f, 0xFF23262E.toInt(), rad * .16f)
            d.rect(x + 8, y + h - 16f, w - 16, 14f, C.WELL, 3f); d.text(q.opts!![v], cx, y + h - 9f, 9.6f, c, 1, max = w - 22) }
        private fun short(s: String) = s.replace(" OSC", "").replace("OSC ", "").replace("PCM+", "P+").replace(" DELAY", "D").replace("WAVEFORM", "WAVE").replace("WAVESHAPE", "WS").replace("COMPRESS", "COMP").replace("DECIMATOR", "DECIM").replace("DISTORT", "DIST").replace("PITCH SHF", "PITCH").replace("GRAIN SHF", "GRAIN").replace("SHORT DLY", "SHORTD").replace("AUDIO IN", "AUDIO")
        override fun press(px: Float, py: Float) { acc = 0f; touch(get()) }
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { acc += (dx - dy) / 16f; val n = acc.toInt(); if (n != 0) { acc -= n; val q = get(); val v = (q.get(p) + n).coerceIn(0, 15); if (v != q.get(p)) { put(v); host.buzz(); touch(get()) } } }
        override fun up(px: Float, py: Float, tap: Boolean) { if (tap) pick(get(), put) } }
    inner class Btn(x: Float, y: Float, w: Float, h: Float, val name: () -> String, val on: () -> Boolean = { false }, val size: Float = 9.4f, val c: () -> Int = { C.COPPER }, val dim: () -> Boolean = { false }, val long: (() -> Unit)? = null, val tap: () -> Unit) : Wg(x, y, w, h) {
        constructor(x: Float, y: Float, w: Float, h: Float, name: String, on: () -> Boolean = { false }, size: Float = 9.4f, c: Int = C.COPPER, tap: () -> Unit) : this(x, y, w, h, { name }, on, size, { c }, tap = tap)
        override fun draw() = d.button(x, y, w, h, name(), on(), down, size, c(), dim())
        override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { this.tap(); invalidate() } }
        override fun hold(): Boolean { val l = long ?: return false; l(); return true } }
    /** a button that steps through choices, their lamps above it */
    inner class Sel(x: Float, y: Float, w: Float, h: Float, val title: String, val c: () -> Int = { C.COPPER }, val lamps: Boolean = true, val allow: (Int) -> Boolean = { true }, val q: () -> Prm) : Wg(x, y, w, h) {
        override fun draw() { val q = q(); val o = q.opts!!; val v = q.get(p) - q.lo; val n = o.size; val bh = 17f; val lh = h - bh - 3
            if (lamps) { val st = min(11f, lh / n); val y0 = y + (lh - st * n) / 2 + st / 2; for (i in o.indices) { val yy = y0 + i * st; d.led(x + 7, yy, i == v, c(), 2.2f); d.text(o[i], x + 13, yy, 8.2f, if (i == v) C.WHITE else if (allow(i)) C.DIM else C.EDGE, b = i == v, max = w - 14) } }
            d.button(x, y + h - bh, w, bh, title, n == 2 && v == 1, down, 8.8f, c()); val b = nth(q.at); if (b > 0) { d.dot(x + 2, y + h - bh, 5f, c()); d.text("$b", x + 2, y + h - bh, 8f, C.BG, 1) } }
        override fun press(px: Float, py: Float) { touch(q()) }
        override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { val q = q(); val n = q.opts!!.size; var i = q.get(p) - q.lo; do i = (i + 1) % n while (!allow(i)); set(q, q.lo + i) } } }
    /** a dark window with a value: tap for the list, the ends step */
    inner class Win(x: Float, y: Float, w: Float, h: Float, val title: String?, val c: () -> Int = { C.COPPER }, val q: () -> Prm) : Wg(x, y, w, h) {
        override fun draw() { val q = q(); val ty = if (title != null) { d.text(title, x + w / 2, y + 5, 8.6f, C.TEXT, 1, max = w); y + 11 } else y; val hh = y + h - ty; d.rect(x, ty, w, hh, C.WELL, 4f); d.frame(x, ty, w, hh, if (down) c() else C.EDGE, 1f, 4f); d.text("‹", x + 7, ty + hh / 2 - 1, 15f, C.DIM, 1); d.text("›", x + w - 7, ty + hh / 2 - 1, 15f, C.DIM, 1); d.text(q.text(p), x + w / 2, ty + hh / 2, min(12f, hh * .62f), c(), 1, max = w - 30) }
        override fun press(px: Float, py: Float) { touch(q()) }
        override fun up(px: Float, py: Float, tap: Boolean) { if (!tap) return; val q = q(); if (px < x + w * .24f) set(q, q.get(p) - 1) else if (px > x + w * .76f) set(q, q.get(p) + 1) else if (q.opts != null) pick(q) { set(q(), it) } } }

    /** a list over the panel */
    inner class Pop(val title: String, val items: List<String>, val now: Int, val colour: Int, val take: (Int) -> Unit) { var y0 = 0f; private val cols = if (items.size > 60) 8 else if (items.size > 24) 6 else if (items.size > 12) 4 else 3; private val cw = (W - 40) / cols; private val ch = 27f; private val rows = (items.size + cols - 1) / cols; private val top = 40f; val room = 400f - top - 14
        init { y0 = (now / cols * ch - room / 2).coerceIn(0f, max(0f, rows * ch - room)) }
        fun draw() { d.rect(0f, 0f, W, 400f, 0xD0080A0E.toInt()); d.grad(12f, 6f, W - 24, 388f, C.PANEL, C.PANEL2, 8f); d.frame(12f, 6f, W - 24, 388f, colour, 1.4f, 8f); d.text(title, 26f, 23f, 14f, colour, sp = .1f); d.text("CLOSE", W - 28, 23f, 11f, C.TEXT, 2)
            d.c.save(); d.c.clipRect(14f, top, W - 14, top + room)
            for (i in items.indices) { val xx = 20 + i % cols * cw; val yy = top + i / cols * ch - y0; if (yy < top - ch || yy > top + room) continue; d.button(xx + 2, yy + 2, cw - 4, ch - 5, items[i], i == now, false, 10.5f, colour) }
            d.c.restore() }
        fun tap(px: Float, py: Float) { if (py < top) { popup = null; return }; val i = ((py - top + y0) / ch).toInt() * cols + ((px - 20) / cw).toInt(); if (px >= 20 && px < W - 20 && i in items.indices) { popup = null; take(i); host.buzz() } }
        fun drag(dy: Float) { y0 = (y0 - dy).coerceIn(0f, max(0f, rows * ch - room)) } }
    private fun pick(q: Prm, put: (Int) -> Unit) { val o = q.opts ?: return; popup = Pop(q.name, o.toList(), q.get(p) - q.lo, col) { put(q.lo + it) }; invalidate() }

    // ------------------------------------------------------------- the layout
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { u = h / 400f; W = w / u; build() }
    private fun q(k: Int) = { Params.q(p, part.coerceAtMost(15), k) }
    private val topH = 246f
    fun build() { wd.clear(); if (W < 10) return
        if (page == Page.PANEL) panel() else { wd += Btn(8f, 6f, 70f, 24f, "‹ PANEL", size = 10.5f) { page = Page.PANEL }; var x = 84f; for (g in Page.entries.drop(1)) { wd += Btn(x, 6f, 78f, 24f, g.label, { page == g }) { page = g }; x += 82f }
            when (page) { Page.PATTERNS -> patterns(); Page.SETUP -> setup(); Page.NOTES -> notes(); Page.MOTION -> motion(); Page.SONG -> songs(); else -> sound() } }
        bottom(); invalidate() }

    private fun panel() { val gap = 5f; val x0 = 6f; val lw = W * .285f; val rest = W - 12 - lw - 5 * gap; val sw = floatArrayOf(.215f, .20f, .185f, .215f, .185f).map { it * rest }
        left(x0, lw)
        var x = x0 + lw + gap; val y = 5f; val h = topH - 5; val m = 6f
        // effects
        run { val w = sw[0]; wd += Sec(x, y, w, h, "EFFECT") { C.COPPER }; wd += Rotary(x + 2, y + 17, w - 4, 112f, C.COPPER, { Params.fx(p, fxSel, 0) }) { set(Params.fx(p, fxSel, 0), it) }
            val k = (w - 8) / 2; for (i in 0..1) wd += Knob(x + 4 + i * k, y + 131, k, 62f) { Params.fx(p, fxSel, 1 + i) }
            val b = (w - 2 * m - 6) / 3; for (i in 0..2) wd += Btn(x + m + i * (b + 3), y + 196, b, 19f, { "FX ${i + 1}" }, { fxSel == i }) { fxSel = i }
            wd += Btn(x + m, y + 219, b * 1.5f + 1, 18f, { "CHAIN " + Params.CHAIN[Pattern.u(p, O.CHAIN) and 3].replace(" ", "") }, { p[O.CHAIN].toInt() != 0 }, 8.4f) { set(Params.chain, (Pattern.u(p, O.CHAIN) + 1) and 3) }
            wd += Btn(x + m + b * 1.5f + 5, y + 219, b * 1.5f + 1, 18f, "MOTION", { Params.fx(p, fxSel, 3).get(p) != 0 }, 8.4f) { val q = Params.fx(p, fxSel, 3); set(q, 1 - q.get(p)) }; x += w + gap }
        val none = { part >= 14 }; val drum = { part < 9 }
        run { val w = sw[1]; wd += Sec(x, y, w, h, "PART COMMON") { col }; val k = (w - 8) / 2; val c = { col }
            wd += Knob(x + 4, y + 19, k, 58f, c = c, dim = none) { Params.q(p, part, if (part < 9) Q.PITCH else Q.GLIDE) }; wd += Knob(x + 4 + k, y + 19, k, 58f, c = c, dim = none, q = q(Q.PAN)); wd += Knob(x + 4, y + 78, k, 58f, c = c, dim = none, q = q(Q.EGT)); wd += Knob(x + 4 + k, y + 78, k, 58f, c = c, q = q(Q.LEVEL))
            val b = (w - 2 * m - 4) / 2; wd += Sel(x + m, y + 140, b, 46f, "AMP EG", c, q = q(Q.AMPEG)); wd += Sel(x + m + b + 4, y + 137, b, 49f, "FX SELECT", c, q = q(Q.FX))
            wd += Btn(x + m, y + 190, b, 17f, { "ROLL" }, { q(Q.ROLL)().get(p) != 0 }, 8.8f, c) { tog(Q.ROLL) }; wd += Btn(x + m + b + 4, y + 190, b, 17f, { "FX SEND" }, { q(Q.SEND)().get(p) != 0 }, 8.8f, c) { tog(Q.SEND) }
            wd += Btn(x + m, y + 211, w - 2 * m, 26f, { "MOTION SEQ: " + Params.MOT[q(Q.MOT)().get(p).coerceIn(0, 2)] }, { q(Q.MOT)().get(p) != 0 }, 9f, c) { val r = q(Q.MOT)(); set(r, (r.get(p) + 1) % 3) }; x += w + gap }
        run { val w = sw[2]; wd += Sec(x, y, w, h, "MODULATION") { col }; val k = (w - 8) / 2; val c = { col }
            wd += Knob(x + 4, y + 19, k, 58f, c = c, dim = none, q = q(Q.MSPD)); wd += Knob(x + 4 + k, y + 19, k, 58f, c = c, dim = none, q = q(Q.MDEP)); wd += Graph(x + m, y + 80, w - 2 * m, 30f)
            val b = (w - 2 * m - 4) / 2; wd += Sel(x + m, y + 114, b, 82f, "TYPE", c, q = q(Q.MTYPE))
            wd += Sel(x + m + b + 4, y + 113, b, 83f, "DEST", c, allow = { part >= 9 || it == 0 || it >= 4 }, q = q(Q.MDST))
            wd += Btn(x + m, y + 200, w - 2 * m, 18f, { "BPM SYNC" }, { q(Q.MSYNC)().get(p) != 0 }, 8.8f, c) { tog(Q.MSYNC) }; wd += Btn(x + m, y + 221, b, 16f, { "ACCENT" }, { q(Q.ACC)().get(p) != 0 }, 8.4f, c) { tog(Q.ACC) }; wd += Btn(x + m + b + 4, y + 221, b, 16f, { "SWING" }, { q(Q.SWING)().get(p) != 0 }, 8.4f, c) { tog(Q.SWING) }; x += w + gap }
        run { val w = sw[3]; val syn = { Pattern.synth(part) }
            wd += Sec(x, y, w, h, "SYNTH OSCILLATOR", syn, "DRUM WAVE") { C.TEAL }
            wd += Only({ syn() }, Rotary(x + 2, y + 17, w - 4, 112f, C.TEAL, { Params.q(p, part, Q.OSC) }) { osc(it) }); wd += Only(drum, Waves(x + m, y + 20, w - 2 * m, 172f))
            wd += Only({ part < 14 }, Win(x + m, y + 131, w - 2 * m, 30f, "WAVE", { col }, q(Q.WAVE)), { if (part < 9) 66f else 0f }); val k = (w - 8) / 2
            for (i in 0..1) wd += Only(syn, Knob(x + 4 + i * k, y + 166, k, 70f, c = { C.TEAL }) { Params.q(p, part, Q.ED1 + i) }); x += w + gap }
        run { val w = W - 6 - x; val syn = { Pattern.synth(part) }; wd += Sec(x, y, w, h, "SYNTH FILTER", syn, "SYNTH FILTER") { C.TEAL }; val k = (w - 8) / 2
            for ((i, a) in listOf(Q.CUT, Q.RES, Q.EGI, Q.DRV).withIndex()) wd += Only(syn, Knob(x + 4 + i % 2 * k, y + 19 + i / 2 * 59, k, 58f, c = { C.TEAL }, q = q(a)))
            wd += Only(syn, Resp(x + m, y + 139, w - 2 * m, 40f)); wd += Only(syn, Sel(x + m, y + 182, w - 2 * m, 55f, "TYPE", { C.TEAL }, false, q = q(Q.FTYPE))); wd += Only(syn, Types(x + m, y + 184, w - 2 * m, 34f)) } }
    private fun tog(k: Int) { val r = q(k)(); set(r, 1 - r.get(p)) }
    /** a type just chosen: its knobs where it speaks plainly, as the FM-1 sets them */
    private fun osc(v: Int) { val E = intArrayOf(0, 64, 64, 68, 40, 64, 48, 64, 100, 85, 0, 40, 50, 64, 50, 3, 40, 64, 3, 7, 90, 31, 30, 64, 0, 64, 0, 0, 0, 0, 80, 0)
        synchronized(link) { p[Pattern.q(part, Q.WAVE)] = 0; p[Pattern.q(part, Q.ED1)] = E[2 * v].toByte(); p[Pattern.q(part, Q.ED2)] = E[2 * v + 1].toByte() }; set(Params.q(p, part, Q.OSC), v) }
    inner class Sec(x: Float, y: Float, w: Float, h: Float, val a: String, val on: () -> Boolean = { true }, val other: String = "", val c: () -> Int) : Wg(x, y, w, h) { override fun has(px: Float, py: Float) = false; override fun draw() { val ok = on(); d.section(x, y, w, h, if (ok) a else if (part < 9) other else a, if (ok) c() else if (part < 9 && other != a) C.COPPER else C.DIM)
        if (!ok && a == "SYNTH FILTER") { d.text("SYNTH PARTS", x + w / 2, y + h / 2 - 6, 10f, C.DIM, 1); d.text("ONLY", x + w / 2, y + h / 2 + 7, 10f, C.DIM, 1) } } }
    inner class Only(val on: () -> Boolean, val i: Wg, val dy: () -> Float = { 0f }) : Wg(i.x, i.y, i.w, i.h) { override fun has(px: Float, py: Float) = on() && i.has(px, py - dy()); override fun draw() { if (!on()) return; i.down = down; d.c.save(); d.c.translate(0f, dy()); i.draw(); d.c.restore() }; override fun press(px: Float, py: Float) = i.press(px, py - dy()); override fun drag(px: Float, py: Float, dx: Float, dy: Float) = i.drag(px, py, dx, dy); override fun up(px: Float, py: Float, tap: Boolean) = i.up(px, py - dy(), tap); override fun hold() = i.hold() }
    /** the drums by kind: a tap takes the first of a kind, or the next */
    inner class Waves(x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) { private val G = listOf("KICK" to 0, "SNARE" to 41, "RIM" to 81, "CLAP" to 87, "HAT" to 94, "RIDE" to 120, "CRASH" to 126, "TOM" to 130, "PERC" to 137, "SYNTH" to 191, "REV" to 200, "SCRATCH" to 204)
        private fun at(v: Int) = G.indexOfLast { v >= it.second }
        override fun draw() { val v = Pattern.u(p, Pattern.q(part, Q.WAVE)); val g = at(v); val cw = w / 3; val ch = h / 4; for (i in G.indices) d.button(x + i % 3 * cw + 1.5f, y + i / 3 * ch + 1.5f, cw - 3, ch - 5, G[i].first, i == g, false, 9f, C.COPPER) }
        override fun up(px: Float, py: Float, tap: Boolean) { if (!tap) return; val i = ((py - y) / (h / 4)).toInt().coerceIn(0, 3) * 3 + ((px - x) / (w / 3)).toInt().coerceIn(0, 2); val q = Params.q(p, part, Q.WAVE); val v = q.get(p); val end = G.getOrNull(i + 1)?.second ?: 207; set(q, if (at(v) == i) (if (v + 1 < end) v + 1 else G[i].second) else G[i].second); audition() } }
    private fun audition() { if (st()?.playing != true && part < 9) { link.on(part, 60, 100); link.off(part, 60) } }
    inner class Types(x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) { override fun has(px: Float, py: Float) = super.has(px, py)
        override fun draw() { val v = Params.q(p, part, Q.FTYPE).get(p); val cw = w / 2; for (i in 0..3) { d.led(x + 8 + i % 2 * cw, y + 8 + i / 2 * 16, i == v, C.TEAL); d.text(Params.FTYPE[i], x + 15 + i % 2 * cw, y + 8 + i / 2 * 16, 9f, if (i == v) C.WHITE else C.DIM) } }
        override fun up(px: Float, py: Float, tap: Boolean) { if (tap) set(Params.q(p, part, Q.FTYPE), (if (px > x + w / 2) 1 else 0) + (if (py > y + h / 2) 2 else 0)) } }
    inner class Graph(x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) { override fun has(px: Float, py: Float) = false
        override fun draw() { d.rect(x, y, w, h, C.WELL, 3f); d.rect(x + 2, y + h / 2, w - 4, .6f, C.EDGE); val dep = (Pattern.u(p, Pattern.q(part, Q.MDEP)) - 64) / 63f; val ty = Pattern.u(p, Pattern.q(part, Q.MTYPE)); d.path.rewind()
            for (i in 0..90) { val tt = i / 90f * 3; val ph = tt - floor(tt); val m = when (ty) { 0 -> 1 - 2 * ph; 1 -> if (ph < .5f) 1f else -1f; 2 -> if (ph < .25f) 4 * ph else if (ph < .75f) 2 - 4 * ph else 4 * ph - 4; 3 -> floatArrayOf(.4f, -.7f, .9f, -.2f, .6f, -.9f)[(tt * 2).toInt() % 6]; else -> exp(-tt * 1.7f) }; val xx = x + 3 + i / 90f * (w - 6); val yy = y + h / 2 - m * dep * (h / 2 - 3); if (i == 0) d.path.moveTo(xx, yy) else d.path.lineTo(xx, yy) }; d.stroke(col, 1.5f) } }
    /** what the filter lets through */
    inner class Resp(x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) { override fun has(px: Float, py: Float) = super.has(px, py)
        private fun liv(k: Int): Float { val r = Params.q(p, part, k); val m = moving(r); return if (m >= 0) r.lo + m * (r.hi - r.lo) else r.get(p).toFloat() }
        override fun draw() { d.rect(x, y, w, h, C.WELL, 3f); val fc = 24 * 2f.pow(liv(Q.CUT) * 9.63f / 127); val k = 2 * 2f.pow(-5 * liv(Q.RES) / 127); val ty = Pattern.u(p, Pattern.q(part, Q.FTYPE)); val s12 = p[O.LPF].toInt() != 0; d.path.rewind()
            for (i in 0..100) { val f = 20 * 2f.pow(i / 10f) / fc; val a = 1 - f * f; var m = 1 / sqrt(a * a + k * k * f * f + 1e-4f); when (ty) { 0 -> if (!s12) m /= sqrt(1 + f * f * f * f); 1 -> m *= f * f; 2 -> m *= f * max(k, .6f); else -> m = m * f * .9f + .7f }; val yy = (y + h * .45f - h * .11f * log2(m + 1e-4f)).coerceIn(y + 2, y + h - 1); val xx = x + 2 + i / 100f * (w - 4); if (i == 0) d.path.moveTo(xx, yy) else d.path.lineTo(xx, yy) }; d.stroke(C.TEAL, 1.6f) }
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { val a = Params.q(p, part, Q.CUT); val b = Params.q(p, part, Q.RES); set(b, ((1 - (py - y) / h) * 127).toInt()); set(a, ((px - x) / w * 127).toInt()) } }

    private fun left(ox: Float, ow: Float) { val tw = min(38f, ow * .15f)
        wd += object : Wg(ox, 5f, ow, topH - 5) { override fun has(px: Float, py: Float) = false; override fun draw() { d.grad(x, y, w, h, C.PANEL, C.PANEL2, 5f); d.frame(x + .5f, y + .5f, w - 1, h - 1, C.EDGE, 1f, 5f); d.text("TRIODE", x + 9, 18f, 17f, C.COPPER, sp = .16f); d.text("TUBE GROOVEBOX", x + 10, 31f, 7.4f, C.DIM, sp = .18f)
            val g = tube / 127f; d.tube(x + w - 2 * tw - 14, 9f, tw, g, hit); d.tube(x + w - tw - 7, 9f, tw, g, hit) } }
        val kw = min(62f, (ow - 2 * tw - 22) / 2)
        wd += object : Wg(ox + 5, 38f, kw, 54f) { private var acc = 0f; override fun draw() { val rad = 14.6f; d.knob(x + w / 2, y + 22, rad, tube / 127f, -1f, false, down, C.HOT, badge = nth(0x3FFE)); d.text(if (down) "$tube" else "TUBE GAIN", x + w / 2, y + 50, 8.8f, if (down) C.WHITE else C.TEXT, 1, max = w) }
            override fun drag(px: Float, py: Float, dx: Float, dy: Float) { acc += (dx * .5f - dy) * .75f; val n = acc.toInt(); if (n != 0) { acc -= n; tube = (tube + n).coerceIn(0, 127); tubeAt = t(); link.tube(tube); invalidate() } } }
        wd += object : Wg(ox + 5 + kw, 38f, kw, 54f) { private var acc = 0f; override fun draw() { val q = Params.bpm; d.knob(x + w / 2, y + 22, 14.6f, (q.get(p) - 200) / 2800f, (q.get(link.orig) - 200) / 2800f, false, down); d.text(if (down) q.text(p) else "TEMPO", x + w / 2, y + 50, 8.8f, if (down) C.WHITE else C.TEXT, 1, max = w) }
            override fun drag(px: Float, py: Float, dx: Float, dy: Float) { acc += (dx * .5f - dy) * .5f; val n = acc.toInt(); if (n != 0) { acc -= n; set(Params.bpm, (Params.bpm.get(p) / 10 + n) * 10) } } }
        wd += object : Wg(ox + 6, 98f, ow - 12, 62f) { override fun draw() = display(x, y, w, h); override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { if (link.connected || !host.silent()) { val s = st(); if (px < x + 24 && s != null) link.select((s.want + s.fact + s.user - 1) % (s.fact + s.user)) else if (px > x + w - 24 && s != null) link.select((s.want + 1) % (s.fact + s.user)) else page = Page.PATTERNS } else host.install() } } }
        val n = 6; val b = (ow - 12 - (n - 1) * 3) / n; Page.entries.drop(1).forEachIndexed { i, g -> wd += Btn(ox + 6 + i * (b + 3), 165f, b, 21f, { g.label }, size = 7.8f) { page = g } }
        val ty = 191f; val th = 25f; val c = (ow - 12 - 9) / 4
        wd += Btn(ox + 6, ty, c, th, { "⏮" }, size = 13f) { link.play(3) }; wd += Btn(ox + 9 + c, ty, c, th, { "● REC" }, { st()?.rec == true }, 10f, { C.RED }) { link.rec(st()?.rec != true) }; wd += Btn(ox + 12 + 2 * c, ty, c, th, { "■" }, size = 12f) { link.play(0) }; wd += Btn(ox + 15 + 3 * c, ty, c, th, { "▶" }, { st()?.playing == true }, 13f) { link.play(2) }
        wd += Btn(ox + 6, ty + 29, c, 20f, { "TAP" }) { tap() }; wd += Btn(ox + 9 + c, ty + 29, c, 20f, { "MUTE" }, { muteMode || mute != 0 }, c = { C.RED }, long = { mute = 0; link.mute(0); say("ALL PARTS ON") }) { muteMode = !muteMode; soloMode = false; if (muteMode) say("PART KEYS NOW MUTE") }
        wd += Btn(ox + 12 + 2 * c, ty + 29, c, 20f, { "SOLO" }, { soloMode || solo != 0 }) { if (solo != 0 && soloMode) { solo = 0; link.solo(0); soloMode = false } else { soloMode = !soloMode; muteMode = false; if (!soloMode) { solo = 0; link.solo(0) } else say("PART KEYS NOW SOLO") } }
        wd += Btn(ox + 15 + 3 * c, ty + 29, c, 20f, { "SAVE" }, { st()?.dirty == true }) { saveAsk() } }
    private fun tap() { val n = t(); if (taps.isNotEmpty() && n - taps.last() > 2000) taps.clear(); taps += n; if (taps.size > 6) taps.removeAt(0); if (taps.size >= 3) set(Params.bpm, (600000f * (taps.size - 1) / (taps.last() - taps.first())).roundToInt()) }
    private fun saveAsk() { val s = st() ?: return say("THE FM-1 KEEPS THE PATTERNS: PLUG IT IN"); val f = s.fact; val l = (0 until s.user).map { pname(f + it) + "  " + (if (link.used[f + it]) link.names[f + it] else "—") }
        popup = Pop("SAVE \"${Pattern.name(p)}\" TO", l, if (s.pat >= f) s.pat - f else l.indices.firstOrNull { !link.used[f + it] } ?: 0, C.COPPER) { link.save(it); say("SAVED IN ${pname(f + it)}") }; invalidate() }
    private fun pname(n: Int): String { val f = st()?.fact ?: 32; return if (n < f) "A%02d".format(n + 1) else "B%02d".format(n - f + 1) }
    private fun display(x: Float, y: Float, w: Float, h: Float) { d.rect(x, y, w, h, 0xFF17100A.toInt(), 4f); d.glow(x + w / 2, y + h / 2, w * .5f, C.HOT, .10f); d.frame(x, y, w, h, C.EDGE, 1.2f, 4f); val s = st(); val ink = 0xFFFFB468.toInt(); val dim = 0xFF8A5C34.toInt()
        if (s == null) { val a = if (host.busy()) "THE FM-1 IS IN USE" to "CLOSE THE INSTALLER'S PAGE" else if (host.silent()) "FM-1 FOUND, NOT TRIODE" to "TAP TO INSTALL TRIODE ON IT" else "PLUG IN THE FM-1" to "WITH TRIODE ON IT, BY USB"; d.text(a.first, x + w / 2, y + 20, 14f, ink, 1, max = w - 12); d.text(a.second, x + w / 2, y + 40, 9.6f, dim, 1, max = w - 12) }
        else { d.text("‹", x + 9, y + 18, 18f, dim, 1); d.text("›", x + w - 9, y + 18, 18f, dim, 1); val e = d.text(pname(s.want), x + 20, y + 16, 20f, if (s.want != s.pat && t() / 200 % 2 == 0L) dim else ink); d.text(Pattern.name(p) + (if (s.dirty) " *" else ""), e + 8, y + 17, 14f, ink, max = w - (e - x) - 78)
            d.text(Params.bpm.text(p), x + w - 20, y + 17, 13f, if (s.ext) C.TEAL else ink, 2); d.led(x + w - 9, y + 34, s.playing && s.step % 4 < 2, C.HOT, 2.6f) }
        val q = shown; val now = t()
        if (msg.isNotEmpty() && now - msgAt < 1800) d.text(msg, x + 9, y + 38, 10.5f, C.WHITE, max = w - 26) else if (q != null && now - shownAt < 1800) { val e = d.text(q.name, x + 9, y + 38, 10.5f, dim); d.text(q.text(p), e + 7, y + 38, 13f, C.WHITE, max = w - (e - x) - 24) }
        else if (s != null) { val nm = Names.PART[part] + "   " + when { part < 9 -> Names.DRUM[Pattern.u(p, Pattern.q(part, Q.WAVE)).coerceIn(0, 206)]; part < 14 -> Names.OSC[Params.q(p, part, Q.OSC).get(p) and 15] + "  " + Params.q(p, part, Q.WAVE).text(p); else -> "" }; d.text(nm, x + 9, y + 38, 10.5f, ink, max = w - 28) }
        val n = Pattern.steps(p); val c = (w - 14) / 14; for (i in 0 until 14) { val lit = s != null && s.sounding shr i and 1 != 0; val m = mute shr i and 1 != 0; d.rect(x + 7 + i * c + 1, y + h - 13, c - 2, 4f, if (m) 0xFF5A1E18.toInt() else if (lit) (if (i < 9) C.HOT else C.TEAL) else 0xFF3A2614.toInt(), 1f) }
        if (s != null) { d.rect(x + 8, y + h - 5.5f, w - 16, 1.6f, 0xFF3A2614.toInt()); d.rect(x + 8, y + h - 5.5f, (w - 16) * (s.step + 1f) / n, 1.6f, dim) } }

    // ------------------------------------------------------------- the lower half: always there
    private fun bottom() { val y0 = 252f; val ax = 6f
        wd += Ribbon(ax, y0, 58f, 142f); wd += Slider(ax + 62, y0, 42f, 142f)
        val x0 = ax + 110; val bw = W - 6 - x0; val kw = bw / 16
        for (i in 0 until 16) wd += Part(PORD[i], x0 + i * kw + 1.6f, y0, kw - 3.2f, 44f)
        val my = y0 + 50; wd += Btn(x0 + 1.6f, my, 78f, 20f, { "KEYBOARD" }, { keyboard }, 9f, { C.TEAL }) { keyboard = !keyboard; say(if (keyboard) "STEP KEYS PLAY THE PART" else "STEP KEYS SET THE STEPS") }
        wd += Btn(x0 + 84, my, 34f, 20f, "◀", size = 11f) { sh(-1) }; wd += Btn(x0 + 121, my, 34f, 20f, "▶", size = 11f) { sh(1) }
        wd += object : Wg(x0 + 162, my, 8 * 21f, 20f) { override fun draw() { val n = Pattern.u(p, O.LEN); val s = st(); val here = if (s?.playing == true) s.step / max(1, Pattern.u(p, O.LAST)) else -1
            for (i in 0 until 8) { val cx = x + 10 + i * 21; d.text("${i + 1}", cx - 7, y + 10, 7f, if (i < n) C.TEXT else C.EDGE, 1); d.led(cx, y + 5.5f, i == here, 0xFF7BE07A.toInt()); d.led(cx, y + 14.5f, i == (if (keyboard) oct else bar), C.RED) } }
            override fun up(px: Float, py: Float, tap: Boolean) { val i = ((px - x) / 21).toInt().coerceIn(0, 7); if (keyboard) oct = i else if (i < Pattern.u(p, O.LEN)) { bar = i; follow = false } } }
        wd += Btn(x0 + 336, my, 60f, 20f, { "FOLLOW" }, { follow }, 8.6f) { follow = !follow }
        wd += Btn(x0 + 400, my, 62f, 20f, { "CLEAR" }, size = 8.6f, long = { synchronized(link) { Pattern.clearPart(p, part) }; host.buzz(); say(Names.PART[part] + " CLEARED") }) { say("HOLD CLEAR TO EMPTY " + Names.PART[part]) }
        wd += Btn(x0 + 466, my, 36f, 20f, "«", size = 12f) { synchronized(link) { Pattern.move(p, part, -1) } }; wd += Btn(x0 + 505, my, 36f, 20f, "»", size = 12f) { synchronized(link) { Pattern.move(p, part, 1) } }
        if (bw > 640) wd += Btn(x0 + 545, my, 70f, 20f, "DOUBLE", size = 8.6f) { val ok = synchronized(link) { Pattern.double(p) }; say(if (ok) "PATTERN DOUBLED" else "8 BARS ARE THE MOST") }
        if (bw > 700) wd += Btn(x0 + 619, my, min(84f, bw - 621), 20f, "AS SAVED", size = 8.6f) { link.reload(); say("AS IT WAS SAVED") }
        for (i in 0 until 16) wd += Step(i, x0 + i * kw + 1.6f, y0 + 77, kw - 3.2f, 65f) }
    private fun sh(n: Int) { if (keyboard) oct = (oct + n).coerceIn(0, 7) else { bar = (bar + n).coerceIn(0, Pattern.u(p, O.LEN) - 1); follow = false } }
    fun choose(n: Int) { part = n; link.part(n); invalidate() }
    inner class Part(val n: Int, x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) { private var note = -1
        override fun draw() { val c = if (Pattern.synth(n) || n == 15) C.TEAL else C.COPPER; val s = st(); val lit = if (n < 14) s != null && s.sounding shr n and 1 != 0 else s?.playing == true && Pattern.on(p, n, s.step); val m = n < 14 && (mute shr n and 1 != 0 || (solo != 0 && solo shr n and 1 == 0)); d.pad(x, y, w, h, if (m) 0f else if (lit) .9f else if (n == part) .28f else 0f, c, n == part, false, down, m)
            d.text(if (n >= 14) "ACC" else Names.PARTS[n], x + w / 2, y + h / 2 - 5, if (n >= 14) 11f else 15f, if (m) C.DIM else if (lit) C.BG else C.CREAM, 1); d.text(if (m) "MUTED" else when { n < 9 -> Names.DRUM[Pattern.u(p, Pattern.q(n, Q.WAVE)).coerceIn(0, 206)]; n < 14 -> Names.OSC[Pattern.u(p, Pattern.q(n, Q.OSC)) and 15]; else -> if (n == 14) "DRUMS" else "SYNTHS" }, x + w / 2, y + h - 9, 7.4f, if (m) C.RED else if (lit) C.BG else C.TEXT, 1, max = w - 3) }
        override fun press(px: Float, py: Float) { if (n < 14 && muteMode) { mute = mute xor (1 shl n); link.mute(mute); return }; if (n < 14 && soloMode) { solo = solo xor (1 shl n); link.solo(solo); return }
            choose(n); if (n < 14) { note = if (n < 9) 60 else lastNote[n]; if (n < 9 || st()?.playing != true) { val v = (60 + 67 * (1 - abs((py - y) / h - .5f) * 1.2f)).toInt().coerceIn(1, 127); link.on(n, note, v) } else note = -1 } }
        override fun up(px: Float, py: Float, tap: Boolean) { if (note >= 0) link.off(n, note); note = -1 } }
    inner class Step(val i: Int, x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) { private var note = -1; private var was = false; private var moved = 0f; private val black = i in BLK
        private fun s() = bar * Pattern.u(p, O.LAST) + i
        override fun draw() { val c = col; if (keyboard) { val n = key(i); d.pad(x, y, w, h, if (down) 1f else 0f, C.TEAL, false, false, down, black); d.text(if (part < 9 || part >= 14) (if (i < 9) Names.PARTS[i] else "") else Params.note(n), x + w / 2, y + h - 12, 10f, if (black) C.TEXT else C.CREAM, 1); return }
            val last = Pattern.u(p, O.LAST); if (i >= last) { d.frame(x + 2, y + 2, w - 4, h - 4, C.EDGE, 1f, 5f); return }
            val s = s(); val on = s < 128 && Pattern.on(p, part, s); val st = st(); val here = st?.playing == true && st.step == s; val ac = Pattern.on(p, if (Pattern.synth(part) || part == 15) 15 else 14, s)
            d.pad(x, y, w, h, if (on) (if (here) 1f else .8f) else 0f, c, false, here, down); val beat = if (Pattern.u(p, O.BEAT) >= 2) 3 else 4
            d.text("${i + 1}", x + w / 2, y + 12, if (i % beat == 0) 11.5f else 9.5f, if (on) C.BG else if (i % beat == 0) C.CREAM else C.DIM, 1)
            if (on && Pattern.synth(part)) { d.text(Params.note(Pattern.note(p, part, s)), x + w / 2, y + h / 2 + 3, 12.5f, C.BG, 1, max = w - 4); val g = Pattern.gateSteps(Pattern.gate(p, part, s)); d.rect(x + 5, y + h - 19, (w - 10) * min(1f, g), 3.4f, if (g > 1.01f) C.RED else C.BG, 1.5f) }
            if (ac && part < 14) d.dot(x + w / 2, y + h - 8, 2.4f, if (on) C.WHITE else C.DIM) }
        override fun press(px: Float, py: Float) { moved = 0f; if (keyboard) { if (part < 9 || part >= 14) { if (i < 9) { link.on(i, 60, 105); note = 60 } } else { note = key(i); lastNote[part] = note; link.on(part, note, 105) } } else was = s() < 128 && Pattern.on(p, part, s()) }
        override fun drag(px: Float, py: Float, dx: Float, dy: Float) { if (keyboard || !Pattern.synth(part) || i >= Pattern.u(p, O.LAST)) return; moved -= dy; val n = (moved / 9).toInt(); if (n != 0) { moved -= n * 9; synchronized(link) { if (!Pattern.on(p, part, s())) Pattern.set(p, part, s(), true, lastNote[part]); val v = (Pattern.note(p, part, s()) + n).coerceIn(1, 127); p[O.NOTE + (part - 9) * 128 + s()] = v.toByte(); lastNote[part] = v }; say("STEP ${s() + 1}   " + Params.note(lastNote[part])) } }
        override fun up(px: Float, py: Float, tap: Boolean) { if (keyboard) { if (note >= 0) link.off(if (part < 9 || part >= 14) i else part, note); note = -1; return }; if (tap && i < Pattern.u(p, O.LAST) && s() < 128) synchronized(link) { Pattern.set(p, part, s(), !was, lastNote[part]) } }
        override fun hold(): Boolean { if (keyboard || i >= Pattern.u(p, O.LAST)) return false; val a = if (Pattern.synth(part) || part == 15) 15 else 14; val v = !Pattern.on(p, a, s()); synchronized(link) { Pattern.set(p, a, s(), v) }; say("STEP ${s() + 1} ACCENT " + (if (v) "ON" else "OFF")); return true } }
    private fun key(i: Int) = (9 + 12 * oct + i).coerceIn(1, 127)
    inner class Ribbon(x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) {
        override fun draw() { d.section(x, y, w, h, "RIBBON"); d.grad(x + 7, y + 20, w - 14, h - 27, 0xFF1A1D24.toInt(), 0xFF0E1014.toInt(), 4f); if (rib > 0) { val yy = y + h - 9 - (h - 31) * rib / 127f; d.glow(x + w / 2, yy, 34f, col, .7f); d.rect(x + 9, yy - 2, w - 18, 4f, col, 2f) }; for (i in 1..5) d.rect(x + w / 2 - 6, y + 20 + (h - 27) * i / 6, 12f, .8f, C.EDGE) }
        private fun go(py: Float) { rib = (127 * (1 - (py - y - 20) / (h - 29))).toInt().coerceIn(1, 127); if (part < 14) link.arp(part, rib, sl); invalidate() }
        override fun press(px: Float, py: Float) = go(py); override fun drag(px: Float, py: Float, dx: Float, dy: Float) = go(py); override fun up(px: Float, py: Float, tap: Boolean) { rib = 0; if (part < 14) link.arp(part, 0, sl) } }
    inner class Slider(x: Float, y: Float, w: Float, h: Float) : Wg(x, y, w, h) {
        override fun draw() { d.section(x, y, w, h, "ARP"); d.rect(x + w / 2 - 2, y + 24, 4f, h - 34, C.WELL, 2f); for (i in 0..8) d.rect(x + 7, y + 26 + (h - 38) * i / 8, if (i == 4) w - 14 else 6f, .8f, C.EDGE); val yy = y + 26 + (h - 38) * (.5f - sl / 126f); d.rect(x + 7, yy - 6, w - 14, 14f, 0x80000000.toInt(), 3f); d.grad(x + 7, yy - 7.5f, w - 14, 14f, 0xFFF7EEDC.toInt(), 0xFFA79A82.toInt(), 3f); d.rect(x + 9, yy - 1.2f, w - 18, 1.8f, col) }
        private fun go(py: Float) { sl = (126 * (.5f - (py - y - 26) / (h - 38))).toInt().coerceIn(-63, 63); if (rib > 0 && part < 14) link.arp(part, rib, sl); invalidate() }
        private var last = 0L; override fun press(px: Float, py: Float) { val n = t(); if (n - last < 300) { sl = 0; host.buzz() } else go(py); last = n }; override fun drag(px: Float, py: Float, dx: Float, dy: Float) = go(py) }

    // ------------------------------------------------------------- the other pages, above the keys
    private val py0 = 36f; private val ph = 210f
    private fun patterns() { val s = st(); val f = s?.fact ?: 32; val n = 32; val cols = 8; val cw = (W - 12 - 92) / cols; val ch = ph / 4.6f
        val B = listOf("A 1-32", "B 1-32", "B 33-64", "PHONE"); for (i in B.indices) wd += Btn(6f, py0 + i * 28, 84f, 25f, B[i], { bank == i }) { bank = i; build() }
        wd += Btn(6f, py0 + 114, 84f, 22f, { "SAVE" }, { s?.dirty == true }) { saveAsk() }; wd += Btn(6f, py0 + 139, 84f, 22f, "RENAME") { host.rename() }; wd += Btn(6f, py0 + 164, 41f, 22f, "IN", size = 8.6f) { host.importFile() }; wd += Btn(49f, py0 + 164, 41f, 22f, "OUT", size = 8.6f) { host.exportFile() }
        if (bank < 3) for (i in 0 until n) { val k = if (bank == 0) i else f + i + 32 * (bank - 1); if (bank == 0 && i >= f) continue
            wd += object : Wg(98 + i % cols * cw, py0 + i / cols * (ch + 5), cw - 4, ch) { override fun draw() { val on = st()?.pat == k; val w8 = st()?.want == k; val us = link.used[k] || bank == 0; d.pad(x, y, w, h, if (on) .8f else 0f, C.COPPER, w8, false, down, !us); d.text(pname(k), x + 7, y + 12, 9f, if (on) C.BG else C.COPPER); d.text(link.names[k]?.takeIf { us } ?: if (bank == 0) "" else "EMPTY", x + w / 2, y + h / 2 + 8, 13f, if (on) C.BG else if (us) C.CREAM else C.EDGE, 1, max = w - 8) }
                override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { link.select(k); if (st()?.playing == true) say("${pname(k)} AT THE PATTERN'S END") } } } }
        else { val l = host.kept(); wd += Btn(98f, py0, 150f, 25f, "KEEP THIS ONE HERE") { host.keep(); build() }; if (l.isEmpty()) wd += note(98f, py0 + 45, "PATTERNS KEPT ON THE PHONE, AS MANY AS YOU LIKE. HOLD ONE TO DELETE IT.")
            l.take(48).forEachIndexed { i, a -> wd += Btn(98 + i % cols * cw, py0 + 31 + i / cols * 30f, cw - 4, 26f, { a }, long = { host.forget(a); build(); say("DELETED $a") }) { host.fetch(a) } } } }
    private fun note(x: Float, y: Float, s: String) = object : Wg(x, y, 10f, 10f) { override fun has(px: Float, py: Float) = false; override fun draw() { d.text(s, x, y, 10.5f, C.TEXT, max = W - x - 12) } }
    private fun setup() { val L = listOf<() -> Prm>({ Params.beat }, { Params.last(p) }, { Params.len }, { Params.swing }, { Params.roll }, { Params.scale }, { Params.centre }, { Params.lpf }); val cw = (W - 12) / 8f
        wd += Box(6f, py0, W - 12, 92f, "PATTERN"); for ((i, q) in L.withIndex()) if (q().opts != null) wd += Win(10 + i * cw, py0 + 36, cw - 8, 38f, q().name, q = q) else wd += Knob(8 + i * cw, py0 + 20, cw - 6, 68f, q = q)
        val y = py0 + 98; val w = W - 12; wd += Box(6f, y, w, 112f, "PARTS: SWING, ACCENT, TUNE, WAVE"); val kw = (w - 78) / 14
        for ((r, a) in listOf(Q.SWING to "SWING", Q.ACC to "ACCENT").withIndex()) { wd += note(14f, y + 34 + r * 25, a.second); for (i in 0 until 14) wd += Btn(78 + i * kw, y + 23 + r * 25, kw - 4, 22f, { Names.PARTS[i] }, { Pattern.u(p, Pattern.q(i, a.first)) != 0 }, 9f, { if (i < 9) C.COPPER else C.TEAL }) { val q = Params.q(p, i, a.first); set(q, 1 - q.get(p)) } }
        wd += Win(78f, y + 74, 150f, 34f, "WAVE OF THIS PART", { col }) { Params.q(p, part.coerceAtMost(13), Q.WAVE) }; wd += Only({ Pattern.synth(part) }, Win(236f, y + 74, 130f, 34f, "TUNE", { C.TEAL }, q(Q.TUNE)))
        wd += Btn(380f, y + 84, 52f, 24f, "− SEMI") { trans(-1) }; wd += Btn(436f, y + 84, 52f, 24f, "+ SEMI") { trans(1) }; wd += Btn(492f, y + 84, 52f, 24f, "− OCT") { trans(-12) }; wd += Btn(548f, y + 84, 52f, 24f, "+ OCT") { trans(12) }; wd += note(380f, y + 79, "TRANSPOSE ALL SYNTHS") }
    private fun trans(n: Int) { synchronized(link) { for (i in 0 until 5 * 128) { val v = Pattern.u(p, O.NOTE + i); if (v != 0) p[O.NOTE + i] = (v + n).coerceIn(1, 127).toByte() } }; say("TRANSPOSED " + Prm.sgn(n)) }
    inner class Box(x: Float, y: Float, w: Float, h: Float, val a: String) : Wg(x, y, w, h) { override fun has(px: Float, py: Float) = false; override fun draw() = d.section(x, y, w, h, a) }

    /** a synth part's notes over time, or all nine drums; the whole pattern wide */
    private fun notes() { wd += object : Wg(6f, py0, W - 12, ph) { private var base = 36; private var s0 = -1; private var mode = 0; private var add = true; private var n0 = 0; private var acc = 0f
        private fun rows() = if (Pattern.synth(part)) 25 else 11; private val lx = x + 46
        init { center() }
        private fun center() { if (Pattern.synth(part)) { val v = (0 until Pattern.steps(p)).map { Pattern.note(p, part, it) }.filter { it > 0 }; if (v.isNotEmpty()) base = ((v.min() + v.max()) / 2 - 12).coerceIn(0, 102) } }
        private fun cw() = (x + w - 4 - lx) / Pattern.steps(p); private fun rh() = (h - 6) / rows(); private fun row(py: Float) = ((py - y - 3) / rh()).toInt().coerceIn(0, rows() - 1); private fun st(px: Float) = ((px - lx) / cw()).toInt().coerceIn(0, Pattern.steps(p) - 1)
        override fun draw() { val syn = Pattern.synth(part); val n = Pattern.steps(p); val cw = cw(); val rh = rh(); val last = Pattern.u(p, O.LAST); d.rect(x, y, w, h, C.WELL, 5f); val beat = if (Pattern.u(p, O.BEAT) >= 2) 3 else 4
            for (r in 0 until rows()) { val yy = y + 3 + r * rh; if (syn) { val k = base + 24 - r; val b = k % 12 in intArrayOf(1, 3, 6, 8, 10); d.rect(lx, yy, w - 50, rh - .6f, if (b) 0xFF14171D.toInt() else 0xFF1E222B.toInt()); d.rect(x + 3, yy, 40f, rh - .6f, if (b) 0xFF2A2E38.toInt() else 0xFFDCD0B8.toInt(), 1f); if (k % 12 == 0) d.text(Params.note(k), x + 40, yy + rh / 2, 7.6f, C.BG, 2) }
                else { val a = if (r < 9) r else if (r == 9) 14 else 15; val c = a == part; d.rect(lx, yy, w - 50, rh - .8f, if (c) 0xFF2C303A.toInt() else 0xFF1A1D24.toInt()); d.text(if (a == 14) "D.ACC" else if (a == 15) "S.ACC" else Names.PARTS[a], x + 40, yy + rh / 2, 9.4f, if (c) C.COPPER else C.TEXT, 2) } }
            for (s in 0..n) if (s % beat == 0 || s % last == 0) d.rect(lx + s * cw, y + 2, if (s % last == 0) 1.4f else .6f, h - 4, if (s % last == 0) C.DIM else C.EDGE)
            val cur = st()?.takeIf { it.playing }?.step ?: -1; if (cur >= 0) d.rect(lx + cur * cw, y + 2, cw, h - 4, 0x30FFFFFF)
            if (syn) { for (s in 0 until n) { val k = Pattern.note(p, part, s); if (k == 0) continue; val r = base + 24 - k; if (r !in 0..24) { d.dot(lx + (s + .5f) * cw, if (r < 0) y + 4 else y + h - 4, 2f, C.TEAL); continue }; val g = Pattern.gateSteps(Pattern.gate(p, part, s)); val ww = min(g * cw, (n - s) * cw); d.rect(lx + s * cw + .8f, y + 3 + r * rh + .5f, max(3f, ww - 1.2f), rh - 1.4f, if (s == cur) C.WHITE else C.TEAL, 1.6f); if (ww > 24) d.text(Params.note(k), lx + s * cw + 4, y + 3 + r * rh + rh / 2, 7.4f, C.BG) } }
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
        wd += object : Wg(6f, py0, lw, ph) { private var off = 0f; private val rh = 20f
            override fun draw() { d.section(x, y, w, h, "MOTION  ${Pattern.motions(p)} OF 24"); d.c.save(); d.c.clipRect(x + 2, y + 18, x + w - 2, y + h - 3); lanes.forEachIndexed { i, (a, k) -> val yy = y + 20 + i * rh - off; if (yy > y - rh && yy < y + h) { val on = Pattern.motion(p, a, k) >= 0; val c = if (a >= 16) C.COPPER else col; if (i == lane) d.rect(x + 4, yy, w - 8, rh - 2, d.alpha(c, .28f), 3f); d.led(x + 12, yy + rh / 2 - 1, on, c); d.text((if (a >= 16) "FX${a - 15} " else "") + Params.mot(p, a, k).name, x + 20, yy + rh / 2 - 1, 9.8f, if (i == lane) C.WHITE else if (on) C.CREAM else C.DIM, max = w - 28) } }; d.c.restore() }
            private var m = 0f; override fun press(px: Float, py: Float) { m = 0f }; override fun drag(px: Float, py: Float, dx: Float, dy: Float) { m += abs(dy); off = (off - dy).coerceIn(0f, max(0f, lanes.size * rh - h + 24)) }
            override fun up(px: Float, py: Float, tap: Boolean) { if (tap && py > y + 18) { val i = ((py - y - 20 + off) / rh).toInt(); if (i in lanes.indices) lane = i } } }
        wd += object : Wg(6 + lw + 6, py0, W - lw - 18, ph - 26) { private var ls = -1; private var lv = 0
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
        val y = py0 + ph - 22; val x = 6 + lw + 6; wd += Btn(x, y, 96f, 21f, { "PLAY: " + (if (lanes[lane].first >= 16) (if (Params.fx(p, lanes[lane].first - 16, 3).get(p) != 0) "ON" else "OFF") else Params.MOT[q(Q.MOT)().get(p).coerceIn(0, 2)]) }, size = 8.8f) { val a = lanes[lane].first; if (a >= 16) { val r = Params.fx(p, a - 16, 3); set(r, 1 - r.get(p)) } else { val r = q(Q.MOT)(); set(r, (r.get(p) + 1) % 3) } }
        wd += Btn(x + 100, y, 70f, 21f, "ERASE", size = 8.8f) { val (a, k) = lanes[lane]; val i = Pattern.motion(p, a, k); if (i >= 0) synchronized(link) { p[O.MOTP + i] = -1 } }
        for ((j, s) in listOf("RISE", "FALL", "ARCH", "WAVE", "RANDOM").withIndex()) wd += Btn(x + 178 + j * 62, y, 58f, 21f, s, size = 8.6f) { val (a, k) = lanes[lane]; val q = Params.mot(p, a, k); val n = Pattern.steps(p); synchronized(link) { var i = Pattern.motion(p, a, k); if (i < 0) i = Pattern.addMotion(p, a, k, q.get(p)); if (i < 0) say("ALL 24 MOTIONS ARE USED") else for (z in 0 until n) { val t = z / max(1f, n - 1f); val v = when (j) { 0 -> t; 1 -> 1 - t; 2 -> sin(PI.toFloat() * t); 3 -> .5f - .5f * cos(4 * PI.toFloat() * z / n); else -> Math.random().toFloat() }; p[O.MOT + i * 128 + z] = (q.lo + v * (q.hi - q.lo)).roundToInt().toByte() } } } }

    private fun songs() { if (link.songs[song] == null && link.connected) link.askSong(song); val s = { link.songs[song] ?: IntArray(0) }; val put = { a: IntArray -> link.putSong(song, a); build() }
        for (i in 0 until 16) wd += Btn(6f + i % 2 * 44, py0 + i / 2 * 26f, 41f, 23f, "${i + 1}", { song == i }) { song = i; if (link.songs[i] == null) link.askSong(i); build() }
        val sx = 100f; wd += Btn(sx, py0, 110f, 24f, { if (st()?.song == song + 1) "SONG IS ON" else "PLAY AS A SONG" }, { st()?.song == song + 1 }) { if (st()?.song == song + 1) link.song(0) else if (s().isEmpty()) say("ADD A PATTERN FIRST") else { link.song(song + 1); link.play(1) } }
        wd += Btn(sx + 115, py0, 120f, 24f, { "ADD " + pname(st()?.pat ?: 0) }) { val a = s(); if (a.size < 128 && st() != null) put(a + intArrayOf(st()!!.pat + 1, 64)) }; wd += Btn(sx + 240, py0, 100f, 24f, "REMOVE LAST") { val a = s(); if (a.isNotEmpty()) put(a.copyOf(a.size - 2)) }; wd += note(sx + 352, py0 + 12, "TAP A PLACE: ITS TRANSPOSE UP. HOLD: TAKE IT OUT.")
        val cols = 12; val cw = (W - sx - 6) / cols
        for (i in 0 until 64) { val r = i / cols; if (py0 + 30 + r * 30 > py0 + ph) break; wd += object : Wg(sx + i % cols * cw, py0 + 30 + r * 30f, cw - 3, 27f) { override fun has(px: Float, py: Float) = 2 * i < s().size && super.has(px, py)
            override fun draw() { val a = s(); if (2 * i + 1 >= a.size) { d.frame(x + 1, y + 1, w - 2, h - 2, C.EDGE, .8f, 4f); return }; val on = st()?.let { it.song == song + 1 && it.songPos == i } == true; d.pad(x, y, w, h, if (on) .8f else 0f, C.COPPER, false, on, down); val tr = a[2 * i + 1] - 64; d.text(pname(a[2 * i] - 1), x + w / 2, y + h / 2 - (if (tr != 0) 5 else 0), 11f, if (on) C.BG else C.CREAM, 1); if (tr != 0) d.text(Prm.sgn(tr), x + w / 2, y + h / 2 + 7, 8.6f, if (on) C.BG else C.TEAL, 1) }
            override fun up(px: Float, py: Float, tap: Boolean) { if (tap) { val a = s().copyOf(); var v = a[2 * i + 1] - 64 + 1; if (v > 12) v = -12; a[2 * i + 1] = v + 64; put(a) } }
            override fun hold(): Boolean { val a = s().toMutableList(); a.removeAt(2 * i); a.removeAt(2 * i); put(a.toIntArray()); return true } } } }

    private fun sound() { val lw = 330f; wd += Box(6f, py0, lw, ph, "THE FM-1'S SOUND ON THIS PHONE")
        wd += Btn(16f, py0 + 28, lw - 20, 34f, { if (monitoring) "HEARD THROUGH THE PHONE" else "HEAR IT THROUGH THE PHONE" }, { monitoring }, 11.5f, dim = { !usbIn }) { host.monitor(!monitoring) }
        wd += Btn(16f, py0 + 68, lw - 20, 34f, { if (recording) "RECORDING  %d:%02d".format(recSecs / 60, recSecs % 60) else "RECORD TO A WAV FILE" }, { recording }, 11.5f, { C.RED }, { !usbIn }) { host.record(!recording) }
        wd += object : Wg(16f, py0 + 110, lw - 20, 62f) { override fun has(px: Float, py: Float) = false; override fun draw() { d.rect(x, y, w, h, C.WELL, 4f); d.path.rewind(); for (i in 0 until 128) { val xx = x + 3 + i * (w - 6) / 127; val yy = y + h / 2 - (scope[2 * i] + scope[2 * i + 1]) * .5f * h * .46f; if (i == 0) d.path.moveTo(xx, yy) else d.path.lineTo(xx, yy) }; d.stroke(C.HOT, 1.4f) } }
        wd += object : Wg(16f, py0 + 176, 10f, 10f) { override fun has(px: Float, py: Float) = false; override fun draw() { d.text(if (soundNote.isNotEmpty()) soundNote else if (usbIn) "THE FM-1'S SOUND IS ON THE CABLE" else "NO SOUND ON THE CABLE YET", x, y + 10, 9.6f, C.TEXT, max = lw - 20) } }
        val x = 6 + lw + 6; val s = st(); wd += Box(x, py0, W - x - 6, ph, "THE FM-1"); wd += object : Wg(x, py0, 10f, 10f) { override fun has(px: Float, py: Float) = false; override fun draw() { val s = st(); val l = if (s == null) listOf("Not connected.", "Plug it in by USB with TRIODE on it.") else listOf("Connected, working at ${s.cpu} %", if (s.quiet) "Its own speaker rests while the phone listens" else "Playing from its own output", "Clock: " + (if (s.ext) "from outside" else "its own"), "Both hold the same pattern: " + (if (s.synced) "yes" else "sending"))
            l.forEachIndexed { i, a -> d.text(a, x + 14, y + 34 + i * 20, 12f, C.CREAM, b = false, max = W - x - 34) } } }
        wd += Btn(x + 12, py0 + ph - 36, 180f, 26f, "INSTALL PAGE FOR THE FM-1") { host.install() } }

    // ------------------------------------------------------------- drawing and fingers
    override fun onDraw(cv: Canvas) { d.c = cv; cv.drawColor(C.BG); cv.save(); cv.scale(u, u); val s = st()
        if (s != null) { if (s.part != part && t() - partAt > 400) { part = s.part; if (page == Page.NOTES) build() }; mute = s.mute; solo = s.solo; if (t() - tubeAt > 700) tube = s.tube; val n = Integer.bitCount(s.sounding); hit = max(hit * .86f, if (s.playing) min(1f, n / 5f) else 0f)
            if (follow && s.playing && !keyboard) bar = (s.step / max(1, Pattern.u(p, O.LAST))).coerceAtMost(7) } else hit *= .9f
        if (bar >= Pattern.u(p, O.LEN)) bar = max(0, Pattern.u(p, O.LEN) - 1)
        for (i in wd.indices) wd.getOrNull(i)?.draw(); popup?.draw(); cv.restore(); if (hit > .02f || t() - msgAt < 2000 || t() - shownAt < 2000) postInvalidateDelayed(33) }
    private var partAt = 0L
    private class F(val w: Wg?, var x: Float, var y: Float, val t: Long) { var moved = 0f; var held = false }
    private val fs = HashMap<Int, F>()
    private val holder = object : Runnable { override fun run() { val n = t(); for (f in fs.values) if (!f.held && f.moved < 9 && f.w != null && n - f.t > 480) { f.held = true; if (f.w.hold()) { host.buzz(); f.moved = 999f } }; invalidate(); if (fs.values.any { !it.held }) postDelayed(this, 60) } }
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean { val i = e.actionIndex; val id = e.getPointerId(i)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> { val x = e.getX(i) / u; val y = e.getY(i) / u; val w = if (popup != null) null else wd.lastOrNull { it.has(x, y) }; fs[id] = F(w, x, y, t()); if (w != null) { w.down = true; if (w is Part) partAt = t(); w.press(x, y); removeCallbacks(holder); postDelayed(holder, 60) } }
            MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) { val f = fs[e.getPointerId(k)] ?: continue; val x = e.getX(k) / u; val y = e.getY(k) / u; val dx = x - f.x; val dy = y - f.y; if (dx == 0f && dy == 0f) continue; f.moved += abs(dx) + abs(dy); f.x = x; f.y = y; if (f.w == null) popup?.drag(dy) else f.w.drag(x, y, dx, dy) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> { val f = fs.remove(id); if (f != null) { val tap = f.moved < 9; if (f.w != null) { f.w.down = false; f.w.up(f.x, f.y, tap) } else if (tap) popup?.tap(f.x, f.y) } }
            MotionEvent.ACTION_CANCEL -> { for (f in fs.values) { f.w?.down = false; f.w?.up(f.x, f.y, false) }; fs.clear() } }
        invalidate(); return true }
    fun back(): Boolean { if (popup != null) { popup = null; invalidate(); return true }; if (page != Page.PANEL) { page = Page.PANEL; return true }; return false }
    /** for the tests: a widget's middle, by what it says */
    fun find(name: String): Pair<Float, Float>? = wd.filterIsInstance<Btn>().firstOrNull { it.name() == name }?.let { (it.x + it.w / 2) * u to (it.y + it.h / 2) * u }
    fun stepAt(i: Int) = wd.filterIsInstance<Step>()[i].let { (it.x + it.w / 2) * u to (it.y + it.h / 2) * u }; fun partKey(n: Int) = wd.filterIsInstance<Part>().first { it.n == n }.let { (it.x + it.w / 2) * u to (it.y + it.h / 2) * u }
    companion object { val PORD = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 14, 9, 10, 11, 12, 13, 15); val BLK = setOf(1, 4, 6, 9, 11, 13) }
}
