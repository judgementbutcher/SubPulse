package dev.subpulse.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.data.sync.PairingParser
import dev.subpulse.app.data.sync.SyncResult
import dev.subpulse.app.data.sync.SyncWorker
import dev.subpulse.app.reminder.ReminderScheduler
import dev.subpulse.app.security.BiometricGuard
import dev.subpulse.app.ui.components.NavRoute
import dev.subpulse.app.ui.components.QrScannerDialog
import dev.subpulse.app.ui.components.SearchPaletteDialog
import dev.subpulse.app.ui.components.SubPulseSidebarContent
import dev.subpulse.app.ui.screens.CalendarScreen
import dev.subpulse.app.ui.screens.FamilyScreen
import dev.subpulse.app.ui.screens.OverviewScreen
import dev.subpulse.app.ui.screens.PrivacyLockOverlay
import dev.subpulse.app.ui.screens.ReportScreen
import dev.subpulse.app.ui.screens.SettingsScreen
import dev.subpulse.app.ui.screens.SubscriptionDetailSheet
import dev.subpulse.app.ui.screens.SubscriptionEditorSheet
import dev.subpulse.app.ui.screens.SubscriptionsScreen
import dev.subpulse.app.ui.screens.WalletScreen
import dev.subpulse.app.ui.theme.SubPulseTheme
import dev.subpulse.app.widget.WidgetUpdater
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var pendingDeepLink by mutableStateOf<String?>(null)
    private var pendingSubId by mutableStateOf<String?>(null)
    private var locked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SubPulseApp
        locked = app.secureStore.biometricLockEnabled
        pendingDeepLink = intent?.dataString
        pendingSubId = intent?.getStringExtra(ReminderScheduler.EXTRA_SUB_ID)

        setContent {
            val scope = rememberCoroutineScope()
            val subs by app.repository.subscriptionsFlow.collectAsState(initial = emptyList())
            val methods by app.repository.methodsFlow.collectAsState(initial = emptyList())
            val settings by app.repository.settingsFlow.collectAsState(initial = SyncedSettingsDto())
            val fx by app.repository.fxFlow.collectAsState(initial = FxTableDto())
            val outbox by app.repository.outboxFlow.collectAsState(initial = emptyList())

            var themeMode by remember { mutableStateOf(app.secureStore.themeMode) }
            var showOriginalCurrency by remember { mutableStateOf(app.secureStore.showOriginalCurrency) }
            var hideAmounts by remember { mutableStateOf(app.secureStore.widgetHideAmounts) }
            var biometricEnabled by remember { mutableStateOf(app.secureStore.biometricLockEnabled) }
            var isPaired by remember { mutableStateOf(app.secureStore.isPaired) }
            var serverUrl by remember { mutableStateOf(app.secureStore.serverUrl) }
            var lastSyncedAtMs by remember { mutableStateOf(app.secureStore.lastSyncedAtMs) }
            var syncing by remember { mutableStateOf(false) }
            var syncStatus by remember { mutableStateOf<String?>(null) }

            var currentRoute by remember { mutableStateOf(NavRoute.OVERVIEW) }
            var showEditor by remember { mutableStateOf(false) }
            var editingSub by remember { mutableStateOf<SubscriptionDto?>(null) }
            var detailSubId by remember { mutableStateOf<String?>(null) }
            var showSearch by remember { mutableStateOf(false) }
            var showQr by remember { mutableStateOf(false) }

            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val snackbar = remember { SnackbarHostState() }
            val pendingCount = outbox.count { it.status == "pending" }
            val detailSub = detailSubId?.let { id -> subs.find { it.id == id } }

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

            val pairWithServerCode: (String, String) -> Unit = { server, code ->
                scope.launch {
                    val res = app.repository.pair(server, code)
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

            val handlePairingUri: (String) -> Unit = { raw ->
                val payload = PairingParser.parse(raw)
                if (payload == null) {
                    scope.launch { snackbar.showSnackbar("无效的配对二维码或链接") }
                } else {
                    pairWithServerCode(payload.serverUrl, payload.code)
                }
            }

            // Auto-sync once on launch if already paired
            LaunchedEffect(isPaired) {
                if (isPaired) runSync()
            }

            // Handle subpulse://connect?... deep link from Web browser
            LaunchedEffect(pendingDeepLink) {
                pendingDeepLink?.let { uri ->
                    pendingDeepLink = null
                    handlePairingUri(uri)
                }
            }

            // Handle tap on reminder notification -> open subscription detail
            LaunchedEffect(pendingSubId, subs) {
                val target = pendingSubId
                if (target != null && subs.any { it.id == target }) {
                    pendingSubId = null
                    detailSubId = target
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

            SubPulseTheme(
                themeMode = themeMode,
                redGain = settings.gainColor == "red",
            ) {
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
                    BackHandler(enabled = drawerState.isOpen || currentRoute != NavRoute.OVERVIEW) {
                        when {
                            drawerState.isOpen -> scope.launch { drawerState.close() }
                            currentRoute != NavRoute.OVERVIEW -> currentRoute = NavRoute.OVERVIEW
                        }
                    }

                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        drawerContent = {
                            SubPulseSidebarContent(
                                currentRoute = currentRoute,
                                subs = subs,
                                settings = settings,
                                isPaired = isPaired,
                                pendingOutboxCount = pendingCount,
                                themeMode = themeMode,
                                showOriginalCurrency = showOriginalCurrency,
                                hideAmounts = hideAmounts,
                                onSelectRoute = { currentRoute = it },
                                onAddSubscription = {
                                    editingSub = null
                                    showEditor = true
                                },
                                onOpenSearch = { showSearch = true },
                                onOpenDetail = { detailSubId = it.id },
                                onToggleCurrencyMode = {
                                    showOriginalCurrency = !showOriginalCurrency
                                    app.secureStore.showOriginalCurrency = showOriginalCurrency
                                },
                                onCycleTheme = {
                                    val next = when (themeMode) {
                                        "system" -> "light"
                                        "light" -> "dark"
                                        else -> "system"
                                    }
                                    themeMode = next
                                    app.secureStore.themeMode = next
                                },
                                onToggleMask = {
                                    hideAmounts = !hideAmounts
                                    app.secureStore.widgetHideAmounts = hideAmounts
                                    scope.launch { WidgetUpdater.refreshAll(this@MainActivity) }
                                },
                                onCloseDrawer = { scope.launch { drawerState.close() } },
                            )
                        },
                    ) {
                        val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
                        val openNewSub: () -> Unit = {
                            editingSub = null
                            showEditor = true
                        }

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbar) },
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = innerPadding.calculateBottomPadding()),
                            ) {
                                when (currentRoute) {
                                    NavRoute.OVERVIEW -> OverviewScreen(
                                        subs = subs,
                                        methods = methods,
                                        settings = settings,
                                        fx = fx,
                                        hideAmounts = hideAmounts,
                                        showOriginalCurrency = showOriginalCurrency,
                                        syncing = syncing,
                                        isPaired = isPaired,
                                        pendingOutboxCount = pendingCount,
                                        onOpenDrawer = openDrawer,
                                        onOpenSearch = { showSearch = true },
                                        onAddSubscription = openNewSub,
                                        onSync = runSync,
                                        onOpenDetail = { detailSubId = it.id },
                                        onOpenWallet = { currentRoute = NavRoute.WALLET },
                                        onOpenSettings = { currentRoute = NavRoute.SETTINGS },
                                    )
                                    NavRoute.LIST -> SubscriptionsScreen(
                                        subs = subs,
                                        methods = methods,
                                        settings = settings,
                                        fx = fx,
                                        hideAmounts = hideAmounts,
                                        showOriginalCurrency = showOriginalCurrency,
                                        onOpenDrawer = openDrawer,
                                        onAddSubscription = openNewSub,
                                        onOpenDetail = { detailSubId = it.id },
                                    )
                                    NavRoute.CALENDAR -> CalendarScreen(
                                        subs = subs,
                                        settings = settings,
                                        fx = fx,
                                        hideAmounts = hideAmounts,
                                        onOpenDrawer = openDrawer,
                                        onOpenDetail = { detailSubId = it.id },
                                    )
                                    NavRoute.REPORT -> ReportScreen(
                                        subs = subs,
                                        methods = methods,
                                        settings = settings,
                                        fx = fx,
                                        hideAmounts = hideAmounts,
                                        onOpenDrawer = openDrawer,
                                        onOpenDetail = { detailSubId = it.id },
                                    )
                                    NavRoute.WALLET -> WalletScreen(
                                        methods = methods,
                                        subs = subs,
                                        settings = settings,
                                        fx = fx,
                                        hideAmounts = hideAmounts,
                                        onOpenDrawer = openDrawer,
                                        onOpenSubDetail = { detailSubId = it.id },
                                        onSaveMethod = { prev, updated ->
                                            scope.launch {
                                                app.repository.saveMethodOffline(prev, updated)
                                                SyncWorker.enqueueImmediate(this@MainActivity)
                                                snackbar.showSnackbar("支付方式已保存")
                                            }
                                        },
                                        onDeleteMethod = { id ->
                                            scope.launch {
                                                app.repository.deleteMethodOffline(id)
                                                SyncWorker.enqueueImmediate(this@MainActivity)
                                                snackbar.showSnackbar("已删除支付方式")
                                            }
                                        },
                                    )
                                    NavRoute.FAMILY -> FamilyScreen(
                                        subs = subs,
                                        settings = settings,
                                        fx = fx,
                                        hideAmounts = hideAmounts,
                                        onOpenDrawer = openDrawer,
                                        onOpenDetail = { detailSubId = it.id },
                                    )
                                    NavRoute.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        isPaired = isPaired,
                                        serverUrl = serverUrl,
                                        lastSyncedAtMs = lastSyncedAtMs,
                                        syncStatus = syncStatus,
                                        syncing = syncing,
                                        pendingOutboxCount = pendingCount,
                                        themeMode = themeMode,
                                        showOriginalCurrency = showOriginalCurrency,
                                        biometricEnabled = biometricEnabled,
                                        widgetHideAmounts = hideAmounts,
                                        onOpenDrawer = openDrawer,
                                        onScanQr = { showQr = true },
                                        onPairWithCode = pairWithServerCode,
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
                                                snackbar.showSnackbar("已断开服务器同步")
                                            }
                                        },
                                        onChangeTheme = { next ->
                                            themeMode = next
                                            app.secureStore.themeMode = next
                                        },
                                        onToggleOriginalCurrency = { v ->
                                            showOriginalCurrency = v
                                            app.secureStore.showOriginalCurrency = v
                                        },
                                        onUpdateSettings = { transform ->
                                            scope.launch {
                                                app.repository.updateSettingsOffline(transform)
                                                ReminderScheduler.rescheduleAll(this@MainActivity)
                                                WidgetUpdater.refreshAll(this@MainActivity)
                                                if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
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
                    }

                    if (showSearch) {
                        SearchPaletteDialog(
                            subs = subs,
                            methods = methods,
                            hideAmounts = hideAmounts,
                            onDismiss = { showSearch = false },
                            onOpenSub = { detailSubId = it.id },
                            onNavigate = { currentRoute = it },
                            onAddSubscription = {
                                editingSub = null
                                showEditor = true
                            },
                        )
                    }

                    if (showEditor) {
                        SubscriptionEditorSheet(
                            initial = editingSub,
                            methods = methods,
                            defaultCurrency = settings.baseCurrency,
                            defaultMethodId = settings.defaultMethodId,
                            onDismiss = {
                                showEditor = false
                                editingSub = null
                            },
                            onSave = { prev, updated ->
                                showEditor = false
                                editingSub = null
                                scope.launch {
                                    if (prev == null) app.repository.addSubscriptionOffline(updated)
                                    else app.repository.updateSubscriptionOffline(prev, updated)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                    snackbar.showSnackbar(if (prev == null) "已保存（支持离线同步）" else "已更新订阅")
                                }
                            },
                        )
                    }

                    detailSub?.let { current ->
                        SubscriptionDetailSheet(
                            sub = current,
                            methods = methods,
                            settings = settings,
                            fx = fx,
                            hideAmounts = hideAmounts,
                            onDismiss = { detailSubId = null },
                            onEdit = {
                                detailSubId = null
                                editingSub = current
                                showEditor = true
                            },
                            onMarkRenewed = {
                                detailSubId = null
                                scope.launch {
                                    app.repository.markRenewedOffline(current.id)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                    snackbar.showSnackbar("已确认续费并更新到期日")
                                }
                            },
                            onSetStatus = { action ->
                                scope.launch {
                                    app.repository.setSubscriptionStatusOffline(current.id, action)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                    snackbar.showSnackbar("状态已更新")
                                }
                            },
                            onTogglePlanToDrop = { nextVal ->
                                scope.launch {
                                    app.repository.togglePlanToDropOffline(current.id, nextVal)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                }
                            },
                            onDelete = {
                                detailSubId = null
                                scope.launch {
                                    app.repository.deleteSubscriptionOffline(current.id)
                                    ReminderScheduler.rescheduleAll(this@MainActivity)
                                    WidgetUpdater.refreshAll(this@MainActivity)
                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                    snackbar.showSnackbar("已删除订阅")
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
        intent.getStringExtra(ReminderScheduler.EXTRA_SUB_ID)?.let { pendingSubId = it }
    }

    override fun onStop() {
        super.onStop()
        val app = application as SubPulseApp
        if (app.secureStore.biometricLockEnabled) {
            locked = true
        }
    }
}
