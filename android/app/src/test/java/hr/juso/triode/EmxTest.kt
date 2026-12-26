package hr.juso.triode
import org.junit.Assert.*
import org.junit.Test

/** a pattern laid out by hand after Korg's tables, sent as a dump and as a card file, against what comes out, and played by the firmware */
class EmxTest {
    private fun made(name: String, last: Int = 16): ByteArray { val b = ByteArray(Emx.SIZE); fun s(o: Int, vararg v: Int) = v.forEachIndexed { i, x -> b[o + i] = x.toByte() }
        name.padEnd(8).forEachIndexed { i, c -> b[i] = c.code.toByte() }; val t = 137 shl 7 or 5; s(8, t shr 8, t and 255, 12, 1 or (0 shl 4) or (1 shl 6), 3, last - 1, 7, 60, 0, 0, 0, 0b101, 0x3F, 0xFF, 0x3F, 0xFF)
        for (d in 0 until 9) s(24 + 26 * d, 10 * d + 126, 64, 100, 64, 90, 0b10100, 0x20, 30, 64, 0); s(24, 206, 70, 99, 0, 33, 0b11110, 0xC5, 77, 1, 2); s(24 + 10, 0b00010001, 0x80, 0b00000001)
        for (k in 0 until 5) { val a = 258 + 276 * k; s(a, 3, 50, 0, 20, 64, 0, 0, 80, 30, 64, 5, 100, 64, 70, 0x10, 0, 0x20, 40, 64, 0); for (i in 0 until 128) s(a + 20 + i, 255) }
        val a = 258 + 276; s(a, 75, 0, 13, 127, 0, 9, 3, 127, 126, 0, 125, 124, 127, 123, 0b01101, 0, 0xB1, 122, 127, 1); s(a + 20, 36); s(a + 148, 3); s(a + 20 + 5, 48); s(a + 148 + 5, 128); s(a + 20 + 16, 0); s(a + 148 + 16, 255)
        s(1638, 88, 2, 1, 0); s(1656, 44, 0, 0, 2); s(1674, 13, 0, 64, 1, 1, 74, 56, 0, 15, 127, 0, 0)
        for (i in 0 until 24) s(1686 + 130 * i, 0xFF, 0xFF); fun m(i: Int, op: Int, f: (Int) -> Int) { s(1686 + 130 * i, op shr 8, op and 255); for (q in 0 until 128) s(1688 + 130 * i + q, f(q)) }
        m(0, 0x027) { if (it % 4 == 0) it and 127 else 255 }; m(3, 0x0A7) { 127 - (it and 127) }; m(4, 0x032) { if (it < 8) 0x20 else 0x60 }; m(5, 0x1E6) { 17 }; m(6, 0x1E0) { 99 }
        return b }
    private fun syx(d: ByteArray, vararg head: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); for (h in intArrayOf(0xF0, 0x42, 0x30, 0x69) + head) o.write(h); var i = 0
        while (i < d.size) { val n = minOf(7, d.size - i); var top = 0; for (j in 0 until n) top = top or ((d[i + j].toInt() and 255 shr 7) shl j); o.write(top); for (j in 0 until n) o.write(d[i + j].toInt() and 127); i += n }; o.write(0xF7); return o.toByteArray() }
    private fun check(p: ByteArray, n: String) {
        fun q(r: Int, k: Int) = Pattern.u(p, Pattern.q(r, k))
        assertEquals(n, Pattern.name(p)); assertEquals(1375, Pattern.u(p, O.BPM) or (Pattern.u(p, O.BPM + 1) shl 8)); assertEquals(62, Pattern.u(p, O.SWING)); assertEquals(3, Pattern.u(p, O.ROLL)); assertEquals(3, Pattern.u(p, O.CHAIN)); assertEquals(2, Pattern.u(p, O.LEN))
        assertEquals(listOf(206, 70, 99, 1, 33, 1, 1, 1, 2, 77, 1, 4, 5, 1, 2, 1, 1), listOf(Q.WAVE, Q.PITCH, Q.LEVEL, Q.PAN, Q.EGT, Q.AMPEG, Q.ROLL, Q.SEND, Q.FX, Q.MSPD, Q.MDEP, Q.MTYPE, Q.MDST, Q.MSYNC, Q.MOT, Q.SWING, Q.ACC).map { q(0, it) }); assertEquals(0, q(1, Q.SWING)); assertEquals(1, q(2, Q.SWING))
        assertEquals(listOf(75, 1, 13, 127, 0, 9, 3, 127, 126, 1, 125, 124, 127, 123, 1, 1, 0, 0, 1, 3, 1, 122, 127, 1), listOf(Q.WAVE, Q.TUNE, Q.OSC, Q.ED1, Q.ED2, Q.GLIDE, Q.FTYPE, Q.CUT, Q.RES, Q.EGI, Q.DRV, Q.LEVEL, Q.PAN, Q.EGT, Q.FX, Q.SEND, Q.ROLL.let { Q.SND }, Q.AMPEG, Q.ROLL, Q.MTYPE, Q.MDST, Q.MSPD, Q.MDEP, Q.MOT).map { q(10, it) })
        assertEquals(88, q(14, Q.LEVEL)); assertEquals(2, q(14, Q.MOT)); assertEquals(44, q(15, Q.LEVEL)); assertEquals(listOf(13, 1, 64, 1, 1, 74, 56, 0, 15, 127, 0, 0), (0 until 12).map { Pattern.u(p, O.FX + it) }) }
    @Test fun dump() { val g = Emx.read(syx(made("One"), 0x40)); assertEquals(1, g.size); val p = g[0].pat; check(p, "One")
        assertEquals(listOf(0, 4, 15, 16), (0 until 32).filter { Pattern.on(p, 0, it) }); assertTrue(Pattern.on(p, 14, 0)); assertTrue(Pattern.on(p, 15, 9))
        assertEquals(36, Pattern.note(p, 10, 0)); assertEquals(1f, Pattern.gateSteps(Pattern.gate(p, 10, 0))); assertEquals(48, Pattern.note(p, 10, 5)); assertEquals(32f, Pattern.gateSteps(Pattern.gate(p, 10, 5)), 1f); assertEquals(1, Pattern.note(p, 10, 16)); assertEquals(3, (0 until 128).count { Pattern.on(p, 10, it) })
        val c = Pattern.motion(p, 10, Q.CUT); assertEquals(listOf(0, 0, 0, 0, 4, 4), (0 until 6).map { Pattern.u(p, O.MOT + c * 128 + it) }); assertEquals(120, Pattern.u(p, O.MOT + Pattern.motion(p, 0, Q.LEVEL) * 128 + 7)); val f = Pattern.motion(p, 10, Q.FX); assertEquals(listOf(0, 2), listOf(7, 8).map { Pattern.u(p, O.MOT + f * 128 + it) }); assertTrue(Pattern.motion(p, 16, 1) >= 0); assertTrue(Pattern.motion(p, 15, Q.LEVEL) >= 0); assertEquals(5, Pattern.motions(p)) }
    @Test fun shortBars() { val p = Emx.read(syx(made("Short", 12), 0x40))[0].pat; assertEquals(24, Pattern.steps(p)); assertEquals(listOf(0, 4, 12), (0 until 24).filter { Pattern.on(p, 0, it) }); assertEquals(1, Pattern.note(p, 10, 12)) }
    @Test fun bank() { val all = (0 until 64).map { made("P$it") }; val g = Emx.read(syx(all.reduce { a, b -> a + b }, 0x4C, 2)); assertEquals(64, g.size); assertEquals("C01", g[0].place); assertEquals("C64", g[63].place); check(g[63].pat, "P63") }
    @Test fun cardFile() { val h = "KORG".toByteArray() + ByteArray(508); var f = h; for (i in 0 until 256) f += made("Q$i"); f += ByteArray(300000); val g = Emx.read(f); assertEquals(256, g.size); assertEquals("D64", g[255].place); check(g[255].pat, "Q255") }
    @Test fun others() { assertTrue(Emx.read(ByteArray(O.SIZE)).isEmpty()); assertTrue(Emx.read("KORG".toByteArray() + ByteArray(90000) { (it * 7).toByte() }).isEmpty()); assertTrue(Emx.read(syx(ByteArray(500), 0x40)).isEmpty()); assertTrue(Emx.read(ByteArray(0)).isEmpty()) }
    /** the FM-1's own firmware takes it, plays it, keeps it; and the user's patterns come off it and go back */
    @Test fun onTheFm1() { val s = Sim(); s.run(1500); assertTrue(s.link.live); val p = Emx.read(syx(made("Real"), 0x40))[0].pat; synchronized(s.link) { p.copyInto(s.link.pat, 4, 4) }; s.run(600); s.expect("q0", 206); s.link.play(1); s.run(1500); assertTrue(s.link.status!!.playing); s.link.play(0); s.run(200)
        for (k in intArrayOf(23, 0, 5, 16, 29, 31, 22, 0)) { synchronized(s.link) { Pattern.setName(s.link.pat, "Mine$k") }; s.link.save(k); s.run(1200) }; s.link.select(3); s.run(500)
        val mv = Moves(s.link, { s.run(it.toInt()) }) {}; val l = mv.read()!!; assertEquals(listOf(0, 5, 16, 22, 23, 29, 31), l.map { it.first }); assertEquals(listOf("Mine0", "Mine5", "Mine16", "Mine22", "Mine23", "Mine29", "Mine31"), l.map { Pattern.name(it.second) }); s.run(500); assertEquals(3, s.link.status!!.pat); assertEquals(listOf(23, 29), mv.read(23..29)!!.map { it.first }); s.run(300); assertEquals(3, s.link.status!!.pat)
        s.close(); val f = Sim(); f.run(1500); val more = l + (60 to l[0].second.copyOf().also { Pattern.setName(it, "Sixty") }); assertEquals(8, Moves(f.link, { f.run(it.toInt()) }) {}.write(more)); f.run(500); assertEquals(listOf("Mine0", "Sixty", "Mine5", "Mine31"), listOf(0, 1, 5, 31).map { f.link.names[f.link.status!!.fact + it] }); assertTrue(f.bad.toString(), f.bad.isEmpty()); f.close() }
}
