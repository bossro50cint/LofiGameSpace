package com.lofi.gamespace.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.lofi.gamespace.R
import com.lofi.gamespace.SettingsManager

/** مؤشر تصويب ثابت وسط الشاشة. مجرد رسم، لا يلمس اللعبة ولا يقرأها */
class Crosshair(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var view: CrosshairView? = null

    fun show() {
        if (view != null) return
        val drawing = CrosshairView(context)
        drawing.id = R.id.crosshair
        windowManager.addView(drawing, params())
        view = drawing
    }

    /** بعد تغيير الشكل أو الحجم من الإعدادات */
    fun refresh() {
        val drawing = view ?: return
        windowManager.updateViewLayout(drawing, params())
        drawing.invalidate()
    }

    private fun params(): WindowManager.LayoutParams {
        val size = context.dp(SettingsManager(context).crosshairSize)
        val params = overlayParams(
            size, size,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        ).useWholeScreen()
        params.gravity = Gravity.CENTER
        params.alpha = 0.8f
        return params
    }

    fun setHidden(hidden: Boolean) {
        view?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    fun hide() {
        view?.let { windowManager.removeView(it) }
        view = null
    }

    private class CrosshairView(context: Context) : View(context) {
        private val settings = SettingsManager(context)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val center = width / 2f
            val thick = context.resources.displayMetrics.density * 2
            paint.color = COLORS[settings.crosshairColor.mod(COLORS.size)]
            paint.strokeWidth = thick
            paint.strokeCap = Paint.Cap.ROUND
            when (settings.crosshairStyle.mod(STYLES)) {
                0 -> {
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(center, center, maxOf(thick, width / 8f), paint)
                }
                1 -> {
                    val gap = width / 8f
                    canvas.drawLine(center, thick, center, center - gap, paint)
                    canvas.drawLine(center, center + gap, center, width - thick, paint)
                    canvas.drawLine(thick, center, center - gap, center, paint)
                    canvas.drawLine(center + gap, center, width - thick, center, paint)
                }
                else -> {
                    paint.style = Paint.Style.STROKE
                    canvas.drawCircle(center, center, center - thick, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(center, center, thick, paint)
                }
            }
        }
    }

    companion object {
        const val STYLES = 3
        val COLORS = intArrayOf(
            Color.parseColor("#FF1744"), Color.parseColor("#00E676"), Color.parseColor("#00E5FF"),
            Color.WHITE, Color.YELLOW
        )
    }
}
