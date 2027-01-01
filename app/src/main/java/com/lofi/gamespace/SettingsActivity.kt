package com.lofi.gamespace

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import com.lofi.gamespace.ui.AppTheme
import com.lofi.gamespace.ui.ThemedActivity
import android.widget.TextView
import com.lofi.gamespace.auto.GameAccessService
import com.lofi.gamespace.shell.ShellCommands
import com.lofi.gamespace.shell.ShizukuShell
import com.lofi.gamespace.shell.ShizukuState
import com.lofi.gamespace.ui.toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import com.lofi.gamespace.overlay.OverlayService
import com.lofi.gamespace.ui.onSeek

/** إعدادات التطبيق والتخصيص */
class SettingsActivity : ThemedActivity() {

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

        switch(R.id.switchAutoMode, settings.autoMode) { settings.autoMode = it }
        switch(R.id.switchAutoRam, settings.autoFreeRam) { settings.autoFreeRam = it }

        findViewById<Button>(R.id.btnEnableService).setOnClickListener { enableService() }
        findViewById<Button>(R.id.btnAccessSettings).setOnClickListener {
            tools.openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }

        // زر لكل ثيم
        val themes = findViewById<LinearLayout>(R.id.themeList)
        for (theme in AppTheme.values()) {
            val button = layoutInflater.inflate(R.layout.item_theme, themes, false) as Button
            button.text = getString(
                if (theme == settings.theme) R.string.theme_selected else theme.title, getString(theme.title)
            )
            button.setOnClickListener {
                if (theme == settings.theme) return@setOnClickListener
                settings.theme = theme
                OverlayService.instance?.rebuild()
                recreate()
            }
            themes.addView(button)
        }

        val styles = resources.getStringArray(R.array.crosshair_styles)
        val colors = resources.getStringArray(R.array.crosshair_colors)
        val style = findViewById<Button>(R.id.btnCrosshairStyle)
        val color = findViewById<Button>(R.id.btnCrosshairColor)
        fun showCrosshair() {
            style.text = getString(R.string.crosshair_style, styles[settings.crosshairStyle.mod(styles.size)])
            color.text = getString(R.string.crosshair_color, colors[settings.crosshairColor.mod(colors.size)])
        }
        showCrosshair()
        style.setOnClickListener {
            settings.crosshairStyle = (settings.crosshairStyle + 1) % styles.size
            showCrosshair()
            apply()
        }
        color.setOnClickListener {
            settings.crosshairColor = (settings.crosshairColor + 1) % colors.size
            showCrosshair()
            apply()
        }
        val crosshairSize = findViewById<SeekBar>(R.id.crosshairSizeBar)
        crosshairSize.progress = settings.crosshairSize - 12
        crosshairSize.onSeek {
            settings.crosshairSize = it + 12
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

    override fun onResume() {
        super.onResume()
        showServiceState()
        // الخدمة قد تتصل بعد لحظة
        findViewById<TextView>(R.id.autoStatus).postDelayed({ showServiceState() }, 1000L)
    }

    private fun showServiceState() {
        findViewById<TextView>(R.id.autoStatus).setText(
            when {
                GameAccessService.instance != null -> R.string.service_on
                GameAccessService.isEnabled(this) -> R.string.service_stuck
                else -> R.string.service_off
            }
        )
    }

    /** يفعّل خدمة الوصول عن طريق Shizuku، دون المرور بصفحات الإعدادات */
    private fun enableService() {
        if (ShizukuShell.state(this) != ShizukuState.READY) {
            toast(R.string.need_shizuku)
            BoostActivity.start(this)
            return
        }
        val component = GameAccessService.component(this)
        ShizukuShell.execute(this, { run ->
            val key = "enabled_accessibility_services"
            val current = run(ShellCommands.getSecure(key))
            if (!current.success) return@execute false
            run(ShellCommands.putSecure(key, ShellCommands.addService(current.output, component))).success &&
                run(ShellCommands.putSecure("accessibility_enabled", "1")).success
        }) { ok ->
            if (ok != true) toast(R.string.action_failed)
            findViewById<TextView>(R.id.autoStatus).postDelayed({ showServiceState() }, 800L)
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
