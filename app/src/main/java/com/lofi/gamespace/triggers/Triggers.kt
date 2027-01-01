package com.lofi.gamespace.triggers

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.PowerManager
import android.view.Display
import com.lofi.gamespace.shell.ShizukuShell
import java.util.concurrent.Executors

/** حالة أزرار اللعب: زر خفض الصوت = L1، وزر رفع الصوت = R1. الاستخدام من خيط الواجهة */
object Triggers {
    const val L1 = 0
    const val R1 = 1

    private val executor = Executors.newSingleThreadExecutor()

    var isArmed = false
        private set

    /** اللعبة التي شُغّلت فيها الأزرار، وnull تعني أي تطبيق */
    var target: String? = null
        private set

    var positions = TriggerPositions.DEFAULT

    /** يعيد null عند النجاح، أو سبب الفشل */
    fun arm(context: Context, packageName: String?, at: TriggerPositions, done: (String?) -> Unit) {
        ShizukuShell.call(context, executor, { it.openTouch() }) { result ->
            if (result == "ok") {
                isArmed = true
                target = packageName
                positions = at
                done(null)
            } else {
                done(result ?: "Shizuku")
            }
        }
    }

    fun disarm(context: Context) {
        if (!isArmed) return
        isArmed = false
        target = null
        ShizukuShell.call(context, executor, { it.closeTouch() }) {}
    }

    /** هل نأخذ أزرار الصوت الآن؟ وإلا تبقى للصوت كالعادة */
    fun shouldConsume(context: Context): Boolean {
        if (!isArmed) return false
        // قبل أول خبر من خدمة الوصول لا نعرف التطبيق، فنسمح
        if (target != null && Foreground.current != null && Foreground.current != target) return false
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return power.isInteractive && !keyguard.isKeyguardLocked &&
            audio.mode != AudioManager.MODE_IN_CALL && audio.mode != AudioManager.MODE_RINGTONE
    }

    fun press(context: Context, finger: Int, down: Boolean) {
        val u = if (finger == L1) positions.lx else positions.rx
        val v = if (finger == L1) positions.ly else positions.ry
        val rotation = display(context)?.rotation ?: 0
        ShizukuShell.call(context, executor, { it.touch(finger, down, u, v, rotation) }) {}
    }

    private fun display(context: Context): Display? =
        (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY)

    /** حجم الشاشة الكامل بالبكسل حسب اتجاهها الحالي */
    @Suppress("DEPRECATION")
    fun screenSize(context: Context): Point = Point().also { display(context)?.getRealSize(it) }
}
