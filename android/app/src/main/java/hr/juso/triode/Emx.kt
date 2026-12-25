// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

import kotlin.math.roundToInt

/**
 * Patterns made on a Korg EMX-1, from its MIDI dump (.syx: one pattern or a bank of 64) or its card file (.emx), after Korg's own
 * "EMX-1 MIDI Implementation" 1.2: every note, knob, effect and motion has its place here. The sounds are TRIODE's.
 */
object Emx {
    const val SIZE = 4806
    class Got(val place: String, val pat: ByteArray)
    /** everything in the file that is an EMX-1 pattern; empty: it is something else */
    fun read(f: ByteArray): List<Got> = dumps(f).ifEmpty { card(f) }

    private fun u(b: ByteArray, o: Int) = b[o].toInt() and 255
    private fun place(n: Int) = "ABCD"[n shr 6 and 3] + "%02d".format((n and 63) + 1)
    private fun dumps(f: ByteArray): List<Got> { val out = ArrayList<Got>(); var i = 0
        while (i < f.size) { if (u(f, i) != 0xF0) { i++; continue }; var e = i + 1; while (e < f.size && u(f, e) < 0x80) e++
            if (e - i > 6 && u(f, i + 1) == 0x42 && u(f, i + 2) shr 4 == 3 && u(f, i + 3) == 0x69) { val fn = u(f, i + 4)
                if (fn == 0x40) { val d = eights(f, i + 5, e); if (d.size >= SIZE && good(d, 0)) out += Got("", convert(d, 0)) }
                else if (fn == 0x4C) { val bank = u(f, i + 5) and 3; val d = eights(f, i + 6, e); for (k in 0 until minOf(64, d.size / SIZE)) if (good(d, k * SIZE)) out += Got(place(bank * 64 + k), convert(d, k * SIZE)) } }
            i = e }
        return out }
    /** eight bytes of seven bits are seven of eight, their top bits in the first */
    private fun eights(f: ByteArray, a: Int, e: Int): ByteArray { val o = ByteArray((e - a) * 7 / 8 + 7); var n = 0; var i = a
        while (i < e) { val top = u(f, i); for (j in 0 until 7) { if (i + 1 + j >= e) break; o[n++] = (u(f, i + 1 + j) or ((top shr j and 1) shl 7)).toByte() }; i += 8 }; return o.copyOf(n) }
    /** a card file: the patterns lie one after the other; where they begin is looked for */
    private fun card(f: ByteArray): List<Got> { if (f.size < SIZE + 16 || String(f, 0, 4, Charsets.ISO_8859_1) != "KORG") return emptyList()
        for (at in 16..minOf(4096, f.size - SIZE)) { if (!good(f, at)) continue; val n = (f.size - at) / SIZE; val full = minOf(256, n); if (n >= 4 && !(1..3).all { good(f, at + it * SIZE) }) continue
            return (0 until full).mapNotNull { k -> if (good(f, at + k * SIZE)) Got(if (full > 1) place(k) else "", convert(f, at + k * SIZE)) else null } }
        return emptyList() }

    /** does an EMX-1 pattern begin here? */
    private fun good(b: ByteArray, o: Int): Boolean { if (o + SIZE > b.size) return false; for (i in 0 until 8) if (u(b, o + i) !in 32..126) return false
        val t = u(b, o + 8) shl 8 or u(b, o + 9); if (t shr 7 !in 20..300 || u(b, o + 10) > 25 || u(b, o + 11) shr 6 > 2 || u(b, o + 12) > 3 || u(b, o + 13) > 15 || u(b, o + 15) > 127) return false
        for (d in 0 until 9) { val p = o + 24 + 26 * d; if (u(b, p) > 206 || (1..4).any { u(b, p + it) > 127 } || u(b, p + 9) > 2) return false }
        for (s in 0 until 5) { val p = o + 258 + 276 * s; if (u(b, p) > 75 || u(b, p + 2) > 15 || u(b, p + 6) > 3 || (7..13).any { u(b, p + it) > 127 } || u(b, p + 19) > 2) return false }
        return (0 until 3).all { u(b, o + 1674 + 4 * it) <= 15 } }

