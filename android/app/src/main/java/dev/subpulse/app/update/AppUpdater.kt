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
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url")
    val downloadUrl: String = "",
    val digest: String? = null,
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
    val apkDigest: String,
)

object AppUpdater {
    private const val RELEASES_API = "https://api.github.com/repos/judgementbutcher/SubPulse/releases?per_page=10"
    private const val LATEST_API = "https://api.github.com/repos/judgementbutcher/SubPulse/releases/latest"
    const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .build()

    private fun extractVersion(tag: String): String {
        val trimmed = tag.trim()
        val withoutPrefix = when {
            trimmed.startsWith("android-", ignoreCase = true) -> trimmed.substring(8)
            else -> trimmed
        }
        return withoutPrefix.trimStart('v', 'V')
    }

    /** Compare semantic version strings like "1.1.0" vs "1.0.0". Returns >0 if candidate is newer. */
    fun compareVersions(candidate: String, current: String): Int {
        val a = extractVersion(candidate).split("-", "+").first().split(".").map { it.toIntOrNull() ?: 0 }
        val b = extractVersion(current).split("-", "+").first().split(".").map { it.toIntOrNull() ?: 0 }
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    internal fun toUpdateInfo(rel: GitHubReleaseDto, currentVersion: String): AppUpdateInfo? {
        if (rel.draft || rel.prerelease || rel.tagName.isBlank()) return null
        val version = extractVersion(rel.tagName)
        if (version.isBlank() || compareVersions(version, currentVersion) <= 0) return null
        if (!Regex("""(?:android-)?v[0-9]+\.[0-9]+\.[0-9]+""").matches(rel.tagName)) return null
        val name = "subpulse-android-${rel.tagName}.apk"
        val url = "https://github.com/judgementbutcher/SubPulse/releases/download/${rel.tagName}/$name"
        val apk = rel.assets.firstOrNull {
            it.name == name && it.downloadUrl == url && it.size in 100_000L..134_217_728L &&
                Regex("sha256:[a-f0-9]{64}").matches(it.digest.orEmpty())
        } ?: return null
        val cleanNotes = rel.body.replace(Regex("<!--[\\s\\S]*?-->"), "").trim()
        return AppUpdateInfo(
            version = version,
            tagName = rel.tagName,
            notes = cleanNotes,
            htmlUrl = rel.htmlUrl,
            apkUrl = url,
            apkDigest = requireNotNull(apk.digest),
            apkName = apk.name,
            apkSizeBytes = apk.size,
        )
    }

    suspend fun checkLatest(currentVersion: String = BuildConfig.VERSION_NAME): Result<AppUpdateInfo?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val listReq = Request.Builder()
                    .url(RELEASES_API)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "SubPulse-Android/$currentVersion")
                    .build()
                http.newCall(listReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val list = json.decodeFromString<List<GitHubReleaseDto>>(body)
                        val match = list
                            .mapNotNull { toUpdateInfo(it, currentVersion) }
                            .maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
                        return@runCatching match
                    }
                }
                val req = Request.Builder()
                    .url(LATEST_API)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "SubPulse-Android/$currentVersion")
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("检查更新失败 (HTTP ${resp.code})")
                    val body = resp.body?.string().orEmpty()
                    val rel = json.decodeFromString<GitHubReleaseDto>(body)
                    toUpdateInfo(rel, currentVersion)
                }
            }
        }

    /** Download APK into app cache/updates/ with live progress callback (0f..1f). */
    suspend fun downloadApk(
        context: Context,
        update: AppUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000L }?.forEach { it.delete() }
            val outFile = File.createTempFile("subpulse-", ".apk", dir)
            val hash = MessageDigest.getInstance("SHA-256")
            try {
                val req = Request.Builder()
                    .url(requireNotNull(update.apkUrl))
                    .header("User-Agent", "SubPulse-Android/${BuildConfig.VERSION_NAME}")
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("下载失败 (HTTP ${resp.code})")
                    val body = resp.body ?: error("空响应体")
                    val total = update.apkSizeBytes
                    var downloaded = 0L
                    val buf = ByteArray(16 * 1024)
                    body.byteStream().use { input ->
                        FileOutputStream(outFile).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buf)
                                if (read <= 0) break
                                check(downloaded + read <= total)
                                hash.update(buf, 0, read)
                                output.write(buf, 0, read)
                                downloaded += read
                                onProgress(downloaded, total)
                            }
                            output.flush()
                        }
                    }
                }
                check(outFile.length() == update.apkSizeBytes)
                check("sha256:" + hash.digest().joinToString("") { "%02x".format(it) } == update.apkDigest)
                verifyPackage(context, outFile, update.version)
                outFile
            } catch (error: Throwable) {
                outFile.delete()
                throw error
            }
        }
    }

    // Compare the original signing identities on all supported APIs, including API 26.
    @Suppress("DEPRECATION")
    private fun verifyPackage(context: Context, file: File, version: String) {
        val pm = context.packageManager
        val flags = android.content.pm.PackageManager.GET_SIGNATURES
        val apk = checkNotNull(pm.getPackageArchiveInfo(file.absolutePath, flags))
        val installed = pm.getPackageInfo(context.packageName, flags)
        check(apk.packageName == installed.packageName && apk.versionName == version && apk.versionCode > installed.versionCode)
        val signers = checkNotNull(installed.signatures).toSet()
        check(signers.isNotEmpty() && signers == apk.signatures?.toSet())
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
