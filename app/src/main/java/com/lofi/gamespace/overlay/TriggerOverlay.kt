package com.lofi.gamespace.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.lofi.gamespace.R
import com.lofi.gamespace.triggers.TriggerPositions
import com.lofi.gamespace.triggers.Triggers
import com.lofi.gamespace.ui.themeColor

private fun circle(context: Context, label: String, id: Int): TextView {
    val view = TextView(context)
    view.id = id
    view.text = label
    view.gravity = Gravity.CENTER
    view.textSize = 14f
    view.setTextColor(Color.WHITE)
    view.background = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(0x66000000)
        setStroke(context.dp(2), context.themeColor(androidx.appcompat.R.attr.colorPrimary))
    }
    return view
}

/** دائرتان خافتتان تُظهران أين يلمس زرا الصوت. لا تستقبلان اللمس */
class TriggerMarkers(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val views = mutableListOf<View>()

    fun show(positions: TriggerPositions) {
        hide()
        val screen = Triggers.screenSize(context)
        val size = context.dp(40)
        add("L1", R.id.markerL1, positions.lx * screen.x, positions.ly * screen.y, size)
        add("R1", R.id.markerR1, positions.rx * screen.x, positions.ry * screen.y, size)
    }

    private fun add(label: String, id: Int, x: Float, y: Float, size: Int) {
        val view = circle(context, label, id)
        val params = overlayParams(
            size, size,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        ).useWholeScreen()
        params.x = x.toInt() - size / 2
        params.y = y.toInt() - size / 2
        params.alpha = 0.5f
        windowManager.addView(view, params)
        views += view
    }

    fun hide() {
        views.forEach { windowManager.removeView(it) }
        views.clear()
    }

    fun setHidden(hidden: Boolean) {
        views.forEach { it.visibility = if (hidden) View.GONE else View.VISIBLE }
    }
}

/** شاشة ضبط الأماكن: يسحب المستخدم L1 وR1 فوق أزرار اللعبة ثم يحفظ */
class TriggerEditor(
    private val context: Context,
    private val start: TriggerPositions,
    private val onDone: (TriggerPositions?) -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: FrameLayout? = null

    fun show() {
        val frame = FrameLayout(context)
        frame.setBackgroundColor(0x66000000)
        frame.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val size = context.dp(64)
        val left = circle(context, "L1", R.id.editL1)
        val right = circle(context, "R1", R.id.editR1)
        for (view in listOf(left, right)) {
            frame.addView(view, FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.LEFT))
            var fromX = 0f
            var fromY = 0f
            view.setOnTouchListener(
                DragListener(
                    onStart = {
                        fromX = view.translationX
                        fromY = view.translationY
                    },
                    onDrag = { dx, dy ->
                        view.translationX = (fromX + dx).coerceIn(-size / 2f, frame.width - size / 2f)
                        view.translationY = (fromY + dy).coerceIn(-size / 2f, frame.height - size / 2f)
                    }
                )
            )
        }

        val bar = LinearLayout(context)
        bar.orientation = LinearLayout.VERTICAL
        bar.gravity = Gravity.CENTER_HORIZONTAL
        val hint = TextView(context)
        hint.setText(R.string.triggers_edit_hint)
        hint.setTextColor(Color.WHITE)
        bar.addView(hint)
        val buttons = LinearLayout(context)
        fun button(text: Int, id: Int, action: () -> Unit) {
            val view = TextView(context)
            view.id = id
            view.setText(text)
            view.gravity = Gravity.CENTER
            view.setTextColor(Color.WHITE)
            view.setBackgroundResource(R.drawable.bg_key)
            view.setOnClickListener { action() }
            val params = LinearLayout.LayoutParams(context.dp(110), context.dp(44))
            params.setMargins(context.dp(6), context.dp(6), context.dp(6), 0)
            buttons.addView(view, params)
        }
        button(R.string.save, R.id.editSave) {
            val positions = read(frame, left, right)
            close()
            onDone(positions)
        }
        button(R.string.cancel, R.id.editCancel) {
            close()
            onDone(null)
        }
        bar.addView(buttons)
        val barParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        )
        barParams.topMargin = context.dp(48)
        frame.addView(bar, barParams)

        windowManager.addView(
            frame,
            overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            ).useWholeScreen()
        )
        root = frame

        // بعد أن نعرف مكان النافذة على الشاشة نضع الدائرتين
        frame.post {
            val screen = Triggers.screenSize(context)
            val origin = IntArray(2).also { frame.getLocationOnScreen(it) }
            left.translationX = start.lx * screen.x - origin[0] - size / 2f
            left.translationY = start.ly * screen.y - origin[1] - size / 2f
            right.translationX = start.rx * screen.x - origin[0] - size / 2f
            right.translationY = start.ry * screen.y - origin[1] - size / 2f
        }
    }

    private fun read(frame: View, left: View, right: View): TriggerPositions {
        val screen = Triggers.screenSize(context)
        fun center(view: View): Pair<Float, Float> {
            val at = IntArray(2).also { frame.getLocationOnScreen(it) }
            val x = at[0] + view.translationX + view.width / 2f
            val y = at[1] + view.translationY + view.height / 2f
            return (x / screen.x).coerceIn(0f, 1f) to (y / screen.y).coerceIn(0f, 1f)
        }
        val l = center(left)
        val r = center(right)
        return TriggerPositions(l.first, l.second, r.first, r.second)
    }

    fun close() {
        root?.let { windowManager.removeView(it) }
        root = null
    }
}
