// SPDX-License-Identifier: MPL-2.0
// Copyright (C) 2026 Charles Vestal
// Copyright (C) 2026 Leo Kuroshita (@kurogedelic), Hügelton Instruments
// Copyright (C) 2026 Chris Farrell
// The FM-1's USB-MIDI update protocol, after fm1-base's web/fm1ota.js and web/fm1pkg.js: the same steps, waits and refusals.
package hr.juso.triode

import java.security.MessageDigest
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32

/** A .fwsc package: whose it is, and the image the FM-1 reads out of it. */
class Fw(raw: ByteArray) {
    val product: String; val image: ByteArray
    /** M-VAVE's own */
    val stock get() = Regex("FM-1_0\\d\\d").matches(product) && product != "FM-1_099"
    /** it brings a loader that can take the fast install */
    val loader: Boolean
    init {
        if (raw.size < 20 * 48 + 64 || raw.size > 0x200000) throw Fault("NOT AN FM-1 FIRMWARE FILE")
        val s = StringBuilder(); for (i in 0 until 20) { val m = raw[i * 48 + 47].toInt() and 255; if (m != 0x7D) s.append((m - i - 1 and 255).toChar()) }; product = s.toString()
        image = ByteArray(raw.size - 20); for (i in 0 until 20) raw.copyInto(image, i * 47, i * 48, i * 48 + 47); raw.copyInto(image, 940, 960)
        val h = dec(image, 0, 64); val n = u16(h, 8); val end = 64 + n * 80
        if (!Regex("FM-1_\\d+").matches(product) || crc16(h, 2, 64) != u16(h, 0)) throw Fault("NOT AN FM-1 FIRMWARE FILE")
        if (n == 0 || end > image.size || crc16(image, 64, end) != u16(h, 2)) throw Fault("THE FILE IS DAMAGED")
        for (i in 0 until n) { val e = dec(image, 64 + i * 80, 80); val off = u32(e, 8); val len = u32(e, 12); if (off + len > image.size) throw Fault("THE FILE IS DAMAGED"); if (u16(e, 0) in setOf(0, 2, 100, 255) && crc16(image, off.toInt(), (off + len).toInt()) != u16(e, 4)) throw Fault("THE FILE IS DAMAGED") }
        PINNED[product]?.let { if (MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { b -> "%02x".format(b) } != it) throw Fault("IT SAYS IT IS M-VAVE'S BUT IT IS NOT THEIR FILE") }
        loader = String(image, Charsets.ISO_8859_1).contains("FELUCCA-LOADER-1")
    }
    companion object {
        private val PINNED = mapOf("FM-1_015" to "db1642b2b6fa5c2cccb11ffd13878068bb28601678d3644049f99dc40e7edb8a", "FM-1_016" to "d017fb65e70aca97ee29d944470c3515a74581df5c0576bf70de917c7b2b61d5")
        fun u16(b: ByteArray, o: Int) = (b[o].toInt() and 255) or (b[o + 1].toInt() and 255 shl 8)
        fun u32(b: ByteArray, o: Int) = u16(b, o).toLong() or (u16(b, o + 2).toLong() shl 16)
        private val T = IntArray(256) { var c = it shl 8; repeat(8) { c = if (c and 0x8000 != 0) c shl 1 xor 0x1021 else c shl 1 }; c and 0xFFFF }
        fun crc16(d: ByteArray, a: Int, b: Int): Int { var c = 0; for (i in a until b) c = (c shl 8 and 0xFFFF) xor T[(c shr 8) xor (d[i].toInt() and 255)]; return c }
        private fun dec(d: ByteArray, o: Int, n: Int): ByteArray { val b = d.copyOfRange(o, o + n); var k = 0xFFFF; for (i in 0 until n) { b[i] = (b[i].toInt() xor k).toByte(); k = (k shl 1 xor (if (k and 0x8000 != 0) 0x1021 else 0)) and 0xFFFF }; return b }
    }
}
class Fault(m: String) : Exception(m)

