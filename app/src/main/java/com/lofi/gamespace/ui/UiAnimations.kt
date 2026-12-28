package com.lofi.gamespace.ui

import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator

/** حركات خفيفة لا تستهلك البطارية */
object UiAnimations {

    /** تظهر عناصر الشاشة واحدًا بعد الآخر من الأسفل */
    fun playEntrance(container: ViewGroup) {
        val offset = 24 * container.resources.displayMetrics.density
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            child.alpha = 0f
            child.translationY = offset
            child.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(i * 40L)
                .setDuration(250L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }
}
