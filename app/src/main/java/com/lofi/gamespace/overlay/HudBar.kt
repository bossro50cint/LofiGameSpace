package com.lofi.gamespace.overlay

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.lofi.gamespace.PerformanceMonitor
import com.lofi.gamespace.R
import com.lofi.gamespace.shell.ShellCommands
import com.lofi.gamespace.shell.ShizukuShell
import com.lofi.gamespace.shell.ShizukuState
import com.lofi.gamespace.ui.themeColor
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

/**
 * شريط صغير فوق اللعبة. في وضع FPS يعرض الإطارات فقط،
 * وفي وضع المعلومات يضيف الحرارة والبطارية وping. الإطارات تحتاج Shizuku.
 */
class HudBar(private val context: Context, val full: Boolean, private val onLost: () -> Unit) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val monitor = PerformanceMonitor(context)
    private val network = Executors.newSingleThreadExecutor()
    private var view: TextView? = null
    private var previous: Map<String, Long>? = null
    private var previousTime = 0L
    private var samples = 0
    private var fps: String? = null
    private var ping: String = "…"
    private var withFps = false

    private val sample = object : Runnable {
        override fun run() {
            if (full && samples % PING_EVERY == 0) measurePing()
            if (!withFps) {
                samples++
                render()
                handler.postDelayed(this, INTERVAL_MS)
                return
            }
            val number = samples++
            ShizukuShell.execute(context, { run ->
                // نمسح السجل أحيانًا لأن النظام يحفظ عددًا محدودًا من الطبقات
                if (number % CLEAR_EVERY == 0) {
                    run(ShellCommands.fpsEnable)
                    run(ShellCommands.fpsClear)
                    previous = null
                }
                ShellCommands.parseFrames(run(ShellCommands.fpsDump).output)
            }) { frames -> showFrames(frames) }
        }
    }

    private fun showFrames(frames: Map<String, Long>?) {
        if (view == null) return
        if (frames == null) {
            onLost()
            return
        }
        val now = SystemClock.elapsedRealtime()
        val before = previous
        fps = if (before == null) null
        else ShellCommands.fps(before, frames, now - previousTime, context.packageName).toString()
        previous = frames
        previousTime = now
        render()
        handler.postDelayed(sample, INTERVAL_MS)
    }

    private fun render() {
        val text = view ?: return
        val parts = mutableListOf<String>()
        if (withFps) parts += "FPS " + (fps ?: "…")
        if (full) {
            val battery = monitor.battery()
            battery.temperature?.let { parts += "%.0f°C".format(java.util.Locale.US, it) }
            battery.percent?.let { parts += "$it%" }
            parts += "ping $ping"
        }
        text.text = parts.joinToString(" · ")
    }

    /** زمن الاتصال بخادم عام (Cloudflare)، وليس بخادم اللعبة نفسه */
    private fun measurePing() {
        network.execute {
            val result = try {
                Socket().use { socket ->
                    val start = SystemClock.elapsedRealtime()
                    socket.connect(InetSocketAddress("1.1.1.1", 443), PING_TIMEOUT_MS)
                    "${SystemClock.elapsedRealtime() - start}ms"
                }
            } catch (e: IOException) {
                "—"
            }
            handler.post { ping = result }
        }
    }

    /** النص الظاهر الآن */
    val label: String get() = view?.text?.toString().orEmpty()

    fun start() {
        if (view != null) return
        withFps = !full || ShizukuShell.state(context) == ShizukuState.READY
        val text = TextView(context)
        text.id = R.id.fpsText
        text.textSize = 13f
        text.typeface = Typeface.MONOSPACE
        text.textDirection = View.TEXT_DIRECTION_LTR
        text.setTextColor(context.themeColor(androidx.appcompat.R.attr.colorPrimary))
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
        if (withFps) text.text = "FPS …" else render()
        handler.post(sample)
    }

    fun setHidden(hidden: Boolean) {
        view?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    fun stop() {
        val text = view ?: return
        view = null
        handler.removeCallbacks(sample)
        network.shutdown()
        windowManager.removeView(text)
        if (withFps) ShizukuShell.execute(context, { run -> run(ShellCommands.fpsDisable) }) {}
    }

    private companion object {
        const val INTERVAL_MS = 1000L
        const val CLEAR_EVERY = 60
        const val PING_EVERY = 4
        const val PING_TIMEOUT_MS = 1500
    }
}
