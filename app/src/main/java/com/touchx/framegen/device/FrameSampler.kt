package com.touchx.framegen.device

import android.view.Choreographer

/** Measures the vsync cadence TouchX itself receives. Runs only while its screen is visible. */
class FrameSampler(private val onUpdate: (DoubleArray) -> Unit) : Choreographer.FrameCallback {
    private val intervals = ArrayDeque<Double>()
    private var running = false
    private var lastFrame = 0L
    private var lastReport = 0L

    fun start() {
        if (running) return
        running = true
        lastFrame = 0L
        intervals.clear()
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (lastFrame != 0L) {
            intervals.addLast((frameTimeNanos - lastFrame) / 1_000_000.0)
            if (intervals.size > WINDOW) intervals.removeFirst()
        }
        lastFrame = frameTimeNanos
        if (frameTimeNanos - lastReport >= REPORT_NANOS) {
            lastReport = frameTimeNanos
            onUpdate(intervals.toDoubleArray())
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    private companion object {
        const val WINDOW = 180
        const val REPORT_NANOS = 500_000_000L
    }
}
