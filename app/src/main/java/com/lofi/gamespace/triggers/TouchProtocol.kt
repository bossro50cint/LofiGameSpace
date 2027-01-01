package com.lofi.gamespace.triggers

import java.nio.ByteBuffer
import java.nio.ByteOrder

// كل ما في هذا الملف حساب فقط بدون أندرويد، حتى يسهل اختباره

/** شاشة اللمس كما يعرفها النظام */
data class TouchDevice(
    val path: String,
    val minX: Int,
    val maxX: Int,
    val minY: Int,
    val maxY: Int,
    val maxSlot: Int,
    val maxTrackingId: Int = 65535,
    val maxPressure: Int = 0,
    val maxMajor: Int = 0,
    val hasBtnTouch: Boolean = false,
    val hasToolFinger: Boolean = false
)

/** حدث إدخال واحد */
data class InputEvent(val type: Int, val code: Int, val value: Int)

/** أماكن الزرين كنسبة من الشاشة (من 0 إلى 1) بالاتجاه الذي تُلعب به اللعبة */
data class TriggerPositions(val lx: Float, val ly: Float, val rx: Float, val ry: Float) {
    fun encode(): String = "$lx,$ly,$rx,$ry"

    companion object {
        val DEFAULT = TriggerPositions(0.12f, 0.55f, 0.88f, 0.55f)

        fun decode(text: String?): TriggerPositions {
            val parts = text?.split(",")?.mapNotNull { it.toFloatOrNull() }
            return if (parts?.size == 4) TriggerPositions(parts[0], parts[1], parts[2], parts[3]) else DEFAULT
        }
    }
}

object TouchProtocol {
    const val EV_SYN = 0
    const val EV_KEY = 1
    const val EV_ABS = 3
    const val SYN_REPORT = 0
    const val BTN_TOOL_FINGER = 0x145
    const val BTN_TOUCH = 0x14a
    const val ABS_MT_SLOT = 0x2f
    const val ABS_MT_TOUCH_MAJOR = 0x30
    const val ABS_MT_POSITION_X = 0x35
    const val ABS_MT_POSITION_Y = 0x36
    const val ABS_MT_TRACKING_ID = 0x39
    const val ABS_MT_PRESSURE = 0x3a

    private val AXIS = Regex("(ABS_MT_[A-Z_]+)\\s*:\\s*value -?\\d+, min (-?\\d+), max (-?\\d+)")

    private fun blocks(getevent: String): List<String> =
        getevent.split(Regex("(?m)^add device \\d+: ")).drop(1)

    private fun pathOf(block: String) = block.substringBefore('\n').trim()

    /** يبحث في مخرجات getevent -lp عن شاشة لمس تدعم عدة أصابع */
    fun findTouchDevice(getevent: String): TouchDevice? {
        val devices = blocks(getevent).mapNotNull { block ->
            val axes = AXIS.findAll(block).associate {
                it.groupValues[1] to (it.groupValues[2].toInt() to it.groupValues[3].toInt())
            }
            val x = axes["ABS_MT_POSITION_X"] ?: return@mapNotNull null
            val y = axes["ABS_MT_POSITION_Y"] ?: return@mapNotNull null
            // بدون خانات (Slots) لا يمكن إضافة إصبع دون إفساد أصابعك
            val slot = axes["ABS_MT_SLOT"] ?: return@mapNotNull null
            if (slot.second < 2) return@mapNotNull null
            TouchDevice(
                path = pathOf(block),
                minX = x.first, maxX = x.second,
                minY = y.first, maxY = y.second,
                maxSlot = slot.second,
                maxTrackingId = axes["ABS_MT_TRACKING_ID"]?.second ?: 65535,
                maxPressure = axes["ABS_MT_PRESSURE"]?.second ?: 0,
                maxMajor = axes["ABS_MT_TOUCH_MAJOR"]?.second ?: 0,
                hasBtnTouch = Regex("\\bBTN_TOUCH\\b").containsMatchIn(block),
                hasToolFinger = Regex("\\bBTN_TOOL_FINGER\\b").containsMatchIn(block)
            ) to block.contains("INPUT_PROP_DIRECT")
        }
        // الشاشة وليس لوحة لمس خارجية
        return (devices.firstOrNull { it.second } ?: devices.firstOrNull())?.first
    }

