// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode
import org.junit.*
import org.junit.Assert.*
import java.io.*

/** The app's installer against the FM-1's own update code (chip/ota.c, loader/ldr_core.c) on pipes, a flash in a file between them. */
class InstallTest {
    private val root = File("../.."); private val tmp = File("/tmp/triode-install").also { it.deleteRecursively(); it.mkdirs() }
    private val new = File(root, "app/build/triode.fwsc"); private val old = File(System.getenv("TRIODE_OLD_FWSC") ?: "/home/claude/w8/repo/app/build/scan-8-1.3.0.fwsc")
    private fun run(vararg a: String) { val p = ProcessBuilder(*a).redirectErrorStream(true).start(); val s = p.inputStream.bufferedReader().readText(); assertEquals(s, 0, p.waitFor()) }
    private fun cc(out: String, src: String, vararg d: String): String { val f = File(tmp, out); run("cc", "-std=c11", "-D_DEFAULT_SOURCE", "-O1", "-w", "-I${root}/base/bsp/chip", *d, "$root/$src", "-o", f.path); return f.path }
    /** an FM-1 on a cable: its firmware, then the loader, then what is in the flash; a new port each time */
    private inner class Fm1(val app: String, val ldr: String, val after: String, val nor: File) : Cable { var stage = 0; var id = 1; @Volatile var up = 0L; var cut = Int.MAX_VALUE; var frames = 0; var biggest = 0; val log = ArrayList<String>(); private var pr: Process? = null
        init { boot(0) }
        fun boot(s: Int) { stage = s; id++; val x = arrayOf(app, ldr, after)[s]; pr = ProcessBuilder(x, "run", nor.path).redirectError(File(tmp, "err$id")).also { it.environment()["LDR_PIPE_TRY_MS"] = "3000" }.start(); up = System.nanoTime() + 200_000_000 }
        override fun ports() = if (pr!!.isAlive && System.nanoTime() > up) mapOf(id to arrayOf("SCAN-8 FM-1", "Felucca Update", "TRIODE FM-1")[stage]) else { if (!pr!!.isAlive && pr!!.exitValue() == 0) boot(stage + 1); emptyMap() }
        fun kill() { pr!!.destroyForcibly().waitFor() }
        override fun open(id: Int): Wire? { val p = pr!!; if (id != this.id || !p.isAlive) return null; val st = stage
            val w = object : Wire() { @Volatile var open = true; override val lost get() = !p.isAlive
                override fun put(b: ByteArray) { biggest = maxOf(biggest, b.size); if (!p.isAlive) throw IOException(); if (st == 1 && ++frames > cut) { cut = Int.MAX_VALUE; p.destroyForcibly().waitFor(); throw IOException() }; p.outputStream.write(b); p.outputStream.flush() }
                override fun close() { open = false } }
            Thread { val b = ByteArray(37); try { while (w.open) { if (p.inputStream.available() == 0) { Thread.sleep(0, 200000); if (!p.isAlive) break; continue }; val n = p.inputStream.read(b); if (n < 0) break; w.feed(b, 0, n) } } catch (_: IOException) {} }.apply { isDaemon = true; start() }
            return w } }
    private fun flash(fw: Fw): Int { for (i in 0 until 8) { val e = fw.image.copyOfRange(64 + 80 * i, 144 + 80 * i); var k = 0xFFFF; for (j in e.indices) { e[j] = (e[j].toInt() xor k).toByte(); k = (k shl 1 xor (if (k and 0x8000 != 0) 0x1021 else 0)) and 0xFFFF }; if (Fw.u16(e, 0) == 0) return Fw.u32(e, 8).toInt() }; error("no flash.bin") }

    @Test fun install() { Assume.assumeTrue("no ${old.path}", old.exists()); val fw = Fw(new.readBytes()); val was = Fw(old.readBytes()); println("${was.product} -> ${fw.product}"); assertTrue(fw.loader)
        val app = cc("app", "tests/fm1_pipe.c", "-DFELUCCA_ID=\"${was.product}\""); val after = cc("after", "tests/fm1_pipe.c", "-DFELUCCA_ID=\"${fw.product}\"")
        val at = flash(fw)
        for (kind in listOf("fast", "classic", "cut")) { val ldr = if (kind == "classic") cc("ldr0", "base/bsp/tests/ldr_pipe.c") else cc("ldr1", "base/bsp/tests/ldr_pipe.c", "-DLDR_FAST_CHUNK=4096u", "-DOTA_FRAME_MAX=4200u")
            val nor = File(tmp, "$kind.nor"); run(app, "init", nor.path, old.path); val head = nor.readBytes().copyOf(0x4000); val f = Fm1(app, ldr, after, nor); Thread.sleep(300); val steps = ArrayList<Pair<String, Int>>(); val ins = Installer(f, 0, 300, false) { a, b -> steps += a to b }
            if (kind == "cut") { f.cut = 40; try { ins.install(fw); fail() } catch (e: Fault) { println("  cut: ${e.message}") }; f.boot(1); Thread.sleep(300) }
            val t = System.nanoTime(); val r = (if (kind == "cut") Installer(f, 0, 300, false) { a, b -> steps += a to b } else ins).install(fw)
            println("  $kind: $r in ${(System.nanoTime() - t) / 1000000} ms, biggest message ${f.biggest}, ${steps.map { it.first }.distinct()}, last ${steps.last()}")
            assertEquals(fw.product, r); val n = nor.readBytes(); assertArrayEquals("the app", fw.image.copyOfRange(at + 0x4000, at + 0x93000), n.copyOfRange(0x4000, 0x93000)); assertArrayEquals("the head untouched", head, n.copyOf(0x4000)); if (kind != "cut") assertTrue(steps.zipWithNext().all { it.second.second >= it.first.second }); if (kind != "cut") assertEquals(kind == "fast", ins.fast); f.kill() } }
    @Test fun files() { val b = new.readBytes(); fun bad(d: ByteArray) = try { Fw(d); false } catch (e: Fault) { true }
        assertTrue(bad(ByteArray(10))); assertTrue(bad(ByteArray(700000))); assertTrue(bad(b.copyOf(b.size - 5000))); assertTrue(bad(b.copyOf().also { it[300000] = (it[300000] + 1).toByte() })); assertFalse(bad(b)) }
    @Test fun nothingThere() { val c = object : Cable { override fun ports() = emptyMap<Int, String>(); override fun open(id: Int): Wire? = null }; try { Installer(c, 0, 10, false) { _, _ -> }.install(Fw(new.readBytes())); fail() } catch (e: Fault) { assertTrue(e.message!!.contains("NO FM-1")) }
        assertEquals("f0003245190000400000203807f7", Installer.frame(0x31, intArrayOf(1, 0, 16)).joinToString("") { "%02x".format(it) }); val d = ByteArray(8192) { ((it * 31) xor (it shr 8)).toByte() }; assertEquals("6204a25f925f5cc59b283583", Installer.table(d, 0, 2).joinToString("") { "%02x".format(it) }) }
}
