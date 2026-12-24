package dev.subpulse.app.ui.components

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Limit bytes while reading, including responses with no Content-Length. */
internal fun readLimitedBytes(input: InputStream, limit: Int): ByteArray? {
    val output = ByteArrayOutputStream(minOf(limit, 8192))
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer, 0, minOf(buffer.size, limit - output.size() + 1))
        if (count < 0) return output.toByteArray()
        if (count == 0) continue
        if (output.size() + count > limit) return null
        output.write(buffer, 0, count)
    }
}

/** Reject invalid dimensions and subsample before allocating raster pixels. */
internal fun imageSampleSize(width: Int, height: Int, maxEdge: Int): Int? {
    if (width <= 0 || height <= 0 || width > 65_536 || height > 65_536) return null
    var sample = 1
    while (maxOf(width, height) / sample > maxEdge) sample *= 2
    return sample
}
