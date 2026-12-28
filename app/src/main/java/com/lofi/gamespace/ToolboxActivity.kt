package com.lofi.gamespace

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.lofi.gamespace.capture.CaptureRequestActivity
import com.lofi.gamespace.capture.CaptureService
import com.lofi.gamespace.ui.onSeek
import com.lofi.gamespace.ui.toast

/** صندوق أدوات اللعب */
class ToolboxActivity : AppCompatActivity() {

    private lateinit var tools: GamingToolsManager
    private lateinit var monitor: PerformanceMonitor

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_toolbox)
        tools = GamingToolsManager(this)
        monitor = PerformanceMonitor(this)

        click(R.id.btnDnd) {
            if (tools.setDnd(!tools.isDndOn())) {
                findViewById<View>(R.id.btnDnd).postDelayed({ showState() }, 200L)
            } else {
                toast(R.string.need_dnd_access)
                tools.openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            }
        }

        findViewById<SeekBar>(R.id.brightnessBar).onSeek { value ->
            if (!tools.setBrightnessPercent(value)) {
                toast(R.string.need_write_settings)
                tools.openSettings(Settings.ACTION_MANAGE_WRITE_SETTINGS, forThisApp = true)
            }
        }
        findViewById<SeekBar>(R.id.volumeBar).onSeek { tools.setVolume(it) }

        click(R.id.btnScreenshot) { CaptureRequestActivity.start(this, CaptureService.MODE_SCREENSHOT) }
        click(R.id.btnRecord) {
            if (CaptureService.isRecording) {
                CaptureService.stop(this)
                findViewById<View>(R.id.btnRecord).postDelayed({ showState() }, 500L)
            } else {
                CaptureRequestActivity.start(this, CaptureService.MODE_RECORD)
            }
        }

        click(R.id.btnNotificationSettings) {
            tools.openSettings(
                if (Build.VERSION.SDK_INT >= 33) Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
                else Settings.ACTION_SETTINGS
            )
        }
        click(R.id.btnSoundSettings) { tools.openSettings(Settings.ACTION_SOUND_SETTINGS) }
        click(R.id.btnTouchSettings) { tools.openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        click(R.id.btnDeveloperSettings) { tools.openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }
        click(R.id.btnNetworkSettings) { tools.openSettings(Settings.ACTION_WIRELESS_SETTINGS) }
        click(R.id.btnBatterySettings) { tools.openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS) }
    }

    override fun onResume() {
        super.onResume()
        showState()
    }

    private fun showState() {
        findViewById<TextView>(R.id.btnDnd).setText(if (tools.isDndOn()) R.string.dnd_on else R.string.dnd_off)
        findViewById<TextView>(R.id.btnRecord)
            .setText(if (CaptureService.isRecording) R.string.stop_recording else R.string.record)
        findViewById<SeekBar>(R.id.brightnessBar).progress = tools.brightnessPercent()
        val volume = findViewById<SeekBar>(R.id.volumeBar)
        volume.max = tools.maxVolume()
        volume.progress = tools.volume()

        val battery = monitor.battery()
        val unknown = getString(R.string.not_available)
        findViewById<TextView>(R.id.batteryInfo).text = getString(
            R.string.battery_details,
            battery.percent?.let { "$it%" } ?: unknown,
            battery.temperature?.let { "%.1f°C".format(it) } ?: unknown,
            battery.volts?.let { "%.2f V".format(it) } ?: unknown,
            getString(if (battery.charging) R.string.charging else R.string.not_charging)
        )
        findViewById<TextView>(R.id.networkInfo).text = tools.networkInfo(this)
    }

    private fun click(id: Int, action: () -> Unit) {
        findViewById<View>(id).setOnClickListener { action() }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(Intent(context, ToolboxActivity::class.java))
        }
    }
}
