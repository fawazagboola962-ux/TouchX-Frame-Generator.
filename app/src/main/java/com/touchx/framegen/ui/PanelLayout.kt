package com.touchx.framegen.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.widget.LinearLayout

/** A panel with cut corners and a red edge. */
class PanelLayout(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val density = resources.displayMetrics.density
    private val outline = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF11131A.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x99FF1F3D.toInt()
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFF1F3D.toInt()
        strokeWidth = 3 * density
    }

    init {
        setWillNotDraw(false)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val cut = 14 * density
        val width = w.toFloat() - density
        val height = h.toFloat() - density
        outline.reset()
        outline.moveTo(cut, density)
        outline.lineTo(width, density)
        outline.lineTo(width, height - cut)
        outline.lineTo(width - cut, height)
        outline.lineTo(density, height)
        outline.lineTo(density, cut)
        outline.close()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawPath(outline, fill)
        canvas.drawPath(outline, edge)
        canvas.drawLine(18 * density, 2 * density, 80 * density, 2 * density, accent)
        super.onDraw(canvas)
    }
}
