package com.lofi.gamespace.triggers

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import com.lofi.gamespace.BoostActivity
import com.lofi.gamespace.GamingToolsManager
import com.lofi.gamespace.R
import com.lofi.gamespace.shell.ShellCommands
import com.lofi.gamespace.shell.ShizukuShell
import com.lofi.gamespace.shell.ShizukuState
import com.lofi.gamespace.ui.ThemedActivity
import com.lofi.gamespace.ui.toast

/** تجهيز أزرار الصوت كأزرار لعب، مع لوحة لاختبارها */
class TriggersActivity : ThemedActivity() {

    private var testing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_triggers)
        findViewById<Button>(R.id.btnTriggerShizuku).setOnClickListener { BoostActivity.start(this) }
        findViewById<Button>(R.id.btnEnableService).setOnClickListener { enableService() }
        findViewById<Button>(R.id.btnAccessSettings).setOnClickListener {
            GamingToolsManager(this).openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        }
        findViewById<Button>(R.id.btnTriggerTest).setOnClickListener {
            if (testing) stopTest() else startTest()
        }
    }

    override fun onResume() {
        super.onResume()
        showState()
        // اتصال Shizuku والخدمة قد يصلان بعد لحظة
        findViewById<TextView>(R.id.serviceStatus).postDelayed({ showState() }, 1000L)
    }

    override fun onPause() {
        stopTest()
        super.onPause()
    }

    private fun showState() {
        val ready = ShizukuShell.state(this) == ShizukuState.READY
        findViewById<TextView>(R.id.triggerShizukuStatus)
            .setText(if (ready) R.string.shizuku_ready else R.string.need_shizuku)
        findViewById<TextView>(R.id.serviceStatus).setText(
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
            findViewById<TextView>(R.id.serviceStatus).postDelayed({ showState() }, 800L)
        }
    }

    private fun startTest() {
        if (ShizukuShell.state(this) != ShizukuState.READY || GameAccessService.instance == null) {
            toast(R.string.triggers_need_setup)
            return
        }
        val pad = findViewById<TriggerTestView>(R.id.testPad)
        Foreground.update(packageName)
        Triggers.arm(this, packageName, pad.positions()) { error ->
            val result = findViewById<TextView>(R.id.testResult)
            if (error == null) {
                testing = true
                findViewById<Button>(R.id.btnTriggerTest).setText(R.string.triggers_test_stop)
                result.setText(R.string.triggers_test_hint)
            } else {
                result.text = getString(R.string.triggers_failed, error)
            }
        }
    }

    private fun stopTest() {
        if (!testing) return
        testing = false
        Triggers.disarm(this)
        findViewById<Button>(R.id.btnTriggerTest).setText(R.string.triggers_test)
        findViewById<TextView>(R.id.testResult).text = ""
    }

    companion object {
        fun start(context: Context) {
            context.startActivity(
                Intent(context, TriggersActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
