package com.lofi.gamespace

import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.Settings

/** أدوات اللعب: عدم الإزعاج، السطوع، الصوت، الشبكة، اختصارات الإعدادات */
class GamingToolsManager(context: Context) {

    private val appContext = context.applicationContext
    private val notifications = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    // ---------- عدم الإزعاج ----------
    fun hasDndAccess(): Boolean = notifications.isNotificationPolicyAccessGranted

    fun isDndOn(): Boolean {
        val filter = notifications.currentInterruptionFilter
        return filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    fun setDnd(on: Boolean): Boolean {
        if (!hasDndAccess()) return false
        notifications.setInterruptionFilter(
            if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return true
    }

    // ---------- السطوع ----------
    fun canWriteSettings(): Boolean = Settings.System.canWrite(appContext)

    // بعض الهواتف تستخدم حدًا أقصى أكبر من 255
    private val maxBrightness: Int by lazy {
        val system = Resources.getSystem()
        val id = system.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
        if (id != 0) system.getInteger(id) else 255
    }

    private fun rawBrightness(): Int =
        Settings.System.getInt(appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS, maxBrightness / 2)

    fun brightnessPercent(): Int = (rawBrightness() * 100 / maxBrightness).coerceIn(1, 100)

    fun setBrightnessPercent(percent: Int): Boolean {
        if (!canWriteSettings()) return false
        val resolver = appContext.contentResolver
        Settings.System.putInt(
            resolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        val value = (maxBrightness * percent.coerceIn(1, 100) / 100).coerceAtLeast(1)
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return true
    }

    // ---------- صوت الوسائط ----------
    fun maxVolume(): Int = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    fun volume(): Int = audio.getStreamVolume(AudioManager.STREAM_MUSIC)

    fun setVolume(value: Int) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
        } catch (e: SecurityException) {
            // يمنع أندرويد ذلك أحيانًا أثناء عدم الإزعاج
        }
    }

    // ---------- الشبكة ----------
    fun networkInfo(context: Context): String {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
            ?: return context.getString(R.string.network_none)
        val type = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> context.getString(R.string.network_mobile)
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> context.getString(R.string.network_other)
        }
        // هذه تقديرات من النظام وليست اختبار سرعة
        return context.getString(
            R.string.network_info, type,
            capabilities.linkDownstreamBandwidthKbps / 1000,
            capabilities.linkUpstreamBandwidthKbps / 1000
        )
    }

    // ---------- ملفات اللعب ----------
    fun applyProfile(profile: GamingProfile, settings: SettingsManager) {
        settings.activeProfile = profile
        if (profile.doNotDisturb && hasDndAccess()) {
            if (settings.savedDndFilter == -1) settings.savedDndFilter = notifications.currentInterruptionFilter
            setDnd(true)
        }
        val percent = profile.brightnessPercent
        if (percent != null && canWriteSettings()) {
            if (settings.savedBrightness == -1) {
                settings.savedBrightness = rawBrightness()
                settings.savedBrightnessMode = Settings.System.getInt(
                    appContext.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0
                )
            }
            setBrightnessPercent(percent)
        }
    }

    /** يعيد إعدادات الهاتف كما كانت قبل اللعبة */
    fun restore(settings: SettingsManager) {
        val filter = settings.savedDndFilter
        if (filter != -1 && hasDndAccess()) {
            notifications.setInterruptionFilter(filter)
            settings.savedDndFilter = -1
        }
        val brightness = settings.savedBrightness
        if (brightness != -1 && canWriteSettings()) {
            val resolver = appContext.contentResolver
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, brightness)
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, settings.savedBrightnessMode)
            settings.savedBrightness = -1
        }
    }

    // ---------- فتح صفحات الإعدادات ----------
    fun openSettings(action: String, forThisApp: Boolean = false): Boolean {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (forThisApp) intent.data = Uri.parse("package:" + appContext.packageName)
        return try {
            appContext.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            openFallback()
        } catch (e: SecurityException) {
            openFallback()
        }
    }

    private fun openFallback(): Boolean = try {
        appContext.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
