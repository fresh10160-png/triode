// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

import android.graphics.*
import kotlin.math.*

object C { // the big display's inks: bright here is dark on the glass, see Draw.k
    const val BG = 0xFF000000.toInt(); const val WELL = 0xFF101010.toInt(); const val EDGE = 0xFF484848.toInt(); const val DIM = 0xFF707070.toInt(); const val TEXT = 0xFFC8C8C8.toInt()
    const val COPPER = 0xFFC0C0C0.toInt(); const val TEAL = 0xFFC0C0C0.toInt(); const val CREAM = -1; const val WHITE = -1; const val HOT = -1; const val RED = -1
}
/** A body colour: metal, its light, its shade, the print on it. */
class Finish(val name: String, val base: Int, val hi: Int, val lo: Int, val print: Int)
val FINISHES = arrayOf(Finish("BLUE", 0xFF34568F.toInt(), 0xFF5479B4.toInt(), 0xFF1D3462.toInt(), 0xFFECEFF4.toInt()), Finish("ALUMINIUM", 0xFFB4B7BA.toInt(), 0xFFD6D8DA.toInt(), 0xFF8C9094.toInt(), 0xFF1B1D21.toInt()), Finish("BLACK", 0xFF2C2E31.toInt(), 0xFF43464A.toInt(), 0xFF17181A.toInt(), 0xFFE6E6E2.toInt()), Finish("RED", 0xFF8C2B2D.toInt(), 0xFFB14A48.toInt(), 0xFF561618.toInt(), 0xFFF3EDE6.toInt()))

/**
 * Two ways to draw. The face: one sheet of metal with print on it, knobs, rubber keys, lamps, all lit from the upper left.
 * The glass: whatever is on the large display, dark ink on a green-grey LCD. Units are 1/400 of the screen's height.
 */
