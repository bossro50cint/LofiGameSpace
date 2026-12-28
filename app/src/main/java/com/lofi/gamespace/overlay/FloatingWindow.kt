package com.lofi.gamespace.overlay

import android.content.Context
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.TextView
import com.lofi.gamespace.R

/** نافذة عائمة: تحريك وتغيير حجم وتصغير وإغلاق */
class FloatingWindow(
    private val context: Context,
    title: Int,
    content: View,
    width: Int,
    height: Int,
    private val onClose: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val root: View = LayoutInflater.from(context).inflate(R.layout.floating_window, null)

    private val frame: FrameLayout = root.findViewById(R.id.windowContent)
    private val resizeHandle: View = root.findViewById(R.id.windowResize)

    private var minimized = false
    private var fullWidth = 0
    private var fullHeight = 0

    private val params = overlayParams(width, height, UNFOCUSED_FLAGS)

    init {
        val screen = context.resources.displayMetrics
        params.width = minOf(width, screen.widthPixels)
        params.height = minOf(height, screen.heightPixels * 9 / 10)
        params.x = (screen.widthPixels - params.width) / 2
        params.y = (screen.heightPixels - params.height) / 4
        params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN

        root.findViewById<TextView>(R.id.windowTitle).setText(title)
        frame.addView(content)

        setupDrag()
        setupResize()
        root.findViewById<View>(R.id.windowMinimize).setOnClickListener { toggleMinimize() }
        root.findViewById<View>(R.id.windowClose).setOnClickListener { close() }

        // عند لمس اللعبة خارج النافذة نعيد لها التركيز
        root.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) setFocusable(false)
            false
        }
        windowManager.addView(root, params)
    }

    private fun setupDrag() {
        var startX = 0
        var startY = 0
        root.findViewById<View>(R.id.windowTitleBar).setOnTouchListener(
            DragListener(
                onStart = {
                    startX = params.x
                    startY = params.y
                },
                onDrag = { dx, dy ->
                    params.x = startX + dx
                    params.y = startY + dy
                    keepOnScreen()
                }
            )
        )
    }

    private fun setupResize() {
        var startWidth = 0
        var startHeight = 0
        resizeHandle.setOnTouchListener(
            DragListener(
                onStart = {
                    startWidth = params.width
                    startHeight = params.height
                },
                onDrag = { dx, dy ->
                    val screen = context.resources.displayMetrics
                    params.width = (startWidth + dx)
                        .coerceIn(context.dp(200), maxOf(context.dp(200), screen.widthPixels - params.x))
                    params.height = (startHeight + dy)
                        .coerceIn(context.dp(200), maxOf(context.dp(200), screen.heightPixels - params.y))
                    update()
                }
            )
        )
    }

    fun toggleMinimize() {
        minimized = !minimized
        if (minimized) {
            setFocusable(false)
            fullWidth = params.width
            fullHeight = params.height
            frame.visibility = View.GONE
            resizeHandle.visibility = View.GONE
            params.width = context.dp(180)
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
        } else {
            frame.visibility = View.VISIBLE
            resizeHandle.visibility = View.VISIBLE
            params.width = fullWidth
            params.height = fullHeight
        }
        keepOnScreen()
    }

    fun restore() {
        if (minimized) toggleMinimize()
    }

    fun keepOnScreen() {
        val screen = context.resources.displayMetrics
        params.x = params.x.coerceIn(0, maxOf(0, screen.widthPixels - params.width))
        params.y = params.y.coerceIn(0, maxOf(0, screen.heightPixels - context.dp(80)))
        update()
    }

    /** تحتاج حقول الكتابة أن تأخذ النافذة التركيز لتظهر لوحة المفاتيح */
    fun requestInput(field: View) {
        setFocusable(true)
        field.postDelayed({
            field.requestFocus()
            val keyboard = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            keyboard.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
        }, 100L)
    }

    private fun setFocusable(focusable: Boolean) {
        val flags = if (focusable) FOCUSED_FLAGS else UNFOCUSED_FLAGS
        if (params.flags != flags) {
            params.flags = flags
            update()
        }
    }

    fun setHidden(hidden: Boolean) {
        root.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    private fun update() {
        if (root.isAttachedToWindow) windowManager.updateViewLayout(root, params)
    }

    fun close() {
        windowManager.removeView(root)
        onClose()
    }

    private companion object {
        const val FOCUSED_FLAGS = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        const val UNFOCUSED_FLAGS = FOCUSED_FLAGS or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
    }
}
