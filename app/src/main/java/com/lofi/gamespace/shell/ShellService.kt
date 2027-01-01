package com.lofi.gamespace.shell

import kotlin.system.exitProcess

/** تعمل في عملية منفصلة يشغّلها Shizuku. تنفّذ الأوامر مباشرة بدون sh */
class ShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun run(command: Array<String>): String = try {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        // حجم الرسالة بين العمليتين محدود
        "${process.waitFor()}\n${output.take(MAX_OUTPUT)}"
    } catch (e: Exception) {
        "-1\n${e.message}"
    }

    private companion object {
        const val MAX_OUTPUT = 300_000
    }
}