    private val SPLIT = intArrayOf(Q.PITCH, Q.PAN, Q.MDEP, Q.EGI, Q.TUNE)          // 64 is their middle, and 0 is not used here
    fun convert(b: ByteArray, o: Int): ByteArray { val p = Pattern.blank()
        fun g(i: Int) = u(b, o + i)
        fun put(at: Int, v: Int) { p[at] = v.toByte() }
        for (i in 0 until 8) put(O.NAME + i, g(i)); val t = g(8) shl 8 or g(9); val bpm = ((t shr 7) * 10 + minOf(9, t and 15)).coerceIn(200, 3000); put(O.BPM, bpm and 255); put(O.BPM + 1, bpm shr 8)
        val len = (g(11) and 7) + 1; val beat = g(11) shr 4 and 3; val last = (g(13) + 1).coerceAtMost(if (beat >= 2) 12 else 16)
        put(O.SWING, 50 + g(10)); put(O.LEN, len); put(O.BEAT, beat); put(O.ROLL, 2 + (g(11) shr 6)); put(O.CHAIN, g(12)); put(O.LAST, last); put(O.SCALE, (g(14) and 31).coerceAtMost(30)); put(O.CENTRE, g(15).coerceIn(12, 115))
        // two bytes, a bit a part; the output bus (all on L/R as a rule) tells which of the two comes first
        val turned = g(20) == 0xFF && g(21) and 0xC0 == 0
        fun bits(i: Int) = if (turned) g(i + 1) shl 8 or g(i) else g(i) shl 8 or g(i + 1)
        val swing = bits(18); val accent = bits(22)
        fun q(part: Int, k: Int, v: Int) = put(Pattern.q(part, k), if (k in SPLIT) v.coerceIn(1, 127) else v.coerceIn(0, 127))
        fun common(part: Int, fx: Int, m: Int, spd: Int, dep: Int, mot: Int) { q(part, Q.FX, (fx and 3).coerceAtMost(2)); q(part, Q.SEND, fx shr 2 and 1); q(part, Q.ROLL, fx shr 3 and 1); q(part, Q.AMPEG, fx shr 4 and 1); q(part, Q.MDST, (m and 7).coerceAtMost(5)); q(part, Q.MTYPE, (m shr 4 and 7).coerceAtMost(4)); q(part, Q.MSYNC, m shr 7)
            q(part, Q.MSPD, spd); q(part, Q.MDEP, dep); q(part, Q.MOT, mot); q(part, Q.SWING, swing shr part and 1); q(part, Q.ACC, accent shr part and 1) }
        // a bar has sixteen places on the EMX-1 however short it is played; here the next bar follows at once
        fun each(f: (Int, Int) -> Unit) { for (a in 0 until len) for (s in 0 until last) f(a * 16 + s, a * last + s) }
        fun row(at: Int, r: Int) = each { from, to -> if (g(at + (from shr 3)) shr (from and 7) and 1 != 0) { val k = O.TRIG + 16 * r + (to shr 3); put(k, u(p, k) or (1 shl (to and 7))) } }
        for (d in 0 until 9) { val a = 24 + 26 * d; q(d, Q.WAVE, g(a)); put(Pattern.q(d, Q.WAVE), g(a)); q(d, Q.PITCH, g(a + 1)); q(d, Q.LEVEL, g(a + 2)); q(d, Q.PAN, g(a + 3)); q(d, Q.EGT, g(a + 4)); common(d, g(a + 5), g(a + 6), g(a + 7), g(a + 8), g(a + 9)); row(a + 10, d) }
        for (s in 0 until 5) { val a = 258 + 276 * s; val r = 9 + s; q(r, Q.WAVE, g(a)); q(r, Q.TUNE, 64 + ((g(a + 1) - 50) * 63 / 50f).roundToInt()); q(r, Q.OSC, g(a + 2)); val split = g(a + 2) in intArrayOf(0, 1, 3, 4, 6, 8, 12)
            q(r, Q.ED1, g(a + 3)); q(r, Q.ED2, if (split) maxOf(1, g(a + 4)) else g(a + 4)); q(r, Q.GLIDE, g(a + 5)); q(r, Q.FTYPE, g(a + 6)); q(r, Q.CUT, g(a + 7)); q(r, Q.RES, g(a + 8)); q(r, Q.EGI, g(a + 9)); q(r, Q.DRV, g(a + 10)); q(r, Q.LEVEL, g(a + 11)); q(r, Q.PAN, g(a + 12)); q(r, Q.EGT, g(a + 13))
            q(r, Q.SND, 0); common(r, g(a + 14), g(a + 16), g(a + 17), g(a + 18), g(a + 19))
            each { from, to -> val n = g(a + 20 + from); if (n < 128) { put(O.NOTE + s * 128 + to, n.coerceAtLeast(1)); put(O.GATE + s * 128 + to, Pattern.gateOf(gate(g(a + 148 + from)))) } else put(O.NOTE + s * 128 + to, 0) } }
        for ((a, part, r) in listOf(Triple(1638, 14, 9), Triple(1656, 15, 10))) { q(part, Q.LEVEL, g(a)); q(part, Q.MOT, g(a + 1).coerceAtMost(2)); row(a + 2, r) }
        for (i in 0 until 3) { val a = 1674 + 4 * i; put(O.FX + 4 * i, g(a)); val eq = g(a) == 13 || g(a) == 8 || g(a) == 9; put(O.FX + 4 * i + 1, g(a + 1).coerceIn(if (g(a) == 13 || g(a) == 9) 1 else 0, 127)); put(O.FX + 4 * i + 2, g(a + 2).coerceIn(if (eq && g(a) != 9) 1 else 0, 127)); put(O.FX + 4 * i + 3, g(a + 3).coerceAtMost(1)) }
        var k = 0; for (i in 0 until 24) { val a = 1686 + 130 * i; val (part, w) = lane(g(a) shl 8 or g(a + 1)) ?: continue; val v = IntArray(128) { -1 }; each { from, to -> val x = g(a + 2 + from); if (x < 128) v[to] = value(part, w, x) }
            val n = len * last; val any = (n - 1 downTo 0).firstOrNull { v[it] >= 0 } ?: continue; var h = v[any]; for (s in 0 until 128) { val x = v[s % n]; if (x >= 0) h = x; put(O.MOT + k * 128 + s, h) }        // a step without one keeps the last
            put(O.MOTP + k, part); put(O.MOTQ + k, w); k++ }
        return p }
    /** table T7-1: quarters of a step, then halves, then whole ones */
    private fun gate(g: Int) = if (g < 128) (g + 1) * .25f else if (g < 192) 32 + (g - 127) * .5f else 64f + (g - 191)
    /** table 23: which knob an operation number is */
    private fun lane(op: Int): Pair<Int, Int>? { if (op and 0x8000 != 0) return null
        if (op in 0x1E0..0x1EF) return when (op) { 0x1E0 -> 15 to Q.LEVEL; 0x1E2 -> 14 to Q.LEVEL; 0x1E5 -> 16 to 0; 0x1E6 -> 16 to 1; 0x1E9 -> 17 to 0; 0x1EA -> 17 to 1; 0x1ED -> 18 to 0; 0x1EE -> 18 to 1; else -> null }
        val n = op shr 5; val k = op and 31; if (n < 5) return SY[k]?.let { 9 + n to it }; if (n < 14) return DR[k]?.let { n - 5 to it }; return null }
    private val SY = mapOf(3 to Q.ED1, 4 to Q.ED2, 5 to Q.GLIDE, 6 to Q.FTYPE, 7 to Q.CUT, 8 to Q.RES, 9 to Q.EGI, 10 to Q.DRV, 11 to Q.LEVEL, 12 to Q.PAN, 13 to Q.EGT, 14 to Q.AMPEG, 15 to Q.ROLL, 17 to Q.SEND, 18 to Q.FX, 19 to Q.MTYPE, 20 to Q.MDEP, 21 to Q.MSPD, 22 to Q.MDST, 23 to Q.MSYNC)
    private val DR = mapOf(1 to Q.PITCH, 7 to Q.LEVEL, 8 to Q.PAN, 9 to Q.EGT, 10 to Q.AMPEG, 11 to Q.ROLL, 13 to Q.SEND, 14 to Q.FX, 15 to Q.MTYPE, 16 to Q.MDEP, 17 to Q.MSPD, 18 to Q.MDST, 19 to Q.MSYNC)
    /** a switch's motion is kept as a controller's 0..127 */
    private fun value(part: Int, q: Int, v: Int): Int = if (part >= 16) v else when (q) { Q.AMPEG, Q.ROLL, Q.SEND, Q.MSYNC -> v shr 6; Q.FX -> if (v < 0x2B) 0 else if (v < 0x56) 1 else 2; Q.MTYPE -> (v shr 4).coerceAtMost(4); Q.FTYPE -> v shr 5
        Q.MDST -> if (part < 9) (if (v < 16) 0 else if (v < 80) 4 else 5) else (v shr 4).coerceAtMost(5); Q.PITCH, Q.PAN, Q.MDEP, Q.EGI -> v.coerceAtLeast(1); else -> v }
}

