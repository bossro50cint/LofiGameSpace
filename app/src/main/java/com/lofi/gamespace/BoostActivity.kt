package com.lofi.gamespace

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.lofi.gamespace.shell.Booster
import com.lofi.gamespace.shell.ShizukuShell
import com.lofi.gamespace.shell.ShizukuState
import com.lofi.gamespace.ui.toast
import rikka.shizuku.Shizuku

/** شاشة التسريع: الاتصال بـ Shizuku وما يفتحه من مزايا */
class BoostActivity : AppCompatActivity() {

    private lateinit var booster: Booster
    private lateinit var settings: SettingsManager

    private val binderReceived = Shizuku.OnBinderReceivedListener { showState() }
    private val binderDead = Shizuku.OnBinderDeadListener { showState() }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { _, _ -> showState() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_boost)
        booster = Booster(this)
        settings = SettingsManager(this)

        click(R.id.btnShizuku) { shizukuAction() }
        click(R.id.btnGrant) {
            booster.grantPermissions {
                showState()
                toast(if (Settings.canDrawOverlays(this)) R.string.grant_done else R.string.action_failed)
            }
        }
        click(R.id.btnFreeMemory) {
            val monitor = PerformanceMonitor(this)
            val before = monitor.memory().first
            booster.freeMemory { ok ->
                if (!ok) return@freeMemory toast(R.string.action_failed)
                // الذاكرة تتحرر بعد لحظة
                findViewById<View>(R.id.btnFreeMemory).postDelayed({
                    val freed = (before - monitor.memory().first).coerceAtLeast(0L)
                    findViewById<TextView>(R.id.memoryResult).apply {
                        text = getString(R.string.freed_memory, freed.toInt())
                        visibility = View.VISIBLE
                    }
                }, 1500L)
            }
        }
        val windows = findViewById<SwitchMaterial>(R.id.switchWindows)
        windows.setOnClickListener {
            booster.setWindows(windows.isChecked) { ok ->
                toast(if (ok) R.string.windows_restart else R.string.action_failed)
                showState()
            }
        }
        click(R.id.btnReset) {
            booster.resetAll { ok ->
                showState()
                toast(if (ok) R.string.reset_done else R.string.action_failed)
            }
        }
        val refresh = findViewById<SwitchMaterial>(R.id.switchRefresh)
        refresh.setOnClickListener {
            booster.setHighRefreshRate(refresh.isChecked) { ok ->
                if (!ok) toast(R.string.action_failed)
                showState()
            }
        }

        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
    }

    override fun onResume() {
        super.onResume()
        showState()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permissionResult)
        super.onDestroy()
    }

    private fun click(id: Int, action: () -> Unit) {
        findViewById<View>(id).setOnClickListener { action() }
    }

    private fun showState() {
        val state = ShizukuShell.state(this)
        val ready = state == ShizukuState.READY

        findViewById<TextView>(R.id.shizukuStatus).setText(
            when (state) {
                ShizukuState.NOT_INSTALLED -> R.string.shizuku_not_installed
                ShizukuState.NOT_RUNNING -> R.string.shizuku_not_running
                ShizukuState.NEEDS_PERMISSION -> R.string.shizuku_needs_permission
                ShizukuState.READY -> R.string.shizuku_ready
            }
        )
        val button = findViewById<MaterialButton>(R.id.btnShizuku)
        button.visibility = if (ready) View.GONE else View.VISIBLE
        button.setText(
            when (state) {
                ShizukuState.NOT_INSTALLED -> R.string.shizuku_get
                ShizukuState.NOT_RUNNING -> R.string.shizuku_open
                else -> R.string.shizuku_allow
            }
        )
        findViewById<View>(R.id.shizukuSteps).visibility =
            if (state == ShizukuState.NOT_INSTALLED || state == ShizukuState.NOT_RUNNING) View.VISIBLE else View.GONE

        for (id in listOf(R.id.btnGrant, R.id.btnFreeMemory, R.id.btnReset, R.id.switchRefresh, R.id.switchWindows)) {
            findViewById<View>(id).isEnabled = ready
        }
        findViewById<TextView>(R.id.overlayStatus).setText(
            if (Settings.canDrawOverlays(this)) R.string.overlay_allowed else R.string.overlay_not_allowed
        )
        val rate = booster.maxRefreshRate
        findViewById<SwitchMaterial>(R.id.switchRefresh).apply {
            text = getString(R.string.lock_refresh_rate, rate)
            isChecked = settings.highRefreshRate
            visibility = if (rate > 60) View.VISIBLE else View.GONE
        }
        // أندرويد يعطّل النوافذ على هواتف الذاكرة القليلة، فنعرض السبب بدل الزر
        val windowsBlocked = booster.isLowRamDevice
        findViewById<SwitchMaterial>(R.id.switchWindows).apply {
            isChecked = booster.windowsEnabled
            visibility = if (windowsBlocked) View.GONE else View.VISIBLE
        }
        findViewById<TextView>(R.id.windowsNote)
            .setText(if (windowsBlocked) R.string.go_note else R.string.windows_note)
    }

    private fun shizukuAction() {
        when (ShizukuShell.state(this)) {
            ShizukuState.NOT_INSTALLED -> openStore()
            ShizukuState.NOT_RUNNING ->
                packageManager.getLaunchIntentForPackage(ShizukuShell.SHIZUKU_PACKAGE)?.let { startActivity(it) }
            ShizukuState.NEEDS_PERMISSION -> Shizuku.requestPermission(1)
            ShizukuState.READY -> showState()
        }
    }

    private fun openStore() {
        val store = Uri.parse("market://details?id=" + ShizukuShell.SHIZUKU_PACKAGE)
        try {
            startActivity(Intent(Intent.ACTION_VIEW, store))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
            } catch (e: ActivityNotFoundException) {
                toast(R.string.launch_failed)
            }
        }
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(
                Intent(context, BoostActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
