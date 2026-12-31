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
import com.lofi.gamespace.ui.toast

/** خدمة تعمل فقط عندما يشغّل المستخدم الشريط الجانبي، وتتوقف بإغلاقه */
class OverlayService : Service() {

    private var sidebar: SidebarController? = null
    private var windows: FloatingWindowManager? = null
    private var fps: FpsMeter? = null

    val isFpsShown: Boolean get() = fps != null
    val fpsLabel: String get() = fps?.label.orEmpty()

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

    private fun createViews() {
        val themed = ContextThemeWrapper(
            ContextCompat.getContextForLanguage(this), R.style.Theme_LofiGameSpace
        )
        val manager = windows ?: FloatingWindowManager(themed).also { windows = it }
        sidebar = SidebarController(themed, manager, this) { stopSelf() }.also { it.show() }
    }

    /** يُظهر عداد الإطارات أو يخفيه */
    fun toggleFps() {
        if (fps != null) {
            stopFps()
            return
        }
        fps = FpsMeter(ContextThemeWrapper(this, R.style.Theme_LofiGameSpace)) {
            // توقف Shizuku
            stopFps()
            toast(R.string.shizuku_lost)
        }.also { it.start() }
    }

    private fun stopFps() {
        fps?.stop()
        fps = null
    }

    /** يطبّق الإعدادات الجديدة على المقبض */
    fun refresh() {
        sidebar?.refresh()
    }

    /** يخفي كل الطبقات، مثلًا أثناء أخذ لقطة الشاشة */
    fun setHidden(hidden: Boolean) {
        sidebar?.setHidden(hidden)
        windows?.setHidden(hidden)
        fps?.setHidden(hidden)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // بعد تدوير الشاشة أو تغيير اللغة
        if (sidebar != null) {
            sidebar?.destroy()
            createViews()
        }
        windows?.onScreenChanged()
    }

    override fun onDestroy() {
        sidebar?.destroy()
        windows?.closeAll()
        stopFps()
        sidebar = null
        windows = null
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
