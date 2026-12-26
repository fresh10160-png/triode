// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode
import android.app.Application
import android.graphics.*
import android.view.MotionEvent
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.*

/** The app's panel against the FM-1's own firmware in the simulator, over the link's real bytes. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = Application::class) @GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiTest {
    private val dir = File("/tmp/uit").also { it.mkdirs() }
    private inner class H : Host { var n = ""; var shelf = listOf("Dubby", "House 2"); override fun importFile() { n = "in" }; override fun exportFile() { n = "out" }; override fun rename() { n = "name" }; override fun monitor(on: Boolean) { n = "mon" }; override fun record(on: Boolean) { n = "rec" }; override fun buzz() {}; override fun install() { n = "install" }; override fun bundled() = "TRIODE 0.6.0"; override fun kept() = shelf }
    private val host = H(); private lateinit var v: Panel; private lateinit var s: Sim; private var U = 1f; private var T = 1000L
    private fun open(w: Int, h: Int, live: Boolean = true) { s = Sim(); s.run(400); if (live) { s.link.open(); s.run(1500) }; v = Panel(RuntimeEnvironment.getApplication(), s.link, host); size(w, h) }
    private fun size(w: Int, h: Int) { v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, 1 shl 30), android.view.View.MeasureSpec.makeMeasureSpec(h, 1 shl 30)); v.layout(0, 0, w, h); U = h / 400f }
    private fun shot(n: String) { val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File(dir, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun ev(a: Int, x: Float, y: Float) { T += 16; val e = MotionEvent.obtain(1000, T, a, x, y, 0); v.onTouchEvent(e); e.recycle() }
    private fun tap(p: Pair<Float, Float>) { ev(0, p.first, p.second); s.run(20); ev(1, p.first, p.second); s.run(100) }
    private fun drag(x: Float, y: Float, x2: Float, y2: Float) { ev(0, x, y); for (i in 1..20) { ev(2, x + (x2 - x) * i / 20, y + (y2 - y) * i / 20); if (i % 4 == 0) s.run(10) }; ev(1, x2, y2); s.run(120) }
    private fun btn(n: String) = v.find(n) ?: error("no button $n")
    private fun tapMenu(n: String) { val m = wd().first { it.w > 100 && it.y == 98f }; for (yy in 0..6) for (xx in 0..5) { val x = (m.x + (xx + .4f) * m.w / 6) * U; val y = (m.y + 4 + yy * 7.6f) * U; val o = v.itemName(); ev(0, x, y); ev(1, x, y); if (v.itemName() == n) return }; error("no $n in the menu") }
    private fun turn(a: Float) { val w = wd().first { it is Panel.Dial } as Panel.Dial; val r = w.rad * .8f; ev(0, (w.cx + r) * U, w.cy * U); for (i in 1..16) { val q = a * i / 16; ev(2, (w.cx + r * Math.cos(q.toDouble()).toFloat()) * U, (w.cy + r * Math.sin(q.toDouble()).toFloat()) * U) }; ev(1, 0f, 0f); s.run(100) }
    private fun q(part: Int, k: Int) = Pattern.u(s.link.pat, Pattern.q(part, k))
    private var fin = 0
    @Suppress("UNCHECKED_CAST") private fun wd() = Panel::class.java.getDeclaredField("wd").apply { isAccessible = true }.get(v) as List<Panel.Wg>
    private fun knob(at: Int): Pair<Float, Float> { for (w in wd()) { val k = w as? Panel.Pot ?: continue; if (k.q()?.at == at) return (w.x + w.w / 2) * U to (w.y + w.h * .4f) * U }; error("no knob") }
    private fun good() = assertTrue(s.bad.toString(), s.bad.isEmpty())

    @Test fun panel() { open(2400, 1080); assertTrue(s.link.live); s.run(900); assertEquals(s.link.names[0], Pattern.name(s.link.pat)); assertTrue(s.link.names[0]!!.isNotEmpty()); shot("0drum")
        tap(v.partKey(9)); s.expect("part", 9); shot("1synth")
        val a = q(9, Q.CUT); knob(Pattern.q(9, Q.CUT)).let { drag(it.first, it.second, it.first, it.second + 80 * U) }; assertTrue(q(9, Q.CUT) < a - 20); s.expect("q${Q.CUT}", q(9, Q.CUT))
        v.partKey(3).let { tap(it) }; s.expect("part", 3); val on = Pattern.on(s.link.pat, 3, 2); tap(v.stepAt(2)); assertEquals(!on, Pattern.on(s.link.pat, 3, 2)); s.expect("step2", if (on) 0 else 1)
        tap(v.playKey()); s.run(700); s.expect("playing", 1); assertTrue(s.link.status!!.playing); tap(v.partKey(0)); s.run(300); shot("2play"); good()
        tap(btn("MUTE")); tap(v.partKey(0)); s.expect("mute", 1); shot("3mute"); tap(v.partKey(0)); s.expect("mute", 0); tap(btn("MUTE"))
        // the dial: a quarter turn on TEMPO; the menu; WRITE and what STOP lets go
        val t0 = Params.bpm.get(s.link.pat); tapMenu("TEMPO"); shot("3tempo"); turn(1.6f); assertTrue(Params.bpm.get(s.link.pat) > t0 + 30); s.run(100); s.expect("bpm", Params.bpm.get(s.link.pat)); shot("3tempo2")
        s.link.select(1); s.run(9000); assertEquals(s.link.names[1], Pattern.name(s.link.pat)); tap(v.partKey(9)); shot("4acid"); s.expect("pat", 1); good()
        s.cmd("shot a_fm1.png"); s.run(20); s.close() }
    @Test fun pages() { open(2400, 1080); tap(v.partKey(9)); v.page = Panel.Page.PATTERNS; s.run(800); shot("5patterns"); tap(btn("PHONE")); shot("5phone"); host.shelf = listOf("Dubby", "House 2") + (0 until 256).map { "EMX " + "ABCD"[it / 64] + "%02d Pattern".format(it % 64 + 1) }; v.shelf(); tap(btn(">")); shot("5emx"); host.shelf = emptyList(); v.build(); shot("5none"); v.page = Panel.Page.SETUP; shot("6setup"); v.page = Panel.Page.NOTES; shot("7notes")
        s.link.select(13); s.run(400); v.page = Panel.Page.NOTES; val n0 = (0 until 32).count { Pattern.note(s.link.pat, 9, it) != 0 }; drag(700 * 1f, 40 * U + 100 * U, 900f, 140 * U); assertEquals(n0 + 1, (0 until 32).count { Pattern.note(s.link.pat, 9, it) != 0 }); shot("7lofi"); tap(v.partKey(0)); v.page = Panel.Page.NOTES; shot("7drums")
        tap(v.partKey(9)); v.page = Panel.Page.MOTION; val m0 = Pattern.motions(s.link.pat); drag(1250f, 205 * U, 2300f, 60 * U); assertEquals(m0 + 1, Pattern.motions(s.link.pat)); shot("8motion"); val i = Pattern.motion(s.link.pat, 9, Q.CUT); assertTrue(i >= 0); assertTrue(Pattern.u(s.link.pat, O.MOT + i * 128 + 56) > Pattern.u(s.link.pat, O.MOT + i * 128 + 36) + 40)
        v.page = Panel.Page.SONG; s.run(300); assertTrue("song 1 is there from the start", (s.link.songs[0]?.size ?: 0) > 8); shot("9first"); s.link.putSong(0, IntArray(0)); s.run(100); v.build(); tap(btn("ADD A14")); s.link.select(2); s.run(300); tap(btn("ADD A03")); s.run(200); assertEquals(4, s.link.songs[0]!!.size); tap(btn("PLAY AS A SONG")); s.run(500); s.expect("song", 1); assertTrue(s.link.status!!.playing); shot("9song"); s.link.askSong(0); s.run(100); assertEquals(4, s.link.songs[0]!!.size); s.link.song(0); s.link.play(0); s.run(100)
        v.page = Panel.Page.SOUND; v.usbIn = true; v.monitoring = true; for (k in v.scope.indices) v.scope[k] = (Math.sin(k * .11) * .5 + Math.sin(k * .31) * .2).toFloat(); shot("10sound"); good()
        s.link.save(5); s.run(1500); val fa = s.link.status!!.fact; s.expect("pat", fa + 5); assertEquals(s.link.names[2], s.link.names[fa + 5]); v.page = Panel.Page.PATTERNS; tap(btn("B 1-32")); shot("5user"); s.close() }
    @Test fun play() { open(2400, 1080); tap(v.partKey(9)); tap(btn("KEYBOARD")); val (x, y) = v.stepAt(3); ev(0, x, y); s.run(60); shot("11keys"); assertTrue(s.link.status!!.sounding shr 9 and 1 == 1); ev(1, x, y); s.run(60)
        ev(0, 35 * U, 330 * U); s.run(300); shot("12ribbon"); assertTrue(s.link.status!!.sounding shr 9 and 1 == 1); ev(1, 35 * U, 330 * U); s.run(2500); assertEquals(0, s.link.status!!.sounding shr 9 and 1); good(); s.close() }
    /** every sound of the list, chosen here, is that sound on the FM-1 too */
    @Test fun everySound() { open(2400, 1080); val m = Names.SOUNDQ.size; for (n in 1..Names.SOUND.size) { val t = 9 + n % 5; synchronized(s.link) { Pattern.sound(s.link.pat, t, n) }; s.run(260); assertNotNull("the same on both sides", s.link.holds(s.link.status!!.pat)); for (k in 0 until m - 1) assertEquals(Names.SOUND[n - 1] + " " + k, Names.SOUNDV[(n - 1) * m + k], q(t, Names.SOUNDQ[k])) }; s.run(1500); for (n in Names.SOUND.size - 4..Names.SOUND.size) assertEquals(Names.SOUNDV[(n - 1) * m + 1], q(9 + n % 5, Q.WAVE)); good() }
    @Test fun hands() { open(2400, 1080); tap(v.partKey(0)); tap(btn("PART EDIT")); val w0 = q(0, Q.WAVE); turn(.9f); assertTrue(q(0, Q.WAVE) > w0); shot("13wave")
        tap(btn("SHIFT")); shot("13shift"); tap(v.stepAt(6)); assertTrue(Pattern.on(s.link.pat, 0, 0)); shot("13ask"); tap(btn("WRITE")); assertFalse(Pattern.on(s.link.pat, 0, 0)); s.run(200); s.expect("step0", 0)
        tap(btn("WRITE")); turn(.5f); shot("13write"); tap(btn("WRITE")); s.run(1500); val fa = s.link.status!!.fact; s.expect("pat", fa + 2); assertEquals(s.link.names[0], s.link.names[fa + 2])
        tap(btn("PATTERN SET")); tap(v.stepAt(4)); s.run(300); shot("13set"); tap(btn("STEP EDIT")); tap(btn("PATTERN SET")); tap(v.partKey(9)); tap(v.stepAt(3)); tapMenu("NOTE NO."); turn(.5f); shot("13step"); good()
        tapMenu("BODY"); for (k in 0..3) { turn(.22f); shot("body$k") }; s.close() }
    /** the FM-1's own hands: what is turned there shows here, and both agree to the byte */
    @Test fun fromTheFm1() { open(2400, 1080); s.cmd("turn K2 5"); s.run(300); val a = q(0, Q.PITCH); assertTrue(a != 64); s.expect("q1", a); s.cmd("press PLAY"); s.run(60); s.cmd("release PLAY"); s.run(400); assertTrue(s.link.status!!.playing); assertTrue(s.link.status!!.synced); good(); s.close() }
    @Test fun otherScreens() { open(1920, 1080, false); shot("s169"); tap(300f to 45 * U); assertEquals(Panel.Page.INSTALL, v.page); shot("14install"); tap(btn("INSTALL")); assertEquals("install", host.n); v.firmware("WRITING", 47, true); shot("14writing"); assertTrue(v.back()); assertEquals(Panel.Page.INSTALL, v.page); v.firmware("THE WRITING STOPPED. PLUG THE FM-1 IN AGAIN AND PRESS INSTALL: IT GOES ON FROM THERE", 47, false, true); shot("14bad"); v.firmware("DONE. THE FM-1 RUNS TRIODE 0.2.1", 100, false); shot("14done"); tap(btn("CLOSE")); assertEquals(Panel.Page.PANEL, v.page); s.link.open(); s.run(1500); size(1920, 1080); shot("s169live"); size(2000, 1200); shot("stab"); size(2340, 1080); shot("s195"); s.close() }
    @Test fun icon() { val c = RuntimeEnvironment.getApplication(); val b = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888); val cv = Canvas(b); for (r in intArrayOf(R.drawable.icon_bg)) c.getDrawable(r)!!.let { it.setBounds(0, 0, 432, 432); it.draw(cv) }; File(dir, "icon.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    /** the app itself, with nothing on the cable: the package is in it, and INSTALL says what is missing */
    @Test fun wholeApp() { val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); assertEquals("TRIODE 0.6.0", a.bundled()); val pn = MainActivity::class.java.getDeclaredField("panel").apply { isAccessible = true }.get(a) as Panel; a.install(); assertTrue(pn.fwRun); for (i in 0..100) { if (!pn.fwRun) break; Thread.sleep(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }; assertFalse(pn.fwRun); assertTrue(pn.fwLine, pn.fwLine.startsWith("NO FM-1")) }
    /** what is touched on the phone is under the FM-1's four knobs, and what is turned there moves here */
    @Test fun follow() { open(2400, 1080); fun kn(vararg q: Int) { s.run(150); assertEquals(q.toList(), (0..3).map { s.link.status!!.knob(it) }) }
        tap(v.partKey(9)); kn(Pattern.q(9, Q.SND), Pattern.q(9, Q.CUT), Pattern.q(9, Q.RES), Pattern.q(9, Q.EGT)); shot("15part")
        tap(knob(Pattern.q(9, Q.RES))); kn(Pattern.q(9, Q.CUT), Pattern.q(9, Q.RES), Pattern.q(9, Q.EGI), Pattern.q(9, Q.DRV)); shot("15filter"); s.cmd("shot b_filter.png")
        val a = q(9, Q.DRV); s.cmd("turn K4 6"); s.run(300); assertTrue(q(9, Q.DRV) != a); turn(.7f)
        tap(knob(O.FX + 1)); kn(O.FX, O.FX + 1, O.FX + 2, Pattern.q(9, Q.SEND)); shot("15fx"); s.cmd("shot b_fx.png"); tap(btn("DEST")); kn(Pattern.q(9, Q.MSPD), Pattern.q(9, Q.MDEP), Pattern.q(9, Q.MTYPE), Pattern.q(9, Q.MDST)); tap(knob(Pattern.q(9, Q.PAN))); kn(Pattern.q(9, Q.GLIDE), Pattern.q(9, Q.EGT), Pattern.q(9, Q.PAN), Pattern.q(9, Q.LEVEL))
        tap(btn("PATTERN")); kn(O.BPM, O.SWING, O.LEN, O.LAST); tap(v.partKey(3)); kn(Pattern.q(3, Q.WAVE), Pattern.q(3, Q.PITCH), Pattern.q(3, Q.EGT), Pattern.q(3, Q.LEVEL)); s.cmd("press ENV"); s.run(50); s.cmd("release ENV"); s.run(200); assertNotEquals(Pattern.q(3, Q.WAVE), s.link.status!!.knob(0))
        // sounds: the window's arrow, the list, and the FM-1's own first knob
        tap(v.partKey(10)); val w = wd().first { it is Panel.SoundWin }; val n0 = q(10, Q.SND); tap((w.x + w.w * .9f) * U to (w.y + 9) * U); assertEquals(n0 + 1, q(10, Q.SND)); s.expect("q${Q.OSC}", q(10, Q.OSC)); s.expect("q${Q.CUT}", q(10, Q.CUT)); tap((w.x + w.w * .5f) * U to (w.y + 9) * U); shot("15sounds"); ev(0, 300f, 90 * U); ev(1, 300f, 90 * U); assertTrue(q(10, Q.SND) != n0 + 1); s.run(100); s.expect("q${Q.CUT}", q(10, Q.CUT)); shot("15sounds2"); ev(0, 300f, 15 * U); ev(1, 300f, 15 * U)
        val n1 = q(10, Q.SND); s.cmd("turn K1 4"); s.run(300); assertTrue(q(10, Q.SND) > n1); s.expect("q${Q.CUT}", q(10, Q.CUT)); tap(v.partKey(0)); tap((w.x + w.w * .5f) * U to (w.y + 9) * U); shot("15drums"); good(); s.close() }
}
