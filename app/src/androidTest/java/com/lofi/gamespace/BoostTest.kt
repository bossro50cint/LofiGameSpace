package com.lofi.gamespace

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.lofi.gamespace.overlay.FloatingWindowManager
import com.lofi.gamespace.overlay.OverlayService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** يختبر مزايا Shizuku مع تطبيق Shizuku الحقيقي المشغّل على المحاكي ولعبة وهمية */
@RunWith(AndroidJUnit4::class)
class BoostTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context: Context = instrumentation.targetContext
    private val pkg = context.packageName
    private val game = "com.lofi.testgame"

    @Before
    fun setUp() {
        shell("mkdir -p /data/local/tmp/shots")
        device.wakeUp()
        allowShizuku()
    }

    @After
    fun tearDown() {
        OverlayService.stop(context)
        shell("am force-stop $game")
        device.pressHome()
    }

    @Test
    fun grantBoostFpsAndReset() {
        // منح الأذونات من داخل التطبيق
        shell("appops set $pkg SYSTEM_ALERT_WINDOW ignore")
        openBoost()
        shot("20-boost")
        find(By.res(pkg, "btnGrant")).click()
        waitUntil("overlay permission not granted") { Settings.canDrawOverlays(context) }

        find(By.res(pkg, "btnFreeMemory")).click()
        find(By.res(pkg, "memoryResult"))
        shot("21-free-memory")

        // حجم اللعبة قبل التسريع ثم بعده
        val full = gameWidth()
        openHome()
        find(By.res(pkg, "gameName").text("LofiTestGame")).click(1200L)
        find(By.text("Speed boost")).click()
        shot("22-boost-levels")
        find(By.text("Medium: 70% resolution")).click()
        waitUntil("overlay config missing") {
            shell("device_config get game_overlay $game").trim() == "mode=2,downscaleFactor=0.7"
        }
        Thread.sleep(3000L)
        val boosted = gameWidth()
        shell("log -t LofiTestGame full=$full boosted=$boosted")
        assertTrue("resolution did not drop: $full -> $boosted", boosted in 1 until full * 8 / 10)

        // عداد الإطارات فوق اللعبة
        OverlayService.start(context)
        shell("am start --windowingMode 1 -n $game/.GameActivity")
        Thread.sleep(2000L)
        find(By.res(pkg, "sidebarHandle")).click()
        find(By.res(pkg, "sidebarPanel"))
        Thread.sleep(500L)
        shot("23-sidebar-tools")
        find(By.res(pkg, "btnFps")).click()
        var fps = 0
        waitUntil("FPS stayed at zero") {
            // العداد لا يستقبل اللمس، لذلك لا تراه أداة الاختبار؛ نقرأ نصه من الخدمة
            var text = ""
            instrumentation.runOnMainSync { text = OverlayService.instance?.fpsLabel.orEmpty() }
            fps = text.removePrefix("FPS ").toIntOrNull() ?: 0
            fps > 0
        }
        shell("log -t LofiTestGame fps=$fps")
        shot("24-fps-over-game")

        // إلغاء كل شيء
        OverlayService.stop(context)
        shell("am force-stop $game")
        openBoost()
        find(By.res(pkg, "btnReset")).click()
        waitUntil("boost not removed") {
            shell("device_config get game_overlay $game").trim() == "null"
        }
    }

    @Test
    fun appWindows() {
        val full = gameWidth()
        shell("logcat -c")
        instrumentation.runOnMainSync {
            assertTrue(FloatingWindowManager(context).launchExternalApp(game))
        }
        val windowed = waitForSize()
        Thread.sleep(1000L)
        shot("25-game-in-window")
        shell("log -t LofiTestGame full=$full windowed=$windowed")
        assertTrue("game did not open in a window: $full -> $windowed", windowed in 1 until full)
        shell("am force-stop $game")

        // مفتاح التجربة يغيّر إعداد النظام ويعيده
        openBoost()
        val switch = find(By.res(pkg, "switchWindows"))
        assertTrue(switch.isChecked)
        switch.click()
        waitUntil("windows still on") { freeform() != "1" }
        find(By.res(pkg, "switchWindows")).click()
        waitUntil("windows still off") { freeform() == "1" }
        assertEquals("1", freeform())
    }

    private fun freeform() = shell("settings get global enable_freeform_support").trim()

    private fun allowShizuku() {
        openBoost()
        val status = find(By.res(pkg, "shizukuStatus"))
        if (status.text.contains("✓")) return
        // اتصال Shizuku قد يصل بعد لحظة من فتح التطبيق
        // أزرار Material تعرض النص بحروف كبيرة، لذلك لا نفرّق بين الحالتين
        val button = By.res(pkg, "btnShizuku").text(Pattern.compile("(?i)allow"))
        val allow = device.wait(Until.findObject(button), 15000L)
        if (allow != null) {
            allow.click()
            find(By.text(Pattern.compile("(?i)allow all the time"))).click()
        }
        find(By.res(pkg, "shizukuStatus").textContains("✓"))
    }

    private fun gameWidth(): Int {
        shell("am force-stop $game")
        shell("logcat -c")
        shell("am start --windowingMode 1 -n $game/.GameActivity")
        val width = waitForSize()
        shell("am force-stop $game")
        return width
    }

    private fun waitForSize(): Int {
        val pattern = Regex("size (\\d+)x\\d+")
        var width = 0
        waitUntil("game did not report its size") {
            val found = pattern.findAll(shell("logcat -d -s LofiTestGame:I")).lastOrNull()
            width = found?.groupValues?.get(1)?.toInt() ?: 0
            width > 0
        }
        return width
    }

    private fun openBoost() {
        context.startActivity(
            Intent(context, BoostActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        find(By.res(pkg, "shizukuStatus"))
        Thread.sleep(800L)
    }

    private fun openHome() {
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        find(By.res(pkg, "deviceName"))
        Thread.sleep(800L)
    }

    private fun waitUntil(message: String, check: () -> Boolean) {
        repeat(40) {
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
