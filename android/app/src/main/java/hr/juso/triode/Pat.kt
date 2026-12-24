// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

import kotlin.math.*

/** A pattern is the firmware's own bytes; this reads and writes them. */
object Pattern {
    const val PARTS = 16; const val NDR = 9; const val STEPS = 128; const val NMOT = 24
    fun blank(): ByteArray { val b = ByteArray(O.SIZE); var o = 0; for (i in Names.BLANK.indices step 2) repeat(Names.BLANK[i]) { b[o++] = Names.BLANK[i + 1].toByte() }; return b }
    fun u(p: ByteArray, o: Int) = p[o].toInt() and 255
    fun name(p: ByteArray) = String(p, O.NAME, 8, Charsets.US_ASCII).trimEnd()
    fun setName(p: ByteArray, s: String) { for (i in 0 until 8) p[O.NAME + i] = (s.getOrNull(i)?.takeIf { it.code in 32..126 } ?: ' ').code.toByte() }
    fun q(part: Int, q: Int) = O.Q + part * 32 + q
    fun steps(p: ByteArray) = (u(p, O.LEN) * u(p, O.LAST)).coerceIn(1, 128)
    fun synth(part: Int) = part in NDR until 14
    private fun row(part: Int) = O.TRIG + 16 * (if (part < NDR) part else part - 14 + 9)
    fun on(p: ByteArray, part: Int, s: Int) = if (synth(part)) u(p, O.NOTE + (part - NDR) * 128 + s) != 0 else u(p, row(part) + (s shr 3)) shr (s and 7) and 1 != 0
    fun set(p: ByteArray, part: Int, s: Int, v: Boolean, note: Int = 48) {
        if (synth(part)) { val o = (part - NDR) * 128 + s; if (v) { if (p[O.NOTE + o].toInt() == 0) p[O.GATE + o] = 3; p[O.NOTE + o] = note.toByte() } else p[O.NOTE + o] = 0 }
        else { val o = row(part) + (s shr 3); val b = 1 shl (s and 7); p[o] = (if (v) u(p, o) or b else u(p, o) and b.inv()).toByte() } }
    fun note(p: ByteArray, part: Int, s: Int) = u(p, O.NOTE + (part - NDR) * 128 + s)
    fun gate(p: ByteArray, part: Int, s: Int) = u(p, O.GATE + (part - NDR) * 128 + s)
    fun gateSteps(g: Int) = if (g <= 64) g * .25f else if (g <= 96) 16 + (g - 64) * .5f else 32 + (g - 96) * 3f
    fun gateOf(st: Float) = (if (st <= 16) (st * 4).roundToInt() else if (st <= 32) 64 + ((st - 16) * 2).roundToInt() else 96 + ((st - 32) / 3).roundToInt()).coerceIn(1, 128)
    /** a motion's lane: part 0..15 and its parameter, or 16..18 and an effect's edit 0/1; -1 none */
    fun motion(p: ByteArray, part: Int, q: Int): Int { for (i in 0 until NMOT) if (u(p, O.MOTP + i) == part && u(p, O.MOTQ + i) == q) return i; return -1 }
    fun motions(p: ByteArray) = (0 until NMOT).count { u(p, O.MOTP + it) != 255 }
    fun addMotion(p: ByteArray, part: Int, q: Int, v: Int): Int { val i = (0 until NMOT).firstOrNull { u(p, O.MOTP + it) == 255 } ?: return -1
        for (s in 0 until STEPS) p[O.MOT + i * 128 + s] = v.toByte(); p[O.MOTQ + i] = q.toByte(); p[O.MOTP + i] = part.toByte()
        if (part >= 16) p[O.FX + 4 * (part - 16) + 3] = 1 else if (p[q(part, Q.MOT)].toInt() == 0) p[q(part, Q.MOT)] = 1
        return i }
    /** a whole sound into a synth part, as loud beside the others as the last one was (the firmware's sound_set) */
    fun sound(p: ByteArray, part: Int, n: Int) { if (!synth(part) || n !in 1..Names.SOUND.size) return; val m = Names.SOUNDQ.size; val was = u(p, q(part, Q.SND)); val v = { k: Int, i: Int -> Names.SOUNDV[(k - 1) * m + i] }
        for (i in 0 until m - 1) p[q(part, Names.SOUNDQ[i])] = v(n, i).toByte()
        val l = if (was in 1..Names.SOUND.size) u(p, q(part, Q.LEVEL)) * v(n, m - 1) / max(1, v(was, m - 1)) else v(n, m - 1) * 3 / 4; p[q(part, Q.LEVEL)] = l.coerceIn(12, 127).toByte(); p[q(part, Q.SND)] = n.toByte() }
    fun clearPart(p: ByteArray, part: Int) { for (s in 0 until STEPS) set(p, part, s, false) }
    fun move(p: ByteArray, part: Int, by: Int) { val n = steps(p); val on = BooleanArray(n) { on(p, part, it) }; val nt = IntArray(n) { if (synth(part)) note(p, part, it) else 0 }; val g = IntArray(n) { if (synth(part)) gate(p, part, it) else 0 }
        for (s in 0 until n) { val f = (s - by + n) % n; set(p, part, s, on[f], nt[f]); if (synth(part)) p[O.GATE + (part - NDR) * 128 + s] = g[f].toByte() } }
    fun double(p: ByteArray): Boolean { val l = u(p, O.LEN); if (l > 4) return false; val n = steps(p)
        for (t in 0 until 16) for (s in 0 until n) { set(p, t, s + n, on(p, t, s), if (synth(t)) note(p, t, s) else 0); if (synth(t)) p[O.GATE + (t - NDR) * 128 + s + n] = p[O.GATE + (t - NDR) * 128 + s] }
        for (i in 0 until NMOT) for (s in 0 until n) p[O.MOT + i * 128 + s + n] = p[O.MOT + i * 128 + s]
        p[O.LEN] = (l * 2).toByte(); return true }
}