class Draw(private val font: Typeface, private val fontB: Typeface, private val warm: Bitmap, private val hot: Bitmap) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val tp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG); private val r = RectF(); val path = Path()
    lateinit var c: Canvas; var lcd = false; var fin = FINISHES[0]
    fun mix(a: Int, b: Int, t: Float): Int { fun ch(s: Int): Int { val x = (a ushr s) and 255; val y = (b ushr s) and 255; return (x + (y - x) * t).toInt() shl s }; return ch(24) or ch(16) or ch(8) or ch(0) }
    fun alpha(col: Int, a: Float) = (col and 0xFFFFFF) or ((a.coerceIn(0f, 1f) * 255).toInt() shl 24)
    /** on the glass every colour is an amount of ink */
    private fun k(col: Int): Int { if (!lcd) return col; val l = ((col ushr 16 and 255) * .3f + (col ushr 8 and 255) * .59f + (col and 255) * .11f) / 255; return (mix(GLASS, INK, ((l - .04f) * 1.4f).coerceIn(0f, 1f)) and 0xFFFFFF) or (col and 0xFF000000.toInt()) }
    fun rect(x: Float, y: Float, w: Float, h: Float, col: Int, round: Float = 0f) { p.style = Paint.Style.FILL; p.shader = null; p.color = k(col); if (round > 0 && !lcd) { r.set(x, y, x + w, y + h); c.drawRoundRect(r, round, round, p) } else c.drawRect(x, y, x + w, y + h, p) }
    fun grad(x: Float, y: Float, w: Float, h: Float, a: Int, b: Int, round: Float = 0f) { if (lcd) { rect(x, y, w, h, mix(a, b, .5f)); return }; p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(0f, y, 0f, y + h, a, b, Shader.TileMode.CLAMP); r.set(x, y, x + w, y + h); c.drawRoundRect(r, round, round, p); p.shader = null }
    fun frame(x: Float, y: Float, w: Float, h: Float, col: Int, t: Float, round: Float = 0f) { p.style = Paint.Style.STROKE; p.strokeWidth = t; p.shader = null; p.color = k(col); r.set(x, y, x + w, y + h); val q = if (lcd) 0f else round; c.drawRoundRect(r, q, q, p) }
    fun line(x: Float, y: Float, x2: Float, y2: Float, col: Int, t: Float) { p.style = Paint.Style.STROKE; p.strokeCap = if (lcd) Paint.Cap.BUTT else Paint.Cap.ROUND; p.strokeWidth = t; p.shader = null; p.color = k(col); c.drawLine(x, y, x2, y2, p) }
    fun dot(x: Float, y: Float, rad: Float, col: Int) { p.style = Paint.Style.FILL; p.shader = null; p.color = k(col); c.drawCircle(x, y, rad, p) }
    fun stroke(col: Int, t: Float) { p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeCap = Paint.Cap.BUTT; p.strokeWidth = t; p.shader = null; p.color = k(col); c.drawPath(path, p) }
    fun width(s: String, size: Float, b: Boolean = true, sp: Float = 0.02f): Float { tp.textSize = size * 1.14f; tp.typeface = if (b) fontB else font; tp.textScaleX = 1f; tp.letterSpacing = sp; return tp.measureText(s) }
    /** al: 0 left, 1 middle, 2 right; y the text's middle; squeezed to fit max */
    fun text(s: String, x: Float, y: Float, size: Float, col: Int, al: Int = 0, b: Boolean = true, max: Float = 0f, sp: Float = 0.02f): Float {
        var w = width(s, size, b, sp); tp.color = k(col); if (max > 0 && w > max) { tp.textScaleX = max / w; w = max }
        val x0 = if (al == 0) x else if (al == 1) x - w / 2 else x - w; c.drawText(s, x0, y + size * .40f, tp); return x0 + w }

    // ------------------------------------------------------------- on the glass
    fun section(x: Float, y: Float, w: Float, h: Float, name: String, col: Int = -1) { frame(x + .5f, y + .5f, w - 1, h - 1, C.WHITE, 1f); rect(x, y, w, 14f, C.WHITE); text(name, x + 6, y + 7f, 9f, C.BG, max = w - 10, sp = .05f) }
    fun led(x: Float, y: Float, on: Boolean, col: Int = -1, rad: Float = 2.4f) { if (on) rect(x - 2.6f, y - 2.6f, 5.2f, 5.2f, -1) else frame(x - 2.2f, y - 2.2f, 4.4f, 4.4f, C.DIM, .8f) }
    fun button(x: Float, y: Float, w: Float, h: Float, name: String, on: Boolean, down: Boolean = false, size: Float = 9.6f, col: Int = -1, dim: Boolean = false) { val i = on != down; if (i) rect(x, y, w, h, -1) else frame(x + .5f, y + .5f, w - 1, h - 1, if (dim) C.EDGE else -1, 1f); text(name, x + w / 2, y + h / 2, size, if (i) C.BG else if (dim) C.DIM else -1, 1, max = w - 6) }
    fun pad(x: Float, y: Float, w: Float, h: Float, lit: Float, col: Int, sel: Boolean, here: Boolean, down: Boolean, dark: Boolean = false) { if (lit > .5f || down) rect(x, y, w, h, -1) else frame(x + .5f, y + .5f, w - 1, h - 1, if (dark) C.EDGE else -1, if (sel || here) 2f else .9f) }
    fun knob(cx: Float, cy: Float, rad: Float, v: Float, org: Float, mid: Boolean, down: Boolean, col: Int = -1, live: Float = -1f, badge: Int = 0) { dial(cx, cy, rad * 1.15f, v, mid) }
    private fun dial(cx: Float, cy: Float, ro: Float, v: Float, mid: Boolean) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT; p.shader = null; r.set(cx - ro, cy - ro, cx + ro, cy + ro); p.strokeWidth = 1f; p.color = k(C.DIM); c.drawArc(r, 135f, 270f, false, p); p.strokeWidth = ro * .24f; p.color = k(-1); val a = if (mid) min(v, .5f) else 0f; val b = if (mid) max(v, .5f) else v; c.drawArc(r, 135f + 270 * a, max(270 * (b - a), 2f), false, p); val an = Math.toRadians(135.0 + 270 * v); line(cx, cy, cx + cos(an).toFloat() * ro * .7f, cy + sin(an).toFloat() * ro * .7f, -1, ro * .13f) }
    /** the display itself, set into the metal */
    fun glass(x: Float, y: Float, w: Float, h: Float) { val s = lcd; lcd = false; well(x - 5, y - 5, w + 10, h + 10, 0xFF0D0E0F.toInt(), 3f); p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(x, y, x + w * .4f, y + h, intArrayOf(0xFFBBC79E.toInt(), GLASS, 0xFFCFD9B4.toInt()), null, Shader.TileMode.CLAMP); c.drawRect(x, y, x + w, y + h, p); p.shader = LinearGradient(0f, y, 0f, y + 7, 0x50000000, 0, Shader.TileMode.CLAMP); c.drawRect(x, y, x + w, y + 7, p); p.shader = LinearGradient(x, 0f, x + 5, 0f, 0x38000000, 0, Shader.TileMode.CLAMP); c.drawRect(x, y, x + 5, y + h, p); p.shader = null; lcd = s }
    /** letters of 5 x 8 points, px a point */
    fun dots(s: String, x: Float, y: Float, px: Float, ghost: Boolean = true) { p.style = Paint.Style.FILL; p.shader = null; val g = px * .88f
        for (i in s.indices) { val ch = (s[i].code - 32).let { if (it in 0..94) it else 31 }; for (cx in 0 until 5) { val bits = DOTS.substring(ch * 10 + cx * 2, ch * 10 + cx * 2 + 2).toInt(16); for (cy in 0 until 8) { val on = bits shr cy and 1 != 0; if (!on && !ghost) continue; p.color = if (on) INK else 0x0E1A2214; val xx = x + (i * 6 + cx) * px; val yy = y + cy * px; c.drawRect(xx, yy, xx + g, yy + g, p) } } } }

    // ------------------------------------------------------------- the metal
    private val grain: Bitmap by lazy { val n = 160; val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val px = IntArray(n * n); var s = 12345; for (i in px.indices) { s = s * 1664525 + 1013904223; val v = (s ushr 24) - 128; px[i] = if (v > 0) (v / 9 shl 24) or 0xFFFFFF else (-v / 7 shl 24) }; b.setPixels(px, 0, n, 0, 0, n, n); b }
    fun plate(W: Float, u: Float) { val H = 400f; p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(0f, 0f, W * .75f, H * 1.15f, intArrayOf(mix(fin.base, fin.hi, .75f), fin.base, mix(fin.base, fin.lo, .55f)), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, W, H, p)
        p.shader = BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also { m -> m.setLocalMatrix(Matrix().apply { setScale(1.4f / u, 1.4f / u) }) }; c.drawRect(0f, 0f, W, H, p); p.shader = null
        rect(0f, 0f, W, 1.3f, 0x70FFFFFF); rect(0f, 0f, 1.3f, H, 0x40FFFFFF); rect(0f, H - 1.8f, W, 1.8f, 0x70000000); rect(W - 1.5f, 0f, 1.5f, H, 0x50000000) }
    fun screw(x: Float, y: Float) { val s = 5.4f; dot(x + .8f, y + 1f, s + .6f, 0x60000000); p.style = Paint.Style.FILL; p.color = -1; p.shader = SweepGradient(x, y, intArrayOf(0xFF8F9396.toInt(), 0xFFDFE1E3.toInt(), 0xFF74787B.toInt(), 0xFFB9BCBF.toInt(), 0xFF8F9396.toInt()), null); c.drawCircle(x, y, s, p); p.shader = null; path.rewind(); for (i in 0..5) { val a = Math.toRadians(18.0 + 60 * i); val px = x + cos(a).toFloat() * 2.9f; val py = y + sin(a).toFloat() * 2.9f; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }; path.close(); p.style = Paint.Style.FILL; p.color = 0xFF17181A.toInt(); c.drawPath(path, p) }
    /** a hole or a recess: dark, its upper edge in shade, its lower edge catching light */
    fun well(x: Float, y: Float, w: Float, h: Float, col: Int, round: Float) { rect(x - .6f, y - .6f, w + 1.2f, h + 2f, 0x48FFFFFF, round + .6f); rect(x - 1f, y - 1f, w + 1.6f, h + 1.4f, 0x66000000, round + .6f); rect(x, y, w, h, col, round) }
    /** the sign of the HALFBOX series, a box with one half filled: s high, its right edge at x */
    fun series(x: Float, y: Float, s: Float) { rect(x - s, y - s / 2, s * .46f, s, fin.print); val t = s * .115f; frame(x - s * .42f + t / 2, y - s / 2 + t / 2, s * .42f - t, s - t, fin.print, t) }
    fun print(s: String, x: Float, y: Float, size: Float = 7.6f, al: Int = 1, b: Boolean = true, max: Float = 0f) = text(s, x, y, size, fin.print, al, b, max, .035f)
    /** print the other way round: metal letters in a printed bar */
    fun inverse(s: String, x: Float, y: Float, size: Float = 7.6f, w: Float = 0f) { val ww = if (w > 0) w else width(s, size, true, .035f) + 7; rect(x - ww / 2, y - size * .64f, ww, size * 1.28f, fin.print, .8f); text(s, x, y, size, mix(fin.base, fin.lo, .6f), 1, true, ww - 3, .035f) }
    fun rule(x: Float, y: Float, x2: Float, y2: Float) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT; p.strokeWidth = .9f; p.shader = null; p.color = fin.print; c.drawLine(x, y, x2, y2, p) }
    fun ticks(cx: Float, cy: Float, rad: Float, mid: Boolean) { for (i in 0..10) { val a = Math.toRadians(135.0 + 27 * i); val q = cos(a).toFloat(); val s = sin(a).toFloat(); val o = rad * (if (i % 5 == 0) 1.44f else 1.36f); p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.BUTT; p.strokeWidth = if (i % 5 == 0) 1.1f else .75f; p.shader = null; p.color = fin.print; c.drawLine(cx + q * rad * 1.2f, cy + s * rad * 1.2f, cx + q * o, cy + s * o, p) }
        if (mid) { path.rewind(); path.moveTo(cx, cy - rad * 1.3f); path.lineTo(cx - 2.2f, cy - rad * 1.3f - 3.4f); path.lineTo(cx + 2.2f, cy - rad * 1.3f - 3.4f); path.close(); p.style = Paint.Style.FILL; p.color = fin.print; c.drawPath(path, p) } }
    private fun shade(cx: Float, cy: Float, rad: Float, far: Float) { p.style = Paint.Style.FILL; p.color = -1; val x = cx + rad * .22f * far; val y = cy + rad * .34f * far; p.shader = RadialGradient(x, y, rad * 1.22f, intArrayOf(0x9A000000.toInt(), 0x80000000.toInt(), 0), floatArrayOf(0f, .72f, 1f), Shader.TileMode.CLAMP); c.drawCircle(x, y, rad * 1.22f, p); p.shader = null }
    private fun skirt(cx: Float, cy: Float, rad: Float, n: Int, turn: Float) { p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(cx - rad, cy - rad, cx + rad, cy + rad, 0xFF55585C.toInt(), 0xFF0C0D0E.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, rad, p); p.shader = null
        for (i in 0 until n) { val a = 2 * PI * i / n + turn; val q = cos(a).toFloat(); val s = sin(a).toFloat(); val l = .5f - .5f * (q * .6f + s * .8f); line(cx + q * rad * .84f, cy + s * rad * .84f, cx + q * rad * .97f, cy + s * rad * .97f, if (l > .5f) alpha(-1, (l - .5f) * .5f) else alpha(0, .55f), rad * .06f) } }
    /** a potentiometer's knob: ribbed black plastic, a flat top, a white line */
    fun pot(cx: Float, cy: Float, rad: Float, v: Float, big: Boolean = false, from: Double = 135.0, span: Double = 270.0) { val an = Math.toRadians(from + span * v); val q = cos(an).toFloat(); val s = sin(an).toFloat(); shade(cx, cy, rad, 1f); skirt(cx, cy, rad, if (big) 30 else 20, an.toFloat())
        p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(cx - rad * .6f, cy - rad * .7f, cx + rad * .5f, cy + rad * .7f, 0xFF4A4D51.toInt(), 0xFF222427.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, rad * .78f, p); p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = rad * .045f; p.color = 0x50FFFFFF; r.set(cx - rad * .77f, cy - rad * .77f, cx + rad * .77f, cy + rad * .77f); c.drawArc(r, 170f, 110f, false, p)
        line(cx + q * rad * .18f, cy + s * rad * .18f, cx + q * rad * .93f, cy + s * rad * .93f, 0xFFF4F4F0.toInt(), rad * .15f) }
    /** the value dial: turned aluminium with finger flutes, no end to it */
    fun wheel(cx: Float, cy: Float, rad: Float, turn: Float) { shade(cx, cy, rad, 1.1f); p.style = Paint.Style.FILL; p.color = -1; p.shader = LinearGradient(cx - rad, cy - rad, cx + rad, cy + rad, 0xFFF1F2F3.toInt(), 0xFF6E7276.toInt(), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, rad, p); p.shader = null
        for (i in 0 until 12) { val a = 2 * PI * i / 12 + turn; val x = cx + cos(a).toFloat() * rad * .86f; val y = cy + sin(a).toFloat() * rad * .86f; val l = (-(cos(a) * .6 + sin(a) * .8)).toFloat(); dot(x, y, rad * .135f, if (l > 0) 0xFF77797D.toInt() else 0xFFE4E6E8.toInt()); dot(x + rad * .02f, y + rad * .03f, rad * .115f, 0xFF9EA2A6.toInt()) }
        p.style = Paint.Style.FILL; p.color = -1; p.shader = SweepGradient(cx, cy, intArrayOf(0xFFB4B7BA.toInt(), 0xFF8D9195.toInt(), 0xFFD9DBDD.toInt(), 0xFFFAFAFA.toInt(), 0xFFB0B3B6.toInt(), 0xFF85898D.toInt(), 0xFFCFD1D3.toInt(), 0xFFF0F1F2.toInt(), 0xFFB4B7BA.toInt()), null); c.drawCircle(cx, cy, rad * .66f, p); p.shader = null; for (i in 1..4) { p.style = Paint.Style.STROKE; p.strokeWidth = .35f; p.color = 0x28000000; c.drawCircle(cx, cy, rad * .15f * i, p) }; p.strokeWidth = .7f; p.color = 0x60000000; c.drawCircle(cx, cy, rad * .66f, p) }
    fun lamp(x: Float, y: Float, on: Boolean, green: Boolean = false, rad: Float = 2.3f) { val a = if (green) 0xFF63F05E.toInt() else 0xFFFF4024.toInt(); dot(x, y, rad + .7f, 0xB0101010.toInt()); if (on) { p.style = Paint.Style.FILL; p.color = -1; p.shader = RadialGradient(x, y, rad * 2.8f, alpha(a, .5f), alpha(a, 0f), Shader.TileMode.CLAMP); c.drawCircle(x, y, rad * 2.8f, p); p.shader = null; dot(x, y, rad, a); dot(x - .5f, y - .6f, rad * .42f, 0xFFFFE3D8.toInt()) } else { dot(x, y, rad, if (green) 0xFF1F4A22.toInt() else 0xFF5A1712.toInt()); dot(x - .7f, y - .8f, rad * .35f, 0x60FFFFFF) } }
    /** a silicone key, milky, a lamp under it */
    fun rubber(x: Float, y: Float, w: Float, h: Float, lit: Float, down: Boolean, green: Boolean = false, round: Float = 3.4f, dark: Boolean = false) { well(x - 1.3f, y - 1.3f, w + 2.6f, h + 2.6f, 0xFF0B0B0C.toInt(), round + 1.2f); val o = if (down) .9f else 0f; val xx = x + o * .5f; val yy = y + o; val ww = w - o; val hh = h - o * 1.4f
        val a = if (dark) 0xFF55585B.toInt() else 0xFFDFE1DD.toInt(); val b = if (dark) 0xFF323437.toInt() else 0xFFA9ACAA.toInt(); val g = if (green) 0xFF4FD84A.toInt() else 0xFFFF4B2B.toInt()
        grad(xx, yy, ww, hh, mix(a, g, lit * .55f), mix(b, g, lit * .72f), round)
        if (lit > 0) { p.style = Paint.Style.FILL; p.color = -1; r.set(xx, yy, xx + ww, yy + hh); p.shader = RadialGradient(xx + ww / 2, yy + hh * .55f, max(ww, hh) * .62f, intArrayOf(alpha(if (green) 0xFFD8FFCF.toInt() else 0xFFFFC9A8.toInt(), lit * .95f), alpha(g, lit * .75f), alpha(g, 0f)), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP); c.drawRoundRect(r, round, round, p); p.shader = null }
        if (!down) { rect(xx + round * .7f, yy + .5f, ww - round * 1.4f, .9f, 0xA0FFFFFF.toInt()); rect(xx + round * .6f, yy + hh - 1.6f, ww - round * 1.2f, 1.3f, 0x38000000) } else rect(xx + 1, yy, ww - 2, 1.6f, 0x40000000) }
    /** what is written on a key */
    fun legend(s: String, x: Float, y: Float, size: Float, dark: Boolean = false, max: Float = 0f) = text(s, x, y, size, if (dark) 0xFFECECE8.toInt() else 0xFF1E2023.toInt(), 1, true, max, .03f)
    /** two tubes standing behind a slot in the metal: one picture of them warm, over it one of them hot (art/tube) */
    fun tubes(x: Float, y: Float, w: Float, h: Float, heat: Float, hit: Float) { well(x, y, w, h, 0xFF070708.toInt(), 7f); c.save(); path.rewind(); r.set(x, y, x + w, y + h); path.addRoundRect(r, 7f, 7f, Path.Direction.CW); c.clipPath(path)
        p.style = Paint.Style.FILL; p.shader = null; p.color = -1; c.drawBitmap(warm, null, r, p); p.alpha = ((.12f + .55f * heat + .33f * hit).coerceIn(0f, 1f) * 255).toInt(); c.drawBitmap(hot, null, r, p); p.color = -1
        p.shader = LinearGradient(0f, y, 0f, y + h * .16f, 0xC0000000.toInt(), 0, Shader.TileMode.CLAMP); c.drawRect(x, y, x + w, y + h * .16f, p); p.shader = LinearGradient(x, 0f, x + 5f, 0f, 0x90000000.toInt(), 0, Shader.TileMode.CLAMP); c.drawRect(x, y, x + 5f, y + h, p); p.shader = null; c.restore() }
    companion object { const val GLASS = 0xFFC6D1AA.toInt(); const val INK = 0xFF1A2214.toInt()
        /** the letters 32..126 of a character display, five columns each, the low bit on top */
        const val DOTS = "0000000000" + "00005F0000" + "0007000700" + "147F147F14" + "242A7F2A12" + "2313086462" + "3649562050" + "0008070300" + "001C224100" + "0041221C00" + "2A1C7F1C2A" + "08083E0808" + "0080703000" + "0808080808" + "0000606000" + "2010080402" +
            "3E5149453E" + "00427F4000" + "7249494946" + "2141494D33" + "1814127F10" + "2745454539" + "3C4A494931" + "4121110907" + "3649494936" + "464949291E" + "0000140000" + "0040340000" + "0008142241" + "1414141414" + "0041221408" + "0201590906" +
            "3E415D594E" + "7C1211127C" + "7F49494936" + "3E41414122" + "7F4141413E" + "7F49494941" + "7F09090901" + "3E41415173" + "7F0808087F" + "00417F4100" + "2040413F01" + "7F08142241" + "7F40404040" + "7F021C027F" + "7F0408107F" + "3E4141413E" +
            "7F09090906" + "3E4151215E" + "7F09192946" + "2649494932" + "03017F0103" + "3F4040403F" + "1F2040201F" + "3F4038403F" + "6314081463" + "0304780403" + "6159494D43" + "007F414141" + "0204081020" + "004141417F" + "0402010204" + "4040404040" +
            "0003070800" + "2054547840" + "7F28444438" + "3844444428" + "384444287F" + "3854545418" + "00087E0902" + "18A4A49C78" + "7F08040478" + "00447D4000" + "2040403D00" + "7F10284400" + "00417F4000" + "7C04780478" + "7C08040478" + "3844444438" +
            "FC18242418" + "18242418FC" + "7C08040408" + "4854545424" + "04043F4424" + "3C4040207C" + "1C2040201C" + "3C4030403C" + "4428102844" + "4C9090907C" + "4464544C44" + "0008364100" + "0000770000" + "0041360800" + "0201020402" }
}
