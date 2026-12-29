package com.touchx.framegen.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

enum class Verdict { SMOOTH, STEADY_BUT_SLOW, MINOR_HITCHES, UNEVEN }

data class FrameStats(
    val frames: Int,
    val averageFps: Double,
    val medianMs: Double,
    val p95Ms: Double,
    val p99Ms: Double,
    val worstMs: Double,
    val jitterMs: Double,
    val onePercentLowFps: Double,
    val hitches: Int,
    val verdict: Verdict
) {
    val hitchPercent: Double get() = if (frames == 0) 0.0 else hitches * 100.0 / frames

    fun report(): String = buildString {
        appendLine("Average      %.1f FPS".format(averageFps))
        appendLine("1%% low       %.1f FPS".format(onePercentLowFps))
        appendLine("Median frame %.1f ms".format(medianMs))
        appendLine("95th / 99th  %.1f / %.1f ms".format(p95Ms, p99Ms))
        appendLine("Worst frame  %.1f ms".format(worstMs))
        appendLine("Jitter       %.1f ms".format(jitterMs))
        appendLine("Hitches      %d (%.1f%%)".format(hitches, hitchPercent))
        append("Frames       %d".format(frames))
    }

    fun advice(): String = when (verdict) {
        Verdict.SMOOTH ->
            "SMOOTH. Frames arrive evenly. No change needed."
        Verdict.STEADY_BUT_SLOW ->
            "STEADY BUT BELOW SCREEN RATE. This may be the game's own FPS cap. " +
                "If not, try lower in-game graphics or 80% resolution on the TUNE tab."
        Verdict.MINOR_HITCHES ->
            "MINOR HITCHES. Close other apps, turn off battery saver and let the phone cool."
        Verdict.UNEVEN ->
            "UNEVEN PACING. Lower in-game graphics, pick a 30 FPS cap if the game has one, " +
                "or try 70-80% resolution on the TUNE tab."
    }
}

object FrameAnalyzer {
    const val MIN_FRAMES = 30

    /** Longer gaps are loading screens or pauses, not frame pacing. */
    private const val PAUSE_MS = 1000.0

    fun analyze(intervalsMs: DoubleArray, refreshHz: Float): FrameStats? {
        val ordered = intervalsMs.filter { it > 0.0 && it < PAUSE_MS }
        if (ordered.size < MIN_FRAMES) return null

        val count = ordered.size
        val sorted = ordered.sorted()
        val median = percentile(sorted, 50.0)
        val vsync = 1000.0 / (if (refreshHz > 1f) refreshHz.toDouble() else 60.0)

        // A hitch is measured against the app's own cadence, so a steady 30 FPS cap is not one.
        val hitchLimit = max(median, vsync) * 1.5
        val hitches = sorted.count { it > hitchLimit }

        // Jitter: average change between one frame and the next.
        var change = 0.0
        for (i in 1 until count) change += abs(ordered[i] - ordered[i - 1])
        val jitter = change / (count - 1)

        val slowest = sorted.takeLast(max(1, ceil(count * 0.01).toInt()))
        val hitchPercent = hitches * 100.0 / count

        val verdict = when {
            hitchPercent >= 5.0 || jitter > vsync * 0.4 -> Verdict.UNEVEN
            hitchPercent >= 1.0 -> Verdict.MINOR_HITCHES
            median > vsync * 1.25 -> Verdict.STEADY_BUT_SLOW
            else -> Verdict.SMOOTH
        }

        return FrameStats(
            frames = count,
            averageFps = 1000.0 * count / sorted.sum(),
            medianMs = median,
            p95Ms = percentile(sorted, 95.0),
            p99Ms = percentile(sorted, 99.0),
            worstMs = sorted.last(),
            jitterMs = jitter,
            onePercentLowFps = 1000.0 / slowest.average(),
            hitches = hitches,
            verdict = verdict
        )
    }

    private fun percentile(sorted: List<Double>, percent: Double): Double {
        val index = ceil(percent / 100.0 * sorted.size).toInt() - 1
        return sorted[index.coerceIn(0, sorted.size - 1)]
    }
}
