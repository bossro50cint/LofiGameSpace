package com.lofi.gamespace

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable

/** تطبيق مثبت على الهاتف */
class InstalledApp(val packageName: String, val label: String, val icon: Drawable)

/** ما تعرضه الشاشة الرئيسية */
class GameLibrary(val games: List<InstalledApp>, val recent: List<InstalledApp>)

/** المسؤول عن اكتشاف الألعاب وحفظها وتشغيلها */
class GameManager(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val prefs = appContext.getSharedPreferences("games", Context.MODE_PRIVATE)

    /** الألعاب المحفوظة وآخر ما شُغّل. استدعها خارج خيط الواجهة */
    fun loadLibrary(): GameLibrary {
        val apps = launchableApps()
        val games = gamePackages(apps).map { toApp(apps.getValue(it)) }
            .sortedBy { it.label.lowercase() }
        val byPackage = games.associateBy { it.packageName }
        val recent = recentPackages().mapNotNull { byPackage[it] }
        return GameLibrary(games, recent)
    }

    /** كل التطبيقات القابلة للفتح، مع أسماء الألعاب المضافة. استدعها خارج خيط الواجهة */
    fun loadAllApps(): Pair<List<InstalledApp>, Set<String>> {
        val apps = launchableApps()
        val list = apps.values.map { toApp(it) }.sortedBy { it.label.lowercase() }
        return list to gamePackages(apps)
    }

    fun add(packageName: String) {
        prefs.edit()
            .putStringSet(KEY_ADDED, read(KEY_ADDED) + packageName)
            .putStringSet(KEY_REMOVED, read(KEY_REMOVED) - packageName)
            .apply()
    }

    fun remove(packageName: String) {
        prefs.edit()
            .putStringSet(KEY_ADDED, read(KEY_ADDED) - packageName)
            .putStringSet(KEY_REMOVED, read(KEY_REMOVED) + packageName)
            .apply()
    }

    /** هل هذا التطبيق في قائمة الألعاب؟ */
    @Suppress("DEPRECATION")
    fun isGame(packageName: String): Boolean {
        if (packageName == appContext.packageName) return false
        if (packageName in read(KEY_ADDED)) return true
        if (packageName in read(KEY_REMOVED)) return false
        return try {
            isDeclaredGame(packageManager.getApplicationInfo(packageName, 0))
        } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
            false
        }
    }

    /** يشغّل اللعبة ويعيد false إذا تعذّر ذلك */
    fun launch(packageName: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return try {
            appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            saveRecent(packageName)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun launchableApps(): Map<String, ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != appContext.packageName }
            .associateBy { it.activityInfo.packageName }
    }

    /** المكتشفة تلقائيًا (ما لم تُحذف) مع المضافة يدويًا */
    private fun gamePackages(apps: Map<String, ResolveInfo>): Set<String> {
        val added = read(KEY_ADDED)
        val removed = read(KEY_REMOVED)
        return apps.filter { (packageName, info) ->
            packageName in added ||
                (packageName !in removed && isDeclaredGame(info.activityInfo.applicationInfo))
        }.keys
    }

    // بعض الألعاب لا تعرّف نفسها كلعبة، لذلك توجد الإضافة اليدوية
    @Suppress("DEPRECATION")
    private fun isDeclaredGame(info: ApplicationInfo): Boolean =
        info.category == ApplicationInfo.CATEGORY_GAME ||
            (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0

    private fun toApp(info: ResolveInfo) = InstalledApp(
        info.activityInfo.packageName,
        info.loadLabel(packageManager).toString(),
        info.loadIcon(packageManager)
    )

    private fun read(key: String): Set<String> =
        prefs.getStringSet(key, null)?.toSet() ?: emptySet()

    private fun recentPackages(): List<String> =
        prefs.getString(KEY_RECENT, "").orEmpty().split("\n").filter { it.isNotEmpty() }

    private fun saveRecent(packageName: String) {
        val list = (listOf(packageName) + (recentPackages() - packageName)).take(MAX_RECENT)
        prefs.edit().putString(KEY_RECENT, list.joinToString("\n")).apply()
    }

    private companion object {
        const val KEY_ADDED = "added"
        const val KEY_REMOVED = "removed"
        const val KEY_RECENT = "recent"
        const val MAX_RECENT = 8
    }
}
