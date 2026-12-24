package dev.subpulse.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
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
import androidx.compose.ui.platform.LocalContext
import com.caverock.androidsvg.SVG
import dev.subpulse.app.data.model.SubscriptionDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.ResponseBody

/**
 * Full-featured subscription icon & favicon loader matching Web `shared/icon.ts` and `worker/favicon.ts`:
 * - Decodes PNG/JPEG/WebP/GIF, SVG (via AndroidSVG), and multi-entry `.ico` containers (PNG & BMP entries)
 * - Supports `data:image/...` (including `image/svg+xml`), server relative paths (`/brands/...`), external URLs,
 *   domain category default icon, authenticated `/api/sync/v1/favicon` & `/api/sync/v1/img` endpoints, and
 *   direct site HTML/manifest/origin favicon discovery (so icons like BBcloud / 羽迹 / 弘速云 load even on v1.0.0 servers!)
 * - Uses memory LRU + disk PNG cache with short failure cooldown so offline misses recover automatically.
 */
object SubIconLoader {
    private val cache = LruCache<String, ImageBitmap>(180)
    private val failedAtMs = ConcurrentHashMap<String, Long>()
    private const val FAIL_COOLDOWN_MS = 60_000L
    private const val RENDER_PX = 192

    private val http = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val DOMAIN_CATS = setOf("域名", "domains", "domain")

    private fun isDomainCategory(category: String): Boolean =
        category.trim().lowercase() in DOMAIN_CATS

