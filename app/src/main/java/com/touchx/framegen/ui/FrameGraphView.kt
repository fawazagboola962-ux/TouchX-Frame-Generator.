package com.touchx.framegen.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.max

/** One bar per frame: taller is slower, red is a hitch. */
class FrameGraphView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var data = DoubleArray(0)
    private var vsyncMs = 1000.0 / 60.0

    private val good = Paint().apply { color = 0xFF19E3C2.toInt() }
    private val bad = Paint().apply { color = 0xFFFF1F3D.toInt() }
    private val guide = Paint().apply { color = 0x66FFFFFF }

    fun setData(intervalsMs: DoubleArray, refreshHz: Float) {
        data = intervalsMs
        vsyncMs = 1000.0 / (if (refreshHz > 1f) refreshHz.toDouble() else 60.0)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bottom = height.toFloat()
        val ceiling = vsyncMs * 4.0
        val guideY = bottom - (vsyncMs / ceiling).toFloat() * bottom
        canvas.drawLine(0f, guideY, width.toFloat(), guideY, guide)
        if (data.isEmpty()) return

        // Long captures are squeezed to the view width, keeping the slowest frame of each group.
        val bars = minOf(data.size, 180)
        val barWidth = width.toFloat() / bars
        for (i in 0 until bars) {
            val from = i * data.size / bars
            val to = max(from + 1, (i + 1) * data.size / bars)
            var slowest = 0.0
            for (j in from until to) slowest = max(slowest, data[j])
            val barHeight = (slowest / ceiling).coerceIn(0.0, 1.0).toFloat() * bottom
            val paint = if (slowest > vsyncMs * 1.5) bad else good
            canvas.drawRect(i * barWidth, bottom - barHeight, (i + 0.8f) * barWidth, bottom, paint)
        }
    }
}
