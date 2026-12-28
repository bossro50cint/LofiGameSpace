package com.lofi.gamespace.ui

import android.content.Context
import android.widget.SeekBar
import android.widget.Toast
import androidx.core.content.ContextCompat

fun Context.toast(message: Int) {
    val localized = ContextCompat.getContextForLanguage(this)
    Toast.makeText(this, localized.getString(message), Toast.LENGTH_SHORT).show()
}

/** يستدعي الدالة عندما يرفع المستخدم إصبعه عن الشريط */
fun SeekBar.onSeek(action: (Int) -> Unit) {
    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {}
        override fun onStartTrackingTouch(bar: SeekBar) {}
        override fun onStopTrackingTouch(bar: SeekBar) = action(bar.progress)
    })
}