/** One MIDI port of the FM-1, both ways. What arrives is fed in any pieces; SysEx comes out whole. */
abstract class Wire { private val q = LinkedBlockingQueue<IntArray>(); private var buf = IntArray(8192); private var n = -1
    abstract val lost: Boolean; protected abstract fun put(b: ByteArray); abstract fun close()
    fun send(v: IntArray): Boolean = try { put(ByteArray(v.size) { v[it].toByte() }); true } catch (_: java.io.IOException) { false }
    fun feed(d: ByteArray, off: Int = 0, cnt: Int = d.size) { for (i in off until off + cnt) { val b = d[i].toInt() and 255; when { b == 0xF0 -> n = 0; b == 0xF7 -> { if (n > 0) q.put(buf.copyOf(n)); n = -1 }; b >= 0xF8 -> {}; b >= 0x80 -> n = -1; n in 0 until buf.size -> buf[n++] = b } } }
    /** a message without its F0 and F7, or null after ms */
    fun read(ms: Long): IntArray? = q.poll(ms, TimeUnit.MILLISECONDS)
    fun drain() = q.clear() }
interface Cable { /** what is plugged in: a number of its own each time, and a name */ fun ports(): Map<Int, String>; fun open(id: Int): Wire? }

/** Puts a package on the FM-1: the firmware on it checks the package and stages the update loader, the loader writes. Blocks; cut off, it goes on where it was. */
class Installer(private val cable: Cable, private val pause: Long = 10, private val rest: Long = 3000, private val slow: Boolean = false, private val step: (String, Int) -> Unit) {
    private class Id(val text: String) { val loader get() = text.startsWith("ota-", true); val model get() = text.substringBefore('_'); val short get() = Regex("[^_]+_\\d{3}").matches(text)
        val open get() = Regex("FM1_(OFFICIAL_OPEN|COMMUNITY_\\d+)|FM-1_80000\\d\\d|ota-FM1C_[0-9a-f]+").matches(text); val mvave get() = Regex("(?i)ota-FM-1_0\\d\\d").matches(text) || text.startsWith("ota-FM1C_") }
    private class Dev(val wire: Wire, var id: Id)
    private class Req(val fl: Int, val addr: Long, val len: Int)
    private var before: Set<Int>? = null; private val known = HashSet<Int>()

    private fun usual(n: String) = NAMES.any { it in n.lowercase() }
    private fun find(want: (Id) -> Boolean): Dev? { val b = before
        for ((k, n) in cable.ports()) { if (!usual(n) && k !in known && (b == null || k in b)) continue; ask(k, want)?.let { return it } }; return null }
    private fun ask(port: Int, want: (Id) -> Boolean): Dev? { val w = cable.open(port) ?: return null; val id = shake(w); if (id != null && want(id)) return Dev(w, id); w.close(); return null }
    /** a port of another name: only one that answers fm1-base's HELLO is asked further, other gear ignores it */
    private fun greet() { for ((k, n) in cable.ports()) { if (usual(n) || k in known) continue; val w = cable.open(k) ?: continue; for (t in 0 until 2) { w.send(intArrayOf(0xF0, 0x7D, 0x53, 0x52, 1, 1, 0xF7)); val p = w.read(500) ?: continue; if (p.size > 6 && p[0] == 0x7D && p[1] == 0x53 && p[2] == 0x52 && p[3] == 1) { known += k; break } }; w.close() } }
    private fun wait(ms: Long, want: (Id) -> Boolean): Dev? { val end = now() + ms; while (now() < end) { find(want)?.let { return it }; Thread.sleep(minOf(1000, rest)) }; return null }
    private fun now() = System.nanoTime() / 1000000