    /** أول جهاز فيه زر معين، مثل KEY_VOLUMEUP */
    fun findKeyDevice(getevent: String, key: String): String? =
        blocks(getevent).firstOrNull { Regex("\\b$key\\b").containsMatchIn(it) }?.let { pathOf(it) }

    /**
     * يحوّل مكانًا على الشاشة (نسبة) إلى إحداثيات لوحة اللمس،
     * لأن اللوحة تبقى بالاتجاه الطولي مهما دارت الشاشة.
     * rotation هي 0 أو 1 أو 2 أو 3 (كل واحدة 90 درجة)
     */
    fun toRaw(u: Float, v: Float, rotation: Int, device: TouchDevice): Pair<Int, Int> {
        val (a, b) = when (rotation) {
            1 -> (1f - v) to u
            2 -> (1f - u) to (1f - v)
            3 -> v to (1f - u)
            else -> u to v
        }
        val x = device.minX + Math.round(a.coerceIn(0f, 1f) * (device.maxX - device.minX))
        val y = device.minY + Math.round(b.coerceIn(0f, 1f) * (device.maxY - device.minY))
        return x to y
    }

    fun down(device: TouchDevice, slot: Int, trackingId: Int, x: Int, y: Int): List<InputEvent> {
        val events = mutableListOf(
            InputEvent(EV_ABS, ABS_MT_SLOT, slot),
            InputEvent(EV_ABS, ABS_MT_TRACKING_ID, trackingId),
            InputEvent(EV_ABS, ABS_MT_POSITION_X, x),
            InputEvent(EV_ABS, ABS_MT_POSITION_Y, y)
        )
        if (device.maxMajor > 0) events += InputEvent(EV_ABS, ABS_MT_TOUCH_MAJOR, minOf(device.maxMajor, 6))
        if (device.maxPressure > 0) {
            events += InputEvent(EV_ABS, ABS_MT_PRESSURE, maxOf(1, device.maxPressure / 2))
        }
        if (device.hasBtnTouch) events += InputEvent(EV_KEY, BTN_TOUCH, 1)
        if (device.hasToolFinger) events += InputEvent(EV_KEY, BTN_TOOL_FINGER, 1)
        events += InputEvent(EV_SYN, SYN_REPORT, 0)
        return events
    }

    /** lastFinger: لا يوجد أي إصبع آخر على الشاشة */
    fun up(device: TouchDevice, slot: Int, lastFinger: Boolean): List<InputEvent> {
        val events = mutableListOf(
            InputEvent(EV_ABS, ABS_MT_SLOT, slot),
            InputEvent(EV_ABS, ABS_MT_TRACKING_ID, -1)
        )
        if (lastFinger) {
            if (device.hasBtnTouch) events += InputEvent(EV_KEY, BTN_TOUCH, 0)
            if (device.hasToolFinger) events += InputEvent(EV_KEY, BTN_TOOL_FINGER, 0)
        }
        events += InputEvent(EV_SYN, SYN_REPORT, 0)
        return events
    }

    /** حجم struct input_event: الوقت (16 أو 8 بايت) ثم النوع والرمز والقيمة */
    fun eventSize(is64Bit: Boolean): Int = if (is64Bit) 24 else 16

    fun encode(events: List<InputEvent>, is64Bit: Boolean): ByteArray {
        val size = eventSize(is64Bit)
        val buffer = ByteBuffer.allocate(size * events.size).order(ByteOrder.nativeOrder())
        events.forEachIndexed { index, event ->
            // الوقت يبقى صفرًا، والنظام يضعه بنفسه
            buffer.position(index * size + size - 8)
            buffer.putShort(event.type.toShort())
            buffer.putShort(event.code.toShort())
            buffer.putInt(event.value)
        }
        return buffer.array()
    }

    fun decode(bytes: ByteArray, length: Int, is64Bit: Boolean): List<InputEvent> {
        val size = eventSize(is64Bit)
        val buffer = ByteBuffer.wrap(bytes, 0, length).order(ByteOrder.nativeOrder())
        return (0 until length / size).map { index ->
            val at = index * size + size - 8
            InputEvent(
                buffer.getShort(at).toInt() and 0xffff,
                buffer.getShort(at + 2).toInt() and 0xffff,
                buffer.getInt(at + 4)
            )
        }
    }
}
