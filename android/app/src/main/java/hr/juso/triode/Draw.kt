// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

import android.graphics.*

/** The look: a graphite panel, copper lines, cream knobs, two tubes. Everything in units of 1/400 of the screen's height. */
object C {
    const val BG = 0xFF101218.toInt(); const val PANEL = 0xFF23272F.toInt(); const val PANEL2 = 0xFF191C23.toInt(); const val EDGE = 0xFF3B414E.toInt(); const val WELL = 0xFF0B0C10.toInt()
    const val COPPER = 0xFFE09454.toInt(); const val COPPER2 = 0xFF8A5632.toInt(); const val CREAM = 0xFFF4E8D2.toInt(); const val TEXT = 0xFFB9BECB.toInt(); const val DIM = 0xFF737988.toInt(); const val WHITE = 0xFFFFFCF4.toInt()
    const val TEAL = 0xFF56CEC4.toInt(); const val RED = 0xFFFF4A3C.toInt(); const val HOT = 0xFFFF9636.toInt(); const val OFF = 0xFF3A3F4B.toInt()
}
class Draw {
    val p = Paint(Paint.ANTI_ALIAS_FLAG); private val tp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG); private val r = RectF(); val path = Path()
    private val bold = Typeface.create("sans-serif-condensed", Typeface.BOLD); private val plain = Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    lateinit var c: Canvas
    private fun ch(a: Int, b: Int, t: Float, s: Int): Int { val x = (a ushr s) and 255; val y = (b ushr s) and 255; return (x + (y - x) * t).toInt() shl s }
    fun mix(a: Int, b: Int, t: Float) = ch(a, b, t, 24) or ch(a, b, t, 16) or ch(a, b, t, 8) or ch(a, b, t, 0)
    fun alpha(col: Int, a: Float) = col and 0xFFFFFF or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
    fun rect(x: Float, y: Float, w: Float, h: Float, col: Int, round: Float = 0f) { p.style = Paint.Style.FILL; p.shader = null; p.color = col; if (round > 0) { r.set(x, y, x + w, y + h); c.drawRoundRect(r, round, round, p) } else c.drawRect(x, y, x + w, y + h, p) }
    fun grad(x: Float, y: Float, w: Float, h: Float, a: Int, b: Int, round: Float = 0f) { p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(0f, y, 0f, y + h, a, b, Shader.TileMode.CLAMP); r.set(x, y, x + w, y + h); c.drawRoundRect(r, round, round, p); p.shader = null }
    fun frame(x: Float, y: Float, w: Float, h: Float, col: Int, t: Float, round: Float = 0f) { p.style = Paint.Style.STROKE; p.strokeWidth = t; p.shader = null; p.color = col; r.set(x, y, x + w, y + h); c.drawRoundRect(r, round, round, p) }
    fun line(x: Float, y: Float, x2: Float, y2: Float, col: Int, t: Float) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = t; p.shader = null; p.color = col; c.drawLine(x, y, x2, y2, p) }
    fun dot(x: Float, y: Float, rad: Float, col: Int) { p.style = Paint.Style.FILL; p.shader = null; p.color = col; c.drawCircle(x, y, rad, p) }
    fun stroke(col: Int, t: Float) { p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = t; p.shader = null; p.color = col; c.drawPath(path, p) }
    fun glow(x: Float, y: Float, rad: Float, col: Int, a: Float) { if (a <= 0f) return; p.style = Paint.Style.FILL; p.color = -1; p.shader = RadialGradient(x, y, rad, intArrayOf(alpha(col, a), alpha(col, a * .35f), alpha(col, 0f)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); c.drawCircle(x, y, rad, p); p.shader = null }
    fun width(s: String, size: Float, b: Boolean = true, sp: Float = 0.02f): Float { tp.textSize = size; tp.typeface = if (b) bold else plain; tp.textScaleX = 1f; tp.letterSpacing = sp; return tp.measureText(s) }
    /** al: 0 left, 1 middle, 2 right; y the text's middle; squeezed to fit max */
    fun text(s: String, x: Float, y: Float, size: Float, col: Int, al: Int = 0, b: Boolean = true, max: Float = 0f, sp: Float = 0.02f): Float {
        var w = width(s, size, b, sp); tp.color = col; if (max > 0 && w > max) { tp.textScaleX = max / w; w = max }
        val x0 = if (al == 0) x else if (al == 1) x - w / 2 else x - w; c.drawText(s, x0, y + size * 0.355f, tp); return x0 + w }
    fun section(x: Float, y: Float, w: Float, h: Float, name: String, col: Int = C.COPPER) { grad(x, y, w, h, C.PANEL, C.PANEL2, 5f); frame(x + .5f, y + .5f, w - 1, h - 1, C.EDGE, 1f, 5f); rect(x + 8, y + 15.5f, w - 16, 1f, alpha(col, .7f)); text(name, x + w / 2, y + 8.6f, 9.6f, col, 1, max = w - 12, sp = .14f) }
    fun led(x: Float, y: Float, on: Boolean, col: Int = C.HOT, rad: Float = 2.4f) { if (on) glow(x, y, rad * 3.2f, col, .55f); dot(x, y, rad, if (on) col else C.OFF); if (on) dot(x - rad * .25f, y - rad * .3f, rad * .4f, C.WHITE) }
    fun button(x: Float, y: Float, w: Float, h: Float, name: String, on: Boolean, down: Boolean = false, size: Float = 9.6f, col: Int = C.COPPER, dim: Boolean = false) {
        rect(x, y + 1.6f, w, h, 0x80000000.toInt(), 4f); grad(x, y, w, h, if (on) mix(col, C.WHITE, .12f) else if (down) 0xFF2A2F3A.toInt() else 0xFF4A505E.toInt(), if (on) mix(col, C.BG, .18f) else if (down) 0xFF3A404C.toInt() else 0xFF2D323D.toInt(), 4f)
        text(name, x + w / 2, y + h / 2, size, if (on) 0xFF1A130C.toInt() else if (dim) C.DIM else C.CREAM, 1, max = w - 5, sp = .04f) }
    fun knob(cx: Float, cy: Float, rad: Float, v: Float, org: Float, mid: Boolean, down: Boolean, col: Int = C.COPPER, live: Float = -1f, badge: Int = 0) {
        val ro = rad * 1.38f; val t = rad * .17f; val s = if (live >= 0) live else v
        p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = t; p.shader = null; r.set(cx - ro, cy - ro, cx + ro, cy + ro); p.color = C.EDGE; c.drawArc(r, 135f, 270f, false, p)
        val a = if (mid) minOf(s, .5f) else 0f; val b = if (mid) maxOf(s, .5f) else s
        if (b - a > .004f || mid) { if (down) { p.color = alpha(col, .3f); p.strokeWidth = t * 2.6f; c.drawArc(r, 135f + 270 * a, maxOf(270 * (b - a), 1f), false, p); p.strokeWidth = t }; p.color = if (down) mix(col, C.WHITE, .35f) else col; c.drawArc(r, 135f + 270 * a, maxOf(270 * (b - a), 1f), false, p) }
        if (org >= 0) { val an = Math.toRadians(135.0 + 270 * org); val sn = Math.sin(an).toFloat(); val q = Math.cos(an).toFloat(); dot(cx + q * ro, cy + sn * ro, t * .42f, C.CREAM) }
        p.style = Paint.Style.FILL; p.color = -1; p.shader = RadialGradient(cx, cy + rad * .25f, rad * 1.2f, intArrayOf(0xB0000000.toInt(), 0x70000000, 0), floatArrayOf(0f, .78f, 1f), Shader.TileMode.CLAMP); c.drawCircle(cx, cy + rad * .25f, rad * 1.2f, p)
        p.shader = LinearGradient(cx, cy - rad, cx, cy + rad, 0xFFF7EEDC.toInt(), 0xFF9C907A.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, rad, p)
        p.shader = RadialGradient(cx - rad * .3f, cy - rad * .45f, rad * 1.5f, 0xFFFBF3E4.toInt(), 0xFFC9BCA3.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, rad * .84f, p); p.shader = null
        val an = Math.toRadians(135.0 + 270 * v); val sn = Math.sin(an).toFloat(); val q = Math.cos(an).toFloat(); line(cx + q * rad * .30f, cy + sn * rad * .30f, cx + q * rad * .80f, cy + sn * rad * .80f, 0xFF23262E.toInt(), rad * .17f)
        if (badge > 0) { dot(cx - ro, cy - ro + 3f, 5.4f, col); text("$badge", cx - ro, cy - ro + 3f, 8.6f, C.BG, 1) } }
    /** a pad: lit from inside in its colour when it is on */
    fun pad(x: Float, y: Float, w: Float, h: Float, lit: Float, col: Int, sel: Boolean, here: Boolean, down: Boolean, dark: Boolean = false) {
        rect(x, y + 2.2f, w, h, 0x90000000.toInt(), 5f)
        val a = if (dark) 0xFF20242C.toInt() else if (down) 0xFF3C424F.toInt() else 0xFF565D6C.toInt(); val b = if (dark) 0xFF15181E.toInt() else if (down) 0xFF4A505E.toInt() else 0xFF343A46.toInt()
        if (lit > 0) { glow(x + w / 2, y + h / 2, maxOf(w, h) * .8f, col, .35f * lit); grad(x, y, w, h, mix(a, mix(col, C.WHITE, .25f), .35f + .65f * lit), mix(b, col, .3f + .6f * lit), 5f) } else grad(x, y, w, h, a, b, 5f)
        if (here) frame(x + 1, y + 1, w - 2, h - 2, C.WHITE, 2.2f, 4.4f) else if (sel) frame(x - .4f, y - .4f, w + .8f, h + .8f, col, 1.8f, 5.4f) }
    /** a triode in its glass, w wide, 1.9 w high */
    fun tube(x: Float, y: Float, w: Float, heat: Float, hit: Float) { val h = w * 1.9f; val cx = x + w / 2
        glow(cx, y + h * .52f, w * (1.1f + .5f * hit), C.HOT, .16f + .5f * heat * .6f + .35f * hit)
        path.rewind(); r.set(x, y, x + w, y + w); path.arcTo(r, 180f, 180f, true); path.lineTo(x + w, y + h * .88f); path.lineTo(x + w * .9f, y + h * .93f); path.lineTo(x + w * .1f, y + h * .93f); path.lineTo(x, y + h * .88f); path.close()
        p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(x, 0f, x + w, 0f, intArrayOf(0x66C8D4E4, 0x14C8D4E4, 0x0AC8D4E4, 0x40C8D4E4), floatArrayOf(0f, .22f, .75f, 1f), Shader.TileMode.CLAMP); c.drawPath(path, p); p.shader = null
        rect(cx - w * .06f, y + h * .10f, w * .12f, h * .1f, 0x809AA2B4.toInt()); rect(x + w * .16f, y + h * .2f, w * .68f, h * .035f, 0xFF6E7484.toInt(), 1f)
        for (s in 0..1) { val px = x + w * (if (s == 0) .2f else .56f); grad(px, y + h * .25f, w * .24f, h * .52f, 0xFF7B8292.toInt(), 0xFF454B59.toInt(), 1.5f); for (i in 1..5) line(px + 1, y + h * (.25f + .087f * i), px + w * .24f - 1, y + h * (.25f + .087f * i), 0x60101218, .7f) }
        grad(cx - w * .05f, y + h * .24f, w * .1f, h * .56f, mix(C.HOT, 0xFFFFF0B8.toInt(), .3f + .6f * heat), mix(0xFFB03C10.toInt(), C.HOT, heat), 1.5f); glow(cx, y + h * .5f, w * .42f, 0xFFFFB050.toInt(), .35f + .45f * heat + .2f * hit)
        rect(x + w * .16f, y + h * .79f, w * .68f, h * .035f, 0xFF6E7484.toInt(), 1f); line(x + w * .16f, y + w * .42f, x + w * .16f, y + h * .74f, 0x70FFFFFF, w * .045f); p.style = Paint.Style.STROKE; p.strokeWidth = 1f; p.color = 0x80C8D4E4.toInt(); c.drawPath(path, p)
        grad(x + w * .02f, y + h * .91f, w * .96f, h * .1f, C.COPPER, C.COPPER2, 2f) }
}
