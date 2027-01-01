package com.lofi.gamespace

import com.lofi.gamespace.shell.ShellCommands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellCommandsTest {

    private fun dump(frames: Int) = """
        statsStart = 1
        totalFrames = 999
        layerName = SurfaceView[com.some.game/com.some.game.Main](BLAST)#12
        packageName = com.some.game
        totalFrames = $frames
        droppedFrames = 0
        layerName = com.lofi.gamespace/com.lofi.gamespace.MainActivity#3
        totalFrames = ${frames * 3}
        layerName = StatusBar#40
        totalFrames = ${frames * 2}
    """.trimIndent()

    @Test
    fun countsOnlyLayerFrames() {
        val frames = ShellCommands.parseFrames(dump(100))
        assertEquals(3, frames.size)
        assertEquals(100L, frames["SurfaceView[com.some.game/com.some.game.Main](BLAST)#12"])
    }

    @Test
    fun fpsIgnoresOurLayersAndSystemBars() {
        val before = ShellCommands.parseFrames(dump(100))
        val after = ShellCommands.parseFrames(dump(160))
        assertEquals(60, ShellCommands.fps(before, after, 1000L, "com.lofi.gamespace"))
        assertEquals(30, ShellCommands.fps(before, after, 2000L, "com.lofi.gamespace"))
        assertEquals(0, ShellCommands.fps(after, after, 1000L, "com.lofi.gamespace"))
    }

    @Test
    fun writesScaleTheWayAndroidReadsIt() {
        assertEquals("mode=2,downscaleFactor=0.7", ShellCommands.setOverlay("a.b", 70).last())
        assertEquals("mode=2,downscaleFactor=0.5", ShellCommands.setOverlay("a.b", 50).last())
    }

    @Test
    fun rejectsBadPackageNames() {
        assertTrue(ShellCommands.isValidPackage("com.tencent.ig"))
        assertFalse(ShellCommands.isValidPackage("com.a b"))
        assertFalse(ShellCommands.isValidPackage("x; reboot"))
        assertFalse(ShellCommands.isValidPackage("nodots"))
    }

    @Test
    fun addsOurServiceWithoutRemovingOthers() {
        val ours = "com.lofi.gamespace/com.lofi.gamespace.auto.GameAccessService"
        assertEquals(ours, ShellCommands.addService("null\n", ours))
        assertEquals("a.b/.C:$ours", ShellCommands.addService("a.b/.C\n", ours))
        assertEquals("a.b/.C:$ours", ShellCommands.addService("a.b/.C:$ours", ours))
    }
}
