package com.fittmm.app.ui.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.fittmm.app.R
import kotlin.math.roundToInt

/**
 * A small line chart for the homepage. The full one (My progress) has a grid that starts
 * at zero and can be tapped to pick a day. The compact one (the Body card's weight trend)
 * is a single line scaled to its own lowest and highest values, with the newest point marked.
 */
class LineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {
    data class Series(val name: String, val color: Int, val values: List<Double>)

    var compact = false
    var onSelect: ((Int) -> Unit)? = null

    private var series: List<Series> = emptyList()
    private var labels: List<String> = emptyList()
    private var selected = -1
    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.rule)
        strokeWidth = density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.textSecondary)
        textSize = 12 * density
    }
    private val path = Path()

    /** Labels has one entry per point; I only draw the first and last under the chart. */
    fun setData(list: List<Series>, pointLabels: List<String>, description: String) {
        series = list
        labels = pointLabels
        selected = -1
        contentDescription = description
        invalidate()
    }

    fun clearSelection() {
        selected = -1
        invalidate()
    }

    private val points get() = series.maxOfOrNull { it.values.size } ?: 0
    private val chartLeft get() = 6 * density
    private val chartRight get() = width - 6 * density

    private fun xFor(i: Int): Float {
        val n = points
        return if (n <= 1) width / 2f else chartLeft + (chartRight - chartLeft) * i / (n - 1)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = ((if (compact) 72 else 200) * density).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(height, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = points
        if (n == 0) return
        val top = (if (compact) 8 else 12) * density
        val bottom = height - 20 * density
        val all = series.flatMap { it.values }
        // The full chart starts at zero so bars of work compare fairly; the trend line zooms in
        val min = if (compact) all.minOrNull() ?: 0.0 else 0.0
        val max = (all.maxOrNull() ?: 1.0).let { if (it <= min) min + 1 else it }
        val yFor = { v: Double -> (bottom - (bottom - top) * ((v - min) / (max - min))).toFloat() }

        if (!compact) {
            for (i in 0..2) {
                val y = bottom - (bottom - top) * i / 2
                canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
            }
            if (selected in 0 until n) {
                canvas.drawLine(xFor(selected), top, xFor(selected), bottom, gridPaint)
            }
        }

        // Dots only when there's room for them
        val dotRadius = 3.5f * density
        val showDots = !compact && n <= 31
        for (line in series) {
            linePaint.color = line.color
            dotPaint.color = line.color
            path.reset()
            line.values.forEachIndexed { i, v ->
                if (i == 0) path.moveTo(xFor(i), yFor(v)) else path.lineTo(xFor(i), yFor(v))
            }
            canvas.drawPath(path, linePaint)
            line.values.forEachIndexed { i, v ->
                val last = i == line.values.size - 1
                if (showDots || (compact && last) || i == selected) {
                    canvas.drawCircle(xFor(i), yFor(v), if (i == selected || compact) dotRadius * 1.3f else dotRadius, dotPaint)
                }
            }
        }

        if (labels.isNotEmpty()) {
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(labels.first(), 0f, height - 4 * density, textPaint)
            if (labels.size > 1) {
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(labels.last(), width.toFloat(), height - 4 * density, textPaint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val n = points
        if (compact || n == 0) return super.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            // Keep the page from scrolling while a finger slides along the chart
            parent?.requestDisallowInterceptTouchEvent(true)
            val step = if (n <= 1) 1f else (chartRight - chartLeft) / (n - 1)
            val index = ((event.x - chartLeft) / step).roundToInt().coerceIn(0, n - 1)
            if (index != selected) {
                selected = index
                onSelect?.invoke(index)
                invalidate()
            }
            return true
        }
        return super.onTouchEvent(event)
    }
}
