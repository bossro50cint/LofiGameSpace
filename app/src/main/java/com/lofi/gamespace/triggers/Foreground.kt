package com.lofi.gamespace.triggers

/** التطبيق الظاهر الآن، تخبرنا به خدمة الوصول. كل الاستخدام من خيط الواجهة */
object Foreground {
    var current: String? = null
        private set

    private val listeners = mutableListOf<(String) -> Unit>()

    fun add(listener: (String) -> Unit) {
        listeners += listener
    }

    fun remove(listener: (String) -> Unit) {
        listeners -= listener
    }

    fun update(packageName: String) {
        if (packageName == current) return
        current = packageName
        listeners.toList().forEach { it(packageName) }
    }

    fun clear() {
        current = null
    }
}
