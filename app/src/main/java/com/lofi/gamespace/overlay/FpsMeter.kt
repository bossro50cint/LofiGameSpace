package com.lofi.gamespace.overlay

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.lofi.gamespace.R
import com.lofi.gamespace.shell.ShellCommands
import com.lofi.gamespace.shell.ShizukuShell

/** عداد صغير لعدد الإطارات في الثانية، يقرأ من نظام العرض كل ثانية عن طريق Shizuku */
class FpsMeter(private val context: Context, private val onLost: () -> Unit) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var view: TextView? = null
    private var previous: Map<String, Long>? = null
    private var previousTime = 0L
    private var samples = 0

    private val sample = object : Runnable {
        override fun run() {
            ShizukuShell.execute(context, { run ->
                // نمسح السجل أحيانًا لأن النظام يحفظ عددًا محدودًا من الطبقات
                if (samples % CLEAR_EVERY == 0) {
                    run(ShellCommands.fpsEnable)
                    run(ShellCommands.fpsClear)
                    previous = null
                }
                samples++
                ShellCommands.parseFrames(run(ShellCommands.fpsDump).output)
            }) { frames -> show(frames) }
        }
    }

    private fun show(frames: Map<String, Long>?) {
        val text = view ?: return
        if (frames == null) {
            onLost()
            return
        }
        val now = SystemClock.elapsedRealtime()
        val before = previous
        text.text = if (before == null) "FPS …" else {
            "FPS " + ShellCommands.fps(before, frames, now - previousTime, context.packageName)
        }
        previous = frames
        previousTime = now
        handler.postDelayed(sample, INTERVAL_MS)
    }

    /** النص الظاهر الآن */
    val label: String get() = view?.text?.toString().orEmpty()

    fun start() {
        if (view != null) return
        val text = TextView(context)
        text.id = R.id.fpsText
        text.text = "FPS …"
        text.textSize = 13f
        text.typeface = Typeface.MONOSPACE
        text.setTextColor(context.getColor(R.color.neon_red))
        text.setBackgroundResource(R.drawable.bg_key)
        text.setPadding(context.dp(8), context.dp(2), context.dp(8), context.dp(2))
        val params = overlayParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        )
        // أندرويد 12 يحجب اللمس عبر الطبقات التي يزيد وضوحها عن 80%
        params.alpha = 0.8f
        params.x = context.dp(12)
        params.y = context.dp(32)
        windowManager.addView(text, params)
        view = text
        samples = 0
        handler.post(sample)
    }

    fun setHidden(hidden: Boolean) {
        view?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    fun stop() {
        val text = view ?: return
        view = null
        handler.removeCallbacks(sample)
        windowManager.removeView(text)
        ShizukuShell.execute(context, { run -> run(ShellCommands.fpsDisable) }) {}
    }

    private companion object {
        const val INTERVAL_MS = 1000L
        const val CLEAR_EVERY = 60
    }
}
