package com.lofi.gamespace.auto

import android.content.Context
import android.provider.Settings
import com.lofi.gamespace.GameManager
import com.lofi.gamespace.GamingToolsManager
import com.lofi.gamespace.SettingsManager
import com.lofi.gamespace.overlay.OverlayService
import com.lofi.gamespace.shell.Booster
import com.lofi.gamespace.shell.ShizukuShell
import com.lofi.gamespace.shell.ShizukuState

/** وضع اللعب التلقائي: يطبّق إعدادات اللعبة عند فتحها من أي مكان، ويعيدها عند الخروج */
class AutoMode(context: Context) {

    private val appContext = context.applicationContext
    private val settings = SettingsManager(appContext)
    private val tools = GamingToolsManager(appContext)
    private val games = GameManager(appContext)
    private var playing: String? = null

    fun onApp(packageName: String) {
        if (settings.autoMode && games.isGame(packageName)) enter(packageName) else leave()
    }

    private fun enter(packageName: String) {
        if (playing == packageName) return
        playing = packageName
        tools.applyProfile(settings.gameProfile(packageName) ?: settings.defaultProfile, settings)
        if (settings.autoFreeRam && ShizukuShell.state(appContext) == ShizukuState.READY) {
            Booster(appContext).freeMemory {}
        }
        if (settings.autoSidebar && Settings.canDrawOverlays(appContext)) OverlayService.start(appContext)
    }

    fun leave() {
        if (playing == null) return
        playing = null
        tools.restore(settings)
    }
}