    private fun query(w: Wire, q: IntArray, ms: Long): Id? { if (!w.send(q)) return null; val end = now() + ms; while (true) { val left = end - now(); if (left <= 0) return null; val p = w.read(left) ?: return null; val d = unpack(p)
            if (d.size == 34 && d[0] == 0 && d[1] == 0x59 && d[2] == 0x11) { val s = StringBuilder(); for (i in 6 until 33) { if (d[i] == 0) break; s.append(d[i].toChar()) }; val id = Id(s.toString()); if (Regex("[^_]+_\\d+").matches(id.text) || id.open) return id } } }
    private fun shake(w: Wire): Id? { w.drain(); for (t in 0 until 2) { val id = query(w, ASK, 1000) ?: continue; if (id.loader || !id.short) return id; val f = query(w, FULL, 600); return if (f != null && f.model == id.model && f.text.startsWith(id.text)) f else id }; return null }

    private class End(val served: Int, val done: Boolean, val lost: Boolean)
    private fun serve(w: Wire, im: ByteArray, finish: Long, idle: Long, ldr: Boolean, fast: Boolean, seen: (Int, Long, Int) -> Unit, check: (Int, Int) -> Unit = { _, _ -> }): End { var served = 0; var bytes = 0; var last = now()
        while (true) { val p = w.read(1000)
            if (p == null) { if (w.lost) return End(served, false, true); if (now() - last > idle) return End(served, false, false); continue }
            val u = unpack(p); val r = req(u); if (r == null) { val f = body(u); if (ldr && f != null && u[2] == 0x32 && f.size == 4) { last = now(); check(f[0] or (f[1] shl 8), f[2] or (f[3] shl 8)) }; continue }
            last = now()
            if (r.addr == 0xE0000000L || r.addr == 0xF0000000L) { w.send(answer(r.addr, "success\u0000".toByteArray(), 0)); if (r.addr == finish) return End(served, true, false); continue }
            val data: ByteArray
            if (ldr && r.addr in TABLE until 0xE0000000L) { val off = (r.addr - TABLE).toInt(); val n = r.len / 6; if (r.len == 0 || r.len % 6 != 0 || r.len > 4096 || off.toLong() + n * 4096L > im.size) throw Fault("THE FM-1 ASKED FOR SOMETHING THAT IS NOT THERE"); data = table(im, off, n) }
            else { if (r.len > (if (ldr) 4096 else 512) || r.addr + r.len > im.size) throw Fault("THE FM-1 ASKED FOR SOMETHING THAT IS NOT THERE"); data = im.copyOfRange(r.addr.toInt(), r.addr.toInt() + r.len) }
            if (!fast && pause > 0) Thread.sleep(pause)
            if (!w.send(answer(r.addr, data, r.fl))) return End(served, false, true)
            served++; bytes += r.len; seen(bytes, r.addr, r.len) } }

    /** true: the fast install was used */
    var fast = false; private set
    private fun write(d: Dev, fw: Fw): End { val w = d.wire; fast = false
        if (fw.loader && !slow) { w.drain(); w.send(frame(0x31, intArrayOf(1, 0, 16))); val end = now() + 500; while (!fast) { val left = end - now(); if (left <= 0) break; val u = unpack(w.read(left) ?: break); val f = body(u); if (f != null && u[2] == 0x31 && f.size == 3 && f[0] == 1 && (f[1] or (f[2] shl 8)) >= 4096) fast = true } }
        var pct = 0; var off = -1L; var n = 0; val show = { p: Int -> if (p > pct) { pct = p; step("WRITING", 12 + pct * 86 / 100) } }
        w.send(UPGRADE); step("WRITING", 12); Thread.sleep(if (fast) 50 else minOf(2000, rest))
        val e = serve(w, fw.image, 0xF0000000L, if (fast) 60000 else 180000, true, fast, { b, a, l -> if (a >= TABLE) { off = a - TABLE; n = l / 6 } else if (off >= 0) { if (n > 0 && a >= off) show(minOf(99, (((a - off) / 4096 + 1) * 100 / n).toInt())) } else show(minOf(99, (b * 100L / 620000).toInt())) }) { k, all -> if (all > 0) show(minOf(99, k * 100 / all)) }
        w.close(); return e }
    private fun back(fw: Fw): String { step("RESTARTING", 99); Thread.sleep(rest)
        val d = wait(40000) { !it.loader } ?: throw Fault("WRITTEN, BUT THE FM-1 DID NOT COME BACK. SWITCH IT OFF AND ON")
        val end = now() + 10000; while (d.id.text != fw.product && fw.product.startsWith(d.id.text) && now() < end) { Thread.sleep(500); query(d.wire, FULL, 1500)?.let { if (it.text.startsWith(d.id.text)) d.id = it } }; d.wire.close()
        if (d.id.text != fw.product && !(d.id.short && fw.product.startsWith(d.id.text))) throw Fault("THE FM-1 SAYS IT IS STILL ${d.id.text}. INSTALL AGAIN"); return d.id.text }

