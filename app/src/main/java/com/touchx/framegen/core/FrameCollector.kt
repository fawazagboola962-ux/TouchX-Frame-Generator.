package com.touchx.framegen.core

/** Reads the text printed by `dumpsys SurfaceFlinger --latency <layer>`. */
object LatencyParser {
    private val SPACES = Regex("\\s+")

    /** Sorted "actual present" times in nanoseconds. The first line is the refresh period. */
    fun presentTimes(output: String): LongArray =
        output.lineSequence()
            .drop(1)
            .mapNotNull { line ->
                val columns = line.trim().split(SPACES)
                if (columns.size != 3) return@mapNotNull null
                columns[1].toLongOrNull()?.takeIf { it > 0L && it != Long.MAX_VALUE }
            }
            .distinct()
            .sorted()
            .toList()
            .toLongArray()
}

/** Joins overlapping snapshots of SurfaceFlinger's short history into frame intervals. */
class FrameCollector(private val maxSamples: Int) {
    private val intervals = ArrayList<Long>()
    private var lastNanos = -1L

    fun add(times: LongArray) {
        if (times.isEmpty()) return
        if (lastNanos < 0L) {
            // First snapshot is history from before the capture started.
            lastNanos = times.last()
            return
        }
        // No overlap means frames were lost in between: never measure across that hole.
        if (times.first() > lastNanos) lastNanos = times.first()
        for (time in times) {
            if (time > lastNanos) {
                if (intervals.size < maxSamples) intervals.add(time - lastNanos)
                lastNanos = time
            }
        }
    }

    fun intervalsNanos(): LongArray = intervals.toLongArray()
}
