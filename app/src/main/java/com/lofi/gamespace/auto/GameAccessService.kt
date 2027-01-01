package com.lofi.gamespace.auto

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.lofi.gamespace.capture.CaptureRequestActivity

/**
 * خدمة الوصول لوضع اللعب التلقائي: تعرف اسم التطبيق الظاهر فقط.
 * لا تقرأ محتوى الشاشة ولا تلمسها.
 */
class GameAccessService : AccessibilityService() {

    private lateinit var auto: AutoMode

    override fun onServiceConnected() {
        auto = AutoMode(this)
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val name = event.packageName?.toString() ?: return
        if (isApp(name, event.className?.toString().orEmpty())) auto.onApp(name)
    }

    /** نتجاهل لوحة المفاتيح وشريط الإشعارات ونوافذنا العائمة وطلب تصوير الشاشة */
    private fun isApp(name: String, className: String): Boolean {
        if (className.endsWith("SoftInputWindow")) return false
        if (name == packageName) {
            return className.endsWith("Activity") && className != CaptureRequestActivity::class.java.name
        }
        if (packageManager.getLaunchIntentForPackage(name) != null) return true
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == name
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
