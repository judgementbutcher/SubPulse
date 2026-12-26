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
import dev.subpulse.app.ui.theme.SubPulseColors
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

internal data class BoardPalette(
    val surface: Color,
    val tile: Color,
    val border: Color,
    val track: Color,
    val text: Color,
    val muted: Color,
    val pillBg: Color,
    val pillText: Color,
    val totalTint: Color,
    val activityTint: Color,
    val paidTint: Color,
    val pendingTint: Color,
    val gridLine: Color,
) {
    fun tint(metric: BoardMetric): Color = when (metric) {
        BoardMetric.TOTAL -> totalTint
        BoardMetric.ACTIVITY -> activityTint
        BoardMetric.PAID -> paidTint
        BoardMetric.PENDING -> pendingTint
    }

    companion object {
        fun from(sp: SubPulseColors) = BoardPalette(
            surface = sp.card,
            tile = sp.card2,
            border = sp.border,
            track = sp.fill,
            text = sp.label,
            muted = sp.label2,
            pillBg = sp.pillBg,
            pillText = sp.pillText,
            totalTint = sp.chartInk,
            activityTint = sp.accent,
            paidTint = sp.gain,
            pendingTint = sp.orange,
            gridLine = sp.border.copy(alpha = 0.7f),
        )

        /** Matches GlanceWidgets.kt obsidian palette so all home screen widgets stay visually unified. */
        val Widget = BoardPalette(
            surface = Color(0xFF141413),
            tile = Color(0xFF1F1F1D),
            border = Color(0xFF2B2B28),
            track = Color(0xFF2D2D29),
            text = Color(0xFFF5F5F0),
            muted = Color(0xFF9C9A93),
            pillBg = Color(0xFFF5F5F0),
            pillText = Color(0xFF141413),
            totalTint = Color(0xFFF5F5F0),
            activityTint = Color(0xFF818CF8),
            paidTint = Color(0xFF3DD68C),
            pendingTint = Color(0xFFE07A47),
            gridLine = Color(0xFF2D2D29),
        )
    }
}

// Compose and the launcher bitmap use the same drawing code. Masked charts only use counts.
internal fun DrawScope.drawBoardChart(
    board: SpendBoard,
    metric: BoardMetric,
    masked: Boolean,
    progress: Float,
    palette: BoardPalette,
) {
    val color = palette.tint(metric)
    val track = palette.track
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
                drawCircle(
                    if (value == 0.0) track else color.copy(alpha = (.45f + .55f * (value / max).toFloat()) * progress),
                    min(step * .29f, 5.dp.toPx()),
                    p,
                )
            }
        }
        BoardMetric.PAID -> {
            val d = min(w, h) * .84f
            val stroke = Stroke(d * .09f, cap = StrokeCap.Round)
            drawCircle(track, d / 2, style = stroke)
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = board.paidFraction * progress * 360f,
                useCenter = false,
                topLeft = Offset((w - d) / 2, (h - d) / 2),
                size = Size(d, d),
                style = stroke,
            )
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
                if (!wave) drawRoundRect(track.copy(alpha = .55f), Offset(x, 0f), Size(bar, h), radius)
                val top = if (wave) (h - height) / 2 else h - height
                val ink = when {
                    value == 0.0 -> track
                    value < 0 -> palette.paidTint
                    else -> color
                }
                drawRoundRect(
                    Brush.verticalGradient(listOf(ink, ink.copy(alpha = .65f)), top, top + height),
                    Offset(x, top),
                    Size(bar, height),
                    radius,
                )
            }
        }
    }
}

internal fun DrawScope.drawCumulative(
    values: List<Double>,
    color: Color,
    palette: BoardPalette,
    progress: Float,
) {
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
        val gy = pad + h * i / 4
        drawLine(palette.gridLine, Offset(pad, gy), Offset(pad + w, gy))
    }
    val end = pad + w * progress
    clipRect(right = end + 1f) {
        drawPath(line, color = color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        line.lineTo(w + pad, pad + h)
        line.lineTo(pad, pad + h)
        line.close()
        drawPath(line, Brush.verticalGradient(listOf(color.copy(alpha = .18f), Color.Transparent)))
    }
    drawCircle(color, 3.dp.toPx(), Offset(end, y((progress * values.size + .5f).toInt().coerceIn(sums.indices))))
}
