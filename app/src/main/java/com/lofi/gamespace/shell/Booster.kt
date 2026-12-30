package com.lofi.gamespace.shell

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.view.Display
import com.lofi.gamespace.SettingsManager
import kotlin.math.roundToInt

/** ما يستطيع التطبيق فعله عن طريق Shizuku. كل الدوال تعيد النتيجة على خيط الواجهة */
class Booster(context: Context) {

    private val context = context.applicationContext
    private val settings = SettingsManager(context)

    /** هاتف ذاكرة قليلة (Android Go): يعطّل النظام فيه بعض المزايا */
    val isLowRamDevice: Boolean
        get() = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice

    /** أعلى معدل تحديث تدعمه الشاشة */
    val maxRefreshRate: Int
        get() {
            val display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager)
                .getDisplay(Display.DEFAULT_DISPLAY) ?: return 60
            return display.supportedModes.maxOf { it.refreshRate }.roundToInt()
        }

    val windowsEnabled: Boolean
        get() = Settings.Global.getInt(context.contentResolver, "enable_freeform_support", 0) != 0

    /** يغيّر إعدادَي المطور الخاصين بالنوافذ. يسري بعد إعادة تشغيل الهاتف */
    fun setWindows(enabled: Boolean, done: (Boolean) -> Unit) {
        ShizukuShell.execute(context, { run -> applyWindows(run, enabled) }) { done(it == true) }
    }

    private fun applyWindows(run: (Array<String>) -> ShellResult, enabled: Boolean): Boolean {
        val alreadyOn = windowsEnabled
        return ShellCommands.WINDOW_KEYS.all { key ->
            if (enabled) {
                if (!alreadyOn) {
                    settings.setOriginalSetting(key, run(ShellCommands.getGlobal(key)).output.trim())
                }
                run(ShellCommands.putGlobal(key, "1")).success
            } else {
                val original = settings.originalSetting(key)
                if (original == null || original == "null") run(ShellCommands.deleteGlobal(key)).success
                else run(ShellCommands.putGlobal(key, original)).success
            }
        }
    }

    /** يفتح تطبيقًا في نافذة صغيرة */
    fun startInWindow(component: ComponentName, done: (Boolean) -> Unit) {
        ShizukuShell.execute(context, { run ->
            val result = run(ShellCommands.startInWindow(component.flattenToString()))
            result.success && !result.output.contains("Error")
        }) { done(it == true) }
    }

    fun grantPermissions(done: (Boolean) -> Unit) {
        ShizukuShell.execute(context, { run ->
            ShellCommands.grantPermissions(context.packageName).forEach { run(it) }
            true
        }) { done(it == true) }
    }

    fun freeMemory(done: (Boolean) -> Unit) {
        ShizukuShell.execute(context, { run -> run(ShellCommands.freeMemory).success }) { done(it == true) }
    }

    /** أندرويد لا يطبّق وضع اللعبة إلا على التطبيقات المعرّفة كلعبة */
    @Suppress("DEPRECATION")
    fun canBoost(packageName: String): Boolean = try {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        info.category == ApplicationInfo.CATEGORY_GAME || (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** percent = دقة اللعبة (70 أو 50)، أو 0 لإلغاء التسريع. تُغلق اللعبة لتطبيق التغيير */
    fun setBoost(packageName: String, percent: Int, done: (Boolean) -> Unit) {
        if (!ShellCommands.isValidPackage(packageName)) return done(false)
        ShizukuShell.execute(context, { run -> applyBoost(run, packageName, percent) }) { ok ->
            if (ok == true) settings.setBoost(packageName, percent)
            done(ok == true)
        }
    }

    private fun applyBoost(run: (Array<String>) -> ShellResult, pkg: String, percent: Int): Boolean {
        run(ShellCommands.forceStop(pkg))
        if (percent == 0) {
            run(ShellCommands.gameMode("standard", pkg))
            return run(ShellCommands.deleteOverlay(pkg)).success
        }
        if (!run(ShellCommands.setOverlay(pkg, percent)).success) return false
        // النظام يقرأ الإعداد الجديد بعد لحظة
        Thread.sleep(1500L)
        return run(ShellCommands.gameMode("performance", pkg)).success
    }

    /** يثبّت الشاشة على أعلى معدل تحديث، أو يعيد الإعداد الأصلي */
    fun setHighRefreshRate(enabled: Boolean, done: (Boolean) -> Unit) {
        val rate = "$maxRefreshRate.0"
        ShizukuShell.execute(context, { run -> applyRefreshRate(run, enabled, rate) }) { ok ->
            if (ok == true) settings.highRefreshRate = enabled
            done(ok == true)
        }
    }

    private fun applyRefreshRate(run: (Array<String>) -> ShellResult, enabled: Boolean, rate: String): Boolean =
        ShellCommands.REFRESH_KEYS.all { key ->
            if (enabled) {
                if (!settings.highRefreshRate) {
                    settings.setOriginalSetting(key, run(ShellCommands.getSetting(key)).output.trim())
                }
                run(ShellCommands.putSetting(key, rate)).success
            } else {
                val original = settings.originalSetting(key)
                if (original == null || original == "null") run(ShellCommands.deleteSetting(key)).success
                else run(ShellCommands.putSetting(key, original)).success
            }
        }

    /** يلغي كل ما غيّرناه في الهاتف */
    fun resetAll(done: (Boolean) -> Unit) {
        val boosted = settings.boostedGames()
        val restoreRate = settings.highRefreshRate
        val restoreWindows = settings.originalSetting(ShellCommands.WINDOW_KEYS.first()) != null && windowsEnabled
        ShizukuShell.execute(context, { run ->
            boosted.forEach { applyBoost(run, it, 0) }
            if (restoreRate) applyRefreshRate(run, false, "")
            if (restoreWindows) applyWindows(run, false)
            true
        }) { ok ->
            if (ok == true) {
                boosted.forEach { settings.setBoost(it, 0) }
                settings.highRefreshRate = false
            }
            done(ok == true)
        }
    }
}