    /** the whole of it: what the FM-1 says it is afterwards. A Fault says, in words for the screen, what went wrong */
    fun install(fw: Fw): String { step("LOOKING FOR THE FM-1", 0)
        val d = find { true } ?: run { greet(); find { true } } ?: throw Fault(if (cable.ports().isEmpty()) "NO FM-1 ON THE CABLE. PLUG IT IN AND SWITCH IT ON" else "THE FM-1 DOES NOT ANSWER. CLOSE OTHER MUSIC APPS, UNPLUG IT AND PLUG IT IN AGAIN")
        before = cable.ports().keys
        if (d.id.loader) {                                             // cut off before: on from there
            if (!fw.stock && d.id.mvave) { d.wire.close(); throw Fault("THE FM-1 WAITS FOR M-VAVE'S OWN FIRMWARE: CHOOSE THEIR FILE FIRST. NOTHING WAS WRITTEN") }
            val e = write(d, fw); if (!e.done) throw Fault("THE WRITING STOPPED. PLUG THE FM-1 IN AGAIN AND PRESS INSTALL: IT GOES ON FROM THERE"); return back(fw) }
        if (d.id.model != "FM-1") { d.wire.close(); if (d.id.open) throw Fault("M-VAVE'S OPEN FIRMWARE IS ON IT: PUT THEIR OWN BACK FIRST, WITH A COMPUTER"); throw Fault("THIS IS ${d.id.text}, NOT AN FM-1") }
        if (d.id.open) { d.wire.close(); throw Fault("M-VAVE'S OPEN FIRMWARE IS ON IT: PUT THEIR OWN BACK FIRST, WITH A COMPUTER") }
        step("CHECKING", 1); d.wire.send(UPGRADE); Thread.sleep(minOf(2000, rest))
        val a = serve(d.wire, fw.image, 0xE0000000L, 8000, false, false, { b, _, _ -> step("CHECKING", minOf(10, 1 + b / 6000)) }); d.wire.close()
        if (!a.done) throw Fault(if (a.lost) "THE CABLE CAME OUT. NOTHING WAS WRITTEN: TRY AGAIN" else "THE FM-1 STOPPED ASKING. NOTHING WAS WRITTEN: SWITCH IT OFF AND ON AND TRY AGAIN")
        step("GETTING READY TO WRITE", 11); Thread.sleep(rest)
        val o = wait(30000) { it.loader } ?: throw Fault("THE FM-1 IS READY TO BE WRITTEN BUT IS NOT SEEN. UNPLUG IT, PLUG IT IN AND PRESS INSTALL AGAIN")
        if (!write(o, fw).done) throw Fault("THE WRITING STOPPED. PLUG THE FM-1 IN AGAIN AND PRESS INSTALL: IT GOES ON FROM THERE")
        return back(fw) }

