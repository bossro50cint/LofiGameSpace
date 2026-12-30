package com.lofi.gamespace.overlay

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.lofi.gamespace.Calculator
import com.lofi.gamespace.R
import com.lofi.gamespace.SettingsManager
import com.lofi.gamespace.shell.Booster
import com.lofi.gamespace.shell.ShizukuShell
import com.lofi.gamespace.shell.ShizukuState
import com.lofi.gamespace.ui.toast

enum class WindowType(val title: Int, val widthDp: Int, val heightDp: Int) {
    CALCULATOR(R.string.calculator, 260, 360),
    NOTES(R.string.notes, 280, 300),
    BROWSER(R.string.browser, 320, 420)
}

/** يفتح النوافذ العائمة الخاصة بنا، ويحاول فتح التطبيقات الأخرى في نافذة */
class FloatingWindowManager(private val context: Context) {

    private val open = mutableMapOf<WindowType, FloatingWindow>()
    private val cleanups = mutableMapOf<WindowType, () -> Unit>()

    fun open(type: WindowType) {
        open[type]?.let {
            it.restore()
            it.setHidden(false)
            return
        }
        // النافذة تُمرَّر لمحتواها لأنه يحتاج طلب لوحة المفاتيح منها
        var window: FloatingWindow? = null
        val requestInput = { field: View -> window?.requestInput(field) ?: Unit }
        val content = when (type) {
            WindowType.CALCULATOR -> calculatorView()
            WindowType.NOTES -> notesView(requestInput)
            WindowType.BROWSER -> browserView(type, requestInput)
        }
        window = FloatingWindow(context, type.title, content, context.dp(type.widthDp), context.dp(type.heightDp)) {
            open.remove(type)
            cleanups.remove(type)?.invoke()
        }
        open[type] = window
    }

    fun setHidden(hidden: Boolean) = open.values.forEach { it.setHidden(hidden) }

    fun onScreenChanged() = open.values.forEach { it.keepOnScreen() }

    fun closeAll() = open.values.toList().forEach { it.close() }

    // ---------- الآلة الحاسبة ----------
    private fun calculatorView(): View {
        val view = LayoutInflater.from(context).inflate(R.layout.window_calculator, null)
        val display = view.findViewById<TextView>(R.id.calcDisplay)
        val keys = view.findViewById<LinearLayout>(R.id.calcKeys)
        val rows = listOf(
            listOf("C", "⌫", "÷", "×"),
            listOf("7", "8", "9", "-"),
            listOf("4", "5", "6", "+"),
            listOf("1", "2", "3", "="),
            listOf("0", ".")
        )
        var expression = ""
        var showingResult = false

        fun press(key: String) {
            when (key) {
                "C" -> expression = ""
                "⌫" -> expression = expression.dropLast(1)
                "=" -> {
                    val result = Calculator.evaluate(expression)
                    if (result == null) {
                        display.setText(R.string.calc_error)
                        return
                    }
                    expression = result
                }
                else -> {
                    // رقم جديد بعد النتيجة يبدأ عملية جديدة
                    if (showingResult && (key[0].isDigit() || key == ".")) expression = ""
                    expression += key
                }
            }
            showingResult = key == "="
            display.text = expression.ifEmpty { "0" }
        }

        val margin = context.dp(2)
        for (row in rows) {
            val line = LinearLayout(context)
            line.layoutDirection = View.LAYOUT_DIRECTION_LTR
            for (key in row) {
                val button = TextView(context)
                button.text = key
                button.textSize = 20f
                button.gravity = Gravity.CENTER
                button.setTextColor(context.getColor(R.color.text_primary))
                button.setBackgroundResource(R.drawable.bg_key)
                button.setOnClickListener { press(key) }
                val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                params.setMargins(margin, margin, margin, margin)
                line.addView(button, params)
            }
            keys.addView(line, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        return view
    }

    // ---------- الملاحظات (تُحفظ تلقائيًا) ----------
    @SuppressLint("ClickableViewAccessibility")
    private fun notesView(requestInput: (View) -> Unit): View {
        val view = LayoutInflater.from(context).inflate(R.layout.window_notes, null)
        val field = view.findViewById<EditText>(R.id.notesField)
        val settings = SettingsManager(context)
        field.setText(settings.notes)
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                settings.notes = s?.toString().orEmpty()
            }
        })
        field.setOnTouchListener { touched, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP) requestInput(touched)
            false
        }
        return view
    }

    // ---------- متصفح بسيط ----------
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun browserView(type: WindowType, requestInput: (View) -> Unit): View {
        val view = LayoutInflater.from(context).inflate(R.layout.window_browser, null)
        val address = view.findViewById<EditText>(R.id.browserAddress)
        val web = view.findViewById<WebView>(R.id.browserWeb)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.webViewClient = object : WebViewClient() {
            // نبقي صفحات الويب فقط داخل النافذة
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.scheme !in listOf("http", "https")

            override fun onPageFinished(view: WebView, url: String) {
                if (!address.hasFocus()) address.setText(url)
            }
        }

        fun go() {
            val text = address.text.toString().trim()
            if (text.isEmpty()) return
            val url = when {
                text.startsWith("http://") || text.startsWith("https://") -> text
                text.contains('.') && !text.contains(' ') -> "https://$text"
                else -> "https://www.google.com/search?q=" + Uri.encode(text)
            }
            address.clearFocus()
            web.loadUrl(url)
        }

        address.setOnTouchListener { touched, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP) requestInput(touched)
            false
        }
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) go()
            true
        }
        view.findViewById<View>(R.id.browserGo).setOnClickListener { go() }
        view.findViewById<View>(R.id.browserBack).setOnClickListener { if (web.canGoBack()) web.goBack() }
        web.setOnTouchListener { touched, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP) requestInput(touched)
            false
        }
        web.loadUrl("https://www.google.com")

        cleanups[type] = { web.destroy() }
        return view
    }

    // ---------- التطبيقات الأخرى ----------
    /** هل يدعم الهاتف النوافذ الحرة؟ معظم الهواتف لا تدعمها */
    fun supportsFreeform(): Boolean {
        // أندرويد يعطّل النوافذ على هواتف الذاكرة القليلة (Go) مهما كانت الإعدادات
        val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (activity.isLowRamDevice) return false
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT) ||
            Settings.Global.getInt(context.contentResolver, "enable_freeform_support", 0) != 0
    }

    /** يفتح التطبيق في نافذة إن أمكن، وإلا بملء الشاشة */
    fun launchExternalApp(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val component = intent.component
        if (supportsFreeform() && component != null && ShizukuShell.state(context) == ShizukuState.READY) {
            // أضمن طريقة لفتح نافذة هي أمر النظام عن طريق Shizuku
            Booster(context).startInWindow(component) { ok ->
                if (!ok) context.toast(R.string.launch_failed)
            }
            return true
        }
        var options: ActivityOptions? = null
        if (supportsFreeform()) {
            val screen = context.resources.displayMetrics
            intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            options = ActivityOptions.makeBasic().setLaunchBounds(
                Rect(
                    screen.widthPixels / 6, screen.heightPixels / 6,
                    screen.widthPixels * 5 / 6, screen.heightPixels * 5 / 6
                )
            )
        }
        return try {
            context.startActivity(intent, options?.toBundle())
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }
}
