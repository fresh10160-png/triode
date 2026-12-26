// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

/**
 * The phone's half of the link (PROTOCOL.md): F0 7D 54 52 cmd .. F7. Both sides hold the whole pattern and send only what
 * changes. No Android in here, so the tests run it against the FM-1's own firmware in the simulator.
 */
class Link(private val send: (ByteArray) -> Unit, private val now: () -> Long) {
    class Status(val b: ByteArray) {
        private fun f(m: Int) = b[0].toInt() and m != 0; private fun w(i: Int) = b[i].toInt() shl 7 or b[i + 1].toInt()
        val playing get() = f(1); val rec get() = f(2); val dirty get() = f(4); val ext get() = f(8); val synced get() = f(16); val quiet get() = f(32)
        val step get() = b[1].toInt(); val pat get() = w(2); val want get() = w(4); val sounding get() = w(6); val mute get() = w(8); val solo get() = w(10)
        val tube get() = b[12].toInt(); val part get() = b[13].toInt() and 15; val version get() = b[14].toInt(); val saves get() = b[15].toInt(); val song get() = b[16].toInt(); val songPos get() = b[17].toInt(); val turns get() = b[18].toInt()
        fun knob(i: Int) = w(19 + 2 * i)
        val sum get() = w(27); val cpu get() = b[29].toInt(); val trans get() = b[30].toInt() - 64; val fact get() = b[31].toInt(); val user get() = b[32].toInt()
    }
    val pat = Pattern.blank()                 // what the panel shows and edits
    private val theirs = pat.copyOf()         // what the FM-1 is known to have
    var orig = pat.copyOf(); private set      // the pattern as it was loaded
    @Volatile var status: Status? = null; private set
    val names = arrayOfNulls<String>(128); val used = BooleanArray(128); var npat = 96; private set
    val songs = arrayOfNulls<IntArray>(16)    // pattern + 1, transpose + 64, ..
    var connected = false; private set
    var onChange: () -> Unit = {}
    private var lastRx = 0L; private var lastHello = 0L; private var takeOrig = true; private var synced = false
    private val out = ArrayDeque<ByteArray>(); private var sent = 0; private var acked = 0; private var ackAt = 0L; private var nameAt = 999; private var nameAsked = 0L; private var odd = 0
    val live get() = connected && synced
    /** every name has been told */
    val named get() = connected && nameAt >= npat && now() - nameAsked > 300
    /** pattern k as the FM-1 has it, once all of it is here */
    @Synchronized fun holds(k: Int): ByteArray? { val s = status ?: return null; return if (synced && s.synced && s.pat == k && s.want == k && out.isEmpty() && !pending() && s.sum == sum()) theirs.copyOf() else null }

