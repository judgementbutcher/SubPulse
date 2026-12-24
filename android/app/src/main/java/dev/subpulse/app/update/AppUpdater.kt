package dev.subpulse.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dev.subpulse.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url")
    val downloadUrl: String = "",
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GitHubAssetDto> = emptyList(),
)

data class AppUpdateInfo(
    val version: String,
    val tagName: String,
    val notes: String,
    val htmlUrl: String,
    val apkUrl: String?,
    val apkName: String?,
    val apkSizeBytes: Long,
)

object AppUpdater {
    private const val LATEST_API = "https://api.github.com/repos/judgementbutcher/SubPulse/releases/latest"
    const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** Compare semantic version strings like "1.1.0" vs "1.0.0". Returns >0 if candidate is newer. */
    fun compareVersions(candidate: String, current: String): Int {
        val a = candidate.trimStart('v', 'V').split("-", "+").first().split(".").map { it.toIntOrNull() ?: 0 }
        val b = current.trimStart('v', 'V').split("-", "+").first().split(".").map { it.toIntOrNull() ?: 0 }
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    suspend fun checkLatest(currentVersion: String = BuildConfig.VERSION_NAME): Result<AppUpdateInfo?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(LATEST_API)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "SubPulse-Android/$currentVersion")
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("检查更新失败 (HTTP ${resp.code})")
                    val body = resp.body?.string().orEmpty()
                    val rel = json.decodeFromString<GitHubReleaseDto>(body)
                    if (rel.draft || rel.prerelease || rel.tagName.isBlank()) return@runCatching null
                    val version = rel.tagName.trimStart('v', 'V')
                    if (compareVersions(version, currentVersion) <= 0) return@runCatching null
                    val apk = rel.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && !it.name.contains("unsigned", ignoreCase = true) }
                        ?: rel.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    AppUpdateInfo(
                        version = version,
                        tagName = rel.tagName,
                        notes = rel.body.trim(),
                        htmlUrl = rel.htmlUrl,
                        apkUrl = apk?.downloadUrl?.takeIf { it.startsWith("http") },
                        apkName = apk?.name,
                        apkSizeBytes = apk?.size ?: 0L,
                    )
                }
            }
        }

    /** Download APK into app cache/updates/ with live progress callback (0f..1f). */
    suspend fun downloadApk(
        context: Context,
        url: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { runCatching { it.delete() } }
            val outFile = File(dir, "subpulse-update.apk")

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SubPulse-Android/${BuildConfig.VERSION_NAME}")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("下载失败 (HTTP ${resp.code})")
                val body = resp.body ?: error("空响应体")
                val total = body.contentLength()
                var downloaded = 0L
                val buf = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                        output.flush()
                    }
                }
            }
            if (!outFile.exists() || outFile.length() < 100_000L) {
                error("安装包不完整，请重试")
            }
            outFile
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun installApk(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
