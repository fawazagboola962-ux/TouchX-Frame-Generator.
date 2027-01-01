package com.example.displaycontroller

import kotlin.system.exitProcess

/** Runs in a separate process that Shizuku starts with shell permission. */
class DisplayUserService : IDisplayService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun setRefreshRate(hz: Float): String {
        if (hz !in 30f..240f) return "Unsupported refresh rate."
        // Peak first, so the minimum is never above the peak when raising the rate.
        return settings("put", "system", "peak_refresh_rate", hz.toString())
            .ifEmpty { settings("put", "system", "min_refresh_rate", hz.toString()) }
    }

    override fun resetRefreshRate(): String =
        settings("delete", "system", "min_refresh_rate")
            .ifEmpty { settings("delete", "system", "peak_refresh_rate") }

    override fun setPointerSpeed(speed: Int): String =
        settings("put", "system", "pointer_speed", speed.coerceIn(-7, 7).toString())

    // Arguments are passed as a list, never through a shell.
    private fun settings(vararg args: String): String = try {
        val process = ProcessBuilder(listOf("settings") + args).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val code = process.waitFor()
        if (code == 0 && !output.contains("Exception")) {
            ""
        } else {
            output.lineSequence().firstOrNull { it.isNotBlank() }?.take(200)
                ?: "settings failed with exit code $code"
        }
    } catch (e: Exception) {
        e.message ?: e.javaClass.simpleName
    }
}
