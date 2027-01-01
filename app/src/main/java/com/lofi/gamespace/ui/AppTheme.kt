package com.lofi.gamespace.ui

import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import androidx.appcompat.app.AppCompatActivity
import com.lofi.gamespace.R
import com.lofi.gamespace.SettingsManager

/** ثيمات الألوان */
enum class AppTheme(val style: Int, val title: Int) {
    RED(R.style.Theme_Neonix, R.string.theme_red),
    BLUE(R.style.Theme_Neonix_Blue, R.string.theme_blue),
    GREEN(R.style.Theme_Neonix_Green, R.string.theme_green),
    PURPLE(R.style.Theme_Neonix_Purple, R.string.theme_purple),
    GOLD(R.style.Theme_Neonix_Gold, R.string.theme_gold)
}

/** لون من الثيم الحالي، مثل colorPrimary */
fun Context.themeColor(attribute: Int): Int {
    val value = TypedValue()
    theme.resolveAttribute(attribute, value, true)
    return value.data
}

/** أساس كل الشاشات: يطبّق الثيم المختار */
open class ThemedActivity : AppCompatActivity() {

    private var applied = AppTheme.RED

    override fun onCreate(savedInstanceState: Bundle?) {
        applied = SettingsManager(this).theme
        setTheme(applied.style)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        // تغيّر الثيم من شاشة أخرى
        if (SettingsManager(this).theme != applied) recreate()
    }
}
