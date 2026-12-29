package com.lofi.gamespace

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.view.Display
import java.io.File
import java.io.IOException

class BatteryInfo(
    val percent: Int?,
    val temperature: Float?,
    val volts: Float?,
    val charging: Boolean
)

/** يقرأ فقط المعلومات التي يسمح بها أندرويد بدون روت */
class PerformanceMonitor(context: Context) {

    private val appContext = context.applicationContext

    fun battery(): BatteryInfo {
        val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val temperature = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val millivolts = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return BatteryInfo(
            percent = if (level >= 0 && scale > 0) level * 100 / scale else null,
            temperature = if (temperature > 0) temperature / 10f else null,
            volts = if (millivolts > 0) millivolts / 1000f else null,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        )
    }

    /** المستخدم والإجمالي بالميجابايت */
    fun memory(): Pair<Long, Long> {
        val manager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return (info.totalMem - info.availMem) / MB to info.totalMem / MB
    }

    /** المساحة الفارغة والإجمالية بالجيجابايت */
    fun storage(): Pair<Float, Float> {
        val stat = StatFs(Environment.getDataDirectory().path)
        return stat.availableBytes / GB to stat.totalBytes / GB
    }

    val cpuCores: Int
        get() = Runtime.getRuntime().availableProcessors()

    /** تردد كل نواة الآن بالميجاهرتز، إن سمح الهاتف بقراءته. ليس نسبة استخدام */
    fun cpuFrequencies(): List<Int> = (0 until cpuCores).mapNotNull { core ->
        try {
            val file = File("/sys/devices/system/cpu/cpu$core/cpufreq/scaling_cur_freq")
            file.readText().trim().toIntOrNull()?.div(1000)?.takeIf { it > 0 }
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        }
    }

    /** معدل تحديث الشاشة (ليس FPS اللعبة) */
    fun refreshRate(): Int {
        val manager = appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        return manager.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.toInt() ?: 0
    }

    /** مستوى الحرارة من النظام (أندرويد 10 فأحدث) */
    fun thermalLabel(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return context.getString(R.string.not_available)
        val power = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        return context.getString(
            when (power.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> R.string.thermal_normal
                PowerManager.THERMAL_STATUS_LIGHT, PowerManager.THERMAL_STATUS_MODERATE -> R.string.thermal_warm
                else -> R.string.thermal_hot
            }
        )
    }

    private companion object {
        const val MB = 1024L * 1024L
        const val GB = 1024f * 1024f * 1024f
    }
}