    private fun normalizeSiteUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") && !trimmed.startsWith("/") -> "https://$trimmed"
            else -> return null
        }
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        if (!host.contains(".")) return null
        return withScheme
    }

    private fun isEmojiOrShortText(raw: String): Boolean =
        raw.isNotEmpty() && !raw.startsWith("http://", true) && !raw.startsWith("https://", true) &&
            !raw.startsWith("/") && !raw.startsWith("data:", true) && raw.length <= 6

    fun cacheKeyFor(sub: SubscriptionDto, serverUrl: String?): String? {
        val rawIcon = sub.icon?.trim().orEmpty()
        if (rawIcon.isNotEmpty()) {
            if (isEmojiOrShortText(rawIcon)) return null
            return "icon:${serverUrl.orEmpty()}:$rawIcon"
        }
        val siteUrl = normalizeSiteUrl(sub.url) ?: normalizeSiteUrl(sub.manageUrl)
        if (siteUrl != null) {
            return "site:${serverUrl.orEmpty()}:$siteUrl"
        }
        if (isDomainCategory(sub.category) && !serverUrl.isNullOrBlank()) {
            return "icon:${serverUrl.trimEnd('/')}:/brands/cloudflare.svg"
        }
        return null
    }

    fun clearCache() {
        cache.evictAll()
        failedAtMs.clear()
    }

    suspend fun loadForSub(
        context: Context,
        sub: SubscriptionDto,
        serverUrl: String?,
        syncToken: String?,
    ): ImageBitmap? {
        val key = cacheKeyFor(sub, serverUrl) ?: return null
        cache.get(key)?.let { return it }
        val lastFail = failedAtMs[key]
        if (lastFail != null && System.currentTimeMillis() - lastFail < FAIL_COOLDOWN_MS) {
            return null
        }

        return withContext(Dispatchers.IO) {
            // 1. Persistent disk cache
            val diskFile = diskCacheFile(context, key)
            if (diskFile.exists() && diskFile.length() > 32L) {
                val diskBmp = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
                if (diskBmp != null) {
                    val img = diskBmp.asImageBitmap()
                    cache.put(key, img)
                    return@withContext img
                }
            }

            // 2. Network / data URI resolution
            val bmp = resolveBitmap(sub, serverUrl?.trimEnd('/'), syncToken)
            if (bmp != null) {
                failedAtMs.remove(key)
                runCatching {
                    diskFile.parentFile?.mkdirs()
                    diskFile.outputStream().use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
                val img = bmp.asImageBitmap()
                cache.put(key, img)
                img
            } else {
                failedAtMs[key] = System.currentTimeMillis()
                null
            }
        }
    }

    private fun resolveBitmap(sub: SubscriptionDto, serverBase: String?, syncToken: String?): Bitmap? {
        val rawIcon = sub.icon?.trim().orEmpty()
        if (rawIcon.isNotEmpty() && !isEmojiOrShortText(rawIcon)) {
            if (rawIcon.startsWith("data:image/", true)) {
                return decodeDataUrl(rawIcon)
            }
            if (rawIcon.startsWith("/")) {
                if (!serverBase.isNullOrBlank()) {
                    fetchAndDecode("$serverBase$rawIcon", syncToken, sendAuth = true)?.let { return it }
                    fetchAndDecode("$serverBase$rawIcon", null, sendAuth = false)?.let { return it }
                }
            } else if (rawIcon.startsWith("http://", true) || rawIcon.startsWith("https://", true)) {
                // Direct fetch first, then authenticated server proxy fallback
                fetchAndDecode(rawIcon, null, sendAuth = false)?.let { return it }
                if (!serverBase.isNullOrBlank() && !syncToken.isNullOrBlank()) {
                    val enc = URLEncoder.encode(rawIcon, "UTF-8")
                    fetchAndDecode("$serverBase/api/sync/v1/img?u=$enc", syncToken, sendAuth = true)?.let { return it }
                }
            }
        }

        val siteUrl = normalizeSiteUrl(sub.url) ?: normalizeSiteUrl(sub.manageUrl)
        if (siteUrl != null) {
            // Strategy A: Server-side favicon extractor (matches Web 1:1 when server >= v1.2.0)
            if (!serverBase.isNullOrBlank() && !syncToken.isNullOrBlank()) {
                val enc = URLEncoder.encode(siteUrl, "UTF-8")
                fetchAndDecode("$serverBase/api/sync/v1/favicon?u=$enc", syncToken, sendAuth = true)?.let { return it }
            }
            // Strategy B: Direct site discovery (HTML link icons + manifest + origin /favicon.svg & /favicon.ico)
            discoverSiteFavicon(siteUrl)?.let { return it }
            // Strategy C: External favicon resolvers (reject tiny 16px Google placeholder globes)
            val host = runCatching { URI(siteUrl).host }.getOrNull()
            if (!host.isNullOrBlank()) {
                fetchAndDecode("https://icons.duckduckgo.com/ip3/$host.ico", null, false)?.let { return it }
                fetchAndDecode("https://icon.horse/icon/$host", null, false)?.let { return it }
                fetchAndDecode("https://www.google.com/s2/favicons?domain=$host&sz=128", null, false, minEdgePx = 24)?.let { return it }
            }
        }

        if (isDomainCategory(sub.category) && !serverBase.isNullOrBlank()) {
            fetchAndDecode("$serverBase/brands/cloudflare.svg", null, false)?.let { return it }
        }
        return null
    }

    private fun discoverSiteFavicon(siteUrl: String): Bitmap? {
        val baseUri = runCatching { URI(siteUrl) }.getOrNull() ?: return null
        val scheme = baseUri.scheme ?: "https"
        val portSuffix = if (baseUri.port > 0 && baseUri.port != 80 && baseUri.port != 443) ":${baseUri.port}" else ""
        val origin = "$scheme://${baseUri.host}$portSuffix"

        val candidates = mutableListOf<Pair<Int, String>>()
        // Fetch HTML page to find <link rel="...icon..."> and manifest
        val htmlText = fetchText(siteUrl) ?: if (siteUrl != origin) fetchText(origin) else null
        if (!htmlText.isNullOrBlank()) {
            val linkRegex = Regex("""<link\b[^>]*>""", setOf(RegexOption.IGNORE_CASE))
            val attrRegex = Regex("""([a-zA-Z0-9_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
            for (match in linkRegex.findAll(htmlText)) {
                val tag = match.value
                val attrs = mutableMapOf<String, String>()
                for (a in attrRegex.findAll(tag)) {
                    val k = a.groupValues[1].lowercase()
                    val v = a.groupValues[2].ifEmpty { a.groupValues[3] }.ifEmpty { a.groupValues[4] }
                    attrs[k] = v
                }
                val rel = attrs["rel"].orEmpty().lowercase()
                val href = attrs["href"].orEmpty().trim()
                if (href.isEmpty()) continue
                val resolved = resolveRelativeUrl(baseUri, href) ?: continue
                when {
                    rel.contains("apple-touch-icon") -> candidates.add(100 to resolved)
                    rel.contains("icon") -> {
                        val sizes = attrs["sizes"].orEmpty()
                        val maxSz = Regex("""(\d+)x\d+""").find(sizes)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 32
                        val score = when {
                            resolved.endsWith(".svg", true) || attrs["type"]?.contains("svg", true) == true -> 95
                            maxSz >= 96 -> 90
                            maxSz >= 48 -> 75
                            else -> 55
                        }
                        candidates.add(score to resolved)
                    }
                    rel == "manifest" -> {
                        val manifestText = fetchText(resolved)
                        if (!manifestText.isNullOrBlank()) {
                            val srcRegex = Regex(""""src"\s*:\s*"([^"]+)"""")
                            val manifestUri = runCatching { URI(resolved) }.getOrNull() ?: baseUri
                            for (m in srcRegex.findAll(manifestText).take(6)) {
                                resolveRelativeUrl(manifestUri, m.groupValues[1])?.let { iconUrl ->
                                    candidates.add(85 to iconUrl)
                                }
                            }
                        }
                    }
                }
            }
        }

        candidates.add(50 to "$origin/apple-touch-icon.png")
        candidates.add(45 to "$origin/favicon.svg")
        candidates.add(40 to "$origin/favicon.png")
        candidates.add(35 to "$origin/favicon.ico")

        val tried = mutableSetOf<String>()
        for ((_, url) in candidates.sortedByDescending { it.first }) {
            if (!tried.add(url)) continue
            if (url.startsWith("data:image/", true)) {
                decodeDataUrl(url)?.let { return it }
            } else {
                fetchAndDecode(url, null, sendAuth = false)?.let { return it }
            }
        }
        return null
    }

    private fun resolveRelativeUrl(base: URI, href: String): String? {
        if (href.startsWith("data:", true)) return href
        if (href.startsWith("//")) return "${base.scheme ?: "https"}:$href"
        return runCatching { base.resolve(href).toString() }.getOrNull()
    }

    private fun fetchText(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.5")
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val bytes = resp.body?.let { readBounded(it, 256 * 1024) } ?: return@use null
            String(bytes, Charsets.UTF_8)
        }
    }.getOrNull()

    private fun fetchAndDecode(
        url: String,
        token: String?,
        sendAuth: Boolean,
        minEdgePx: Int = 12,
    ): Bitmap? = runCatching {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_UA)
            .header("Accept", "image/avif,image/webp,image/png,image/svg+xml,image/x-icon,image/*;q=0.8,*/*;q=0.5")
        if (sendAuth && !token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
        }
        http.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val bytes = resp.body?.let { readBounded(it, 4 * 1024 * 1024) } ?: return@use null
            if (bytes.size < 20) return@use null
            val bmp = decodeImageBytes(bytes, contentType, url) ?: return@use null
            if (bmp.width < minEdgePx && bmp.height < minEdgePx) return@use null
            bmp
        }
    }.getOrNull()

    private fun decodeDataUrl(dataUrl: String): Bitmap? = runCatching {
        if (dataUrl.length > 6 * 1024 * 1024) return null
        val comma = dataUrl.indexOf(',')
        if (comma <= 0) return null
        val header = dataUrl.substring(0, comma).lowercase()
        val payload = dataUrl.substring(comma + 1)
        if (header.contains("svg")) {
            val svgText = if (header.contains(";base64")) {
                String(Base64.decode(payload, Base64.DEFAULT), Charsets.UTF_8)
            } else {
                java.net.URLDecoder.decode(payload, "UTF-8")
            }
            renderSvg(svgText)
        } else {
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            decodeImageBytes(bytes, header, "")
        }
    }.getOrNull()

    private fun decodeImageBytes(bytes: ByteArray, contentType: String, urlHint: String): Bitmap? {
        val head = String(bytes, 0, minOf(bytes.size, 256), Charsets.UTF_8).trimStart()
        val looksSvg = contentType.contains("svg") ||
            urlHint.substringBefore('?').endsWith(".svg", true) ||
            head.startsWith("<svg", true) ||
            (head.startsWith("<?xml", true) && head.contains("<svg", true))
        if (looksSvg) {
            return renderSvg(String(bytes, Charsets.UTF_8))
        }
        // Standard raster decode (PNG, JPEG, WebP, GIF, BMP, single-entry ICO on newer Android)
        decodeRaster(bytes)?.let { return it }
        // Multi-entry or BMP-packed `.ico` container fallback
        if (isIcoHeader(bytes)) {
            decodeIco(bytes)?.let { return it }
        }
        return null
    }

    private fun readBounded(body: ResponseBody, limit: Int): ByteArray? {
        if (body.contentLength() > limit) return null
        return body.byteStream().use { readLimitedBytes(it, limit) }
    }

    private fun decodeRaster(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val sample = imageSampleSize(bounds.outWidth, bounds.outHeight, RENDER_PX) ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun renderSvg(svgText: String): Bitmap? = runCatching {
        val svg = SVG.getFromString(svgText)
        val vb = svg.documentViewBox
        val docW = svg.documentWidth
        val docH = svg.documentHeight
        if (vb == null && docW > 0f && docH > 0f) {
            svg.setDocumentViewBox(0f, 0f, docW, docH)
        }
        svg.setDocumentWidth("${RENDER_PX}px")
        svg.setDocumentHeight("${RENDER_PX}px")
        val bmp = Bitmap.createBitmap(RENDER_PX, RENDER_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        svg.renderToCanvas(canvas)
        bmp
    }.getOrNull()

    private fun isIcoHeader(b: ByteArray): Boolean =
        b.size >= 22 && b[0].toInt() == 0 && b[1].toInt() == 0 &&
            (b[2].toInt() == 1 || b[2].toInt() == 2) && b[3].toInt() == 0

    /** Pure-Kotlin ICO parser supporting embedded PNG frames and 32/24-bit DIB entries. */
    private fun decodeIco(b: ByteArray): Bitmap? = runCatching {
        val count = u16le(b, 4).coerceAtMost(32)
        if (count <= 0) return null
        var bestBmp: Bitmap? = null
        var bestScore = -1
        for (i in 0 until count) {
            val entryOff = 6 + i * 16
            if (entryOff + 16 > b.size) break
            val w = (b[entryOff].toInt() and 0xFF).let { if (it == 0) 256 else it }
            val h = (b[entryOff + 1].toInt() and 0xFF).let { if (it == 0) 256 else it }
            val bpp = u16le(b, entryOff + 6)
            val dataSize = u32le(b, entryOff + 8)
            val dataOff = u32le(b, entryOff + 12)
            if (dataSize <= 0 || dataOff < 0 || dataOff + dataSize > b.size) continue

            val score = w * h * 10 + bpp
            if (score <= bestScore) continue

            // Check PNG magic header inside ICO frame
            val isPng = dataSize >= 8 &&
                (b[dataOff].toInt() and 0xFF) == 0x89 &&
                b[dataOff + 1].toInt() == 0x50 &&
                b[dataOff + 2].toInt() == 0x4E &&
                b[dataOff + 3].toInt() == 0x47
            val decoded = if (isPng) {
                decodeRaster(b.copyOfRange(dataOff, dataOff + dataSize))
            } else {
                decodeIcoDib(b, dataOff, dataSize, w, h)
            }
            if (decoded != null) {
                bestBmp = decoded
                bestScore = score
            }
        }
        bestBmp
    }.getOrNull()

    private fun decodeIcoDib(b: ByteArray, off: Int, size: Int, entryW: Int, entryH: Int): Bitmap? {
        if (size < 40) return null
        val headerSize = u32le(b, off)
        if (headerSize < 40 || headerSize > size) return null
        val width = u32le(b, off + 4).takeIf { it in 1..512 } ?: entryW
        val rawHeight = u32le(b, off + 8)
        val height = (rawHeight / 2).takeIf { it in 1..512 } ?: entryH
        val bpp = u16le(b, off + 14)
        val compression = u32le(b, off + 16)
        if (compression != 0) return null

        val pixelOff = off + headerSize
        if (bpp == 32) {
            val needed = width * height * 4
            if (pixelOff + needed > off + size) return null
            val pixels = IntArray(width * height)
            var hasAlpha = false
            for (y in 0 until height) {
                val srcRow = pixelOff + (height - 1 - y) * width * 4
                for (x in 0 until width) {
                    val p = srcRow + x * 4
                    val blue = b[p].toInt() and 0xFF
                    val green = b[p + 1].toInt() and 0xFF
                    val red = b[p + 2].toInt() and 0xFF
                    val alpha = b[p + 3].toInt() and 0xFF
                    if (alpha != 0) hasAlpha = true
                    pixels[y * width + x] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
                }
            }
            if (!hasAlpha) {
                for (idx in pixels.indices) pixels[idx] = pixels[idx] or (0xFF shl 24)
            }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }
        if (bpp == 24) {
            val rowStride = ((width * 3 + 3) / 4) * 4
            if (pixelOff + rowStride * height > off + size) return null
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val srcRow = pixelOff + (height - 1 - y) * rowStride
                for (x in 0 until width) {
                    val p = srcRow + x * 3
                    val blue = b[p].toInt() and 0xFF
                    val green = b[p + 1].toInt() and 0xFF
                    val red = b[p + 2].toInt() and 0xFF
                    pixels[y * width + x] = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
                }
            }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }
        // Fallback: synthesize BMP file header for palette-indexed icons (1/4/8 bpp)
        val bmpOut = ByteArrayOutputStream(14 + size)
        bmpOut.write('B'.code)
        bmpOut.write('M'.code)
        write32le(bmpOut, 14 + size)
        write32le(bmpOut, 0)
        val paletteColors = if (bpp <= 8) (1 shl bpp) else 0
        write32le(bmpOut, 14 + headerSize + paletteColors * 4)
        val patched = b.copyOfRange(off, off + size)
        // Patch biHeight to actual height (ICO stores 2*height)
        patched[8] = (height and 0xFF).toByte()
        patched[9] = ((height shr 8) and 0xFF).toByte()
        patched[10] = ((height shr 16) and 0xFF).toByte()
        patched[11] = ((height shr 24) and 0xFF).toByte()
        bmpOut.write(patched)
        val fullBmp = bmpOut.toByteArray()
        return BitmapFactory.decodeByteArray(fullBmp, 0, fullBmp.size)
    }

    private fun u16le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun u32le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or
            ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or
            ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun write32le(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
        out.write((v shr 16) and 0xFF)
        out.write((v shr 24) and 0xFF)
    }

    private fun diskCacheFile(context: Context, key: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        return File(File(context.cacheDir, "sub_icons"), "$hex.png")
    }

    private fun renderSvgAspect(svgText: String, maxPx: Int): Bitmap? = runCatching {
        val svg = SVG.getFromString(svgText)
        val vb = svg.documentViewBox
        val rawW = if (vb != null && vb.width() > 0f) vb.width() else svg.documentWidth
        val rawH = if (vb != null && vb.height() > 0f) vb.height() else svg.documentHeight
        if (vb == null && rawW > 0f && rawH > 0f) {
            svg.setDocumentViewBox(0f, 0f, rawW, rawH)
        }
        val aspect = if (rawW > 0f && rawH > 0f) rawW / rawH else 1f
        val (w, h) = if (aspect >= 1f) {
            maxPx to (maxPx / aspect).toInt().coerceAtLeast(1)
        } else {
            (maxPx * aspect).toInt().coerceAtLeast(1) to maxPx
        }
        svg.setDocumentWidth("${w}px")
        svg.setDocumentHeight("${h}px")
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        svg.renderToCanvas(canvas)
        bmp
    }.getOrNull()

    /** Load a bundled SVG from `android/app/src/main/assets/<assetPath>` and rasterize via AndroidSVG keeping aspect ratio. */
    suspend fun loadAssetSvg(context: Context, assetPath: String, targetWidthPx: Int = 192): ImageBitmap? {
        val key = "asset:$assetPath:$targetWidthPx"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val svgText = context.assets.open(assetPath).bufferedReader().use { it.readText() }
                val bmp = renderSvgAspect(svgText, targetWidthPx) ?: return@runCatching null
                val img = bmp.asImageBitmap()
                cache.put(key, img)
                img
            }.getOrNull()
        }
    }

    /** Load a static SVG/PNG asset from the paired server (e.g. `/banks/cmbchina-rect.svg`) with disk caching. */
    suspend fun loadServerAsset(
        context: Context,
        pathOrUrl: String,
        serverUrl: String?,
        syncToken: String?,
    ): ImageBitmap? {
        val trimmed = pathOrUrl.trim()
        if (trimmed.isEmpty()) return null
        val fullUrl = when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            trimmed.startsWith("/") && !serverUrl.isNullOrBlank() -> "${serverUrl.trimEnd('/')}$trimmed"
            else -> return null
        }
        val key = "srvasset:$fullUrl"
        cache.get(key)?.let { return it }
        val lastFail = failedAtMs[key]
        if (lastFail != null && System.currentTimeMillis() - lastFail < FAIL_COOLDOWN_MS) return null
        return withContext(Dispatchers.IO) {
            val diskFile = diskCacheFile(context, key)
            if (diskFile.exists() && diskFile.length() > 32L) {
                val diskBmp = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
                if (diskBmp != null) {
                    val img = diskBmp.asImageBitmap()
                    cache.put(key, img)
                    return@withContext img
                }
            }
            val bmp = fetchAndDecode(fullUrl, null, sendAuth = false)
                ?: if (!syncToken.isNullOrBlank()) fetchAndDecode(fullUrl, syncToken, sendAuth = true) else null
            if (bmp != null) {
                failedAtMs.remove(key)
                runCatching {
                    diskFile.parentFile?.mkdirs()
                    diskFile.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
                }
                val img = bmp.asImageBitmap()
                cache.put(key, img)
                img
            } else {
                failedAtMs[key] = System.currentTimeMillis()
                null
            }
        }
    }
}

@Composable
fun rememberAssetSvgBitmap(assetPath: String?, targetWidthPx: Int = 192): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(assetPath, targetWidthPx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(assetPath, targetWidthPx) {
        bitmap = if (!assetPath.isNullOrBlank()) SubIconLoader.loadAssetSvg(context, assetPath, targetWidthPx) else null
    }
    return bitmap
}

@Composable
fun rememberServerAssetBitmap(pathOrUrl: String?, serverUrl: String?): ImageBitmap? {
    val context = LocalContext.current
    val syncToken = LocalSyncToken.current
    var bitmap by remember(pathOrUrl, serverUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(pathOrUrl, serverUrl, syncToken) {
        bitmap = if (!pathOrUrl.isNullOrBlank()) {
            SubIconLoader.loadServerAsset(context, pathOrUrl, serverUrl, syncToken)
        } else {
            null
        }
    }
    return bitmap
}

@Composable
fun rememberSubIconBitmap(sub: SubscriptionDto, serverUrl: String?): ImageBitmap? {
    val context = LocalContext.current
    val syncToken = LocalSyncToken.current
    val key = remember(sub.id, sub.icon, sub.url, sub.manageUrl, sub.category, serverUrl) {
        SubIconLoader.cacheKeyFor(sub, serverUrl)
    }
    var bitmap by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(key, syncToken) {
        bitmap = if (key != null) {
            SubIconLoader.loadForSub(context, sub, serverUrl, syncToken)
        } else {
            null
        }
    }
    return bitmap
}
