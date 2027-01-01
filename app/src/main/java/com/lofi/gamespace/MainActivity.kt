package com.lofi.gamespace

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.lofi.gamespace.ui.ThemedActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.lofi.gamespace.overlay.FloatingWindowManager
import com.lofi.gamespace.overlay.OverlayService
import com.lofi.gamespace.shell.Booster
import com.lofi.gamespace.shell.ShizukuShell
import com.lofi.gamespace.shell.ShizukuState
import com.lofi.gamespace.triggers.TriggersActivity
import com.lofi.gamespace.ui.DashboardTiles
import com.lofi.gamespace.ui.GameCards
import com.lofi.gamespace.ui.Tile
import com.lofi.gamespace.ui.UiAnimations
import com.lofi.gamespace.ui.toast
import java.util.concurrent.Executors

/** الشاشة الرئيسية للتطبيق */
class MainActivity : ThemedActivity() {

    private lateinit var games: GameManager
    private lateinit var settings: SettingsManager
    private lateinit var tools: GamingToolsManager
    private lateinit var monitor: PerformanceMonitor
    private lateinit var booster: Booster
    private val background = Executors.newSingleThreadExecutor()
    private var sidebarRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        games = GameManager(this)
        settings = SettingsManager(this)
        tools = GamingToolsManager(this)
        monitor = PerformanceMonitor(this)
        booster = Booster(this)

        findViewById<View>(R.id.languageButton).setOnClickListener { switchLanguage() }
        findViewById<View>(R.id.boostButton).setOnClickListener { BoostActivity.start(this) }
        findViewById<View>(R.id.triggersButton).setOnClickListener { TriggersActivity.start(this) }
        findViewById<View>(R.id.addGameButton).setOnClickListener {
            AppPickerActivity.start(this, AppPickerActivity.MODE_GAMES)
        }

