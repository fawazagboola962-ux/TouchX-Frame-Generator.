package com.touchx.framegen.shizuku

import android.os.SystemClock
import com.touchx.framegen.core.FrameCollector
import com.touchx.framegen.core.LatencyParser
import com.touchx.framegen.core.ShellRules
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Runs in a separate process started by Shizuku with ADB (shell) permission.
 * It only reads frame timing and toggles Android's own per-app downscaling flags.
 * A capture lasts at most 60 seconds, and the process exits after 10 idle minutes.
 */
class TouchXUserService : ITouchXService.Stub() {

    private class Result(val code: Int, val output: String)

    private val lock = Any()
    private var worker: Thread? = null

    @Volatile private var state = IDLE
    @Volatile private var error = ""
    @Volatile private var layer = ""
    @Volatile private var target = ""
    @Volatile private var intervals = LongArray(0)
    @Volatile private var lastUsed = SystemClock.elapsedRealtime()

    init {
        thread(isDaemon = true, name = "idle-exit") {
            while (true) {
                Thread.sleep(30_000L)
                val busy = state == WAITING || state == RECORDING
                if (!busy && SystemClock.elapsedRealtime() - lastUsed > IDLE_LIMIT_MS) exitProcess(0)
            }
        }
    }

    override fun destroy() {
        exitProcess(0)
    }

    // ---- Frame capture ----

    override fun startCapture(packageName: String, delaySeconds: Int, durationSeconds: Int) {
        touch()
        synchronized(lock) {
            worker?.interrupt()
            target = packageName
            layer = ""
            error = ""
            intervals = LongArray(0)
            if (!ShellRules.isValidPackage(packageName)) {
                error = "Invalid package name."
                state = FAILED
                return
            }
            state = WAITING
            worker = thread(start = true, name = "capture") {
                record(packageName, delaySeconds.coerceIn(0, 30), durationSeconds.coerceIn(5, 60))
            }
        }
    }

    override fun cancelCapture() {
        touch()
        synchronized(lock) {
            worker?.interrupt()
            worker = null
            state = IDLE
        }
    }

    override fun getCaptureState(): String = state.also { touch() }
    override fun getCaptureError(): String = error
    override fun getCaptureLayer(): String = layer
    override fun getCapturePackage(): String = target
    override fun getFrameIntervalsNanos(): LongArray = intervals

    private fun record(packageName: String, delaySeconds: Int, durationSeconds: Int) {
        try {
            Thread.sleep(delaySeconds * 1000L)
            val active = findActiveLayer(packageName)
            if (active == null) {
                publish {
                    error = "The game was not drawing frames. Stay in live gameplay when " +
                        "recording starts. Some firmware also hides frame timing."
                    state = FAILED
                }
                return
            }
            publish {
                layer = active
                state = RECORDING
            }
            val collector = FrameCollector(MAX_SAMPLES)
            val end = SystemClock.elapsedRealtime() + durationSeconds * 1000L
            collector.add(presentTimes(active))
            while (SystemClock.elapsedRealtime() < end) {
                Thread.sleep(POLL_MS)
                collector.add(presentTimes(active))
            }
            publish {
                intervals = collector.intervalsNanos()
                state = DONE
                touch()
            }
        } catch (ignored: InterruptedException) {
            // Cancelled or replaced by a newer capture.
        } catch (e: Exception) {
            publish {
                error = e.message ?: e.javaClass.simpleName
                state = FAILED
            }
        }
    }

    /** Applies a change only if this thread is still the current capture. */
    private fun publish(change: () -> Unit) {
        synchronized(lock) {
            if (worker === Thread.currentThread()) change()
        }
    }

    private fun findActiveLayer(packageName: String): String? {
        val list = exec("dumpsys", "SurfaceFlinger", "--list")
        check(list.code == 0) { "Cannot read the layer list: " + list.output.take(160) }
        val layers = list.output.lineSequence()
            .map { it.trim() }
            .filter { ShellRules.layerBelongsTo(it, packageName) }
            .take(12)
            .toList()

        val before = layers.associateWith { presentTimes(it).lastOrNull() ?: 0L }
        Thread.sleep(1000L)
        var best: String? = null
        var bestCount = 0
        for (name in layers) {
            val seen = before[name] ?: 0L
            val fresh = presentTimes(name).count { it > seen }
            if (fresh > bestCount) {
                best = name
                bestCount = fresh
            }
        }
        return best
    }

    private fun presentTimes(layerName: String): LongArray =
        LatencyParser.presentTimes(exec("dumpsys", "SurfaceFlinger", "--latency", layerName).output)

    // ---- Resolution downscaling (Android 12 compat framework) ----

    override fun setDownscale(packageName: String, percent: Int): String {
        touch()
        if (!ShellRules.isValidPackage(packageName)) return "Invalid package name."
        if (percent !in ShellRules.SCALES) return "Unsupported scale."
        if (!isUserApp(packageName)) return "Only apps that you installed can be tuned."
        val resetError = resetDownscale(packageName)
        if (resetError.isNotEmpty()) return resetError
        val scaleError = compat("enable", "DOWNSCALE_$percent", packageName)
        if (scaleError.isNotEmpty()) return scaleError
        return compat("enable", "DOWNSCALED", packageName)
    }

    override fun resetDownscale(packageName: String): String {
        touch()
        if (!ShellRules.isValidPackage(packageName)) return "Invalid package name."
        var firstError = ""
        val changes = listOf("DOWNSCALED") + ShellRules.SCALES.map { "DOWNSCALE_$it" }
        for (change in changes) {
            val result = compat("reset", change, packageName)
            if (firstError.isEmpty()) firstError = result
        }
        return firstError
    }

    override fun getDownscaleState(packageName: String): String {
        touch()
        if (!ShellRules.isValidPackage(packageName)) return "UNKNOWN"
        return ShellRules.downscaleState(exec("dumpsys", "platform_compat").output, packageName)
    }

    private fun isUserApp(packageName: String): Boolean =
        exec("pm", "list", "packages", "-3", packageName).output
            .lineSequence()
            .any { it.trim() == "package:$packageName" }

    /** Empty string means success. */
    private fun compat(action: String, change: String, packageName: String): String {
        val result = exec("am", "compat", action, change, packageName)
        val failed = result.code != 0 ||
            result.output.contains("Exception") ||
            result.output.contains("Unknown or invalid")
        if (!failed) return ""
        return result.output.lineSequence().firstOrNull { it.isNotBlank() }?.take(200)
            ?: "am compat failed with exit code ${result.code}"
    }

    // Arguments are passed as a list, never through a shell, so nothing can be injected.
    private fun exec(vararg command: String): Result {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val watchdog = thread(isDaemon = true) {
            try {
                if (!process.waitFor(15L, TimeUnit.SECONDS)) process.destroyForcibly()
            } catch (ignored: InterruptedException) {
                // The command finished in time.
            }
        }
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val code = process.waitFor()
        watchdog.interrupt()
        return Result(code, output)
    }

    private fun touch() {
        lastUsed = SystemClock.elapsedRealtime()
    }

    companion object {
        const val IDLE = "IDLE"
        const val WAITING = "WAITING"
        const val RECORDING = "RECORDING"
        const val DONE = "DONE"
        const val FAILED = "FAILED"

        private const val POLL_MS = 1000L
        private const val MAX_SAMPLES = 8000
        private const val IDLE_LIMIT_MS = 10 * 60 * 1000L
    }
}