/** The user's own patterns off an FM-1 and back, around an install that writes over the place they were in. Blocks. */
class Moves(private val link: Link, private val sleep: (Long) -> Unit, private val step: (String) -> Unit) {
    private fun wait(ms: Int, ok: () -> Boolean): Boolean { var t = 0; while (!ok()) { if (t >= ms) return false; sleep(20); t += 20 }; return true }
    /** slot and pattern; null: the FM-1 is not there or stopped answering */
    fun read(places: IntRange = 0..127): List<Pair<Int, ByteArray>>? { val s = link.status ?: return null; if (!wait(4000) { link.live && link.named }) return null; link.play(0); val was = s.pat; val n = (s.fact until s.fact + s.user).filter { link.used[it] && it - s.fact in places }; val out = ArrayList<Pair<Int, ByteArray>>()
        for ((i, k) in n.withIndex()) { step("KEEPING YOUR PATTERNS: ${i + 1} OF ${n.size}"); link.select(k); var b: ByteArray? = null; if (!wait(4000) { b = link.holds(k); b != null }) return null; out += k - s.fact to b!! }
        link.select(was); return out }
    /** back into the same places, or the free ones when there are fewer now; how many went in */
    fun write(l: List<Pair<Int, ByteArray>>): Int { if (l.isEmpty() || !wait(25000) { link.live }) return 0; val s = link.status ?: return 0; val free = (0 until s.user).filter { u -> l.none { it.first == u } }.toMutableList(); var n = 0
        for ((slot, b) in l) { val to = if (slot < s.user) slot else free.removeFirstOrNull() ?: break; step("PUTTING YOUR PATTERNS BACK: ${n + 1} OF ${l.size}"); val had = link.status?.saves ?: return n
            synchronized(link) { b.copyInto(link.pat, 4, 4) }; link.save(to); if (!wait(5000) { link.status?.let { it.saves != had && it.pat == s.fact + to } == true }) return n; n++ }
        return n }
}