        // الحركة تظهر عند أول فتح فقط، وليس عند تدوير الشاشة
        if (savedInstanceState == null && settings.animations) {
            UiAnimations.playEntrance(findViewById<ViewGroup>(R.id.content))
        }
    }

    override fun onResume() {
        super.onResume()
        // انتهت جلسة اللعب: نعيد إعدادات الهاتف كما كانت
        tools.restore(settings)
        showDeviceInfo()
        showTiles()
        loadGames()

        // رجع المستخدم من صفحة الإذن
        if (sidebarRequested && Settings.canDrawOverlays(this)) startSidebar()
        sidebarRequested = false
    }

    override fun onDestroy() {
        background.shutdown()
        super.onDestroy()
    }

    private fun showDeviceInfo() {
        // بعض الهواتف تكتب اسم الشركة داخل اسم الموديل أيضًا
        findViewById<TextView>(R.id.deviceName).text =
            if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) Build.MODEL
            else getString(R.string.device_name, Build.MANUFACTURER, Build.MODEL)
        findViewById<TextView>(R.id.androidVersion).text =
            getString(R.string.android_version, Build.VERSION.RELEASE)
        val percent = monitor.battery().percent
        findViewById<TextView>(R.id.batteryLevel).text =
            if (percent != null) getString(R.string.battery_level, percent)
            else getString(R.string.battery_unknown)
    }

    private fun showTiles() {
        val running = OverlayService.instance != null
        DashboardTiles.fill(
            findViewById(R.id.tilesGrid),
            listOf(
                Tile(R.drawable.ic_speed, R.string.tile_performance, R.string.tile_performance_sub) {
                    PerformanceActivity.start(this)
                },
                Tile(R.drawable.ic_tools, R.string.tile_toolbox, R.string.tile_toolbox_sub) {
                    ToolboxActivity.start(this)
                },
                Tile(R.drawable.ic_sidebar, R.string.tile_sidebar, if (running) R.string.on else R.string.off) {
                    toggleSidebar()
                },
                Tile(R.drawable.ic_settings, R.string.tile_settings, R.string.tile_settings_sub) {
                    SettingsActivity.start(this)
                }
            )
        )
    }

    private fun loadGames() {
        background.execute {
            val library = games.loadLibrary()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                GameCards.fillGrid(findViewById(R.id.gamesGrid), library.games, ::play, ::showGameMenu)
                GameCards.fillRow(findViewById(R.id.recentRow), library.recent, ::play, ::showGameMenu)
                findViewById<View>(R.id.recentSection).visibility =
                    if (library.recent.isEmpty()) View.GONE else View.VISIBLE
                findViewById<TextView>(R.id.gamesHint)
                    .setText(if (library.games.isEmpty()) R.string.no_games else R.string.games_hint)
            }
        }
    }

    private fun play(game: InstalledApp) {
        tools.applyProfile(settings.gameProfile(game.packageName) ?: settings.defaultProfile, settings)
        if (settings.autoSidebar && Settings.canDrawOverlays(this)) OverlayService.start(this)
        if (!games.launch(game.packageName)) {
            tools.restore(settings)
            toast(R.string.launch_failed)
        }
    }

    private fun showGameMenu(game: InstalledApp) {
        val options = arrayOf(
            getString(R.string.play),
            getString(R.string.open_in_window),
            getString(R.string.game_profile),
            getString(R.string.game_boost),
            getString(R.string.remove_game)
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(game.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> play(game)
                    1 -> openInWindow(game)
                    2 -> chooseProfile(game)
                    3 -> chooseBoost(game)
                    else -> {
                        if (settings.boost(game.packageName) != 0) booster.setBoost(game.packageName, 0) {}
                        games.remove(game.packageName)
                        loadGames()
                    }
                }
            }
            .show()
    }

    private fun openInWindow(game: InstalledApp) {
        val windows = FloatingWindowManager(this)
        if (!windows.supportsFreeform()) toast(R.string.no_freeform)
        if (!windows.launchExternalApp(game.packageName)) toast(R.string.launch_failed)
    }

    private fun chooseProfile(game: InstalledApp) {
        val profiles = GamingProfile.values()
        val names = arrayOf(getString(R.string.profile_default)) + profiles.map { getString(it.title) }
        val current = settings.gameProfile(game.packageName)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.game_profile)
            .setSingleChoiceItems(names, if (current == null) 0 else current.ordinal + 1) { dialog, which ->
                settings.setGameProfile(game.packageName, profiles.getOrNull(which - 1))
                dialog.dismiss()
            }
            .show()
    }

    /** تقليل دقة اللعبة يخفف الحمل على كرت الشاشة */
    private fun chooseBoost(game: InstalledApp) {
        if (ShizukuShell.state(this) != ShizukuState.READY) {
            toast(R.string.need_shizuku)
            BoostActivity.start(this)
            return
        }
        if (!booster.canBoost(game.packageName)) {
            toast(R.string.boost_not_game)
            return
        }
        val levels = intArrayOf(0, 70, 50)
        val names = arrayOf(
            getString(R.string.boost_off), getString(R.string.boost_medium), getString(R.string.boost_strong)
        )
        val current = levels.indexOf(settings.boost(game.packageName)).coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.game_boost)
            .setSingleChoiceItems(names, current) { dialog, which ->
                dialog.dismiss()
                booster.setBoost(game.packageName, levels[which]) { ok ->
                    toast(if (ok) R.string.boost_applied else R.string.action_failed)
                }
            }
            .show()
    }

    private fun toggleSidebar() {
        if (OverlayService.instance != null) {
            OverlayService.stop(this)
            findViewById<View>(R.id.tilesGrid).postDelayed({ showTiles() }, 300L)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            askForOverlay()
            return
        }
        startSidebar()
    }

    private fun askForOverlay() {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.permission_needed)
            .setNegativeButton(android.R.string.cancel, null)
        val openSettings = {
            sidebarRequested = true
            tools.openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, forThisApp = true)
        }
        if (booster.isLowRamDevice) {
            // صفحة الإذن معطّلة غالبًا على Android Go
            dialog.setMessage(R.string.overlay_explanation_go)
                .setPositiveButton(R.string.use_shizuku) { _, _ -> BoostActivity.start(this) }
                .setNeutralButton(R.string.open_settings) { _, _ -> openSettings() }
        } else {
            dialog.setMessage(R.string.overlay_explanation)
                .setPositiveButton(R.string.open_settings) { _, _ -> openSettings() }
        }
        dialog.show()
    }

    private fun startSidebar() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        OverlayService.start(this)
        findViewById<View>(R.id.tilesGrid).postDelayed({ showTiles() }, 500L)
    }

    private fun switchLanguage() {
        val current = resources.configuration.locales[0].language
        val next = if (current == "ar") "en" else "ar"
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next))
    }
}
