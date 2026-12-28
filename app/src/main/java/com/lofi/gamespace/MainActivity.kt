package com.lofi.gamespace

import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.lofi.gamespace.ui.DashboardTiles
import com.lofi.gamespace.ui.UiAnimations

/** الشاشة الرئيسية للتطبيق */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        setupLanguageButton()
        setupAddGameButton()
        DashboardTiles.fill(findViewById<GridLayout>(R.id.tilesGrid)) { stage ->
            showComingSoon(stage)
        }

        // الحركة تظهر عند أول فتح فقط، وليس عند تدوير الشاشة
        if (savedInstanceState == null) {
            UiAnimations.playEntrance(findViewById<ViewGroup>(R.id.content))
        }
    }

    override fun onResume() {
        super.onResume()
        // نحدّث المعلومات كلما رجع المستخدم للتطبيق (بدون خدمة في الخلفية)
        showDeviceInfo()
    }

    private fun showDeviceInfo() {
        findViewById<TextView>(R.id.deviceName).text =
            getString(R.string.device_name, Build.MANUFACTURER, Build.MODEL)
        findViewById<TextView>(R.id.androidVersion).text =
            getString(R.string.android_version, Build.VERSION.RELEASE)

        val batteryManager = getSystemService(BATTERY_SERVICE) as BatteryManager
        val level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        findViewById<TextView>(R.id.batteryLevel).text =
            if (level in 0..100) getString(R.string.battery_level, level)
            else getString(R.string.battery_unknown)
    }

    private fun setupLanguageButton() {
        findViewById<View>(R.id.languageButton).setOnClickListener {
            val current = resources.configuration.locales[0].language
            val next = if (current == "ar") "en" else "ar"
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next))
        }
    }

    private fun setupAddGameButton() {
        findViewById<View>(R.id.addGameButton).setOnClickListener {
            showComingSoon(2)
        }
    }

    private fun showComingSoon(stage: Int) {
        Toast.makeText(this, getString(R.string.coming_in_stage, stage), Toast.LENGTH_SHORT).show()
    }
}
