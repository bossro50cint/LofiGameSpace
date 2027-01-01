package com.lofi.gamespace.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.abs

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

/** إعدادات نافذة تظهر فوق التطبيقات الأخرى */
fun overlayParams(width: Int, height: Int, flags: Int): WindowManager.LayoutParams {
    val params = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        flags,
        PixelFormat.TRANSLUCENT
    )
    // LEFT وليس START حتى يبقى الإحداثي x صحيحًا في العربية
    params.gravity = Gravity.TOP or Gravity.LEFT
    return params
}

/** سحب بالإصبع. إذا لم يتحرك الإصبع تُعتبر ضغطة */
class DragListener(
    private val onStart: () -> Unit,
    private val onDrag: (dx: Int, dy: Int) -> Unit,
    private val onEnd: () -> Unit = {},
    private val onClick: (() -> Unit)? = null
) : View.OnTouchListener {

    private var startX = 0f
    private var startY = 0f
    private var moved = false

    override fun onTouch(view: View, event: MotionEvent): Boolean {
        val dx = event.rawX - startX
        val dy = event.rawY - startY
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.rawX
                startY = event.rawY
                moved = false
                onStart()
            }
            MotionEvent.ACTION_MOVE -> {
                val slop = ViewConfiguration.get(view.context).scaledTouchSlop
                if (moved || abs(dx) > slop || abs(dy) > slop) {
                    moved = true
                    onDrag(dx.toInt(), dy.toInt())
                }
            }
            MotionEvent.ACTION_UP -> {
                if (moved) onEnd() else onClick?.let { view.performClick(); it() }
            }
            MotionEvent.ACTION_CANCEL -> onEnd()
        }
        return true
    }
}

/** تغطي النافذة الشاشة كلها بما فيها الأشرطة والنوتش، حتى تطابق أماكنُها أماكنَ اللمس */
fun WindowManager.LayoutParams.useWholeScreen(): WindowManager.LayoutParams {
    flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
    if (Build.VERSION.SDK_INT >= 28) {
        layoutInDisplayCutoutMode =
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
    if (Build.VERSION.SDK_INT >= 30) {
        fitInsetsTypes = 0
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }
    return this
}
