// SPDX-License-Identifier: MPL-2.0
package hr.juso.triode

import android.content.Context
import android.media.midi.*
import android.os.*
import java.util.concurrent.*

/** The FM-1 on the USB cable, as Android's MIDI service sees it. */
class Usb(ctx: Context, private val link: () -> Link) {
    private val mm: MidiManager? = ctx.getSystemService(MidiManager::class.java)
    private val th = HandlerThread("midi", Process.THREAD_PRIORITY_URGENT_AUDIO).also { it.start() }; private val h = Handler(th.looper)
    private var dev: MidiDevice? = null; private var inp: MidiInputPort? = null; private var outp: MidiOutputPort? = null; private var id = -1; private var lookAt = 0L
    /** the FM-1 is on the cable, but another app (the installer's browser tab, say) has hold of it */
    @Volatile var busy = false; private set
    @Volatile private var openAt = 0L
    /** on the cable, open, and saying nothing: another firmware is on it */
    val silent get() = openAt != 0L && !link().connected && SystemClock.elapsedRealtime() - openAt > 2500
    @Volatile private var want = true
    @Volatile private var lent = false
    /** let go for the installer, which speaks to the FM-1 by itself; returns when the port is free */
    fun lend(on: Boolean) { if (on) { lent = true; val l = CountDownLatch(1); h.post { busy = false; drop(); l.countDown() }; l.await(2, TimeUnit.SECONDS) } else { lent = false; lookAt = 0L } }
    /** in the background the FM-1 is let go, so that the installer's page (or another app) can have it */
    fun front(on: Boolean) { want = on; h.post { if (on) { lookAt = 0L } else { busy = false; drop() } } }
    private val rx = object : MidiReceiver() { override fun onSend(m: ByteArray, off: Int, n: Int, t: Long) = link().receive(m, off, n) }
    fun send(b: ByteArray) { try { inp?.send(b, 0, b.size) } catch (e: java.io.IOException) { h.post { drop() } } }
    private val cb = object : MidiManager.DeviceCallback() { override fun onDeviceAdded(i: MidiDeviceInfo) { h.post { take(i) } }; override fun onDeviceRemoved(i: MidiDeviceInfo) { h.post { busy = false; if (i.id == id) drop() } } }
    private fun name(i: MidiDeviceInfo) = listOf(MidiDeviceInfo.PROPERTY_NAME, MidiDeviceInfo.PROPERTY_PRODUCT, MidiDeviceInfo.PROPERTY_MANUFACTURER).joinToString(" ") { i.properties.getString(it) ?: "" }.uppercase()
    private fun take(i: MidiDeviceInfo) { if (!want || lent || dev != null || i.type != MidiDeviceInfo.TYPE_USB || i.inputPortCount == 0 || i.outputPortCount == 0) return; val n = name(i); if ("TRIODE" !in n && "FM-1" !in n && "FM1" !in n) return
        id = i.id; mm?.openDevice(i, { d -> if (d == null) { id = -1; return@openDevice }; dev = d; inp = d.openInputPort(0); outp = d.openOutputPort(0); outp?.connect(rx); if (inp == null || outp == null) { busy = true; drop() } else { busy = false; if (!want || lent) drop() else { openAt = SystemClock.elapsedRealtime(); link().open() } } }, h) }
    private fun drop() { link().close(); try { outp?.disconnect(rx); inp?.close(); outp?.close(); dev?.close() } catch (_: java.io.IOException) {}; dev = null; inp = null; outp = null; id = -1; openAt = 0L; link().onChange() }
    private val tick = object : Runnable { override fun run() { if (dev != null) link().tick() else { val t = SystemClock.elapsedRealtime(); if (t - lookAt > 1500) { lookAt = t; look() } }; h.postDelayed(this, if (dev != null) 5L else 200L) } }
    @Suppress("DEPRECATION") private fun look() { if (id == -1) mm?.devices?.forEach { take(it) } }
    fun start() { val m = mm ?: return; m.registerDeviceCallback(cb, h); h.post { look() }; h.post(tick) }
    fun stop() { mm?.unregisterDeviceCallback(cb); h.removeCallbacks(tick); h.post { drop(); th.quitSafely() } }
}

/** every USB MIDI port there is, for the installer: it asks each who it is */
class UsbCable(ctx: Context) : Cable {
    private val mm: MidiManager? = ctx.getSystemService(MidiManager::class.java); private val th = HandlerThread("install").also { it.start() }; private val h = Handler(th.looper)
    @Suppress("DEPRECATION") private fun all() = mm?.devices?.filter { it.type == MidiDeviceInfo.TYPE_USB && it.inputPortCount > 0 && it.outputPortCount > 0 } ?: emptyList()
    override fun ports() = all().associate { i -> i.id to listOf(MidiDeviceInfo.PROPERTY_NAME, MidiDeviceInfo.PROPERTY_PRODUCT, MidiDeviceInfo.PROPERTY_MANUFACTURER).joinToString(" ") { i.properties.getString(it) ?: "" } }
    override fun open(id: Int): Wire? { val i = all().firstOrNull { it.id == id } ?: return null; val box = ArrayBlockingQueue<Array<MidiDevice?>>(1); val late = java.util.concurrent.atomic.AtomicBoolean()
        mm!!.openDevice(i, { d -> if (late.get()) try { d?.close() } catch (_: java.io.IOException) {} else box.offer(arrayOf(d)) }, h)
        val d = box.poll(4, TimeUnit.SECONDS)?.get(0) ?: run { late.set(true); return null }
        val inp = d.openInputPort(0); val out = d.openOutputPort(0); if (inp == null || out == null) { try { inp?.close(); out?.close(); d.close() } catch (_: java.io.IOException) {}; return null }
        return object : Wire() { private val rx = object : MidiReceiver() { override fun onSend(m: ByteArray, off: Int, n: Int, t: Long) = feed(m, off, n) }.also { out.connect(it) }
            override val lost get() = all().none { it.id == id }
            override fun put(b: ByteArray) = inp.send(b, 0, b.size)
            override fun close() { try { out.disconnect(rx); inp.close(); out.close(); d.close() } catch (_: java.io.IOException) {} } } }
    fun stop() { th.quitSafely() }
}
