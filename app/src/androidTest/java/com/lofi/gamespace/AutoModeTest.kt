package com.lofi.gamespace

import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.lofi.gamespace.auto.GameAccessService
import com.lofi.gamespace.overlay.OverlayService
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** يفعّل الخدمة من الإعدادات ثم يفتح لعبة من خارج التطبيق ويخرج منها */
@RunWith(AndroidJUnit4::class)
class AutoModeTest {

    companion object {
        // أداة الاختبار توقف خدمات الوصول الأخرى ما لم نمنعها
        @JvmStatic
        @BeforeClass
        fun keepAccessibilityServices() {
            Configurator.getInstance().uiAutomationFlags =
                UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        }
    }

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device by lazy { UiDevice.getInstance(instrumentation) }
    private val context: Context = instrumentation.targetContext
    private val pkg = context.packageName
    private val game = "com.lofi.testgame"

    @Before
    fun setUp() {
        shell("mkdir -p /data/local/tmp/shots")
        shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
        shell("appops set $pkg WRITE_SETTINGS allow")
        shell("cmd notification allow_dnd $pkg")
        shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        shell("cmd notification set_dnd off")
        shell("settings put system screen_brightness_mode 0")
        shell("settings put system screen_brightness 50")
        device.wakeUp()
        allowShizuku()
    }

    @After
    fun tearDown() {
        OverlayService.stop(context)
        shell("am force-stop $game")
        shell("settings delete secure enabled_accessibility_services")
        device.pressHome()
    }

    @Test
    fun gameSettingsApplyAndRestore() {
        val settings = SettingsManager(context)
        settings.autoFreeRam = false
        GameManager(context).add(game)
        settings.setGameProfile(game, GamingProfile.PERFORMANCE)

        open(SettingsActivity::class.java, "themeList")
        val button = By.res(pkg, "btnEnableService")
        find(By.scrollable(true)).scrollUntil(Direction.DOWN, Until.findObject(button))
        find(button).click()
        waitUntil("accessibility service did not connect") { onMain { GameAccessService.instance != null } }
        shot("30-auto-service-on")

        shell("am start --windowingMode 1 -n $game/.GameActivity")
        waitUntil("brightness not raised: ${brightness()}") { brightness() > 150 }
        waitUntil("do not disturb not on") { zen() != "0" }
        find(By.res(pkg, "sidebarHandle"))
        shot("31-auto-in-game")

        device.pressHome()
        waitUntil("brightness not restored: ${brightness()}") { brightness() == 50 }
        waitUntil("do not disturb still on") { zen() == "0" }
    }

    private fun brightness() = shell("settings get system screen_brightness").trim().toIntOrNull() ?: -1

    private fun zen() = shell("settings get global zen_mode").trim()

    private fun allowShizuku() {
        open(BoostActivity::class.java, "shizukuStatus")
        if (find(By.res(pkg, "shizukuStatus")).text.contains("✓")) return
        val button = By.res(pkg, "btnShizuku").text(Pattern.compile("(?i)allow"))
        val allow = device.wait(Until.findObject(button), 15000L)
        if (allow != null) {
            allow.click()
            find(By.text(Pattern.compile("(?i)allow all the time"))).click()
        }
        find(By.res(pkg, "shizukuStatus").textContains("✓"))
    }

    private fun open(activity: Class<*>, id: String) {
        context.startActivity(
            Intent(context, activity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        find(By.res(pkg, id))
        Thread.sleep(800L)
    }

    private fun <T> onMain(read: () -> T): T {
        var value: T? = null
        instrumentation.runOnMainSync { value = read() }
        @Suppress("UNCHECKED_CAST")
        return value as T
    }

    private fun waitUntil(message: String, check: () -> Boolean) {
        repeat(30) {
            if (check()) return
            Thread.sleep(500L)
        }
        shot("failure-${System.currentTimeMillis()}")
        fail(message)
    }

    private fun find(selector: BySelector): UiObject2 {
        val found = device.wait(Until.findObject(selector), 10000L)
        if (found == null) {
            shot("failure-${System.currentTimeMillis()}")
            fail("Not found on screen: $selector")
        }
        return found!!
    }

    private fun shot(name: String) {
        Thread.sleep(400L)
        shell("screencap -p /data/local/tmp/shots/$name.png")
    }

    private fun shell(command: String): String = device.executeShellCommand(command)
}
