package com.fittmm.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fittmm.app.ui.theme.fittmm
import kotlin.math.roundToInt

data class LineSeries(val name: String, val color: Color, val values: List<Double>)

data class ChartBar(val label: String, val value: Double, val detail: String)

/**
 * A line chart. The full one (My progress) has a grid that starts at zero and can be tapped,
 * or slid along sideways, to pick a day. The compact one (the Body card's weight trend) is a
 * single line scaled to its own lowest and highest values, with the newest point marked.
 * Only sideways drags are taken, so an up or down swipe still scrolls the page.
 * Labels has one entry per point; only the first and last are drawn under the chart.
 */
@Composable
fun LineChart(
    series: List<LineSeries>,
    labels: List<String>,
    description: String,
    compact: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A new set of data clears the picked day
    var selected by remember(series, labels) { mutableIntStateOf(-1) }
    val points = series.maxOfOrNull { it.values.size } ?: 0
    val rule = MaterialTheme.fittmm.rule
    val labelStyle = TextStyle(color = MaterialTheme.fittmm.textSecondary, fontSize = 12.sp)
    val measurer = rememberTextMeasurer()
    val latestOnSelect by rememberUpdatedState(onSelect)

    fun pick(x: Float, width: Float, density: Float) {
        val left = 6 * density
        val step = if (points <= 1) 1f else (width - 6 * density - left) / (points - 1)
        val index = ((x - left) / step).roundToInt().coerceIn(0, points - 1)
        if (index != selected) {
            selected = index
            latestOnSelect(index)
        }
    }

    val interactive = !compact && points > 0
    Canvas(
        modifier
            .fillMaxWidth()
            .height(if (compact) 72.dp else 200.dp)
            .semantics { contentDescription = description }
            .pointerInput(interactive, points) {
                if (interactive) detectTapGestures { pick(it.x, size.width.toFloat(), density) }
            }
            .pointerInput(interactive, points) {
                if (interactive) detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    pick(change.position.x, size.width.toFloat(), density)
                }
            },
    ) {
        if (points == 0) return@Canvas
        val d = density
        val left = 6 * d
        val right = size.width - 6 * d
        fun xFor(i: Int) = if (points <= 1) size.width / 2f else left + (right - left) * i / (points - 1)
        val top = (if (compact) 8 else 12) * d
        val bottom = size.height - 20 * d
        val all = series.flatMap { it.values }
        // The full chart starts at zero so bars of work compare fairly; the trend line zooms in
        val min = if (compact) all.minOrNull() ?: 0.0 else 0.0
        val max = (all.maxOrNull() ?: 1.0).let { if (it <= min) min + 1 else it }
        fun yFor(v: Double) = (bottom - (bottom - top) * ((v - min) / (max - min))).toFloat()

        if (!compact) {
            for (i in 0..2) {
                val y = bottom - (bottom - top) * i / 2
                drawLine(rule, Offset(0f, y), Offset(size.width, y), strokeWidth = d)
            }
            if (selected in 0 until points) {
                drawLine(rule, Offset(xFor(selected), top), Offset(xFor(selected), bottom), strokeWidth = d)
            }
        }

        // Dots only when there's room for them
        val dotRadius = 3.5f * d
        val showDots = !compact && points <= 31
        for (line in series) {
            val path = Path()
            line.values.forEachIndexed { i, v ->
                if (i == 0) path.moveTo(xFor(i), yFor(v)) else path.lineTo(xFor(i), yFor(v))
            }
            drawPath(path, line.color, style = Stroke(2 * d, cap = StrokeCap.Round, join = StrokeJoin.Round))
            line.values.forEachIndexed { i, v ->
                val last = i == line.values.size - 1
                if (showDots || (compact && last) || i == selected) {
                    val r = if (i == selected || compact) dotRadius * 1.3f else dotRadius
                    drawCircle(line.color, r, Offset(xFor(i), yFor(v)))
                }
            }
        }

        if (labels.isNotEmpty()) {
            val textTop = size.height - 4 * d - measurer.measure(labels.first(), labelStyle).size.height
            drawText(measurer, labels.first(), Offset(0f, textTop), labelStyle)
            if (labels.size > 1) {
                val end = measurer.measure(labels.last(), labelStyle)
                drawText(measurer, labels.last(), Offset(size.width - end.size.width, textTop), labelStyle)
            }
        }
    }
}

/**
 * A single-series bar chart: one color, rounded tops, a recessive grid and the first and last
 * labels on the axis. Tap a bar, or slide along them, to see its value.
 */
@Composable
fun BarChart(bars: List<ChartBar>, modifier: Modifier = Modifier) {
    var selected by remember(bars) { mutableIntStateOf(-1) }
    val primary = MaterialTheme.colorScheme.primary
    val rule = MaterialTheme.fittmm.rule
    val labelStyle = TextStyle(color = MaterialTheme.fittmm.textSecondary, fontSize = 12.sp)
    val tipStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    val measurer = rememberTextMeasurer()

    fun pick(x: Float, width: Float) {
        if (bars.isEmpty()) return
        val index = (x / (width / bars.size)).toInt().coerceIn(0, bars.size - 1)
        if (index != selected) selected = index
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(200.dp)
            .semantics { contentDescription = bars.joinToString("; ") { it.detail } }
            .pointerInput(bars) { detectTapGestures { pick(it.x, size.width.toFloat()) } }
            .pointerInput(bars) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    pick(change.position.x, size.width.toFloat())
                }
            },
    ) {
        if (bars.isEmpty()) return@Canvas
        val d = density
        val top = 24 * d
        val bottom = size.height - 20 * d
        val chartHeight = bottom - top
        val max = bars.maxOf { it.value }.coerceAtLeast(1.0)

        for (i in 0..2) {
            val y = bottom - chartHeight * i / 2
            drawLine(rule, Offset(0f, y), Offset(size.width, y), strokeWidth = d)
        }

        val slot = size.width / bars.size
        val barWidth = (slot * 0.7f).coerceAtMost(40 * d)
        val radius = 4 * d
        bars.forEachIndexed { i, bar ->
            val h = (chartHeight * (bar.value / max)).toFloat()
            val x = i * slot + (slot - barWidth) / 2
            val color = if (selected == -1 || selected == i) primary else primary.copy(alpha = 110f / 255f)
            if (h > 0) {
                drawRoundRect(color, Offset(x, bottom - h), Size(barWidth, h), CornerRadius(radius))
                // Square off the bottom so bars sit on the baseline
                val square = minOf(h, radius)
                drawRect(color, Offset(x, bottom - square), Size(barWidth, square))
            }
        }

        val labelTop = size.height - 4 * d - measurer.measure(bars.first().label, labelStyle).size.height
        drawText(measurer, bars.first().label, Offset(0f, labelTop), labelStyle)
        val end = measurer.measure(bars.last().label, labelStyle)
        drawText(measurer, bars.last().label, Offset(size.width - end.size.width, labelTop), labelStyle)

        if (selected in bars.indices) {
            val tip = measurer.measure(bars[selected].detail, tipStyle)
            val centre = selected * slot + slot / 2
            val x = centre.coerceIn(tip.size.width / 2f, size.width - tip.size.width / 2f) - tip.size.width / 2f
            drawText(tip, topLeft = Offset(x, 16 * d - tip.size.height))
        }
    }
}
