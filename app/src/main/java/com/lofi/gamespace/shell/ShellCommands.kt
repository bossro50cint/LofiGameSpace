package com.lofi.gamespace.shell

/** نصوص الأوامر وقراءة مخرجاتها. بدون أي اعتماد على أندرويد حتى يسهل اختبارها */
object ShellCommands {

    private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")

    fun isValidPackage(name: String): Boolean = PACKAGE_NAME.matches(name)

    private fun command(vararg parts: String): Array<String> = arrayOf(*parts)

    /** الأذونات التي يعطّل أندرويد Go صفحاتها */
    fun grantPermissions(pkg: String): List<Array<String>> = listOf(
        command("appops", "set", pkg, "SYSTEM_ALERT_WINDOW", "allow"),
        command("appops", "set", pkg, "WRITE_SETTINGS", "allow"),
        command("cmd", "notification", "allow_dnd", pkg),
        command("pm", "grant", pkg, "android.permission.POST_NOTIFICATIONS")
    )

    val freeMemory: Array<String> = command("am", "kill-all")

    // ---------- تسريع اللعبة (Game Mode في أندرويد 13) ----------
    fun setOverlay(pkg: String, percent: Int): Array<String> = command(
        "device_config", "put", "game_overlay", pkg, "mode=2,downscaleFactor=${scale(percent)}"
    )

    /** النظام يقبل "0.7" و"0.5" بالضبط، ويتجاهل "0.70" */
    private fun scale(percent: Int): String = "0." + percent.toString().trimEnd('0')

    fun deleteOverlay(pkg: String): Array<String> = command("device_config", "delete", "game_overlay", pkg)

    fun gameMode(mode: String, pkg: String): Array<String> = command("cmd", "game", "mode", mode, pkg)

    fun forceStop(pkg: String): Array<String> = command("am", "force-stop", pkg)

    // ---------- نوافذ التطبيقات الأخرى ----------
    val WINDOW_KEYS = listOf("enable_freeform_support", "force_resizable_activities")

    fun getGlobal(key: String): Array<String> = command("settings", "get", "global", key)

    fun putGlobal(key: String, value: String): Array<String> = command("settings", "put", "global", key, value)

    fun deleteGlobal(key: String): Array<String> = command("settings", "delete", "global", key)

    /** 5 = نافذة حرة، و0x18000000 = مهمة جديدة مستقلة */
    fun startInWindow(component: String): Array<String> =
        command("am", "start", "--windowingMode", "5", "-f", "0x18000000", "-n", component)

    // ---------- معدل تحديث الشاشة ----------
    val REFRESH_KEYS = listOf("min_refresh_rate", "peak_refresh_rate")

    fun getSetting(key: String): Array<String> = command("settings", "get", "system", key)

    fun putSetting(key: String, value: String): Array<String> = command("settings", "put", "system", key, value)

    fun deleteSetting(key: String): Array<String> = command("settings", "delete", "system", key)

    // ---------- عداد الإطارات ----------
    val fpsEnable: Array<String> = command("dumpsys", "SurfaceFlinger", "--timestats", "-enable")
    val fpsClear: Array<String> = command("dumpsys", "SurfaceFlinger", "--timestats", "-clear")
    val fpsDump: Array<String> = command("dumpsys", "SurfaceFlinger", "--timestats", "-dump")
    val fpsDisable: Array<String> = command("dumpsys", "SurfaceFlinger", "--timestats", "-disable")

    /** عدد الإطارات المعروضة لكل طبقة على الشاشة */
    fun parseFrames(dump: String): Map<String, Long> {
        val frames = HashMap<String, Long>()
        var layer: String? = null
        for (line in dump.lineSequence()) {
            val text = line.trim()
            if (text.startsWith("layerName = ")) {
                layer = text.removePrefix("layerName = ")
            } else if (text.startsWith("totalFrames = ")) {
                val name = layer ?: continue
                val count = text.removePrefix("totalFrames = ").toLongOrNull() ?: continue
                frames[name] = (frames[name] ?: 0L) + count
                layer = null
            }
        }
        return frames
    }

    /** أسرع طبقة هي اللعبة. نتجاهل طبقات تطبيقنا وشريط النظام */
    fun fps(before: Map<String, Long>, after: Map<String, Long>, millis: Long, ownPackage: String): Int {
        if (millis <= 0) return 0
        val ignored = listOf("$ownPackage/", "StatusBar", "NavigationBar", "com.android.systemui")
        val newest = after.entries
            .filter { entry -> ignored.none { entry.key.contains(it) } }
            .maxOfOrNull { it.value - (before[it.key] ?: 0L) } ?: 0L
        return ((newest.coerceAtLeast(0L) * 1000 + millis / 2) / millis).toInt()
    }

    // ---------- خدمة الوصول ----------
    fun getSecure(key: String): Array<String> = command("settings", "get", "secure", key)

    fun putSecure(key: String, value: String): Array<String> = command("settings", "put", "secure", key, value)

    /** يضيف خدمتنا إلى القائمة دون حذف خدمات المستخدم الأخرى */
    fun addService(current: String, component: String): String {
        val services = current.trim().split(':').filter { it.isNotEmpty() && it != "null" }
        return (if (component in services) services else services + component).joinToString(":")
    }
}
