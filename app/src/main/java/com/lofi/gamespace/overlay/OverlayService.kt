package com.lofi.gamespace.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.IBinder
import android.provider.Settings
import android.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import com.lofi.gamespace.MainActivity
import com.lofi.gamespace.R
import com.lofi.gamespace.SettingsManager
import com.lofi.gamespace.ui.toast

/** خدمة تعمل فقط عندما يشغّل المستخدم الشريط الجانبي، وتتوقف بإغلاقه */
class OverlayService : Service() {

    private var sidebar: SidebarController? = null
    private var windows: FloatingWindowManager? = null
    private var hud: HudBar? = null
    private var crosshair: Crosshair? = null

    val isFpsShown: Boolean get() = hud?.full == false
    val isInfoShown: Boolean get() = hud?.full == true
    val isCrosshairShown: Boolean get() = crosshair != null

    /** نص العداد أو شريط المعلومات */
    val fpsLabel: String get() = hud?.label.orEmpty()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        instance = this
        createViews()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf() else sidebar?.refresh()
        return START_NOT_STICKY
    }

    /** سياق باللغة والثيم المختارين */
    private fun themed() = ContextThemeWrapper(
        ContextCompat.getContextForLanguage(this), SettingsManager(this).theme.style
    )

    private fun createViews() {
        val themed = themed()
        val manager = windows ?: FloatingWindowManager(themed).also { windows = it }
        sidebar = SidebarController(themed, manager, this) { stopSelf() }.also { it.show() }
    }

    /** يعيد رسم كل شيء بعد تغيير الثيم أو اللغة أو تدوير الشاشة */
    fun rebuild() {
        sidebar?.destroy()
        createViews()
        crosshair?.let {
            it.hide()
            crosshair = Crosshair(themed()).also { new -> new.show() }
        }
    }

    /** يُظهر عداد الإطارات أو يخفيه */
    fun toggleFps() = toggleHud(full = false)

    /** يُظهر شريط المعلومات أو يخفيه */
    fun toggleInfo() = toggleHud(full = true)

    private fun toggleHud(full: Boolean) {
        val same = hud?.full == full
        stopHud()
        if (same) return
        hud = HudBar(themed(), full) {
            // توقف Shizuku
            stopHud()
            toast(R.string.shizuku_lost)
        }.also { it.start() }
    }

    private fun stopHud() {
        hud?.stop()
        hud = null
    }

    fun toggleCrosshair() {
        val shown = crosshair
        if (shown != null) {
            shown.hide()
            crosshair = null
        } else {
            crosshair = Crosshair(themed()).also { it.show() }
        }
    }

    /** يطبّق الإعدادات الجديدة على المقبض والمؤشر */
    fun refresh() {
        sidebar?.refresh()
        crosshair?.refresh()
    }

    /** يخفي كل الطبقات، مثلًا أثناء أخذ لقطة الشاشة */
    fun setHidden(value: Boolean) {
        sidebar?.setHidden(value)
        windows?.setHidden(value)
        hud?.setHidden(value)
        crosshair?.setHidden(value)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // بعد تدوير الشاشة أو تغيير اللغة
        if (sidebar != null) rebuild()
        windows?.onScreenChanged()
    }

    override fun onDestroy() {
        crosshair?.hide()
        sidebar?.destroy()
        windows?.closeAll()
        stopHud()
        sidebar = null
        windows = null
        crosshair = null
        instance = null
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.sidebar_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_gamepad)
            .setContentTitle(getString(R.string.sidebar_running))
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build())
            .build()
    }

    companion object {
        private const val CHANNEL = "sidebar"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "com.lofi.gamespace.STOP_SIDEBAR"

        var instance: OverlayService? = null
            private set

        fun start(context: Context) {
            context.startForegroundService(Intent(context, OverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}
