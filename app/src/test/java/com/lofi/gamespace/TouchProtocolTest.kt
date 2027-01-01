package com.lofi.gamespace

import com.lofi.gamespace.shell.ShellCommands
import com.lofi.gamespace.triggers.TouchDevice
import com.lofi.gamespace.triggers.TouchProtocol
import com.lofi.gamespace.triggers.TriggerPositions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TouchProtocolTest {

    private val getevent = """
        add device 1: /dev/input/event0
          name:     "gpio-keys"
          events:
            KEY (0001): KEY_VOLUMEDOWN        KEY_VOLUMEUP          KEY_POWER
          input props:
            <none>
        add device 2: /dev/input/event3
          name:     "touchpanel"
          events:
            KEY (0001): BTN_TOOL_FINGER       BTN_TOUCH
            ABS (0003): ABS_MT_SLOT           : value 0, min 0, max 9, fuzz 0, flat 0, resolution 0
                        ABS_MT_TOUCH_MAJOR    : value 0, min 0, max 255, fuzz 0, flat 0, resolution 0
                        ABS_MT_POSITION_X     : value 0, min 0, max 719, fuzz 0, flat 0, resolution 0
                        ABS_MT_POSITION_Y     : value 0, min 0, max 1611, fuzz 0, flat 0, resolution 0
                        ABS_MT_TRACKING_ID    : value 0, min 0, max 65535, fuzz 0, flat 0, resolution 0
          input props:
            INPUT_PROP_DIRECT
    """.trimIndent()

    private val device = TouchDevice("/dev/input/event3", 0, 719, 0, 1611, 9, hasBtnTouch = true)

    @Test
    fun findsTouchScreenAndVolumeKeys() {
        val found = TouchProtocol.findTouchDevice(getevent)!!
        assertEquals("/dev/input/event3", found.path)
        assertEquals(719, found.maxX)
        assertEquals(1611, found.maxY)
        assertEquals(9, found.maxSlot)
        assertEquals(255, found.maxMajor)
        assertEquals(0, found.maxPressure)
        assertEquals(true, found.hasBtnTouch)
        assertEquals("/dev/input/event0", TouchProtocol.findKeyDevice(getevent, "KEY_VOLUMEUP"))
        assertNull(TouchProtocol.findTouchDevice("add device 1: /dev/input/event0\n  name: x"))
    }

    @Test
    fun mapsScreenPointsForEveryRotation() {
        // نقطة قرب أعلى يسار الشاشة كما يراها المستخدم
        assertEquals(72 to 322, TouchProtocol.toRaw(0.1f, 0.2f, 0, device))
        assertEquals(575 to 161, TouchProtocol.toRaw(0.1f, 0.2f, 1, device))
        assertEquals(647 to 1289, TouchProtocol.toRaw(0.1f, 0.2f, 2, device))
        assertEquals(144 to 1450, TouchProtocol.toRaw(0.1f, 0.2f, 3, device))
    }

    @Test
    fun encodesEventsForBothProcessSizes() {
        val events = TouchProtocol.down(device, 9, 500, 10, 20) + TouchProtocol.up(device, 9, true)
        for (is64 in listOf(true, false)) {
            val bytes = TouchProtocol.encode(events, is64)
            assertEquals(events.size * if (is64) 24 else 16, bytes.size)
            assertEquals(events, TouchProtocol.decode(bytes, bytes.size, is64))
        }
    }

    @Test
    fun keepsTouchDownWhenAnotherFingerStays() {
        val keys = { last: Boolean -> TouchProtocol.up(device, 9, last).count { it.type == TouchProtocol.EV_KEY } }
        assertEquals(1, keys(true))
        assertEquals(0, keys(false))
    }

    @Test
    fun savesTriggerPlaces() {
        val positions = TriggerPositions(0.1f, 0.2f, 0.9f, 0.8f)
        assertEquals(positions, TriggerPositions.decode(positions.encode()))
        assertEquals(TriggerPositions.DEFAULT, TriggerPositions.decode(null))
        assertEquals(TriggerPositions.DEFAULT, TriggerPositions.decode("bad"))
    }

    @Test
    fun addsOurServiceWithoutRemovingOthers() {
        val ours = "com.lofi.gamespace/com.lofi.gamespace.triggers.GameAccessService"
        assertEquals(ours, ShellCommands.addService("null\n", ours))
        assertEquals("a.b/.C:$ours", ShellCommands.addService("a.b/.C\n", ours))
        assertEquals("a.b/.C:$ours", ShellCommands.addService("a.b/.C:$ours", ours))
    }
}