/** One thing a knob or a button sets: where, how far, how it reads. */
class Prm(val at: Int, val name: String, val lo: Int, val hi: Int, val mid: Int = -1, val opts: Array<String>? = null, val wide: Boolean = false, val fmt: ((Int) -> String)? = null) {
    fun get(p: ByteArray) = if (wide) Pattern.u(p, at) or (Pattern.u(p, at + 1) shl 8) else Pattern.u(p, at)
    fun put(p: ByteArray, v: Int) { p[at] = v.toByte(); if (wide) p[at + 1] = (v shr 8).toByte() }
    fun text(p: ByteArray): String { val v = get(p); return fmt?.invoke(v) ?: opts?.getOrNull(v - lo) ?: if (mid >= 0) sgn(v - mid) else "$v" }
    companion object { fun sgn(v: Int) = if (v > 0) "+$v" else "$v" }
}
object Params {
    private val ON = arrayOf("OFF", "ON"); private val sgn = Prm.Companion::sgn
    val MTYPE = arrayOf("SAW", "SQUARE", "TRI", "S&H", "EG"); val MDST = arrayOf("PITCH", "EDIT 1", "EDIT 2", "CUTOFF", "AMP", "PAN"); val FTYPE = arrayOf("LPF", "HPF", "BPF", "BPF+"); val MOT = arrayOf("OFF", "SMOOTH", "TRIG HOLD"); val CHAIN = arrayOf("OFF", "1 > 2", "2 > 3", "1 > 2 > 3")
    val bpm = Prm(O.BPM, "TEMPO", 200, 3000, wide = true) { "%d.%d".format(it / 10, it % 10) }
    val swing = Prm(O.SWING, "SWING", 50, 75) { "$it%" }; val len = Prm(O.LEN, "LENGTH", 1, 8) { if (it == 1) "1 BAR" else "$it BARS" }; val beat = Prm(O.BEAT, "BEAT", 0, 3, opts = arrayOf("16", "32", "8 TRI", "16 TRI"))
    val roll = Prm(O.ROLL, "ROLL TYPE", 2, 4); val scale = Prm(O.SCALE, "ARP SCALE", 0, 30, opts = Names.SCALE); val centre = Prm(O.CENTRE, "ARP CENTRE", 12, 115) { note(it) }; val chain = Prm(O.CHAIN, "FX CHAIN", 0, 3, opts = CHAIN)
    val lpf = Prm(O.LPF, "LPF SLOPE", 0, 1, opts = arrayOf("24 dB", "12 dB"))
    fun last(p: ByteArray) = Prm(O.LAST, "LAST STEP", 1, if (Pattern.u(p, O.BEAT) >= 2) 12 else 16)
    fun note(n: Int) = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")[n % 12] + (n / 12 - 1)
    fun waves(osc: Int): Array<String> { val s = arrayOf("Saw", "Squ", "Tri", "Sin", "Noise")
        return when (osc) { 0, 5 -> arrayOf("Saw", "Pulse", "Tri", "Sin"); 1, 4, 6 -> Array(20) { s[it / 5] + "+" + s[it % 5] }; 3 -> Array(16) { s[it and 3] + " x" + (3 + (it shr 2)) }; 8 -> arrayOf("Type 1", "Type 2"); 10 -> s; 11, 12, 15 -> arrayOf("---"); 13, 14 -> Names.PCM; else -> s.copyOf(4) as Array<String> } }
    /** what a part's knob is now: an oscillator's edits are named and read by its type */
    fun q(p: ByteArray, part: Int, q: Int): Prm { val at = Pattern.q(part, q); val osc = Pattern.u(p, Pattern.q(part, Q.OSC)) and 15
        return when (q) {
            Q.SND -> Prm(at, "SOUND", 1, Names.SOUND.size, opts = Names.SOUND)
            Q.WAVE -> if (part < 9) Prm(at, "SOUND", 0, 206, opts = Names.DRUM) else waves(osc).let { Prm(at, "WAVE", 0, it.size - 1, opts = it) }
            Q.PITCH -> Prm(at, "PITCH", 1, 127, 64); Q.EGT -> Prm(at, "EG TIME", 0, 127); Q.PAN -> Prm(at, "PAN", 1, 127, 64) { if (it == 64) "CENTRE" else if (it < 64) "L${64 - it}" else "R${it - 64}" }
            Q.LEVEL -> Prm(at, "LEVEL", 0, 127); Q.AMPEG -> Prm(at, "AMP EG", 0, 1, opts = arrayOf("GATE", "DECAY")); Q.ROLL -> Prm(at, "ROLL", 0, 1, opts = ON); Q.SEND -> Prm(at, "FX SEND", 0, 1, opts = ON); Q.FX -> Prm(at, "FX SELECT", 0, 2, opts = arrayOf("FX 1", "FX 2", "FX 3"))
            Q.MSPD -> if (Pattern.u(p, Pattern.q(part, Q.MSYNC)) != 0) Prm(at, "SPEED", 0, 127) { Names.SYNC[min(17, it * 18 / 128)] } else Prm(at, "SPEED", 0, 127)
            Q.MDEP -> Prm(at, "DEPTH", 1, 127, 64); Q.MTYPE -> Prm(at, "MOD TYPE", 0, 4, opts = MTYPE); Q.MDST -> Prm(at, "MOD DEST", 0, 5, opts = MDST); Q.MSYNC -> Prm(at, "BPM SYNC", 0, 1, opts = ON)
            Q.OSC -> Prm(at, "OSC TYPE", 0, 15, opts = Names.OSC); Q.TUNE -> Prm(at, "TUNE", 1, 127, 64) { Prm.sgn((it - 64) * 50 / 63) + " ct" }
            Q.CUT -> Prm(at, "CUTOFF", 0, 127); Q.EGI -> Prm(at, "EG INT", 1, 127, 64); Q.RES -> Prm(at, "RESONANCE", 0, 127); Q.DRV -> Prm(at, "DRIVE", 0, 127); Q.FTYPE -> Prm(at, "FILTER", 0, 3, opts = FTYPE)
            Q.SWING -> Prm(at, "SWING SW", 0, 1, opts = ON); Q.ACC -> Prm(at, "ACCENT SW", 0, 1, opts = ON); Q.MOT -> Prm(at, "MOTION SEQ", 0, 2, opts = MOT); Q.GLIDE -> Prm(at, "GLIDE", 0, 127)
            Q.ED1 -> Names.OSCED[2 * osc].let { n -> if (osc == 2) Prm(at, n, 0, 127) { Names.CHORD[it shr 3] } else if (osc == 9) Prm(at, n, 0, 127) { harm(it) } else Prm(at, n, 0, 127) }
            else -> Names.OSCED[2 * osc + 1].let { n -> when (osc) { 2 -> Prm(at, n, 0, 127) { Prm.sgn(it * 7 / 128 - 3) }; 7, 9 -> Prm(at, n, 0, 127) { harm(it) }; 5, 10, 13, 14, 15 -> Prm(at, n, 0, 127); else -> Prm(at, n, 1, 127, 64) } }
        } }
    private fun harm(v: Int) = "%.2f".format(java.util.Locale.US, (v + 1) * .25f)
    /** effect s 0..2: 0 its type, 1 and 2 its edits, 3 motion */
    fun fx(p: ByteArray, s: Int, e: Int): Prm { val at = O.FX + 4 * s + e; val t = Pattern.u(p, O.FX + 4 * s) and 15
        return when (e) { 0 -> Prm(at, "FX ${s + 1}", 0, 15, opts = Names.FX); 3 -> Prm(at, "FX ${s + 1} MOTION", 0, 1, opts = ON)
            else -> { val n = Names.FXED[2 * t + e - 1]; if (e == 1 && (t == 1 || t == 3)) Prm(at, n, 0, 127) { Names.DLY[min(17, it * 18 / 128)] } else if (t == 13 || (t == 8 && e == 2)) Prm(at, n, 1, 127, 64) else if (t == 9 && e == 1) Prm(at, n, 1, 127, 64) { Prm.sgn((it - 64) * 2400 / 63) } else Prm(at, n, 0, 127) } } }
    /** the parameters that can move, by part */
    fun movable(part: Int): List<Int> = if (part >= 16) listOf(0, 1) else if (part >= 14) listOf(Q.LEVEL) else (if (part < 9) listOf(Q.PITCH) else listOf(Q.CUT, Q.RES, Q.EGI, Q.DRV, Q.ED1, Q.ED2, Q.FTYPE, Q.GLIDE)) + listOf(Q.EGT, Q.PAN, Q.LEVEL, Q.MSPD, Q.MDEP, Q.AMPEG, Q.ROLL, Q.SEND, Q.FX, Q.MTYPE, Q.MDST, Q.MSYNC)
    fun mot(p: ByteArray, part: Int, q: Int) = if (part >= 16) fx(p, part - 16, q + 1) else q(p, part, q)
}
