// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.text.InputFilter
import android.text.InputType
import android.view.*
import android.widget.EditText
import java.io.File

class MainActivity : Activity(), Host {
    private lateinit var usb: Usb; private lateinit var link: Link; private lateinit var panel: Panel; private lateinit var sound: Sound; private var after: (() -> Unit)? = null; private var backAt = -9999L
    override fun onCreate(b: Bundle?) { super.onCreate(b)
        usb = Usb(this) { link }; link = Link({ usb.send(it) }) { SystemClock.elapsedRealtime() }
        try { val f = File(filesDir, "last.trd"); if (f.length() == O.SIZE.toLong()) f.readBytes().copyInto(link.pat) } catch (_: java.io.IOException) {}       // last seen, until the FM-1 is on the cable
        panel = Panel(this, link, this); link.onChange = { panel.postInvalidateOnAnimation() }; sound = Sound(this) { panel }
        setContentView(panel); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); usb.start(); sound.start(); hide() }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) hide() }
    override fun onPause() { super.onPause(); try { File(filesDir, "last.trd").writeBytes(synchronized(link) { link.pat.copyOf() }) } catch (_: java.io.IOException) {} }
    override fun onDestroy() { sound.stop(); usb.stop(); super.onDestroy() }
    @Suppress("DEPRECATION") private fun hide() { if (Build.VERSION.SDK_INT >= 30) { window.setDecorFitsSystemWindows(false); window.insetsController?.let { it.hide(WindowInsets.Type.systemBars()); it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE } }
        else window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE }
    @Deprecated("") override fun onBackPressed() { if (panel.back()) return; val t = SystemClock.elapsedRealtime(); if (t - backAt < 2000) { @Suppress("DEPRECATION") super.onBackPressed() } else { backAt = t; panel.say("BACK AGAIN TO CLOSE") } }
    override fun busy() = usb.busy
    override fun silent() = usb.silent
    // the FM-1's firmware: the one in this app, or a file the user chose
    private var file: Fw? = null; private var slow = false
    private val inside by lazy { try { Fw(assets.open("triode.fwsc").use { it.readBytes() }) } catch (_: Exception) { null } }
    private val label by lazy { inside?.product?.takeLast(6)?.chunked(2)?.joinToString(".", "TRIODE ") { it.toInt().toString() } ?: "" }
    override fun bundled() = label
    override fun install() { val fw = file ?: inside ?: return; if (panel.fwRun) return; sound.record(false); sound.monitor(false); panel.firmware("LOOKING FOR THE FM-1", 0, true)
        Thread({ val ours = keepOwn(fw); usb.lend(true); val c = UsbCable(this); val ins = Installer(c, slow = slow) { s, n -> panel.firmware(s, n, true) }; var done = ""
            try { val id = ins.install(fw); slow = false; done = if (fw === inside) "DONE. THE FM-1 RUNS $label" else "DONE. THE FM-1 RUNS $id" }
            catch (e: Fault) { if (ins.fast) slow = true; panel.firmware(e.message ?: "", panel.fwPct.coerceAtMost(99), false, true) }      // a phone that loses long messages gets short ones the next time
            catch (e: Exception) { if (ins.fast) slow = true; panel.firmware("THE CABLE CAME OUT. PLUG IT IN AND PRESS INSTALL AGAIN", panel.fwPct.coerceAtMost(99), false, true) }
            finally { c.stop(); usb.lend(false) }
            if (done.isNotEmpty()) { if (ours.isNotEmpty() && fw === inside) { panel.firmware("PUTTING YOUR PATTERNS BACK", 99, true); val n = Moves(link, { Thread.sleep(it) }) { panel.firmware(it, 99, true) }.write(ours); if (n < ours.size) done += ". $n OF YOUR ${ours.size} PATTERNS ARE BACK, ALL ARE UNDER PATTERNS, PHONE" else done += " AND HAS YOUR ${ours.size} PATTERNS" }; panel.firmware(done, 100, false) } }, "install").start() }
    /** what the user made, off the FM-1 before anything is written over it, and onto this phone as well */
    private fun keepOwn(fw: Fw): List<Pair<Int, ByteArray>> { val s = link.status; if (s == null || !link.live) return emptyList()
        if (s.dirty) store("LAST " + Pattern.name(synchronized(link) { link.pat }), synchronized(link) { link.pat.copyOf() }, true)
        if (s.version >= 5 && fw === inside) return emptyList()                 // from 0.5 on they stay where they are
        val l = Moves(link, { Thread.sleep(it) }) { panel.firmware(it, 0, true) }.read(if (s.version >= 3 && fw === inside) 23..29 else 0..127) ?: return emptyList()      // 0.4's B24 to B30 lay where the sounds are now
        for ((k, b) in l) store("B%02d ".format(k + 1) + Pattern.name(b), b, true); return l }
    private fun store(name: String, b: ByteArray, over: Boolean = false): String { val n = name.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "PATTERN" }; var s = n; var i = 2; while (!over && File(lib, "$s.trd").exists()) s = "$n ${i++}"; File(lib, "$s.trd").writeBytes(b); return s }
    /** patterns of a Korg EMX-1: one goes straight onto the panel, a bank onto the phone's shelf */
    private fun emx(l: List<Emx.Got>) { if (l.size == 1) { val g = l[0]; store("EMX " + Pattern.name(g.pat), g.pat, true); take(g.pat); return }
        lib.listFiles { f -> f.name.startsWith("EMX ") }?.forEach { it.delete() }; for (g in l) store("EMX ${g.place} ${Pattern.name(g.pat)}", g.pat, true); panel.shelf(); panel.say("${l.size} EMX PATTERNS ARE ON THE PHONE: TAP ONE") }
    override fun clearEmx() { val n = lib.listFiles { f -> f.name.startsWith("EMX ") }?.count { it.delete() } ?: 0; panel.say("$n EMX PATTERNS DELETED FROM THE PHONE") }
    override fun pickFirmware() { if (file != null) { file = null; panel.fwName = ""; panel.firmware("", 0, false); return }; try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 3) } catch (e: ActivityNotFoundException) { panel.say("NO FILE PICKER ON THIS PHONE") } }
    override fun onStart() { super.onStart(); usb.front(true) }
    override fun onStop() { if (!panel.monitoring && !panel.recording && !panel.fwRun) usb.front(false); super.onStop() }
    override fun buzz() { panel.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY) }
    override fun finish(set: Int): Int { val s = getSharedPreferences("panel", MODE_PRIVATE); if (set >= 0) s.edit().putInt("body", set).apply(); return s.getInt("body", 0) }
    // patterns kept on the phone, a file each
    private val lib get() = File(filesDir, "patterns").also { it.mkdirs() }
    override fun kept() = lib.list()?.map { it.removeSuffix(".trd") }?.sorted() ?: emptyList()
    override fun keep() { val d = synchronized(link) { link.pat.copyOf() }; try { panel.say("KEPT AS " + store(Pattern.name(d), d)) } catch (e: java.io.IOException) { panel.say("COULD NOT KEEP IT") } }
    override fun fetch(name: String) { try { take(File(lib, "$name.trd").readBytes()) } catch (e: java.io.IOException) { panel.say("COULD NOT READ IT") } }
    override fun forget(name: String) { File(lib, "$name.trd").delete() }
    private fun take(b: ByteArray) { if (b.size != O.SIZE || b[0].toInt() != 0x54 || b[1].toInt() != 0x52 || b[2].toInt() != 0x44) { panel.say("NOT A TRIODE OR EMX-1 PATTERN"); return }; synchronized(link) { b.copyInto(link.pat, 4, 4) }; panel.say("LOADED " + Pattern.name(b)); panel.build() }
    override fun importFile() { try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1) } catch (e: ActivityNotFoundException) { panel.say("NO FILE PICKER ON THIS PHONE") } }
    override fun exportFile() { try { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, Pattern.name(link.pat).ifEmpty { "pattern" } + ".trd"), 2) } catch (e: ActivityNotFoundException) { panel.say("NO FILE PICKER ON THIS PHONE") } }
    @Deprecated("") override fun onActivityResult(q: Int, r: Int, d: Intent?) { @Suppress("DEPRECATION") super.onActivityResult(q, r, d); val u = d?.data ?: return; if (r != RESULT_OK) return
        try { if (q == 3) { try { val f = Fw(contentResolver.openInputStream(u)!!.use { it.readBytes() }); file = f; panel.fwName = f.product + (if (f.stock) "  M-VAVE'S OWN" else ""); panel.firmware("PRESS INSTALL TO PUT IT ON THE FM-1", 0, false) } catch (e: Fault) { panel.firmware(e.message ?: "", 0, false, true) }; return }; if (q == 1) contentResolver.openInputStream(u)!!.use { s -> val o = java.io.ByteArrayOutputStream(); val c = ByteArray(65536); while (o.size() < 32000000) { val k = s.read(c); if (k < 0) break; o.write(c, 0, k) }; val b = o.toByteArray(); val l = if (b.size == O.SIZE) emptyList() else Emx.read(b); if (l.isEmpty()) take(b) else emx(l) } else if (q == 2) { val b = synchronized(link) { link.pat.copyOf() }; contentResolver.openOutputStream(u, "wt")!!.use { it.write(b) }; panel.say("SAVED") } } catch (e: Exception) { panel.say("THAT FILE DID NOT WORK") } }
    override fun rename() { val e = EditText(this).apply { setText(Pattern.name(link.pat)); setSelection(text.length); filters = arrayOf(InputFilter.LengthFilter(8)); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS; imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI }
        AlertDialog.Builder(this).setTitle("Pattern name").setView(e).setPositiveButton("OK") { _, _ -> synchronized(link) { Pattern.setName(link.pat, e.text.toString()) }; panel.invalidate() }.setNegativeButton("Cancel", null).setOnDismissListener { hide() }.show() }
    private fun withMic(f: () -> Unit) { val need = mutableListOf(Manifest.permission.RECORD_AUDIO); if (Build.VERSION.SDK_INT < 29) need += Manifest.permission.WRITE_EXTERNAL_STORAGE; if (need.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) f() else { after = f; requestPermissions(need.toTypedArray(), 7) } }
    override fun onRequestPermissionsResult(q: Int, p: Array<out String>, g: IntArray) { if (q == 7) { if (g.isNotEmpty() && g.all { it == PackageManager.PERMISSION_GRANTED }) after?.invoke() else panel.say("ANDROID CALLS USB SOUND A MICROPHONE: ALLOW IT TO HEAR THE FM-1"); after = null } }
    override fun monitor(on: Boolean) { if (on) withMic { sound.monitor(true) } else sound.monitor(false) }
    override fun record(on: Boolean) { if (on) withMic { sound.record(true) } else sound.record(false) }
}
