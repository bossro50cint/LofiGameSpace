package com.lofi.gamespace.shell

import android.os.Process
import com.lofi.gamespace.triggers.TouchProtocol
import kotlin.system.exitProcess

/** تعمل في عملية منفصلة يشغّلها Shizuku. تنفّذ الأوامر مباشرة بدون sh */
class ShellService : IShellService.Stub() {

    private var touch: TouchInjector? = null

    override fun destroy() {
        closeTouch()
        exitProcess(0)
    }

    override fun run(command: Array<String>): String = try {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        // حجم الرسالة بين العمليتين محدود
        "${process.waitFor()}\n${output.take(MAX_OUTPUT)}"
    } catch (e: Exception) {
        "-1\n${e.message}"
    }

    /** يعيد "ok" أو سبب الفشل */
    @Synchronized
    override fun openTouch(): String = try {
        if (touch != null) {
            "ok"
        } else {
            val device = TouchProtocol.findTouchDevice(run(arrayOf("getevent", "-lp")))
            if (device == null) {
                "no touchscreen found"
            } else {
                touch = TouchInjector(device, Process.is64Bit())
                "ok"
            }
        }
    } catch (e: Exception) {
        e.message ?: "error"
    }

    @Synchronized
    override fun touch(finger: Int, down: Boolean, u: Float, v: Float, rotation: Int) {
        try {
            if (down) touch?.down(finger, u, v, rotation) else touch?.up(finger)
        } catch (e: Exception) {
            // رفض النظام الكتابة
        }
    }

    @Synchronized
    override fun closeTouch() {
        try {
            touch?.close()
        } catch (e: Exception) {
            // الشاشة لم تعد متاحة
        }
        touch = null
    }

    private companion object {
        const val MAX_OUTPUT = 300_000
    }
}
