package com.lofi.gamespace

import android.content.Context
import com.lofi.gamespace.triggers.TriggerPositions
import com.lofi.gamespace.ui.AppTheme

/** يحفظ تفضيلات المستخدم */
class SettingsManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var sidebarOnRight: Boolean
        get() = prefs.getBoolean("sidebar_right", true)
        set(value) = prefs.edit().putBoolean("sidebar_right", value).apply()

    /** حجم المقبض العائم بوحدة dp */
    var handleSize: Int
        get() = prefs.getInt("handle_size", 48)
        set(value) = prefs.edit().putInt("handle_size", value).apply()

    /** وضوح المقبض من 30 إلى 100 */
    var handleOpacity: Int
        get() = prefs.getInt("handle_opacity", 80)
        set(value) = prefs.edit().putInt("handle_opacity", value).apply()

    /** مكان المقبض من أعلى الشاشة، من 0 إلى 1000 */
    var handlePosition: Int
        get() = prefs.getInt("handle_position", 300)
        set(value) = prefs.edit().putInt("handle_position", value).apply()

    var autoSidebar: Boolean
        get() = prefs.getBoolean("auto_sidebar", true)
        set(value) = prefs.edit().putBoolean("auto_sidebar", value).apply()

    var animations: Boolean
        get() = prefs.getBoolean("animations", true)
        set(value) = prefs.edit().putBoolean("animations", value).apply()

    var defaultProfile: GamingProfile
        get() = profileOf(prefs.getString("default_profile", null)) ?: GamingProfile.BALANCED
        set(value) = prefs.edit().putString("default_profile", value.name).apply()

    /** ملف اللعبة التي تعمل الآن */
    var activeProfile: GamingProfile
        get() = profileOf(prefs.getString("active_profile", null)) ?: defaultProfile
        set(value) = prefs.edit().putString("active_profile", value.name).apply()

    fun gameProfile(packageName: String): GamingProfile? =
        profileOf(prefs.getString("profile_$packageName", null))

    fun setGameProfile(packageName: String, profile: GamingProfile?) {
        prefs.edit().putString("profile_$packageName", profile?.name).apply()
    }

    /** تطبيقات الوصول السريع في الشريط الجانبي */
    val favorites: Set<String>
        get() = prefs.getStringSet("favorites", null)?.toSet() ?: emptySet()

    fun toggleFavorite(packageName: String) {
        val current = favorites
        val next = if (packageName in current) current - packageName else current + packageName
        prefs.edit().putStringSet("favorites", next).apply()
    }

    var notes: String
        get() = prefs.getString("notes", "").orEmpty()
        set(value) = prefs.edit().putString("notes", value).apply()

    // القيم الأصلية قبل تشغيل اللعبة حتى نعيدها بعدها (-1 تعني لا يوجد)
    var savedBrightness: Int
        get() = prefs.getInt("saved_brightness", -1)
        set(value) = prefs.edit().putInt("saved_brightness", value).apply()

    var savedBrightnessMode: Int
        get() = prefs.getInt("saved_brightness_mode", 0)
        set(value) = prefs.edit().putInt("saved_brightness_mode", value).apply()

    var savedDndFilter: Int
        get() = prefs.getInt("saved_dnd", -1)
        set(value) = prefs.edit().putInt("saved_dnd", value).apply()

    /** دقة اللعبة المسرّعة بالمئة، و0 تعني بدون تسريع */
    fun boost(packageName: String): Int = prefs.getInt("boost_$packageName", 0)

    fun setBoost(packageName: String, percent: Int) {
        val edit = prefs.edit()
        if (percent == 0) edit.remove("boost_$packageName") else edit.putInt("boost_$packageName", percent)
        edit.apply()
    }

    fun boostedGames(): List<String> =
        prefs.all.keys.filter { it.startsWith("boost_") }.map { it.removePrefix("boost_") }

    var highRefreshRate: Boolean
        get() = prefs.getBoolean("high_refresh", false)
        set(value) = prefs.edit().putBoolean("high_refresh", value).apply()

    fun originalSetting(key: String): String? = prefs.getString("original_$key", null)

    fun setOriginalSetting(key: String, value: String) {
        prefs.edit().putString("original_$key", value).apply()
    }

    var theme: AppTheme
        get() = AppTheme.values().getOrElse(prefs.getInt("theme", 0)) { AppTheme.RED }
        set(value) = prefs.edit().putInt("theme", value.ordinal).apply()

    var autoMode: Boolean
        get() = prefs.getBoolean("auto_mode", true)
        set(value) = prefs.edit().putBoolean("auto_mode", value).apply()

    var autoFreeRam: Boolean
        get() = prefs.getBoolean("auto_free_ram", true)
        set(value) = prefs.edit().putBoolean("auto_free_ram", value).apply()

    var crosshairStyle: Int
        get() = prefs.getInt("crosshair_style", 0)
        set(value) = prefs.edit().putInt("crosshair_style", value).apply()

    var crosshairColor: Int
        get() = prefs.getInt("crosshair_color", 0)
        set(value) = prefs.edit().putInt("crosshair_color", value).apply()

    /** حجم مؤشر التصويب بوحدة dp */
    var crosshairSize: Int
        get() = prefs.getInt("crosshair_size", 24)
        set(value) = prefs.edit().putInt("crosshair_size", value).apply()

    /** أماكن L1 وR1 محفوظة لكل لعبة */
    fun triggerPositions(packageName: String): TriggerPositions =
        TriggerPositions.decode(prefs.getString("triggers_$packageName", null))

    fun setTriggerPositions(packageName: String, positions: TriggerPositions) {
        prefs.edit().putString("triggers_$packageName", positions.encode()).apply()
    }

    private fun profileOf(name: String?): GamingProfile? =
        GamingProfile.values().firstOrNull { it.name == name }
}
