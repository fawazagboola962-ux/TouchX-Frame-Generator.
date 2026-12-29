package com.touchx.framegen.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.Choreographer
import android.view.View
import com.touchx.framegen.core.Interpolation

/** Side-by-side demo: a low-rate animation, with and without interpolated frames. */
class FrameLabView(context: Context, attrs: AttributeSet?) : View(context, attrs),
    Choreographer.FrameCallback {

    var sourceHz = 20
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private var running = false
    private var startNanos = 0L
    private var seconds = 0.0

    private val held = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF1F3D.toInt() }
    private val blended = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF19E3C2.toInt() }
    private val rail = Paint().apply { color = 0xFF232733.toInt() }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD6DAE5.toInt()
        textSize = 13 * density
    }

    fun start() {
        if (running) return
        running = true
        startNanos = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        if (startNanos == 0L) startNanos = frameTimeNanos
        seconds = (frameTimeNanos - startNanos) / 1_000_000_000.0
        invalidate()
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val sample = Interpolation.sample(seconds, sourceHz, PERIOD_SECONDS)
        drawLane(canvas, height * 0.3f, sample.held, "RAW: $sourceHz updates per second", held)
        drawLane(canvas, height * 0.75f, sample.blended, "INTERPOLATED: every screen refresh", blended)
    }

    private fun drawLane(canvas: Canvas, y: Float, position: Double, title: String, paint: Paint) {
        val radius = 16 * density
        val span = width - 2 * radius
        canvas.drawText(title, 0f, y - 30 * density, label)
        canvas.drawRect(0f, y - density, width.toFloat(), y + density, rail)
        canvas.drawCircle(radius + span * position.toFloat(), y, radius, paint)
    }

    private companion object {
        const val PERIOD_SECONDS = 2.4
    }
}
