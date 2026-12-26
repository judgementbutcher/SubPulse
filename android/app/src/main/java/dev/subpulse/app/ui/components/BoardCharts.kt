package dev.subpulse.app.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import dev.subpulse.app.domain.BoardMetric
import dev.subpulse.app.domain.SpendBoard
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

internal val BoardBlack = Color(0xFF0D0D10)
internal val BoardTile = Color(0xFF1B1B20)
internal val BoardMuted = Color(0xFFB8B7C1)
internal val BoardMetric.tint get() = when (this) {
    BoardMetric.TOTAL -> Color(0xFFFF895C)
    BoardMetric.ACTIVITY -> Color(0xFFB19AFF)
    BoardMetric.PAID -> Color(0xFF73E0BE)
    BoardMetric.PENDING -> Color(0xFFA3A3FF)
}

// Compose and the launcher bitmap use the same drawing code. Masked charts only use counts.
internal fun DrawScope.drawBoardChart(board: SpendBoard, metric: BoardMetric, masked: Boolean, progress: Float) {
    val color = metric.tint
    val track = Color(0xFF303036)
    val w = size.width
    val h = size.height
    when (metric) {
        BoardMetric.ACTIVITY -> {
            val values = board.series(metric)
            val cols = if (board.days == 1) 7 else min(7, values.size)
            val rows = ceil(values.size / cols.toFloat()).coerceAtMost(5f)
            val step = min(w / cols, h / rows)
            val max = values.max().coerceAtLeast(1.0)
            values.take(35).forEachIndexed { i, value ->
                val p = Offset((w - step * cols) / 2 + (i % cols + .5f) * step, h / 2 + (i / cols + .5f - rows / 2) * step)
                drawCircle(if (value == 0.0) track else color.copy(alpha = (.45f + .55f * (value / max).toFloat()) * progress), min(step * .29f, 5.dp.toPx()), p)
            }
        }
        BoardMetric.PAID -> {
            val d = min(w, h) * .84f
            val stroke = Stroke(d * .09f, cap = StrokeCap.Round)
            drawCircle(track, d / 2, style = stroke)
            drawArc(Brush.sweepGradient(listOf(color, Color(0xFF33AD94), color)), -90f, board.paidFraction * progress * 360f,
                false, Offset((w - d) / 2, (h - d) / 2), Size(d, d), style = stroke)
        }
        else -> {
            val values = board.series(metric, masked)
            val wave = metric == BoardMetric.PENDING
            val max = values.maxOf { abs(it) }.coerceAtLeast(.0001)
            val step = w / values.size
            val bar = min(step * .62f, if (wave) 5.dp.toPx() else 12.dp.toPx())
            val radius = CornerRadius(bar / 2)
            values.forEachIndexed { i, value ->
                val x = step * (i + .5f) - bar / 2
                val fraction = sqrt(abs(value) / max).toFloat()
                val height = (fraction * progress * (h - bar).coerceAtLeast(0f) + bar).coerceAtMost(h)
                if (!wave) drawRoundRect(track.copy(alpha = .56f), Offset(x, 0f), Size(bar, h), radius)
                val top = if (wave) (h - height) / 2 else h - height
                val ink = when {
                    value == 0.0 -> track
                    value < 0 -> BoardMetric.PAID.tint
                    else -> color
                }
                drawRoundRect(Brush.verticalGradient(listOf(ink, ink.copy(alpha = .48f)), top, top + height), Offset(x, top), Size(bar, height), radius)
            }
        }
    }
}

internal fun DrawScope.drawCumulative(values: List<Double>, color: Color, progress: Float) {
    val sums = values.runningFold(0.0, Double::plus)
    val low = sums.min()
    val range = (sums.max() - low).coerceAtLeast(.0001)
    val pad = 6.dp.toPx()
    val w = size.width - 2 * pad
    val h = size.height - 2 * pad
    fun y(i: Int) = pad + h * (1 - ((sums[i] - low) / range).toFloat())
    val line = Path().apply {
        moveTo(pad, y(0))
        for (i in 1..sums.lastIndex) {
            val x = pad + w * (i - .5f) / sums.lastIndex
            lineTo(x, y(i - 1))
            lineTo(x, y(i))
        }
        lineTo(w + pad, y(sums.lastIndex))
    }
    repeat(5) { i ->
        val y = pad + h * i / 4
        drawLine(Color.White.copy(alpha = .07f), Offset(pad, y), Offset(pad + w, y))
    }
    val end = pad + w * progress
    clipRect(right = end + 1f) {
        drawPath(line, Brush.horizontalGradient(listOf(color, BoardMetric.TOTAL.tint)), style = Stroke(2.dp.toPx()))
        line.lineTo(w + pad, pad + h)
        line.lineTo(pad, pad + h)
        line.close()
        drawPath(line, Brush.verticalGradient(listOf(color.copy(alpha = .21f), Color.Transparent)))
    }
    drawCircle(Color.White, 3.dp.toPx(), Offset(end, y((progress * values.size + .5f).toInt().coerceIn(sums.indices))))
}
