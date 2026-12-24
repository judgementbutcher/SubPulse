package dev.subpulse.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.subpulse.app.BuildConfig
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.reminder.ReminderScheduler
import dev.subpulse.app.ui.components.GroupCell
import dev.subpulse.app.ui.components.SectionGroup
import dev.subpulse.app.ui.components.SegmentedControl
import dev.subpulse.app.ui.components.StatusPill
import dev.subpulse.app.ui.components.SubPulseLogoMark
import dev.subpulse.app.ui.components.SubPulseTopBar
import dev.subpulse.app.ui.theme.LocalSubPulseColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    settings: SyncedSettingsDto,
    isPaired: Boolean,
    serverUrl: String?,
    lastSyncedAtMs: Long,
    syncStatus: String?,
    syncing: Boolean,
    pendingOutboxCount: Int,
    themeMode: String,
    showOriginalCurrency: Boolean,
    biometricEnabled: Boolean,
    widgetHideAmounts: Boolean,
    onOpenDrawer: () -> Unit,
    onScanQr: () -> Unit,
    onPairWithCode: (server: String, code: String) -> Unit,
    onManualConnect: (server: String, token: String) -> Unit,
    onSyncNow: () -> Unit,
    onDisconnect: () -> Unit,
    onChangeTheme: (String) -> Unit,
    onToggleOriginalCurrency: (Boolean) -> Unit,
    onUpdateSettings: ((SyncedSettingsDto) -> SyncedSettingsDto) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleWidgetHide: (Boolean) -> Unit,
) {
    val sp = LocalSubPulseColors.current
    val context = LocalContext.current
    var connectMode by remember { mutableStateOf("none") } // "none" | "code" | "token"
    var serverInput by remember { mutableStateOf(serverUrl.orEmpty()) }
    var codeInput by remember { mutableStateOf("") }
    var tokenInput by remember { mutableStateOf("") }

    val exactOk = ReminderScheduler.canScheduleExactAlarms(context)
    val lastSyncLabel = if (lastSyncedAtMs > 0L) {
        DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(lastSyncedAtMs))
    } else "从未"

    val currencies = listOf("CNY", "USD", "EUR", "GBP", "HKD", "JPY", "TWD", "SGD")
    val remindNodes = listOf(30, 14, 7, 3, 1, 0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(sp.bg),
    ) {
        SubPulseTopBar(
            title = "设置",
            onOpenDrawer = onOpenDrawer,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Device Connection & Sync (matching Web Settings -> 设备连接)
            item {
                SectionGroup(
                    title = "设备连接（App Sync v1）",
                    footer = "支持 Cloudflare Workers 与 Docker 自托管后端。请在 Web 端「设置 → 设备连接」扫码或复制配对码连接。",
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SubPulseLogoMark(size = 38.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("SubPulse 同步", style = MaterialTheme.typography.titleSmall, color = sp.label)
                                    StatusPill(
                                        text = if (isPaired) "已连接" else "未连接",
                                        color = if (isPaired) sp.gain else sp.orange,
                                        containerColor = if (isPaired) sp.gainSoft else sp.orangeSoft,
                                    )
                                }
                                Text(
                                    text = if (isPaired) "$serverUrl · 上次同步 $lastSyncLabel" else "离线账本模式，可随时配对同步",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sp.label2,
                                )
                            }
                        }

                        if (isPaired) {
                            if (pendingOutboxCount > 0) {
                                Text("待同步离线更改：$pendingOutboxCount 条", style = MaterialTheme.typography.labelSmall, color = sp.orange)
                            }
                            syncStatus?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = sp.accent)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onSyncNow,
                                    enabled = !syncing,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (syncing) "同步中…" else "立即同步")
                                }
                                OutlinedButton(
                                    onClick = onDisconnect,
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("断开")
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onScanQr,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("扫码配对")
                                }
                                OutlinedButton(
                                    onClick = { connectMode = if (connectMode == "code") "none" else "code" },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("配对码")
                                }
                                OutlinedButton(
                                    onClick = { connectMode = if (connectMode == "token") "none" else "token" },
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = "令牌", modifier = Modifier.size(16.dp))
                                }
                            }

                            if (connectMode == "code" || connectMode == "token") {
                                OutlinedTextField(
                                    value = serverInput,
                                    onValueChange = { serverInput = it },
                                    label = { Text("服务器地址") },
                                    placeholder = { Text("https://subpulse.example.com") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (connectMode == "code") {
                                    OutlinedTextField(
                                        value = codeInput,
                                        onValueChange = { codeInput = it },
                                        label = { Text("一次性配对码") },
                                        placeholder = { Text("XXXX-XXXX-XXXX") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Button(
                                        enabled = serverInput.startsWith("http") && codeInput.trim().length >= 6,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                                        onClick = { onPairWithCode(serverInput, codeInput) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("配对并同步")
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = tokenInput,
                                        onValueChange = { tokenInput = it },
                                        label = { Text("同步令牌 (cal_sync_...)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Button(
                                        enabled = serverInput.startsWith("http") && tokenInput.isNotBlank(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                                        onClick = { onManualConnect(serverInput, tokenInput) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("使用令牌连接")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. General & Display (aligned with Web Settings -> 通用)
            item {
                SectionGroup(title = "通用与显示") {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("外观主题", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = sp.label)
                        SegmentedControl(
                            options = listOf("system" to "跟随系统", "light" to "亮色", "dark" to "暗色"),
                            selected = themeMode,
                            onSelect = onChangeTheme,
                        )
                    }
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("本位币", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = sp.label)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            currencies.forEach { code ->
                                PillChip(
                                    label = code,
                                    selected = settings.baseCurrency.equals(code, ignoreCase = true),
                                    onClick = { onUpdateSettings { it.copy(baseCurrency = code) } },
                                )
                            }
                        }
                    }
                    GroupCell(
                        label = "列表优先显示原币",
                        subtitle = "关闭时统一折算为本位币 (${settings.baseCurrency})",
                        trailing = { Switch(checked = showOriginalCurrency, onCheckedChange = onToggleOriginalCurrency) },
                    )
                    GroupCell(
                        label = "收支正负号",
                        subtitle = "支出金额前显示负号 (−)",
                        trailing = {
                            Switch(
                                checked = settings.signedAmounts,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(signedAmounts = v) } },
                            )
                        },
                    )
                    GroupCell(
                        label = "盈亏颜色",
                        valueText = if (settings.gainColor == "red") "红盈绿亏" else "绿盈红亏",
                        onClick = {
                            onUpdateSettings { it.copy(gainColor = if (it.gainColor == "red") "green" else "red") }
                        },
                    )
                    GroupCell(
                        label = "每周起始日",
                        valueText = if (settings.weekStart == 0) "周日开始" else "周一开始",
                        showDivider = false,
                        onClick = {
                            onUpdateSettings { it.copy(weekStart = if (it.weekStart == 0) 1 else 0) }
                        },
                    )
                }
            }

            // 3. Reminders (Web synced + Android Exact Alarm)
            item {
                SectionGroup(
                    title = "提醒与本地保活",
                    footer = "多节点提醒与 Web 同步，并在本机通过系统精确闹钟触发，离线或重启手机后仍可靠送达。",
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("全局多节点提醒（天）", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = sp.label)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val currentNodes = settings.remindSchedule ?: emptyList()
                            remindNodes.forEach { d ->
                                val active = d in currentNodes
                                PillChip(
                                    label = if (d == 0) "当天" else "${d}天",
                                    selected = active,
                                    onClick = {
                                        val next = if (active) currentNodes.filterNot { it == d } else (currentNodes + d).distinct().sortedDescending()
                                        onUpdateSettings { it.copy(remindSchedule = next.ifEmpty { null }) }
                                    },
                                )
                            }
                        }
                    }
                    GroupCell(
                        label = "提醒时间",
                        valueText = "${String.format(java.util.Locale.US, "%02d", settings.notifyHour)}:00",
                        onClick = {
                            val nextHour = when (settings.notifyHour) {
                                8 -> 9
                                9 -> 10
                                10 -> 12
                                12 -> 18
                                18 -> 20
                                else -> 8
                            }
                            onUpdateSettings { it.copy(notifyHour = nextHour) }
                        },
                    )
                    GroupCell(
                        label = "精确闹钟权限",
                        subtitle = if (exactOk) "已就绪，重启后自动恢复提醒" else "建议授权以避免省电策略延迟提醒",
                        leading = {
                            Icon(
                                if (exactOk) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = if (exactOk) sp.gain else sp.orange,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        valueText = if (exactOk) "已开启" else "去开启",
                        valueColor = if (exactOk) sp.gain else sp.accent,
                        onClick = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) }
                        } else null,
                    )
                    GroupCell(
                        label = "电池优化白名单",
                        subtitle = "防止后台清理导致定时提醒延迟",
                        valueText = "设置",
                        valueColor = sp.accent,
                        showDivider = false,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    },
                                )
                            }.onFailure {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }
                        },
                    )
                }
            }

            // 4. Privacy & Widgets
            item {
                SectionGroup(title = "隐私与桌面小组件") {
                    GroupCell(
                        label = "指纹 / 面容应用锁",
                        subtitle = "切回后台自动隐藏账本内容",
                        trailing = { Switch(checked = biometricEnabled, onCheckedChange = onToggleBiometric) },
                    )
                    GroupCell(
                        label = "金额打码（含桌面小组件）",
                        subtitle = "侧边栏与小组件右上角均可一键切换",
                        showDivider = false,
                        trailing = { Switch(checked = widgetHideAmounts, onCheckedChange = onToggleWidgetHide) },
                    )
                }
            }

            // 5. About
            item {
                SectionGroup(title = "关于") {
                    GroupCell(
                        label = "SubPulse Android",
                        subtitle = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        leading = { SubPulseLogoMark(size = 24.dp) },
                        valueText = "GitHub",
                        valueColor = sp.accent,
                        showDivider = false,
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/judgementbutcher/SubPulse/releases")),
                            )
                        },
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
fun PrivacyLockOverlay(onUnlock: () -> Unit) {
    val sp = LocalSubPulseColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = sp.bg) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SubPulseLogoMark(size = 64.dp)
                Text("SubPulse 已锁定", style = MaterialTheme.typography.headlineSmall, color = sp.label)
                Text("验证身份以查看订阅账本", style = MaterialTheme.typography.bodySmall, color = sp.label2)
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onUnlock,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = sp.accentSolid),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("生物识别解锁")
                }
            }
        }
    }
}
