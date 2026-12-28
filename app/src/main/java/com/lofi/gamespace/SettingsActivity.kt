package com.lofi.gamespace

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import com.lofi.gamespace.overlay.OverlayService
import com.lofi.gamespace.ui.onSeek

/** إعدادات التطبيق والتخصيص */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        val settings = SettingsManager(this)
        val tools = GamingToolsManager(this)
        fun apply() {
            OverlayService.instance?.refresh()
        }

        fun switch(id: Int, value: Boolean, change: (Boolean) -> Unit) {
            val view = findViewById<SwitchMaterial>(id)
            view.isChecked = value
            view.setOnCheckedChangeListener { _, checked ->
                change(checked)
                apply()
            }
        }
        switch(R.id.switchAutoSidebar, settings.autoSidebar) { settings.autoSidebar = it }
        switch(R.id.switchRight, settings.sidebarOnRight) { settings.sidebarOnRight = it }
        switch(R.id.switchAnimations, settings.animations) { settings.animations = it }

        // الشريط يبدأ من 0 لذلك نضيف الحد الأدنى
        val size = findViewById<SeekBar>(R.id.handleSizeBar)
        size.progress = settings.handleSize - 36
        size.onSeek {
            settings.handleSize = it + 36
            apply()
        }
        val opacity = findViewById<SeekBar>(R.id.handleOpacityBar)
        opacity.progress = settings.handleOpacity - 30
        opacity.onSeek {
            settings.handleOpacity = it + 30
            apply()
        }

        fun click(id: Int, action: () -> Unit) {
            findViewById<View>(id).setOnClickListener { action() }
        }
        click(R.id.btnQuickApps) { AppPickerActivity.start(this, AppPickerActivity.MODE_FAVORITES) }
        click(R.id.btnArabic) { setLanguage("ar") }
        click(R.id.btnEnglish) { setLanguage("en") }
        click(R.id.btnOverlayPermission) {
            tools.openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, forThisApp = true)
        }
        click(R.id.btnDndPermission) {
            tools.openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        }
        click(R.id.btnBrightnessPermission) {
            tools.openSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS, forThisApp = true)
        }
    }

    private fun setLanguage(tag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, SettingsActivity::class.java))
        }
    }
}