    companion object {
        private val NAMES = listOf("fm-1", "fm1", "felucca", "ota", "composite", "sinco", "usb-midi", "optimist", "sloop", "melodee", "loom-8", "loom8", "triode")
        private const val TABLE = 0xD0000000L
        private val ASK = intArrayOf(0xF0, 0, 0x32, 0x45, 0, 0, 0, 0x40, 0x7F, 0xF7); private val FULL = intArrayOf(0xF0, 0, 0x32, 0x45, 8, 0, 0, 0x40, 0, 0x7E, 1, 0xF7); private val UPGRADE = intArrayOf(0xF0, 0x22, 0x24, 0x35, 0x7F, 0xF7)
        private fun pack(b: IntArray, n: Int): IntArray { val o = IntArray((n * 8 + 6) / 7 + 2); o[0] = 0xF0; var k = 1; var acc = 0; var nb = 0; for (i in 0 until n) { acc = acc or (b[i] and 255 shl nb); nb += 8; while (nb >= 7) { o[k++] = acc and 127; acc = acc ushr 7; nb -= 7 } }; if (nb > 0) o[k++] = acc and 127; o[k++] = 0xF7; return o.copyOf(k) }
        fun unpack(s: IntArray): IntArray { val o = IntArray(s.size * 7 / 8); var k = 0; var acc = 0; var nb = 0; for (b in s) { acc = acc or (b and 127 shl nb); nb += 7; if (nb >= 8) { o[k++] = acc and 255; acc = acc ushr 8; nb -= 8 } }; return o }
        private fun close(b: IntArray, n: Int): IntArray { var s = 0; for (i in 6 until n) s += b[i]; b[n] = s.inv() and 255; return pack(b, n + 1) }
        fun frame(cmd: Int, v: IntArray): IntArray { val b = IntArray(7 + v.size); b[1] = 0x59; b[2] = cmd; b[3] = v.size and 255; b[4] = v.size shr 8; v.copyInto(b, 6); return close(b, 6 + v.size) }
        private fun answer(addr: Long, d: ByteArray, fl: Int): IntArray { val b = IntArray(15 + d.size); val n = d.size + 8; b[1] = 0x59; b[2] = 0x30; b[3] = n and 255; b[4] = n shr 8; b[6] = fl; for (i in 0..3) b[7 + i] = (addr shr 8 * i and 255).toInt(); b[11] = d.size and 255; b[12] = d.size shr 8; for (i in d.indices) b[14 + i] = d[i].toInt() and 255; return close(b, 14 + d.size) }
        private fun ok(u: IntArray, n: Int): Boolean { var s = 0; for (i in 6 until n) s += u[i]; return s.inv() and 255 == u[n] }
        private fun req(u: IntArray): Req? = if (u.size != 15 || u[0] != 0 || u[1] != 0x59 || u[2] != 0x30 || !ok(u, 14)) null else Req(u[6], u[7].toLong() or (u[8].toLong() shl 8) or (u[9].toLong() shl 16) or (u[10].toLong() shl 24), u[11] or (u[12] shl 8) or (u[13] shl 16))
        fun body(u: IntArray): IntArray? { if (u.size < 7 || u[0] != 0 || u[1] != 0x59) return null; val n = u[3] or (u[4] shl 8) or (u[5] shl 16); return if (u.size != 7 + n || !ok(u, 6 + n)) null else u.copyOfRange(6, 6 + n) }
        fun table(im: ByteArray, off: Int, n: Int): ByteArray { val o = ByteArray(n * 6); for (k in 0 until n) { val a = off + k * 4096; val c = Fw.crc16(im, a, a + 4096); val z = CRC32().apply { update(im, a, 4096) }.value; o[k * 6] = c.toByte(); o[k * 6 + 1] = (c shr 8).toByte(); for (i in 0..3) o[k * 6 + 2 + i] = (z shr 8 * i).toByte() }; return o }
    }
}
