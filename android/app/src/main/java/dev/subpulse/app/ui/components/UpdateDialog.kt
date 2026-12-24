package dev.subpulse.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.subpulse.app.BuildConfig
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import dev.subpulse.app.update.AppUpdateInfo
import dev.subpulse.app.update.AppUpdater
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun UpdateDialog(
    update: AppUpdateInfo,
    onDismiss: () -> Unit,
    onSkipVersion: () -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var needPermission by remember { mutableStateOf(false) }

    val startInstall: (File) -> Unit = { file ->
        if (AppUpdater.canInstallPackages(context)) {
            needPermission = false
            runCatching { AppUpdater.installApk(context, file) }
                .onFailure { errorMsg = "调起系统安装器失败：${it.localizedMessage}" }
        } else {
            needPermission = true
            AppUpdater.openInstallPermissionSettings(context)
        }
    }

    Dialog(onDismissRequest = { if (!downloading) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = sp.card,
            border = BorderStroke(0.8.dp, sp.border),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SubPulseLogoMark(size = 38.dp)
                    Column {
                        Text("发现新版本 v${update.version}", style = MaterialTheme.typography.titleLarge, color = sp.label)
                        val sizeMb = if (update.apkSizeBytes > 0) {
                            String.format(java.util.Locale.US, " · %.1f MB", update.apkSizeBytes / 1048576.0)
                        } else ""
                        Text("当前 v${BuildConfig.VERSION_NAME}$sizeMb", style = MaterialTheme.typography.bodySmall, color = sp.label2)
                    }
                }

                if (update.notes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = sp.card2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
                    ) {
                        Text(
                            text = update.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = sp.label2,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                        )
                    }
                }

                if (downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            color = sp.accentSolid,
                            trackColor = sp.card2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                        )
                        Text(progressLabel.ifBlank { "正在下载安装包…" }, style = MaterialTheme.typography.labelSmall, color = sp.label2)
                    }
                }

                if (needPermission) {
                    Text(
                        "请在系统设置中允许 SubPulse「安装未知应用」，返回后点击下方按钮即可完成安装。",
                        style = MaterialTheme.typography.bodySmall,
                        color = sp.orange,
                    )
                }

                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = sp.loss)
                }

                if (downloadedApk != null) {
                    PrimaryPillButton(
                        text = "立即安装 v${update.version}",
                        onClick = { startInstall(downloadedApk!!) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (update.apkUrl != null) {
                    PrimaryPillButton(
                        text = if (downloading) "下载中…" else "应用内下载并更新",
                        leadingIcon = Icons.Rounded.Download,
                        enabled = !downloading,
                        onClick = {
                            downloading = true
                            errorMsg = null
                            progress = 0f
                            scope.launch {
                                val res = AppUpdater.downloadApk(context, update.apkUrl) { done, total ->
                                    if (total > 0) {
                                        progress = done.toFloat() / total.toFloat()
                                        progressLabel = String.format(
                                            java.util.Locale.US,
                                            "已下载 %.1f / %.1f MB (%d%%)",
                                            done / 1048576.0,
                                            total / 1048576.0,
                                            (progress * 100).toInt(),
                                        )
                                    } else {
                                        progressLabel = String.format(java.util.Locale.US, "已下载 %.1f MB", done / 1048576.0)
                                    }
                                }
                                downloading = false
                                res.onSuccess { file ->
                                    downloadedApk = file
                                    startInstall(file)
                                }.onFailure { err ->
                                    errorMsg = err.localizedMessage ?: "下载失败，可尝试浏览器下载"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(enabled = !downloading, onClick = onSkipVersion) {
                        Text("忽略此版", color = sp.label3)
                    }
                    Row {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.htmlUrl)))
                            },
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("网页")
                        }
                        Spacer(Modifier.width(6.dp))
                        TextButton(enabled = !downloading, onClick = onDismiss) {
                            Text("稍后", color = sp.label2)
                        }
                    }
                }
            }
        }
    }
}
