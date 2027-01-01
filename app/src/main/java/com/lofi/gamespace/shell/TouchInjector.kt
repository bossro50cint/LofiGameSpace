package com.lofi.gamespace.shell

import com.lofi.gamespace.triggers.InputEvent
import com.lofi.gamespace.triggers.TouchDevice
import com.lofi.gamespace.triggers.TouchProtocol
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

/**
 * يضيف "أصابع" إلى شاشة اللمس الحقيقية، فيراها النظام كأنها من نفس الشاشة
 * ولا يُلغي لمسة إصبعك. يعمل داخل عملية Shizuku فقط.
 */
class TouchInjector(private val device: TouchDevice, private val is64Bit: Boolean) {

    private val output = FileOutputStream(device.path)
    private val input = FileInputStream(device.path)

    /** الأزرار المضغوطة الآن */
    private val held = HashSet<Int>()

    /** خانات أصابعك الحقيقية */
    private val others = HashSet<Int>()
    private var readSlot = 0
    private var nextId = 0

    @Volatile
    private var closed = false

    init {
        Thread(::watch, "touch-watch").apply { isDaemon = true }.start()
    }

    // آخر الخانات حتى لا تصطدم بأصابعك التي تأخذ الأولى
    private fun slotOf(finger: Int) = device.maxSlot - finger

    @Synchronized
    fun down(finger: Int, u: Float, v: Float, rotation: Int) {
        if (closed || finger in held) return
        val (x, y) = TouchProtocol.toRaw(u, v, rotation, device)
        nextId = (nextId + 1) % 500
        held += finger
        write(TouchProtocol.down(device, slotOf(finger), device.maxTrackingId - 1 - nextId, x, y))
    }

    @Synchronized
    fun up(finger: Int) {
        if (!held.remove(finger)) return
        write(TouchProtocol.up(device, slotOf(finger), held.isEmpty() && others.isEmpty()))
    }

    @Synchronized
    fun close() {
        if (closed) return
        held.toList().forEach { up(it) }
        closed = true
        try {
            output.close()
            input.close()
        } catch (e: IOException) {
            // لا شيء نفعله
        }
    }

    private fun write(events: List<InputEvent>) {
        output.write(TouchProtocol.encode(events, is64Bit))
    }

    /** يقرأ أحداث الشاشة ليعرف أين أصابعك الحقيقية */
    private fun watch() {
        val buffer = ByteArray(TouchProtocol.eventSize(is64Bit) * 64)
        try {
            while (!closed) {
                val length = input.read(buffer)
                if (length <= 0) break
                TouchProtocol.decode(buffer, length, is64Bit).forEach(::observe)
            }
        } catch (e: IOException) {
            // أُغلق الجهاز
        }
    }

    @Synchronized
    private fun observe(event: InputEvent) {
        if (closed) return
        val ours = readSlot > device.maxSlot - 2
        when {
            event.type == TouchProtocol.EV_ABS && event.code == TouchProtocol.ABS_MT_SLOT -> readSlot = event.value
            event.type == TouchProtocol.EV_ABS && event.code == TouchProtocol.ABS_MT_TRACKING_ID && !ours ->
                if (event.value >= 0) others += readSlot else others -= readSlot
            // رفعتَ آخر إصبع لك والزر ما زال مضغوطًا: نبقي اللمسة
            event.type == TouchProtocol.EV_KEY && event.code == TouchProtocol.BTN_TOUCH &&
                event.value == 0 && held.isNotEmpty() -> write(
                listOf(
                    InputEvent(TouchProtocol.EV_KEY, TouchProtocol.BTN_TOUCH, 1),
                    InputEvent(TouchProtocol.EV_SYN, TouchProtocol.SYN_REPORT, 0)
                )
            )
        }
    }
}
