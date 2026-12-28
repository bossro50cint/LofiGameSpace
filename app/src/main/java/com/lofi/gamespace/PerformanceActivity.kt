package com.lofi.gamespace

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

/** مركز الأداء: معلومات حقيقية فقط وملفات اللعب */
class PerformanceActivity : AppCompatActivity() {

    private lateinit var monitor: PerformanceMonitor
    private lateinit var settings: SettingsManager
    private val handler = Handler(Looper.getMainLooper())

    private val update = object : Runnable {
        override fun run() {
            showStats()
            handler.postDelayed(this, 2000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_performance)
        monitor = PerformanceMonitor(this)
        settings = SettingsManager(this)
        val tools = GamingToolsManager(this)

        val group = findViewById<RadioGroup>(R.id.profileGroup)
        for (profile in GamingProfile.values()) {
            val button = RadioButton(this)
            button.id = View.generateViewId()
            button.text = getString(R.string.profile_line, getString(profile.title), getString(profile.description))
            button.setTextColor(getColor(R.color.text_primary))
            button.setPadding(8, 16, 8, 16)
            group.addView(button)
            if (profile == settings.defaultProfile) group.check(button.id)
            button.setOnClickListener { settings.defaultProfile = profile }
        }

        findViewById<View>(R.id.btnBatterySaver).setOnClickListener {
            tools.openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS)
        }
        findViewById<View>(R.id.btnDisplay).setOnClickListener {
            tools.openSettings(Settings.ACTION_DISPLAY_SETTINGS)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(update)
    }

    override fun onPause() {
        handler.removeCallbacks(update)
        super.onPause()
    }

    private fun showStats() {
        val battery = monitor.battery()
        val (used, total) = monitor.memory()
        val (free, size) = monitor.storage()
        val unknown = getString(R.string.not_available)
        val frequencies = monitor.cpuFrequencies()

        findViewById<TextView>(R.id.statMemory).text =
            getString(R.string.stat_memory, used.toInt(), total.toInt())
        findViewById<TextView>(R.id.statCpu).text = getString(
            R.string.stat_cpu, monitor.cpuCores,
            if (frequencies.isEmpty()) unknown else frequencies.joinToString(" · ")
        )
        findViewById<TextView>(R.id.statBattery).text = getString(
            R.string.stat_battery,
            battery.percent?.let { "$it%" } ?: unknown,
            battery.temperature?.let { "%.1f°C".format(it) } ?: unknown
        )
        findViewById<TextView>(R.id.statThermal).text =
            getString(R.string.stat_thermal, monitor.thermalLabel(this))
        findViewById<TextView>(R.id.statStorage).text =
            getString(R.string.stat_storage, free, size)
        findViewById<TextView>(R.id.statScreen).text =
            getString(R.string.stat_screen, monitor.refreshRate())
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, PerformanceActivity::class.java))
        }
    }
}
