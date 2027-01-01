package com.lofi.gamespace.shell

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor

enum class ShizukuState { NOT_INSTALLED, NOT_RUNNING, NEEDS_PERMISSION, READY }

/** نتيجة أمر واحد */
class ShellResult(val code: Int, val output: String) {
    val success: Boolean get() = code == 0
}

/** الاتصال بـ Shizuku وتنفيذ الأوامر خارج خيط الواجهة */
object ShizukuShell {

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var service: IShellService? = null

    fun state(context: Context): ShizukuState {
        val running = Shizuku.pingBinder() && !Shizuku.isPreV11()
        return when {
            running && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuState.READY
            running -> ShizukuState.NEEDS_PERMISSION
            isInstalled(context) -> ShizukuState.NOT_RUNNING
            else -> ShizukuState.NOT_INSTALLED
        }
    }

    private fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /**
     * ينفّذ عملًا يحتاج أوامر في خيط خلفي، ثم يعيد النتيجة إلى خيط الواجهة.
     * تكون النتيجة null إذا لم يكن Shizuku متصلًا.
     */
    fun <T> execute(context: Context, work: ((Array<String>) -> ShellResult) -> T, done: (T?) -> Unit) {
        call(context, executor, { shell -> work { command -> parse(shell.run(command)) } }, done)
    }

    /** مثل execute لكن على خيط يحدده المستدعي، حتى لا تنتظر اللمسات قراءة FPS */
    fun <T> call(context: Context, on: Executor, work: (IShellService) -> T, done: (T?) -> Unit) {
        val appContext = context.applicationContext
        on.execute {
            val result = try {
                connect(appContext)?.let(work)
            } catch (e: Exception) {
                // انقطع الاتصال، مثلًا لأن Shizuku توقف
                service = null
                null
            }
            main.post { done(result) }
        }
    }

    private fun parse(raw: String): ShellResult =
        ShellResult(raw.substringBefore('\n').toIntOrNull() ?: -1, raw.substringAfter('\n', ""))

    /** يُستدعى من الخيط الخلفي فقط */
    @Synchronized
    private fun connect(context: Context): IShellService? {
        service?.let { if (it.asBinder().pingBinder()) return it }
        if (state(context) != ShizukuState.READY) return null

        @Suppress("DEPRECATION")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionCode
        val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, ShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("shell")
            .tag("shell")
            .version(version)

        val connected = CountDownLatch(1)
        val found = AtomicReference<IShellService?>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                found.set(IShellService.Stub.asInterface(binder))
                service = found.get()
                connected.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName) {
                service = null
            }
        }
        main.post { Shizuku.bindUserService(args, connection) }
        connected.await(15, TimeUnit.SECONDS)
        return found.get()
    }
}
