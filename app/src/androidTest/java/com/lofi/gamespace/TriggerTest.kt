package com.lofi.gamespace

import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.lofi.gamespace.overlay.OverlayService
import com.lofi.gamespace.triggers.Foreground
import com.lofi.gamespace.triggers.GameAccessService
import com.lofi.gamespace.triggers.InputEvent
import com.lofi.gamespace.triggers.TouchDevice
import com.lofi.gamespace.triggers.TouchProtocol
import com.lofi.gamespace.triggers.TriggerPositions
import com.lofi.gamespace.triggers.TriggerTestView
import com.lofi.gamespace.triggers.Triggers
import com.lofi.gamespace.triggers.TriggersActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern
import kotlin.math.abs

/** يضغط أزرار الصوت الحقيقية للمحاكي ويتأكد أن اللعبة استقبلت لمسات */
@RunWith(AndroidJUnit4::class)
class TriggerTest {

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
    private val audio by lazy { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    private val keyDevice by lazy {
        TouchProtocol.findKeyDevice(shell("getevent -lp"), "KEY_VOLUMEUP") ?: error("no volume key device")
    }
    private val touchDevice: TouchDevice by lazy {
        TouchProtocol.findTouchDevice(shell("getevent -lp")) ?: error("no touch device")
    }

    @Before
    fun setUp() {
        shell("mkdir -p /data/local/tmp/shots")
        shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
        shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        device.wakeUp()
        allowShizuku()
        enableService()
    }

    @After
    fun tearDown() {
        key(VOLUME_UP, false)
        key(VOLUME_DOWN, false)
        OverlayService.stop(context)
        shell("am force-stop $game")
        device.setOrientationNatural()
        device.pressHome()
    }

    @Test
    fun volumeButtonsTouchTheGame() {
        SettingsManager(context).setTriggerPositions(game, TriggerPositions(0.2f, 0.6f, 0.8f, 0.6f))
        OverlayService.start(context)
        startGame()
        waitUntil("service did not see the game") { onMain { Foreground.current } == game }

        find(By.res(pkg, "sidebarHandle")).click()
        find(By.res(pkg, "btnTriggers")).click()
        waitUntil("buttons did not turn on") { onMain { Triggers.isArmed } }
        shot("30-triggers-on")

        audio.setStreamVolume(AudioManager.STREAM_MUSIC, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 2, 0)
        val volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        shell("logcat -c")

        // R1 ثم L1 معًا ثم رفعهما
        key(VOLUME_UP, true)
        expectTouch("ACTION_DOWN", 1, 0.8f, 0.6f)
        key(VOLUME_DOWN, true)
        expectTouch("ACTION_POINTER_DOWN", 2, 0.2f, 0.6f)
        shot("31-both-held")
        key(VOLUME_UP, false)
        expectTouch("ACTION_POINTER_UP", 2, 0.8f, 0.6f)
        key(VOLUME_DOWN, false)
        expectTouch("ACTION_UP", 1, 0.2f, 0.6f)
        assertEquals("volume changed", volume, audio.getStreamVolume(AudioManager.STREAM_MUSIC))

        // إصبع حقيقي على الشاشة، والزر يضاف إليه دون أن يلغيه
        shell("logcat -c")
        val (x, y) = TouchProtocol.toRaw(0.5f, 0.4f, 0, touchDevice)
        send(TouchProtocol.down(touchDevice, 0, 100, x, y))
        expectTouch("ACTION_DOWN", 1, 0.5f, 0.4f)
        key(VOLUME_UP, true)
        expectTouch("ACTION_POINTER_DOWN", 2, 0.8f, 0.6f)
        key(VOLUME_UP, false)
        expectTouch("ACTION_POINTER_UP", 2, 0.8f, 0.6f)
        Thread.sleep(500L)
        val log = touches()
        assertTrue("the real finger was cancelled: $log", log.none { it.action == "ACTION_CANCEL" || it.action == "ACTION_UP" })
        send(TouchProtocol.up(touchDevice, 0, true))
        expectTouch("ACTION_UP", 1, 0.5f, 0.4f)

        // الشاشة بالعرض: الأماكن تبقى صحيحة
        device.setOrientationLeft()
        Thread.sleep(3000L)
        assertTrue("screen did not rotate", Triggers.screenSize(context).let { it.x > it.y })
        shot("32-landscape")
        shell("logcat -c")
        key(VOLUME_UP, true)
        expectTouch("ACTION_DOWN", 1, 0.8f, 0.6f)
        key(VOLUME_UP, false)
        expectTouch("ACTION_UP", 1, 0.8f, 0.6f)
        device.setOrientationNatural()
        Thread.sleep(3000L)

        // بعد الإيقاف يعود الزر للصوت
        find(By.res(pkg, "sidebarHandle")).click()
        find(By.res(pkg, "btnTriggers")).click()
        waitUntil("buttons did not turn off") { !onMain { Triggers.isArmed } }
        shell("logcat -c")
        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        key(VOLUME_UP, true)
        key(VOLUME_UP, false)
        waitUntil("volume button did not change the volume") {
            audio.getStreamVolume(AudioManager.STREAM_MUSIC) > before
        }
        assertTrue("touched while off", touches().isEmpty())
    }

    @Test
    fun testPadAndEditor() {
        open(TriggersActivity::class.java, "testPad")
        find(By.res(pkg, "btnTriggerTest")).click()
        waitUntil("test did not start") { onMain { Triggers.isArmed } }
        val pad = onMain {
            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .first().findViewById<TriggerTestView>(R.id.testPad)
        }
        key(VOLUME_UP, true)
        waitUntil("R1 did not light up") { onMain { pad.rightLit && !pad.leftLit } }
        key(VOLUME_DOWN, true)
        waitUntil("both did not light up") { onMain { pad.rightLit && pad.leftLit && pad.fingers == 2 } }
        shot("33-test-pad")
        key(VOLUME_UP, false)
        key(VOLUME_DOWN, false)
        waitUntil("fingers stayed down") { onMain { pad.fingers == 0 } }
        find(By.res(pkg, "btnTriggerTest")).click()

        // شاشة ضبط الأماكن: نسحب R1 ونحفظ
        OverlayService.start(context)
        startGame()
        waitUntil("service did not see the game") { onMain { Foreground.current } == game }
        SettingsManager(context).setTriggerPositions(game, TriggerPositions.DEFAULT)
        find(By.res(pkg, "sidebarHandle")).click()
        find(By.res(pkg, "btnTriggerEdit")).click()
        val right = find(By.res(pkg, "editR1"))
        Thread.sleep(500L)
        shot("34-editor")
        val screen = Triggers.screenSize(context)
        val from = right.visibleCenter
        device.swipe(from.x, from.y, screen.x / 2, screen.y * 3 / 4, 40)
        find(By.res(pkg, "editSave")).click()
        val saved = SettingsManager(context).triggerPositions(game)
        assertTrue("R1 not saved: $saved", abs(saved.rx - 0.5f) < 0.05f && abs(saved.ry - 0.75f) < 0.05f)
        assertTrue("L1 moved: $saved", abs(saved.lx - 0.12f) < 0.02f && abs(saved.ly - 0.55f) < 0.02f)
    }

    // ---------- أدوات الاختبار ----------

    private class Touch(val action: String, val count: Int, val x: Int, val y: Int) {
        override fun toString() = "$action($count) $x,$y"
    }

    private fun touches(): List<Touch> =
        Regex("touch (\\w+)(?:\\(\\d+\\))? count=(\\d+) at=(-?\\d+),(-?\\d+)")
            .findAll(shell("logcat -d -s LofiTestGame:I"))
            .map { Touch(it.groupValues[1], it.groupValues[2].toInt(), it.groupValues[3].toInt(), it.groupValues[4].toInt()) }
            .toList()

    private fun expectTouch(action: String, count: Int, u: Float, v: Float) {
        val screen = Triggers.screenSize(context)
        waitUntil("no $action count=$count at $u,$v. got: ${touches()}") {
            touches().any {
                it.action == action && it.count == count &&
                    abs(it.x - u * screen.x) < 20 && abs(it.y - v * screen.y) < 20
            }
        }
    }

    private fun key(code: Int, down: Boolean) {
        shell("sendevent $keyDevice 1 $code ${if (down) 1 else 0}")
        shell("sendevent $keyDevice 0 0 0")
        Thread.sleep(300L)
    }

    /** إصبع "حقيقي": يكتب في شاشة اللمس مباشرة */
    private fun send(events: List<InputEvent>) {
        for (event in events) {
            // sendevent لا يقبل الإشارة السالبة
            val value = event.value.toLong() and 0xffffffffL
            shell("sendevent ${touchDevice.path} ${event.type} ${event.code} $value")
        }
        Thread.sleep(300L)
    }

    private fun startGame() {
        shell("am force-stop $game")
        shell("logcat -c")
        shell("am start --windowingMode 1 -n $game/.GameActivity")
        waitUntil("game did not start") { shell("logcat -d -s LofiTestGame:I").contains("size ") }
        Thread.sleep(1500L)
    }

    private fun enableService() {
        open(TriggersActivity::class.java, "testPad")
        if (onMain { GameAccessService.instance } == null) find(By.res(pkg, "btnEnableService")).click()
        waitUntil("accessibility service did not connect") { onMain { GameAccessService.instance } != null }
        Thread.sleep(1500L)
        shot("29-buttons-screen")
    }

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

private const val VOLUME_DOWN = 114
private const val VOLUME_UP = 115
