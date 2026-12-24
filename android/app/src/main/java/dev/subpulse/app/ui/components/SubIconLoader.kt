package dev.subpulse.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.subpulse.app.data.model.SubscriptionDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Lightweight zero-dependency bitmap loader & LRU cache for subscription icons
 * (supports data:image/... base64 icons, synced server relative paths, direct HTTPS URLs,
 * and automatic domain favicons).
 */
object SubIconLoader {
    private val cache = LruCache<String, ImageBitmap>(120)
    private val failed = mutableSetOf<String>()
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun resolveImageKey(sub: SubscriptionDto, serverUrl: String?): String? {
        val raw = sub.icon?.trim().orEmpty()
        if (raw.startsWith("data:image/")) return raw
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        if (raw.startsWith("/") && !raw.endsWith(".svg", ignoreCase = true) && !serverUrl.isNullOrBlank()) {
            return serverUrl.trimEnd('/') + raw
        }
        // Fallback to favicon for website URL if available
        val url = sub.url?.trim().orEmpty()
        if (url.startsWith("http://") || url.startsWith("https://")) {
            val host = runCatching { URI(url).host }.getOrNull()
            if (!host.isNullOrBlank()) {
                return "https://www.google.com/s2/favicons?domain=$host&sz=128"
            }
        }
        return null
    }

    suspend fun load(key: String): ImageBitmap? {
        cache.get(key)?.let { return it }
        if (key in failed) return null
        return withContext(Dispatchers.IO) {
            val bmp: Bitmap? = runCatching {
                if (key.startsWith("data:image/")) {
                    val comma = key.indexOf(',')
                    if (comma > 0 && !key.substring(0, comma).contains("svg", ignoreCase = true)) {
                        val bytes = Base64.decode(key.substring(comma + 1), Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else null
                } else {
                    val req = Request.Builder()
                        .url(key)
                        .header("User-Agent", "SubPulse-Android")
                        .build()
                    http.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val contentType = resp.header("Content-Type").orEmpty()
                        if (contentType.contains("svg", ignoreCase = true)) return@use null
                        val bytes = resp.body?.bytes() ?: return@use null
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                }
            }.getOrNull()

            if (bmp != null) {
                val img = bmp.asImageBitmap()
                cache.put(key, img)
                img
            } else {
                failed.add(key)
                null
            }
        }
    }
}

@Composable
fun rememberSubIconBitmap(sub: SubscriptionDto, serverUrl: String?): ImageBitmap? {
    val key = remember(sub.id, sub.icon, sub.url, serverUrl) {
        SubIconLoader.resolveImageKey(sub, serverUrl)
    }
    var bitmap by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(key) {
        bitmap = if (key != null) SubIconLoader.load(key) else null
    }
    return bitmap
}
