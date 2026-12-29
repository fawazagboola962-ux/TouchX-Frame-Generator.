package com.touchx.framegen.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Arc speedometer for the frame rate. */
class GaugeView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val bounds = RectF()
    private var value = 0.0
    private var maximum = 60.0

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 14 * density
        color = 0xFF232733.toInt()
    }
    private val arc = Paint(track).apply { color = 0xFFFF1F3D.toInt() }
    private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 56 * density
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val unit = Paint(number).apply {
        color = 0xFF8B93A7.toInt()
        textSize = 13 * density
    }

    fun setValue(fps: Double, max: Double) {
        value = fps
        maximum = if (max > 1.0) max else 60.0
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val radius = min(width, height) / 2f - 12 * density
        val cx = width / 2f
        val cy = height / 2f
        bounds.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(bounds, 135f, 270f, false, track)
        val sweep = (value / maximum).coerceIn(0.0, 1.0).toFloat() * 270f
        canvas.drawArc(bounds, 135f, sweep, false, arc)
        canvas.drawText("%.0f".format(value), cx, cy + 18 * density, number)
        canvas.drawText("UI LOOP FPS", cx, cy + 44 * density, unit)
    }
}
