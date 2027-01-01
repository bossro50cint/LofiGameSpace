package com.lofi.gamespace.overlay

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.lofi.gamespace.AppPickerActivity
import com.lofi.gamespace.BoostActivity
import com.lofi.gamespace.GamingToolsManager
import com.lofi.gamespace.PerformanceMonitor
import com.lofi.gamespace.R
import com.lofi.gamespace.SettingsManager
import com.lofi.gamespace.capture.CaptureRequestActivity
import com.lofi.gamespace.capture.CaptureService
import com.lofi.gamespace.shell.Booster
import com.lofi.gamespace.shell.ShizukuShell
import com.lofi.gamespace.shell.ShizukuState
import com.lofi.gamespace.triggers.GameAccessService
import com.lofi.gamespace.triggers.Triggers
import com.lofi.gamespace.triggers.TriggersActivity
import com.lofi.gamespace.ui.onSeek
import com.lofi.gamespace.ui.toast

/** المقبض العائم وقائمة اللعب */
class SidebarController(
    private val context: Context,
    private val windows: FloatingWindowManager,
    private val service: OverlayService,
    private val onStopRequested: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val settings = SettingsManager(context)
    private val tools = GamingToolsManager(context)
    private val monitor = PerformanceMonitor(context)
    private val handler = Handler(Looper.getMainLooper())

    private var handle: View? = null
    private var panel: View? = null
    private var hidden = false

    private val handleParams = overlayParams(0, 0, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)

    private val updateStats = object : Runnable {
        override fun run() {
            val view = panel ?: return
            val battery = monitor.battery()
            val (used, total) = monitor.memory()
            view.findViewById<TextView>(R.id.sidebarStats).text = context.getString(
                R.string.sidebar_stats,
                battery.percent ?: 0,
                battery.temperature?.let { "%.1f°C".format(it) } ?: context.getString(R.string.not_available),
                used.toInt(), total.toInt()
            )
            handler.postDelayed(this, settings.activeProfile.statsIntervalMs)
        }
    }

    fun show() {
        if (handle != null) return
        val view = LayoutInflater.from(context).inflate(R.layout.overlay_handle, null)
        applyHandleSettings()
        var startY = 0
        var startX = 0
        view.setOnTouchListener(
            DragListener(
                onStart = {
                    startX = handleParams.x
                    startY = handleParams.y
                },
                onDrag = { dx, dy ->
                    val screen = context.resources.displayMetrics
                    handleParams.x = (startX + dx).coerceIn(0, screen.widthPixels - handleParams.width)
                    handleParams.y = (startY + dy).coerceIn(0, screen.heightPixels - handleParams.height)
                    windowManager.updateViewLayout(view, handleParams)
                },
                onEnd = { snapHandle() },
                onClick = { openPanel() }
            )
        )
        view.setOnClickListener { openPanel() }
        view.alpha = settings.handleOpacity / 100f
        windowManager.addView(view, handleParams)
        handle = view
    }

    /** يلصق المقبض بأقرب جانب ويحفظ مكانه */
    private fun snapHandle() {
        val view = handle ?: return
        val screen = context.resources.displayMetrics
        settings.sidebarOnRight = handleParams.x + handleParams.width / 2 > screen.widthPixels / 2
        settings.handlePosition = handleParams.y * 1000 / screen.heightPixels
        applyHandleSettings()
        windowManager.updateViewLayout(view, handleParams)
    }

    private fun applyHandleSettings() {
        val screen = context.resources.displayMetrics
        val size = context.dp(settings.handleSize)
        handleParams.width = size
        handleParams.height = size
        handleParams.x = if (settings.sidebarOnRight) screen.widthPixels - size else 0
        handleParams.y = (settings.handlePosition * screen.heightPixels / 1000)
            .coerceIn(0, screen.heightPixels - size)
        handleParams.flags = if (settings.activeProfile.keepScreenOn) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
    }

    fun refresh() {
        val view = handle ?: return
        applyHandleSettings()
        view.alpha = settings.handleOpacity / 100f
        windowManager.updateViewLayout(view, handleParams)
    }

    private fun openPanel() {
        if (panel != null) return
        val view = LayoutInflater.from(context).inflate(R.layout.overlay_sidebar, null)
        val screen = context.resources.displayMetrics
        val width = minOf(context.dp(300), screen.widthPixels - context.dp(24))
        val params = overlayParams(
            width, screen.heightPixels * 85 / 100,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        )
        params.x = if (settings.sidebarOnRight) screen.widthPixels - width else 0
        params.y = screen.heightPixels * 5 / 100

        // الضغط خارج القائمة يغلقها
        view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) closePanel()
            false
        }
        bindPanel(view)
        windowManager.addView(view, params)
        panel = view
        handle?.visibility = View.GONE

        if (settings.animations) {
            view.translationX = if (settings.sidebarOnRight) width.toFloat() else -width.toFloat()
            view.animate().translationX(0f).setDuration(180L).start()
        }
        handler.post(updateStats)
    }

    fun closePanel() {
        handler.removeCallbacks(updateStats)
        panel?.let { windowManager.removeView(it) }
        panel = null
        if (!hidden) handle?.visibility = View.VISIBLE
    }

    private fun bindPanel(view: View) {
        fun click(id: Int, action: () -> Unit) {
            view.findViewById<View>(id).setOnClickListener { action() }
        }
        fun openWindow(type: WindowType) {
            closePanel()
            windows.open(type)
        }

        click(R.id.btnClosePanel) { closePanel() }
        click(R.id.btnCalculator) { openWindow(WindowType.CALCULATOR) }
        click(R.id.btnNotes) { openWindow(WindowType.NOTES) }
        click(R.id.btnBrowser) { openWindow(WindowType.BROWSER) }

        click(R.id.btnScreenshot) {
            closePanel()
            CaptureRequestActivity.start(context, CaptureService.MODE_SCREENSHOT)
        }
        val record = view.findViewById<TextView>(R.id.btnRecord)
        record.setText(if (CaptureService.isRecording) R.string.stop_recording else R.string.record)
        record.setOnClickListener {
            closePanel()
            if (CaptureService.isRecording) CaptureService.stop(context)
            else CaptureRequestActivity.start(context, CaptureService.MODE_RECORD)
        }

        val dnd = view.findViewById<TextView>(R.id.btnDnd)
        fun dndLabel() = dnd.setText(if (tools.isDndOn()) R.string.dnd_on else R.string.dnd_off)
        dndLabel()
        dnd.setOnClickListener {
            if (tools.setDnd(!tools.isDndOn())) {
                dnd.postDelayed({ dndLabel() }, 200L)
            } else {
                closePanel()
                tools.openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            }
        }

        val brightness = view.findViewById<SeekBar>(R.id.sidebarBrightness)
        brightness.progress = tools.brightnessPercent()
        brightness.onSeek { value ->
            if (!tools.setBrightnessPercent(value)) {
                context.toast(R.string.need_write_settings)
                closePanel()
                tools.openSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS, forThisApp = true)
            }
        }
        val volume = view.findViewById<SeekBar>(R.id.sidebarVolume)
        volume.max = tools.maxVolume()
        volume.progress = tools.volume()
        volume.onSeek { tools.setVolume(it) }

        val fps = view.findViewById<TextView>(R.id.btnFps)
        fps.setText(if (service.isFpsShown) R.string.fps_hide else R.string.fps_show)
        fps.setOnClickListener {
            closePanel()
            if (service.isFpsShown || ShizukuShell.state(context) == ShizukuState.READY) service.toggleFps()
            else needShizuku()
        }
        val info = view.findViewById<TextView>(R.id.btnHud)
        info.setText(if (service.isInfoShown) R.string.info_hide else R.string.info_show)
        info.setOnClickListener {
            closePanel()
            service.toggleInfo()
        }
        val aim = view.findViewById<TextView>(R.id.btnCrosshair)
        aim.setText(if (service.isCrosshairShown) R.string.crosshair_hide else R.string.crosshair_show)
        aim.setOnClickListener {
            closePanel()
            service.toggleCrosshair()
        }

        val triggers = view.findViewById<TextView>(R.id.btnTriggers)
        triggers.setText(if (Triggers.isArmed) R.string.triggers_stop else R.string.triggers_start)
        triggers.setOnClickListener {
            closePanel()
            when {
                Triggers.isArmed -> service.stopTriggers()
                ShizukuShell.state(context) != ShizukuState.READY || GameAccessService.instance == null -> {
                    context.toast(R.string.triggers_need_setup)
                    TriggersActivity.start(context)
                }
                else -> service.startTriggers()
            }
        }
        click(R.id.btnTriggerEdit) {
            closePanel()
            service.editTriggers()
        }

        click(R.id.btnFreeRam) {
            closePanel()
            if (ShizukuShell.state(context) == ShizukuState.READY) {
                Booster(context).freeMemory { ok ->
                    context.toast(if (ok) R.string.memory_cleared else R.string.action_failed)
                }
            } else needShizuku()
        }

        fillQuickApps(view.findViewById(R.id.quickApps))
        click(R.id.btnEditApps) {
            closePanel()
            AppPickerActivity.start(context, AppPickerActivity.MODE_FAVORITES)
        }
        click(R.id.btnOpenHub) {
            closePanel()
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            if (intent != null) context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        click(R.id.btnStopSidebar) { onStopRequested() }
    }

    private fun needShizuku() {
        context.toast(R.string.need_shizuku)
        BoostActivity.start(context)
    }

    private fun fillQuickApps(row: LinearLayout) {
        val packageManager = context.packageManager
        val size = context.dp(44)
        row.removeAllViews()
        for (packageName in settings.favorites.sorted()) {
            val icon = try {
                packageManager.getApplicationIcon(packageName)
            } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
                continue
            }
            val image = ImageView(context)
            image.setImageDrawable(icon)
            image.contentDescription = packageName
            image.setPadding(context.dp(4), context.dp(4), context.dp(4), context.dp(4))
            image.setOnClickListener {
                closePanel()
                if (!windows.launchExternalApp(packageName)) context.toast(R.string.launch_failed)
            }
            row.addView(image, LinearLayout.LayoutParams(size, size))
        }
    }

    fun setHidden(value: Boolean) {
        hidden = value
        if (value) closePanel()
        handle?.visibility = if (value) View.GONE else View.VISIBLE
    }

    fun destroy() {
        closePanel()
        handle?.let { windowManager.removeView(it) }
        handle = null
    }
}
