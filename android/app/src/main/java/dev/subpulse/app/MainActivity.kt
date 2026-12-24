package dev.subpulse.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.sync.PairingParser
import dev.subpulse.app.data.sync.SyncResult
import dev.subpulse.app.data.sync.SyncWorker
import dev.subpulse.app.reminder.ReminderScheduler
import dev.subpulse.app.security.BiometricGuard
import dev.subpulse.app.ui.components.QrScannerDialog
import dev.subpulse.app.ui.screens.CalendarReportScreen
import dev.subpulse.app.ui.screens.OverviewScreen
import dev.subpulse.app.ui.screens.PrivacyLockOverlay
import dev.subpulse.app.ui.screens.QuickAddSheet
import dev.subpulse.app.ui.screens.SettingsScreen
import dev.subpulse.app.ui.screens.SubscriptionDetailSheet
import dev.subpulse.app.ui.screens.SubscriptionListScreen
import dev.subpulse.app.ui.screens.WalletScreen
import dev.subpulse.app.ui.theme.SubPulseTheme
import dev.subpulse.app.widget.WidgetUpdater
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var pendingDeepLink by mutableStateOf<String?>(null)
    private var locked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SubPulseApp
        locked = app.secureStore.biometricLockEnabled
        pendingDeepLink = intent?.dataString

        setContent {
            SubPulseTheme {
                val scope = rememberCoroutineScope()
                val subs by app.repository.subscriptionsFlow.collectAsState(initial = emptyList())
                val methods by app.repository.methodsFlow.collectAsState(initial = emptyList())
                val settings by app.repository.settingsFlow.collectAsState(initial = dev.subpulse.app.data.model.SyncedSettingsDto())
                val fx by app.repository.fxFlow.collectAsState(initial = dev.subpulse.app.data.model.FxTableDto())
                val outbox by app.repository.outboxFlow.collectAsState(initial = emptyList())

                var tab by remember { mutableIntStateOf(0) }
                var showAdd by remember { mutableStateOf(false) }
                var showQr by remember { mutableStateOf(false) }
                var detailSub by remember { mutableStateOf<SubscriptionDto?>(null) }
                var hideAmounts by remember { mutableStateOf(app.secureStore.widgetHideAmounts) }
                var biometricEnabled by remember { mutableStateOf(app.secureStore.biometricLockEnabled) }
                var isPaired by remember { mutableStateOf(app.secureStore.isPaired) }
                var serverUrl by remember { mutableStateOf(app.secureStore.serverUrl) }
                var lastSyncedAtMs by remember { mutableStateOf(app.secureStore.lastSyncedAtMs) }
                var syncing by remember { mutableStateOf(false) }
                var syncStatus by remember { mutableStateOf<String?>(null) }
                val snackbar = remember { SnackbarHostState() }

                val runSync: () -> Unit = {
                    if (!syncing && app.secureStore.isPaired) {
                        syncing = true
                        scope.launch {
                            when (val r = app.repository.syncNow()) {
                                is SyncResult.Success -> {
                                    lastSyncedAtMs = app.secureStore.lastSyncedAtMs
                                    syncStatus = "已同步（更新 ${r.updatedCount} 项" + (if (r.rejectedCount > 0) "，冲突 ${r.rejectedCount} 项" else "") + "）"
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                }
                                is SyncResult.Error -> {
                                    syncStatus = r.message
                                    snackbar.showSnackbar(r.message)
                                }
                            }
                            syncing = false
                        }
                    }
                }

                val handlePairingUri: (String) -> Unit = { raw ->
                    val payload = PairingParser.parse(raw)
                    if (payload == null) {
                        scope.launch { snackbar.showSnackbar("无效的配对二维码或链接") }
                    } else {
                        scope.launch {
                            val res = app.repository.pair(payload.serverUrl, payload.code)
                            if (res.isSuccess) {
                                isPaired = true
                                serverUrl = app.secureStore.serverUrl
                                SyncWorker.schedulePeriodic(this@MainActivity)
                                snackbar.showSnackbar("配对成功，正在同步账本…")
                                runSync()
                            } else {
                                snackbar.showSnackbar(res.exceptionOrNull()?.message ?: "配对失败")
                            }
                        }
                    }
                }

                // Handle subpulse://connect?... deep link from Web browser
                LaunchedEffect(pendingDeepLink) {
                    pendingDeepLink?.let { uri ->
                        pendingDeepLink = null
                        handlePairingUri(uri)
                    }
                }

                // Trigger biometric prompt when returning locked
                LaunchedEffect(locked) {
                    if (locked && BiometricGuard.canAuthenticate(this@MainActivity)) {
                        BiometricGuard.prompt(
                            activity = this@MainActivity,
                            onSuccess = { locked = false },
                            onError = { /* Keep locked until user taps unlock */ },
                        )
                    }
                }

                if (locked) {
                    PrivacyLockOverlay(
                        onUnlock = {
                            if (BiometricGuard.canAuthenticate(this@MainActivity)) {
                                BiometricGuard.prompt(
                                    activity = this@MainActivity,
                                    onSuccess = { locked = false },
                                    onError = { /* remain locked */ },
                                )
                            } else {
                                locked = false
                            }
                        },
                    )
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbar) },
                        floatingActionButton = {
                            if (tab == 0 || tab == 1) {
                                FloatingActionButton(onClick = { showAdd = true }) {
                                    Icon(Icons.Rounded.Add, contentDescription = "快速记一笔")
                                }
                            }
                        },
                        bottomBar = {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = tab == 0,
                                    onClick = { tab = 0 },
                                    icon = { Icon(Icons.Rounded.Dashboard, contentDescription = null) },
                                    label = { Text("概览") },
                                )
                                NavigationBarItem(
                                    selected = tab == 1,
                                    onClick = { tab = 1 },
                                    icon = { Icon(Icons.Rounded.FormatListBulleted, contentDescription = null) },
                                    label = { Text("订阅") },
                                )
                                NavigationBarItem(
                                    selected = tab == 2,
                                    onClick = { tab = 2 },
                                    icon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
                                    label = { Text("日历") },
                                )
                                NavigationBarItem(
                                    selected = tab == 3,
                                    onClick = { tab = 3 },
                                    icon = { Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null) },
                                    label = { Text("钱包") },
                                )
                                NavigationBarItem(
                                    selected = tab == 4,
                                    onClick = { tab = 4 },
                                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                    label = { Text("设置") },
                                )
                            }
                        },
                    ) { innerPadding ->
                        Box(modifier = Modifier.padding(innerPadding)) {
                            when (tab) {
                                0 -> OverviewScreen(
                                    subs = subs,
                                    settings = settings,
                                    fx = fx,
                                    hideAmounts = hideAmounts,
                                    syncing = syncing,
                                    pendingOutboxCount = outbox.count { it.status == "pending" },
                                    onToggleMask = {
                                        hideAmounts = !hideAmounts
                                        app.secureStore.widgetHideAmounts = hideAmounts
                                        scope.launch { WidgetUpdater.refreshAll(this@MainActivity) }
                                    },
                                    onSync = runSync,
                                    onOpenDetail = { detailSub = it },
                                )
                                1 -> SubscriptionListScreen(
                                    subs = subs,
                                    hideAmounts = hideAmounts,
                                    onOpenDetail = { detailSub = it },
                                )
                                2 -> CalendarReportScreen(
                                    subs = subs,
                                    settings = settings,
                                    fx = fx,
                                    hideAmounts = hideAmounts,
                                    onOpenDetail = { detailSub = it },
                                )
                                3 -> WalletScreen(methods = methods, hideAmounts = hideAmounts)
                                4 -> SettingsScreen(
                                    isPaired = isPaired,
                                    serverUrl = serverUrl,
                                    lastSyncedAtMs = lastSyncedAtMs,
                                    syncStatus = syncStatus,
                                    syncing = syncing,
                                    biometricEnabled = biometricEnabled,
                                    widgetHideAmounts = hideAmounts,
                                    onScanQr = { showQr = true },
                                    onManualConnect = { url, token ->
                                        app.repository.connectWithToken(url, token)
                                        isPaired = true
                                        serverUrl = app.secureStore.serverUrl
                                        SyncWorker.schedulePeriodic(this@MainActivity)
                                        runSync()
                                    },
                                    onSyncNow = runSync,
                                    onDisconnect = {
                                        scope.launch {
                                            app.repository.disconnect()
                                            isPaired = false
                                            serverUrl = null
                                            lastSyncedAtMs = 0L
                                            syncStatus = null
                                        }
                                    },
                                    onToggleBiometric = { enabled ->
                                        biometricEnabled = enabled
                                        app.secureStore.biometricLockEnabled = enabled
                                    },
                                    onToggleWidgetHide = { enabled ->
                                        hideAmounts = enabled
                                        app.secureStore.widgetHideAmounts = enabled
                                        scope.launch { WidgetUpdater.refreshAll(this@MainActivity) }
                                    },
                                )
                            }
                        }
                    }

                    if (showAdd) {
                        QuickAddSheet(
                            defaultCurrency = settings.baseCurrency,
                            onDismiss = { showAdd = false },
                            onSave = { newSub ->
                                showAdd = false
                                scope.launch {
                                    app.repository.addSubscriptionOffline(newSub)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    SyncWorker.enqueueImmediate(this@MainActivity)
                                    snackbar.showSnackbar("已保存（将自动同步）")
                                }
                            },
                        )
                    }

                    detailSub?.let { current ->
                        SubscriptionDetailSheet(
                            sub = current,
                            hideAmounts = hideAmounts,
                            onDismiss = { detailSub = null },
                            onMarkRenewed = {
                                detailSub = null
                                scope.launch {
                                    app.repository.markRenewedOffline(current.id)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    SyncWorker.enqueueImmediate(this@MainActivity)
                                    snackbar.showSnackbar("已确认续费并更新到期日")
                                }
                            },
                            onTogglePlanToDrop = { nextVal ->
                                detailSub = current.copy(planToDrop = if (nextVal) true else null)
                                scope.launch {
                                    app.repository.togglePlanToDropOffline(current.id, nextVal)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    SyncWorker.enqueueImmediate(this@MainActivity)
                                }
                            },
                            onDelete = {
                                detailSub = null
                                scope.launch {
                                    app.repository.deleteSubscriptionOffline(current.id)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    SyncWorker.enqueueImmediate(this@MainActivity)
                                    snackbar.showSnackbar("已删除")
                                }
                            },
                        )
                    }

                    if (showQr) {
                        QrScannerDialog(
                            onResult = { raw ->
                                showQr = false
                                handlePairingUri(raw)
                            },
                            onDismiss = { showQr = false },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { pendingDeepLink = it }
    }

    override fun onStop() {
        super.onStop()
        val app = application as SubPulseApp
        if (app.secureStore.biometricLockEnabled) {
            locked = true
        }
    }
}
