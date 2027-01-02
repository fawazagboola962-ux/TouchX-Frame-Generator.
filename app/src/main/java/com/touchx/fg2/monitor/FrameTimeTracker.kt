package com.touchx.fg2.monitor
import kotlin.math.sqrt
class FrameTimeTracker(private val windowSize: Int = 120) {
    private val timestamps = ArrayDeque<Long>(windowSize)
    private val frameTimes = ArrayDeque<Long>(windowSize)
    fun recordFrame(t: Long) {
        timestamps.addLast(t)
        if (timestamps.size > windowSize) timestamps.removeFirst()
        if (timestamps.size >= 2) {
            val d = timestamps.last() - timestamps.elementAt(timestamps.size - 2)
            frameTimes.addLast(d)
            if (frameTimes.size > windowSize) frameTimes.removeFirst()
        }
    }
    fun getFps(): Float {
        if (frameTimes.size < 2) return 0f
        return (1_000_000_000.0 / frameTimes.average()).toFloat()
    }
    fun getFrameTimeMs(): Float =
        if (frameTimes.isEmpty()) 0f else (frameTimes.average() / 1_000_000.0).toFloat()
    fun getJitterMs(): Float {
        if (frameTimes.size < 3) return 0f
        val m = frameTimes.average()
        val v = frameTimes.map { (it - m) * (it - m) }.average()
        return (sqrt(v) / 1_000_000.0).toFloat()
    }
    fun reset() { timestamps.clear(); frameTimes.clear() }
}
