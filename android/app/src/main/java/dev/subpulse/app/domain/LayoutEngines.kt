package dev.subpulse.app.domain

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class PackedBubble(
    val index: Int,
    /** Normalized center X in [0..1] */
    val x: Float,
    /** Normalized center Y in [0..aspectHeight] */
    val y: Float,
    /** Normalized radius relative to width */
    val r: Float,
    /** Height / Width ratio of the packed bounding box */
    val aspectHeight: Float,
)

data class TreemapRect(
    val index: Int,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
)

/**
 * Pure Kotlin port of Web `packCircles` (app/src/components/charts.tsx)
 * and `squarify` (shared/treemap.ts) for pixel-faithful Overview Bubble Constellation
 * and Report "钱花在哪" Squarified Treemap.
 */
object LayoutEngines {
    fun packCircles(values: List<Double>, aspect: Double = 1.45): List<PackedBubble> {
        data class RawBubble(val x: Double, val y: Double, val r: Double, val i: Int)

        val order = values.mapIndexed { i, v -> i to v }
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
        if (order.isEmpty()) return emptyList()

        val maxVal = order.first().second
        val top = sqrt(maxVal)
        fun radius(v: Double): Double = top * (0.20 + 0.80 * (v / maxVal).pow(0.45))
        val gap = top * 0.045

        val placed = mutableListOf<RawBubble>()
        for ((i, v) in order) {
            val r = radius(v)
            if (placed.isEmpty()) {
                placed.add(RawBubble(0.0, 0.0, r, i))
                continue
            }
            var best: RawBubble? = null
            var bestD = Double.POSITIVE_INFINITY
            for (p in placed) {
                var a = 0
                while (a < 360) {
                    val rad = Math.toRadians(a.toDouble())
                    val dist = p.r + r + gap
                    val x = p.x + cos(rad) * dist
                    val y = p.y + sin(rad) * dist
                    val collides = placed.any { q -> hypot(q.x - x, q.y - y) < q.r + r + gap - 1e-6 }
                    if (!collides) {
                        val dc = hypot(x / aspect, y) + r * 0.3
                        if (dc < bestD) {
                            bestD = dc
                            best = RawBubble(x, y, r, i)
                        }
                    }
                    a += 12
                }
            }
            if (best != null) placed.add(best)
        }
        if (placed.isEmpty()) return emptyList()

        val minX = placed.minOf { it.x - it.r }
        val maxX = placed.maxOf { it.x + it.r }
        val minY = placed.minOf { it.y - it.r }
        val maxY = placed.maxOf { it.y + it.r }
        val w = (maxX - minX).coerceAtLeast(1e-6)
        val h = (maxY - minY).coerceAtLeast(1e-6)
        val aspectH = (h / w).toFloat()

        return placed.map { p ->
            PackedBubble(
                index = p.i,
                x = ((p.x - minX) / w).toFloat(),
                y = ((p.y - minY) / w).toFloat(),
                r = (p.r / w).toFloat(),
                aspectHeight = aspectH,
            )
        }
    }

    /** Squarified Treemap (Bruls et al.) matching shared/treemap.ts */
    fun squarify(values: List<Double>, x: Float = 0f, y: Float = 0f, w: Float = 100f, h: Float = 100f): List<TreemapRect> {
        val total = values.filter { it > 0.0 }.sum()
        if (total <= 0.0 || w <= 0f || h <= 0f) return emptyList()

        data class Item(val area: Double, val index: Int)

        val items = values.mapIndexed { i, v -> Item(if (v > 0.0) (v / total) * w * h else 0.0, i) }
            .filter { it.area > 0.0 }
            .sortedByDescending { it.area }

        val out = mutableListOf<TreemapRect>()

        fun worst(row: List<Item>, side: Double): Double {
            if (row.isEmpty() || side <= 0.0) return Double.POSITIVE_INFINITY
            val s = row.sumOf { it.area }
            val mx = row.maxOf { it.area }
            val mn = row.minOf { it.area }
            if (s <= 0.0 || mn <= 0.0) return Double.POSITIVE_INFINITY
            val s2 = s * s
            val side2 = side * side
            return max((side2 * mx) / s2, s2 / (side2 * mn))
        }

        var rx = x.toDouble()
        var ry = y.toDouble()
        var rw = w.toDouble()
        var rh = h.toDouble()
        val row = mutableListOf<Item>()

        fun layoutRow(r: List<Item>) {
            val s = r.sumOf { it.area }
            if (s <= 0.0) return
            if (rw >= rh) {
                val cw = (s / rh.coerceAtLeast(1e-6)).coerceAtMost(rw)
                var cy = ry
                for (item in r) {
                    val ch = item.area / cw.coerceAtLeast(1e-6)
                    out.add(TreemapRect(item.index, rx.toFloat(), cy.toFloat(), cw.toFloat(), ch.toFloat()))
                    cy += ch
                }
                rx += cw
                rw = (rw - cw).coerceAtLeast(0.0)
            } else {
                val ch = (s / rw.coerceAtLeast(1e-6)).coerceAtMost(rh)
                var cx = rx
                for (item in r) {
                    val cw = item.area / ch.coerceAtLeast(1e-6)
                    out.add(TreemapRect(item.index, cx.toFloat(), ry.toFloat(), cw.toFloat(), ch.toFloat()))
                    cx += cw
                }
                ry += ch
                rh = (rh - ch).coerceAtLeast(0.0)
            }
        }

        for (item in items) {
            val side = min(rw, rh)
            if (row.isEmpty() || worst(row + item, side) <= worst(row, side)) {
                row.add(item)
            } else {
                layoutRow(row)
                row.clear()
                row.add(item)
            }
        }
        if (row.isNotEmpty()) layoutRow(row)
        return out
    }
}
