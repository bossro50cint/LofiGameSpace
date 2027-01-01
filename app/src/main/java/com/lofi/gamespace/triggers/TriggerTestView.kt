package com.lofi.gamespace.triggers

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.lofi.gamespace.R
import com.lofi.gamespace.ui.themeColor
import kotlin.math.hypot

/** لوحة اختبار: تضيء الدائرة عندما يصلها لمس، وتعدّ الأصابع */
class TriggerTestView(context: Context, attributes: AttributeSet?) : View(context, attributes) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    private val touches = mutableListOf<Pair<Float, Float>>()

    /** أصابع على اللوحة الآن، وأيّ الزرين مضاء */
    var fingers = 0
        private set
    var leftLit = false
        private set
    var rightLit = false
        private set

    private val radius get() = 34 * density
    private fun leftCenter() = width * 0.2f to height * 0.55f
    private fun rightCenter() = width * 0.8f to height * 0.55f

    /** أماكن الدائرتين كنسبة من الشاشة كلها */
    fun positions(): TriggerPositions {
        val screen = Triggers.screenSize(context)
        val at = IntArray(2).also { getLocationOnScreen(it) }
        val l = leftCenter()
        val r = rightCenter()
        return TriggerPositions(
            (at[0] + l.first) / screen.x, (at[1] + l.second) / screen.y,
            (at[0] + r.first) / screen.x, (at[1] + r.second) / screen.y
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // حتى لا تعتبر الصفحة اللمس تمريرًا
        parent?.requestDisallowInterceptTouchEvent(true)
        touches.clear()
        val action = event.actionMasked
        if (action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL) {
            for (index in 0 until event.pointerCount) {
                if (action == MotionEvent.ACTION_POINTER_UP && index == event.actionIndex) continue
                touches += event.getX(index) to event.getY(index)
            }
        }
        fingers = touches.size
        leftLit = touches.any { hit(it, leftCenter()) }
        rightLit = touches.any { hit(it, rightCenter()) }
        invalidate()
        return true
    }

    private fun hit(touch: Pair<Float, Float>, center: Pair<Float, Float>) =
        hypot(touch.first - center.first, touch.second - center.second) <= radius

    override fun onDraw(canvas: Canvas) {
        val accent = context.themeColor(androidx.appcompat.R.attr.colorPrimary)
        canvas.drawColor(context.themeColor(R.attr.appCard))
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 16 * density
        for ((label, center, lit) in listOf(
            Triple("L1", leftCenter(), leftLit), Triple("R1", rightCenter(), rightLit)
        )) {
            paint.style = if (lit) Paint.Style.FILL else Paint.Style.STROKE
            paint.strokeWidth = 3 * density
            paint.color = accent
            canvas.drawCircle(center.first, center.second, radius, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawText(label, center.first, center.second + 6 * density, paint)
        }
        paint.color = Color.WHITE
        canvas.drawText(
            context.getString(R.string.triggers_fingers, fingers), width / 2f, 26 * density, paint
        )
    }
}
