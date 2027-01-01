package com.lofi.gamespace.triggers

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.lofi.gamespace.AutoMode

/**
 * خدمة الوصول تفعل شيئين فقط: تأخذ أزرار الصوت عندما تكون أزرار اللعب مشغّلة،
 * وتعرف اسم التطبيق الظاهر. لا تقرأ محتوى الشاشة.
 */
class GameAccessService : AccessibilityService() {

    private val consumed = mutableSetOf<Int>()
    private lateinit var auto: AutoMode

    override fun onServiceConnected() {
        auto = AutoMode(this)
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val name = event.packageName?.toString() ?: return
        if (!isApp(name, event.className?.toString().orEmpty())) return
        Foreground.update(name)
        auto.onApp(name)
    }

    /** نتجاهل لوحة المفاتيح وشريط الإشعارات ونوافذنا العائمة */
    private fun isApp(name: String, className: String): Boolean {
        if (name == packageName) return className.endsWith("Activity")
        if (packageManager.getLaunchIntentForPackage(name) != null) return true
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == name
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val finger = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> Triggers.L1
            KeyEvent.KEYCODE_VOLUME_UP -> Triggers.R1
            else -> return false
        }
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (finger !in consumed) {
                    if (!Triggers.shouldConsume(this)) return false
                    consumed += finger
                    Triggers.press(this, finger, true)
                }
                true
            }
            KeyEvent.ACTION_UP -> {
                if (!consumed.remove(finger)) return false
                Triggers.press(this, finger, false)
                true
            }
            else -> false
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        stop()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun stop() {
        if (instance !== this) return
        instance = null
        consumed.clear()
        Triggers.disarm(this)
        Foreground.clear()
        auto.leave()
    }

    companion object {
        /** موجودة فقط عندما تكون الخدمة مفعّلة ومتصلة */
        var instance: GameAccessService? = null
            private set

        fun component(context: Context): String =
            ComponentName(context, GameAccessService::class.java).flattenToString()

        fun isEnabled(context: Context): Boolean {
            val list = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val ours = ComponentName(context, GameAccessService::class.java)
            return list.split(':').any { ComponentName.unflattenFromString(it) == ours }
        }
    }
}