    @Synchronized fun open() { connected = false; synced = false; status = null; out.clear(); hello() }
    @Synchronized fun close() { connected = false; synced = false; status = null; out.clear() }
    private fun hello() { lastHello = now(); sent = 0; acked = 0; tx(0x10); nameAt = 0 }
    @Synchronized fun cmd(c: Int, vararg v: Int) { if (connected) out.addLast(frame(c, v)) }
    /** what is played: at once, before anything waiting */
    @Synchronized fun now(c: Int, vararg v: Int) { if (connected) tx(c, *v) }
    fun play(on: Int) = now(0x11, on)
    fun select(n: Int) = cmd(0x12, n shr 7, n and 127)
    fun save(slot: Int) = cmd(0x13, slot shr 7, slot and 127)
    fun rec(on: Boolean) = now(0x15, if (on) 1 else 0)
    fun part(n: Int) = now(0x19, n)
    fun reload() = cmd(0x1D)
    fun on(part: Int, note: Int, vel: Int) = now(0x20, part, note, vel)
    fun off(part: Int, note: Int) = now(0x21, part, note)
    fun arp(part: Int, ribbon: Int, slider: Int) = now(0x22, part, ribbon, slider + 64)
    fun mute(m: Int) = now(0x23, m shr 7, m and 127)
    fun solo(m: Int) = now(0x24, m shr 7, m and 127)
    @Synchronized fun tube(v: Int) { if (!connected) return; if (out.lastOrNull()?.get(4)?.toInt() == 0x25) out.removeLast(); out.addLast(frame(0x25, intArrayOf(v))) }
    fun song(n: Int) = cmd(0x28, n)
    fun askSong(n: Int) = cmd(0x2A, n)
    fun putSong(n: Int, s: IntArray) { songs[n] = s; cmd(0x29, n, *s) }
    /** Called every few milliseconds: changed bytes out, as fast as the FM-1 takes them and no faster. */
    @Synchronized fun tick() { val t = now()
        if (!connected) { if (t - lastHello > 700) hello(); return }
        if (t - lastRx > 2500) { connected = false; synced = false; status = null; onChange(); return }
        if (acked != sent && t - ackAt > 600) acked = sent
        while (out.isNotEmpty() && room()) { if (synced && out.first()[4].toInt() == 0x13 && pending()) { flush(); if (pending()) break; continue }; raw(out.removeFirst()) }        // what is to be kept, there first
        if (synced && out.isEmpty()) flush()
        if (nameAt < npat && t - nameAsked > 30 && out.isEmpty() && synced && room()) { nameAsked = t; tx(0x18, nameAt shr 7, nameAt and 127, 8); nameAt += 8 } }
    private fun sum(): Int { var x = 7; for (i in 4 until O.SIZE) x = x * 31 + (theirs[i].toInt() and 255); return x and 0x3FFF }
    private fun room() = (sent - acked and 127) < 12
    private fun pending(): Boolean { for (i in 4 until O.SIZE) if (pat[i] != theirs[i]) return true; return false }
    private fun flush() { var i = 4
        while (i < O.SIZE) { if (pat[i] == theirs[i]) { i++; continue }
            if (!room()) return
            var k = i; while (k + 1 < O.SIZE && k + 1 - i < 84 && (pat[k + 1] != theirs[k + 1] || (k + 2 < O.SIZE && pat[k + 2] != theirs[k + 2]))) k++
            if (i == O.BPM + 1) i--; if (k == O.BPM) k++                       // both halves of the tempo together
            if (i in O.Q until O.TRIG) { val b = i - (i - O.Q) % 32; if (pat[b + Q.OSC] != theirs[b + Q.OSC]) { i = minOf(i, b + Q.WAVE); k = maxOf(k, b + Q.OSC) } }      // an oscillator's type and its wave too: by itself a wave the old type has not would be put right, wrongly
            val n = k + 1 - i; val v = ArrayList<Int>(n + n / 7 + 5); v += i shr 7; v += i and 127; v += n
            for (a in 0 until n step 7) { val m = minOf(7, n - a); var top = 0; for (j in 0 until m) top = top or ((pat[i + a + j].toInt() and 255 shr 7) shl j); v += top; for (j in 0 until m) { v += pat[i + a + j].toInt() and 127; theirs[i + a + j] = pat[i + a + j] } }
            raw(frame(0x17, v.toIntArray())); i = k + 1 } }
    private fun frame(c: Int, v: IntArray) = ByteArray(6 + v.size).also { it[0] = 0xF0.toByte(); it[1] = 0x7D; it[2] = 0x54; it[3] = 0x52; it[4] = c.toByte(); v.forEachIndexed { i, x -> it[5 + i] = (x and 127).toByte() }; it[it.size - 1] = 0xF7.toByte() }
    private fun tx(c: Int, vararg v: Int) = raw(frame(c, v))
    private fun raw(f: ByteArray) { if (sent == acked) ackAt = now(); sent = sent + 1 and 127; send(f) }

    private val buf = ByteArray(8192); private var n = -1
    fun receive(d: ByteArray, off: Int = 0, cnt: Int = d.size) { for (i in off until off + cnt) { val b = d[i].toInt() and 255
        when { b == 0xF0 -> n = 0; b == 0xF7 -> { if (n > 0) got(buf.copyOf(n)); n = -1 }; b >= 0xF8 -> {}; b >= 0x80 -> n = -1; n in 0 until buf.size -> buf[n++] = b.toByte() } } }
    @Synchronized private fun got(f: ByteArray) {
        if (f.size < 5 || f[0].toInt() != 0x7D || f[1].toInt() != 0x54 || f[2].toInt() != 0x52) return
        val t = now(); lastRx = t
        when (f[3].toInt()) {
            1 -> if (f.size >= 37) { val s = Status(f.copyOfRange(4, f.size)); val o = status; status = s; npat = s.fact + s.user
                if (!connected) { connected = true }
                if (o != null && (o.pat != s.pat || o.dirty && !s.dirty)) takeOrig = true
                if (o != null && o.saves != s.saves && s.pat < 128) { names[s.pat] = Pattern.name(pat); used[s.pat] = true }
                if (s.synced && !synced) { synced = true; takeOrig = true }
                if (takeOrig && s.synced) { orig = theirs.copyOf(); takeOrig = false }
                if (s.synced && synced && out.isEmpty() && sent == acked && !pending() && s.sum != sum()) { if (++odd > 2) { odd = 0; tx(0x1E) } } else odd = 0
                onChange() }
            2 -> { val at = f[4].toInt() shl 7 or f[5].toInt(); for (i in 0 until f[6].toInt()) { val k = 7 + 9 * i; if (at + i >= 128 || k + 9 > f.size) break; used[at + i] = f[k].toInt() != 0; names[at + i] = String(f, k + 1, 8, Charsets.US_ASCII).trimEnd() }; onChange() }
            3 -> { acked = f[4].toInt(); ackAt = t }
            4 -> { var o = f[4].toInt() shl 7 or f[5].toInt(); var c = f[6].toInt(); var i = 7
                while (c > 0 && i < f.size) { val top = f[i++].toInt(); for (j in 0 until minOf(7, c)) { if (i >= f.size || o >= O.SIZE) break; val v = (f[i++].toInt() or ((top shr j and 1) shl 7)).toByte(); val mine = synced && pat[o] != theirs[o]; theirs[o] = v; if (!mine) pat[o] = v; o++ }; c -= 7 }
                onChange() }
            5 -> { songs[f[4].toInt() and 15] = IntArray(f.size - 5) { f[5 + it].toInt() }; onChange() }
        } }
}
