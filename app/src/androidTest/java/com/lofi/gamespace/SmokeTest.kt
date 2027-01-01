package com.lofi.gamespace

import android.content.Context
import android.content.Intent
import android.graphics.Point
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** يشغّل التطبيق على محاكي أندرويد 13 ويضغط أزراره كما يفعل المستخدم */
@RunWith(AndroidJUnit4::class)
class SmokeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context: Context = instrumentation.targetContext
    private val pkg = context.packageName

    @Before
    fun setUp() {
        shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
        shell("appops set $pkg WRITE_SETTINGS allow")
        shell("cmd notification allow_dnd $pkg")
        shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        shell("mkdir -p /data/local/tmp/shots")
        device.wakeUp()
    }

    @After
    fun tearDown() {
        com.lofi.gamespace.overlay.OverlayService.stop(context)
        device.setOrientationNatural()
        device.pressHome()
    }

    @Test
    fun screensOpen() {
        openHome()
        shot("01-home")
        start(PerformanceActivity::class.java)
        find(By.res(pkg, "statMemory"))
        shot("02-performance")
        start(ToolboxActivity::class.java)
        find(By.res(pkg, "brightnessBar"))
        shot("03-toolbox")
        find(By.res(pkg, "btnDnd")).click()
        device.waitForIdle()
        find(By.res(pkg, "btnDnd")).click()
        start(SettingsActivity::class.java)
        find(By.res(pkg, "switchAutoSidebar"))
        shot("04-settings")
    }

    @Test
    fun addAndRemoveGame() {
        openHome()
        AppPickerActivity.start(context, AppPickerActivity.MODE_GAMES)
        find(By.res(pkg, "searchField")).text = "Clock"
        device.waitForIdle()
        val row = find(By.res(pkg, "appName").text("Clock"))
        shot("05-picker")
        row.click()
        device.pressBack()
        device.pressBack()
        openHome()
        val card = find(By.res(pkg, "gameName").text("Clock"))
        shot("06-game-added")
        card.click(1200L)
        find(By.text("Remove from list")).click()
        assertTrue(device.wait(Until.gone(By.res(pkg, "gameName").text("Clock")), 5000L))
    }

    @Test
    fun floatingWindows() {
        openHome()
        com.lofi.gamespace.overlay.OverlayService.start(context)
        device.pressHome()

        openPanel()
        shot("07-sidebar")
        find(By.res(pkg, "btnCalculator")).click()
        for (key in listOf("7", "+", "8", "=")) find(By.pkg(pkg).text(key)).click()
        assertEquals("15", find(By.res(pkg, "calcDisplay")).text)
        shot("08-calculator")

        // تحريك النافذة
        val before = find(By.res(pkg, "windowTitle")).visibleBounds
        device.swipe(before.centerX(), before.centerY(), before.centerX(), before.centerY() + 200, 30)
        device.waitForIdle()
        val after = find(By.res(pkg, "windowTitle")).visibleBounds
        assertTrue("window did not move", after.top > before.top + 100)

        // تغيير الحجم
        val handle = find(By.res(pkg, "windowResize")).visibleCenter
        device.swipe(handle.x, handle.y, handle.x + 60, handle.y + 100, 30)
        device.waitForIdle()
        val bigger: Point = find(By.res(pkg, "windowResize")).visibleCenter
        assertTrue("window did not resize", bigger.y > handle.y + 40)

        // تصغير ثم استرجاع ثم إغلاق
        find(By.res(pkg, "windowMinimize")).click()
        assertTrue(device.wait(Until.gone(By.res(pkg, "calcDisplay")), 3000L))
        shot("09-minimized")
        find(By.res(pkg, "windowMinimize")).click()
        find(By.res(pkg, "calcDisplay"))
        find(By.res(pkg, "windowClose")).click()
        assertTrue(device.wait(Until.gone(By.res(pkg, "windowTitle")), 3000L))

        openPanel()
        find(By.res(pkg, "btnNotes")).click()
        find(By.res(pkg, "notesField")).click()
        device.waitForIdle()
        find(By.res(pkg, "notesField")).text = "hello game"
        shot("10-notes")
        find(By.res(pkg, "windowClose")).click()

        openPanel()
        find(By.res(pkg, "btnBrowser")).click()
        find(By.res(pkg, "browserAddress"))
        Thread.sleep(4000L)
        shot("11-browser")
        find(By.res(pkg, "windowClose")).click()

        // الوضع العرضي (الشاشة الرئيسية للمحاكي لا تدور، لذلك نفتح التطبيق أولًا)
        openHome()
        device.setOrientationLeft()
        Thread.sleep(2000L)
        assertTrue("screen did not rotate", device.displayWidth > device.displayHeight)
        openPanel()
        shot("12-sidebar-landscape")
        find(By.res(pkg, "btnClosePanel")).click()
    }

    @Test
    fun screenshotAndRecording() {
        openHome()
        com.lofi.gamespace.overlay.OverlayService.start(context)
        device.pressHome()

        openPanel()
        find(By.res(pkg, "btnScreenshot")).click()
        approveCapture()
        waitForFile("/sdcard/Pictures/Neonix", ".png")

        Thread.sleep(2000L)
        openPanel()
        find(By.res(pkg, "btnRecord")).click()
        approveCapture()
        Thread.sleep(4000L)
        openPanel()
        find(By.res(pkg, "btnRecord")).click()
        waitForFile("/sdcard/Movies/Neonix", ".mp4")
    }

    @Test
    fun arabicAndLandscape() {
        shell("cmd locale set-app-locales $pkg --locales ar")
        try {
            openHome()
            find(By.text("ألعابي"))
            shot("13-arabic")
            device.setOrientationLeft()
            Thread.sleep(2000L)
            shot("14-arabic-landscape")
            device.setOrientationNatural()
            Thread.sleep(1500L)
            com.lofi.gamespace.overlay.OverlayService.start(context)
            openPanel()
            shot("15-arabic-sidebar")
            find(By.res(pkg, "btnCalculator")).click()
            find(By.res(pkg, "calcDisplay"))
            shot("16-arabic-calculator")
        } finally {
            shell("cmd locale set-app-locales $pkg --locales en")
        }
    }

    @Test
    fun themeCrosshairAndInfoBar() {
        val settings = SettingsManager(context)
        settings.theme = com.lofi.gamespace.ui.AppTheme.BLUE
        try {
            openHome()
            shot("17-blue-home")
            start(SettingsActivity::class.java)
            find(By.res(pkg, "switchAutoMode"))
            shot("18-blue-settings")
            com.lofi.gamespace.overlay.OverlayService.start(context)
            device.pressHome()
            openPanel()
            shot("19a-blue-sidebar")
            find(By.res(pkg, "btnCrosshair")).click()
            openPanel()
            find(By.res(pkg, "btnHud")).click()
            var text = ""
            repeat(20) {
                if (!text.contains("ms")) {
                    Thread.sleep(500L)
                    instrumentation.runOnMainSync {
                        text = com.lofi.gamespace.overlay.OverlayService.instance?.fpsLabel.orEmpty()
                    }
                }
            }
            // بدون Shizuku لا يوجد FPS، لكن البطارية وping يظهران
            assertTrue("info bar shows: $text", text.contains("%") && text.contains("ping"))
            shot("19b-crosshair-info")
        } finally {
            settings.theme = com.lofi.gamespace.ui.AppTheme.RED
        }
    }

    private fun approveCapture() {
        val button = find(By.text(Pattern.compile("(?i)start now|start")))
        button.click()
    }

    private fun openHome() {
        start(MainActivity::class.java)
        find(By.res(pkg, "deviceName"))
        Thread.sleep(800L)
    }

    private fun start(activity: Class<*>) {
        context.startActivity(
            Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        )
        device.waitForIdle()
    }

    private fun openPanel() {
        find(By.res(pkg, "sidebarHandle")).click()
        find(By.res(pkg, "sidebarPanel"))
        Thread.sleep(500L)
    }

    private fun find(selector: BySelector): UiObject2 {
        val found = device.wait(Until.findObject(selector), 10000L)
        if (found == null) {
            shot("failure-${System.currentTimeMillis()}")
            fail("Not found on screen: $selector")
        }
        return found!!
    }

    private fun waitForFile(folder: String, extension: String) {
        repeat(20) {
            if (shell("ls $folder").contains(extension)) return
            Thread.sleep(500L)
        }
        shot("failure-${System.currentTimeMillis()}")
        fail("No $extension file in $folder")
    }

    private fun shot(name: String) {
        Thread.sleep(400L)
        shell("screencap -p /data/local/tmp/shots/$name.png")
    }

    private fun shell(command: String): String = device.executeShellCommand(command)
}
