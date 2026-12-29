package dev.subpulse.app

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import dev.subpulse.app.data.sync.PairingPayload
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.data.sync.PairingParser
import dev.subpulse.app.data.sync.SyncResult
import dev.subpulse.app.data.sync.SyncWorker
import dev.subpulse.app.reminder.ReminderScheduler
import dev.subpulse.app.domain.BillingEngine
import dev.subpulse.app.security.AppLockState
import dev.subpulse.app.security.BiometricGuard
import dev.subpulse.app.ui.components.LocalServerUrl
import dev.subpulse.app.ui.components.LocalSyncToken
import dev.subpulse.app.ui.components.NavRoute
import dev.subpulse.app.ui.components.QrScannerOverlay
import dev.subpulse.app.ui.components.SearchPaletteDialog
import dev.subpulse.app.ui.components.SubPulseSidebarContent
import dev.subpulse.app.ui.components.UpdateDialog
import dev.subpulse.app.ui.components.decodeQrFromUri
import dev.subpulse.app.ui.screens.AssistantScreen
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
import dev.subpulse.app.update.AppUpdateInfo
import dev.subpulse.app.update.AppUpdater
import dev.subpulse.app.widget.WidgetUpdater
import dev.subpulse.app.widget.BoardLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

class MainActivity : FragmentActivity() {
    private var pendingDeepLink by mutableStateOf<String?>(null)
    private var pendingSubId by mutableStateOf<String?>(null)
    private var pendingBoard by mutableStateOf<BoardLink?>(null)
    private var appLock by mutableStateOf(AppLockState())
    private var activityResumed = false
    private var externalUiInFlight = false
    private val unlockHandler = Handler(Looper.getMainLooper())
    private val automaticUnlock = Runnable { requestUnlock(automatic = true) }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) scheduleAutomaticUnlock()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SubPulseApp
        appLock = AppLockState(locked = app.secureStore.biometricLockEnabled)
        if (savedInstanceState == null) pendingDeepLink = intent?.dataString
        pendingSubId = intent?.getStringExtra(ReminderScheduler.EXTRA_SUB_ID)
        if (savedInstanceState == null) pendingBoard = BoardLink.from(intent)

        setContent {
            val scope = rememberCoroutineScope()
            val subs by app.repository.subscriptionsFlow.collectAsState(initial = emptyList())
            val methods by app.repository.methodsFlow.collectAsState(initial = emptyList())
            val settings by app.repository.settingsFlow.collectAsState(initial = SyncedSettingsDto())
            val fx by app.repository.fxFlow.collectAsState(initial = FxTableDto())
            val fxHistory by app.repository.fxHistoryFlow.collectAsState(initial = emptyMap())
            val outbox by app.repository.outboxFlow.collectAsState(initial = emptyList())

            var themeMode by remember { mutableStateOf(app.secureStore.themeMode) }
            var showOriginalCurrency by remember { mutableStateOf(app.secureStore.showOriginalCurrency) }
            var subsGridMode by remember { mutableStateOf(app.secureStore.subsGridMode) }
            var subsSortKey by remember { mutableStateOf(app.secureStore.subsSortKey) }
            var subsSortAsc by remember { mutableStateOf(app.secureStore.subsSortAscending) }
            val hideAmounts by app.secureStore.amountMaskFlow.collectAsState()
            var biometricEnabled by remember { mutableStateOf(app.secureStore.biometricLockEnabled) }
            var startPage by remember { mutableStateOf(app.secureStore.startPage) }
            var hiddenNavIds by remember { mutableStateOf(app.secureStore.hiddenNavIds) }
            var navOrderIds by remember { mutableStateOf(app.secureStore.navOrderIds) }
            var assistantConfigured by remember { mutableStateOf(app.secureStore.assistantConfigured) }

            var isPaired by remember { mutableStateOf(app.secureStore.isPaired) }
            var serverUrl by remember { mutableStateOf(app.secureStore.serverUrl) }
            var syncToken by remember { mutableStateOf(app.secureStore.syncToken) }
            var lastSyncedAtMs by remember { mutableStateOf(app.secureStore.lastSyncedAtMs) }
            var syncing by remember { mutableStateOf(false) }
            var syncStatus by remember { mutableStateOf<String?>(null) }

            var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
            var showUpdateDialog by remember { mutableStateOf(false) }
            var checkingUpdate by remember { mutableStateOf(false) }
            var updateCheckedUpToDate by remember { mutableStateOf(false) }

            val initialNavRoute = remember {
                runCatching { NavRoute.valueOf(app.secureStore.startPage) }.getOrDefault(NavRoute.OVERVIEW)
            }
            var currentRoute by remember { mutableStateOf(initialNavRoute) }
            var boardTarget by remember { mutableStateOf<BoardLink?>(null) }
            var calendarTargetMonth by remember { mutableStateOf<YearMonth?>(null) }
            var assistantPromptHandoff by remember { mutableStateOf<String?>(null) }
            var showEditor by remember { mutableStateOf(false) }
            var editingSub by remember { mutableStateOf<SubscriptionDto?>(null) }
            var editorIsNewDraft by remember { mutableStateOf(false) }
            var detailSubId by remember { mutableStateOf<String?>(null) }
            var showSearch by remember { mutableStateOf(false) }
            var showQr by remember { mutableStateOf(false) }
            var hasCameraPerm by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
                )
            }

            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val snackbar = remember { SnackbarHostState() }
            val exportOutbox = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
                scope.launch {
                    if (uri == null) {
                        snackbar.showSnackbar("已取消导出。")
                        return@launch
                    }
                    val result = runCatching {
                        val text = app.repository.exportOfflineChangesJson()
                        withContext(Dispatchers.IO) {
                            val output = contentResolver.openOutputStream(uri) ?: error("无法创建导出文件")
                            output.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
                        }
                    }
                    snackbar.showSnackbar(if (result.isSuccess) "待处理修改已导出。文件包含账本修改内容，请妥善保管。" else "导出失败，请检查目标位置是否可写。")
                }
            }
            val pendingCount = outbox.count { it.status == "pending" }
            val missingCurrencies = remember(subs, fx, settings.baseCurrency) { BillingEngine.missingCurrencies(subs, settings.baseCurrency, fx) }
            val detailSub = detailSubId?.let { id -> subs.find { it.id == id } }

            val runSync: () -> Unit = {
                if (!syncing && app.secureStore.isPaired) {
                    syncing = true
                    scope.launch {
                        when (val r = app.repository.syncNow()) {
                            is SyncResult.Success -> {
                                lastSyncedAtMs = app.secureStore.lastSyncedAtMs
                                assistantConfigured = app.secureStore.assistantConfigured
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

            val runForceSyncFx: () -> Unit = {
                if (!syncing && app.secureStore.isPaired) {
                    syncing = true
                    scope.launch {
                        val message = try {
                            when (val r = app.repository.refreshFx()) {
                                is SyncResult.Success -> "已从服务器同步汇率，历史记录共 " + r.updatedCount + " 天"
                                is SyncResult.Error -> r.message
                            }
                        } finally {
                            syncing = false
                        }
                        syncStatus = message
                        snackbar.showSnackbar(message)
                    }
                }
            }

            var pairing by remember { mutableStateOf(false) }
            var pendingPair by remember { mutableStateOf<PairingPayload?>(null) }
            val pairWithServerCode: (String, String) -> Unit = { server, code ->
                scope.launch {
                    if (pairing || isPaired || appLock.locked) return@launch
                    pairing = true
                    val res = try {
                        app.repository.pair(server, code)
                    } finally {
                        pairing = false
                    }
                    if (res.isSuccess) {
                        isPaired = true
                        serverUrl = app.secureStore.serverUrl
                        syncToken = app.secureStore.syncToken
                        SyncWorker.schedulePeriodic(this@MainActivity)
                        snackbar.showSnackbar("配对成功，正在同步账本…")
                        runSync()
                    } else {
                        snackbar.showSnackbar("配对失败，请检查服务器地址、网络和配对码")
                    }
                }
            }

            val handlePairingUri: (String) -> Unit = { raw ->
                val payload = PairingParser.parse(raw)
                if (payload == null) {
                    scope.launch { snackbar.showSnackbar("无效的配对二维码或链接") }
                } else {
                    if (isPaired || pairing) {
                        scope.launch { snackbar.showSnackbar("已有绑定或正在配对，未更换服务器") }
                    } else if (pendingPair == null) {
                        pendingPair = payload
                    }
                }
            }

            // Register ActivityResultLaunchers at top level of Activity composition (never conditionally!)
            val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                externalUiInFlight = false
                hasCameraPerm = granted
                showQr = true
                scheduleAutomaticUnlock()
            }
            val qrGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
                externalUiInFlight = false
                scheduleAutomaticUnlock()
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch {
                    val decoded = withContext(Dispatchers.IO) { decodeQrFromUri(this@MainActivity, uri) }
                    if (decoded != null) {
                        showQr = false
                        handlePairingUri(decoded)
                    } else {
                        snackbar.showSnackbar("未在所选图片中识别到配对二维码")
                    }
                }
            }

            val requestCameraPermission: () -> Unit = {
                externalUiInFlight = true
                cameraPermLauncher.launch(Manifest.permission.CAMERA)
            }

            // Dynamic status/navigation bar icon colors matching light/dark theme
            val systemDark = isSystemInDarkTheme()
            val effectiveDark = when (themeMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }
            LaunchedEffect(effectiveDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (effectiveDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (effectiveDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                )
            }

            val checkUpdates: (manual: Boolean) -> Unit = { manual ->
                if (!checkingUpdate) {
                    checkingUpdate = true
                    scope.launch {
                        val res = AppUpdater.checkLatest()
                        checkingUpdate = false
                        app.secureStore.lastUpdateCheckMs = System.currentTimeMillis()
                        res.onSuccess { info ->
                            if (info != null) {
                                availableUpdate = info
                                updateCheckedUpToDate = false
                                if (manual || app.secureStore.skippedUpdateTag != info.tagName) {
                                    showUpdateDialog = true
                                }
                            } else {
                                availableUpdate = null
                                updateCheckedUpToDate = true
                                if (manual) snackbar.showSnackbar("当前已是最新版本 v${BuildConfig.VERSION_NAME}")
                            }
                        }.onFailure { err ->
                            if (manual) snackbar.showSnackbar(err.localizedMessage ?: "检查更新失败")
                        }
                    }
                }
            }

            // Auto-check for updates on launch (throttled every 6 hours)
            LaunchedEffect(Unit) {
                val elapsed = System.currentTimeMillis() - app.secureStore.lastUpdateCheckMs
                if (elapsed >= AppUpdater.AUTO_CHECK_INTERVAL_MS) {
                    delay(1500L)
                    checkUpdates(false)
                }
            }

            // Auto-sync once on launch if already paired
            LaunchedEffect(isPaired) {
                if (isPaired) runSync()
            }

            // Handle subpulse://connect?... deep link from Web browser
            LaunchedEffect(pendingDeepLink, appLock.locked) {
                if (appLock.locked) return@LaunchedEffect
                pendingDeepLink?.let { uri ->
                    pendingDeepLink = null
                    handlePairingUri(uri)
                }
            }

            LaunchedEffect(pendingBoard, appLock.locked) {
                if (!appLock.locked && pendingBoard != null) {
                    boardTarget = pendingBoard
                    pendingBoard = null
                    currentRoute = NavRoute.OVERVIEW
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

            SubPulseTheme(
                themeMode = themeMode,
                redGain = settings.gainColor == "red",
            ) {
                CompositionLocalProvider(
                    LocalServerUrl provides serverUrl,
                    LocalSyncToken provides syncToken,
                ) {
                    if (appLock.locked) {
                        PrivacyLockOverlay(
                            showRetry = appLock.showFallback,
                            error = appLock.error,
                            onUnlock = { requestUnlock(automatic = false) },
                        )
                    } else if (showQr) {
                        QrScannerOverlay(
                            hasCameraPermission = hasCameraPerm,
                            onRequestCameraPermission = requestCameraPermission,
                            onPickFromGallery = {
                                externalUiInFlight = true
                                qrGalleryLauncher.launch("image/*")
                            },
                            onResult = { raw ->
                                showQr = false
                                handlePairingUri(raw)
                            },
                            onDismiss = { showQr = false },
                        )
                    } else {
                        pendingPair?.let { target ->
                            AlertDialog(
                                onDismissRequest = { pendingPair = null },
                                title = { Text("确认配对服务器？") },
                                text = {
                                    Text("同步会更新本地账本，并上传待同步的修改。请核对服务器地址：\n" +
                                        target.serverUrl + if (target.serverUrl.startsWith("http://")) "\nHTTP 连接未加密。" else "")
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        pendingPair = null
                                        pairWithServerCode(target.serverUrl, target.code)
                                    }) { Text("配对并同步") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { pendingPair = null }) { Text("取消") }
                                },
                            )
                        }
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
                                    isPaired = isPaired,
                                    pendingOutboxCount = pendingCount,
                                    availableUpdate = availableUpdate,
                                    hiddenNavIds = hiddenNavIds,
                                    navOrderIds = navOrderIds,
                                    onSelectRoute = { currentRoute = it },
                                    onAddSubscription = {
                                        editingSub = null
                                        editorIsNewDraft = false
                                        showEditor = true
                                    },
                                    onOpenSearch = { showSearch = true },
                                    onOpenUpdate = { showUpdateDialog = true },
                                    onCloseDrawer = { scope.launch { drawerState.close() } },
                                )
                            },
                        ) {
                            val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
                            val openNewSub: () -> Unit = {
                                editingSub = null
                                editorIsNewDraft = false
                                showEditor = true
                            }

                            Scaffold(
                                snackbarHost = { SnackbarHost(snackbar) },
                                bottomBar = {
                                    if (missingCurrencies.isNotEmpty()) Surface {
                                        Text("汇率缺失：${missingCurrencies.joinToString("、")}。跨币种合计仅含可换算部分。", modifier = Modifier.padding(12.dp))
                                    }
                                },
                            ) { innerPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = innerPadding.calculateBottomPadding()),
                                ) {
                                    when (currentRoute) {
                                        NavRoute.OVERVIEW -> OverviewScreen(
                                            boardTarget = boardTarget,
                                            onConsumeBoardTarget = { boardTarget = null },
                                            subs = subs,
                                            methods = methods,
                                            settings = settings,
                                            fx = fx,
                                            fxHistory = fxHistory,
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
                                            gridMode = subsGridMode,
                                            sortKey = subsSortKey,
                                            sortAscending = subsSortAsc,
                                            onChangeGridMode = { next ->
                                                subsGridMode = next
                                                app.secureStore.subsGridMode = next
                                            },
                                            onChangeSort = { key, asc ->
                                                subsSortKey = key
                                                subsSortAsc = asc
                                                app.secureStore.setSubscriptionSort(key, asc)
                                            },
                                            onOpenDrawer = openDrawer,
                                            onAddSubscription = openNewSub,
                                            onOpenDetail = { detailSubId = it.id },
                                        )
                                        NavRoute.CALENDAR -> CalendarScreen(
                                            subs = subs,
                                            methods = methods,
                                            settings = settings,
                                            fx = fx,
                                            fxHistory = fxHistory,
                                            hideAmounts = hideAmounts,
                                            initialMonth = calendarTargetMonth,
                                            onOpenDrawer = openDrawer,
                                            onOpenDetail = { detailSubId = it.id },
                                        )
                                        NavRoute.REPORT -> ReportScreen(
                                            subs = subs,
                                            methods = methods,
                                            settings = settings,
                                            fx = fx,
                                            fxHistory = fxHistory,
                                            hideAmounts = hideAmounts,
                                            onToggleHideAmounts = {
                                                app.secureStore.widgetHideAmounts = !hideAmounts
                                                scope.launch { WidgetUpdater.refreshAll(this@MainActivity) }
                                            },
                                            onOpenDrawer = openDrawer,
                                            onOpenDetail = { detailSubId = it.id },
                                            onOpenWallet = { currentRoute = NavRoute.WALLET },
                                            onJumpToCalendar = { targetYm ->
                                                calendarTargetMonth = targetYm
                                                currentRoute = NavRoute.CALENDAR
                                            },
                                        )
                                        NavRoute.WALLET -> WalletScreen(
                                            fxHistory = fxHistory,
                                            methods = methods,
                                            subs = subs,
                                            settings = settings,
                                            fx = fx,
                                            hideAmounts = hideAmounts,
                                            onOpenDrawer = openDrawer,
                                            onOpenSubDetail = { detailSubId = it.id },
                                            onOpenFamily = { currentRoute = NavRoute.FAMILY },
                                            onSaveMethod = { prev, updated ->
                                                scope.launch {
                                                    if (!app.repository.saveMethodOffline(prev, updated)) {
                                                        snackbar.showSnackbar("账户已变更，请重新打开并编辑")
                                                        return@launch
                                                    }
                                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                                    snackbar.showSnackbar("支付方式已保存")
                                                }
                                            },
                                            onDeleteMethod = { id ->
                                                scope.launch {
                                                    if (!app.repository.deleteMethodOffline(id)) {
                                                        snackbar.showSnackbar("该账户仍有关联订阅、付款或默认设置，请先解除关联")
                                                        return@launch
                                                    }
                                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                                    snackbar.showSnackbar("已删除支付方式")
                                                }
                                            },
                                            onAddTopUp = { methodId, topUp, newBalance, expires ->
                                                scope.launch {
                                                    if (!app.repository.addTopUpOffline(methodId, topUp, newBalance, expires)) {
                                                        snackbar.showSnackbar("账户已变更，请重试")
                                                        return@launch
                                                    }
                                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                                    snackbar.showSnackbar(if (topUp != null) "已记入充值" else "余额已校准")
                                                }
                                            },
                                            onDeleteTopUp = { methodId, index ->
                                                scope.launch {
                                                    if (!app.repository.deleteTopUpOffline(methodId, index)) {
                                                        snackbar.showSnackbar("充值记录已变更，请重试")
                                                        return@launch
                                                    }
                                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                                    snackbar.showSnackbar("已删除充值记录")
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
                                        NavRoute.ASSISTANT -> AssistantScreen(
                                            repository = app.repository,
                                            settings = settings,
                                            serverUrl = serverUrl,
                                            syncToken = syncToken,
                                            isPaired = isPaired,
                                            initialPrompt = assistantPromptHandoff,
                                            onConsumeInitialPrompt = { assistantPromptHandoff = null },
                                            onOpenDrawer = openDrawer,
                                            onOpenSettings = { currentRoute = NavRoute.SETTINGS },
                                            onEditDraftSub = { draft ->
                                                editingSub = draft
                                                editorIsNewDraft = true
                                                showEditor = true
                                            },
                                            onAfterApply = {
                                                runSync()
                                            },
                                        )
                                        NavRoute.SETTINGS -> SettingsScreen(
                                            settings = settings,
                                            subs = subs,
                                            methods = methods,
                                            fx = fx,
                                            fxHistory = fxHistory,
                                            fxHistoryDays = fxHistory.size,
                                            isPaired = isPaired,
                                            serverUrl = serverUrl,
                                            lastSyncedAtMs = lastSyncedAtMs,
                                            syncStatus = syncStatus,
                                            syncing = syncing,
                                            pendingOutboxCount = pendingCount,
                                            outbox = outbox,
                                            onExportOfflineChanges = { runCatching { exportOutbox.launch("subpulse-offline-changes.json") }
                                                .onFailure { scope.launch { snackbar.showSnackbar("无法打开文件选择器。") } } },
                                            onTestReminder = {
                                                if (runCatching { ReminderScheduler.postTestNotification(this@MainActivity) }.getOrDefault(false)) {
                                                    scope.launch { snackbar.showSnackbar("已发出测试提醒，请检查通知栏。") }
                                                } else {
                                                    runCatching {
                                                        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                                                    }
                                                    scope.launch { snackbar.showSnackbar("系统通知未就绪，请检查通知权限和提醒渠道。") }
                                                }
                                            },
                                            checkingUpdate = checkingUpdate,
                                            availableUpdate = availableUpdate,
                                            updateCheckedUpToDate = updateCheckedUpToDate,
                                            themeMode = themeMode,
                                            showOriginalCurrency = showOriginalCurrency,
                                            startPage = startPage,
                                            hiddenNavIds = hiddenNavIds,
                                            navOrderIds = navOrderIds,
                                            biometricEnabled = biometricEnabled,
                                            widgetHideAmounts = hideAmounts,
                                            onOpenDrawer = openDrawer,
                                            onScanQr = {
                                                hasCameraPerm = ContextCompat.checkSelfPermission(
                                                    this@MainActivity,
                                                    Manifest.permission.CAMERA,
                                                ) == PackageManager.PERMISSION_GRANTED
                                                if (hasCameraPerm) showQr = true else requestCameraPermission()
                                            },
                                            onPairWithCode = pairWithServerCode,
                                            onManualConnect = connect@{ url, token ->
                                                if (pairing || isPaired || appLock.locked) return@connect
                                                if (runCatching { app.repository.connectWithToken(url, token) }.isFailure) {
                                                    scope.launch { snackbar.showSnackbar("连接失败，请检查当前绑定和令牌") }
                                                    return@connect
                                                }
                                                isPaired = true
                                                serverUrl = app.secureStore.serverUrl
                                                syncToken = app.secureStore.syncToken
                                                SyncWorker.schedulePeriodic(this@MainActivity)
                                                runSync()
                                            },
                                            onSyncNow = runSync,
                                            onForceSyncFx = runForceSyncFx,
                                            onDisconnect = {
                                                scope.launch {
                                                    app.repository.disconnect()
                                                    isPaired = false
                                                    serverUrl = null
                                                    syncToken = null
                                                    assistantConfigured = false
                                                    lastSyncedAtMs = 0L
                                                    syncStatus = null
                                                    snackbar.showSnackbar("已断开服务器同步")
                                                }
                                            },
                                            onCheckUpdate = { checkUpdates(true) },
                                            onOpenUpdateDialog = { showUpdateDialog = true },
                                            onChangeTheme = { next ->
                                                themeMode = next
                                                app.secureStore.themeMode = next
                                            },
                                            onToggleOriginalCurrency = { v ->
                                                showOriginalCurrency = v
                                                app.secureStore.showOriginalCurrency = v
                                            },
                                            onChangeStartPage = { next ->
                                                startPage = next
                                                app.secureStore.startPage = next
                                            },
                                            onToggleHiddenNav = { id, hidden ->
                                                val next = if (hidden) hiddenNavIds + id else hiddenNavIds - id
                                                hiddenNavIds = next
                                                app.secureStore.hiddenNavIds = next
                                            },
                                            onUpdateNavOrder = { order ->
                                                navOrderIds = order
                                                app.secureStore.navOrderIds = order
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
                                                app.secureStore.widgetHideAmounts = enabled
                                                scope.launch { WidgetUpdater.refreshAll(this@MainActivity) }
                                            },
                                            onClearIconCache = {
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        java.io.File(cacheDir, "sub_icons").deleteRecursively()
                                                    }
                                                    snackbar.showSnackbar("已清除图标缓存，返回页面将重新拉取")
                                                }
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
                                    editorIsNewDraft = false
                                    showEditor = true
                                },
                            )
                        }

                        if (showEditor) {
                            SubscriptionEditorSheet(
                                timezone = settings.timezone,
                                initial = editingSub,
                                allSubs = subs,
                                methods = methods,
                                categories = settings.categories.orEmpty(),
                                fx = fx,
                                defaultCurrency = settings.baseCurrency,
                                defaultMethodId = settings.defaultMethodId,
                                assistantConfigured = assistantConfigured,
                                onDismiss = {
                                    showEditor = false
                                    editingSub = null
                                    editorIsNewDraft = false
                                },
                                onOpenAssistant = {
                                    currentRoute = NavRoute.ASSISTANT
                                },
                                onSave = { prev, updated ->
                                    val treatAsCreate = prev == null || editorIsNewDraft
                                    showEditor = false
                                    editingSub = null
                                    editorIsNewDraft = false
                                    scope.launch {
                                        if (treatAsCreate) app.repository.addSubscriptionOffline(updated)
                                        else if (!app.repository.updateSubscriptionOffline(prev!!, updated)) {
                                            snackbar.showSnackbar("订阅已变更，请重新打开后编辑")
                                            return@launch
                                        }
                                        ReminderScheduler.rescheduleAll(this@MainActivity)
                                        WidgetUpdater.refreshAll(this@MainActivity)
                                        if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                        snackbar.showSnackbar(if (treatAsCreate) "已保存（支持离线同步）" else "已更新订阅")
                                    }
                                },
                            )
                        }

                        detailSub?.let { current ->
                            SubscriptionDetailSheet(
                                sub = current,
                                allSubs = subs,
                                methods = methods,
                                settings = settings,
                                fx = fx,
                                fxHistory = fxHistory,
                                hideAmounts = hideAmounts,
                                onDismiss = { detailSubId = null },
                                onEdit = {
                                    detailSubId = null
                                    editingSub = current
                                    editorIsNewDraft = false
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

                        val update = availableUpdate
                        if (showUpdateDialog && update != null) {
                            UpdateDialog(
                                update = update,
                                onDismiss = { showUpdateDialog = false },
                                onSkipVersion = {
                                    app.secureStore.skippedUpdateTag = update.tagName
                                    showUpdateDialog = false
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { pendingDeepLink = it }
        intent.getStringExtra(ReminderScheduler.EXTRA_SUB_ID)?.let { pendingSubId = it }
        BoardLink.from(intent)?.let { pendingBoard = it }
    }

    override fun onStop() {
        super.onStop()
        val app = application as SubPulseApp
        appLock = appLock.backgrounded(app.secureStore.biometricLockEnabled)
    }

    override fun onPostResume() {
        super.onPostResume()
        activityResumed = true
        scheduleAutomaticUnlock()
    }

    override fun onPause() {
        activityResumed = false
        unlockHandler.removeCallbacks(automaticUnlock)
        super.onPause()
    }

    override fun onDestroy() {
        unlockHandler.removeCallbacks(automaticUnlock)
        super.onDestroy()
    }

    private fun scheduleAutomaticUnlock(delayMs: Long = 120L) {
        if (!activityResumed || externalUiInFlight || !appLock.autoPromptPending) return
        unlockHandler.removeCallbacks(automaticUnlock)
        unlockHandler.postDelayed(automaticUnlock, delayMs)
    }

    private fun requestUnlock(automatic: Boolean) {
        if (externalUiInFlight) return
        val started = appLock.beginPrompt(activityResumed, window.decorView.hasWindowFocus(), automatic) ?: return
        appLock = started
        try {
            if (!BiometricGuard.canAuthenticate(this)) {
                appLock = appLock.failed("系统身份验证不可用，请检查手机的指纹、面容或屏幕锁设置", retryAutomatically = false)
                return
            }
            BiometricGuard.prompt(
                activity = this,
                onSuccess = { appLock = appLock.authenticated() },
                onError = { errorCode, message ->
                    appLock = appLock.failed(message, retryAutomatically = automatic && errorCode == BiometricPrompt.ERROR_CANCELED)
                    if (appLock.autoPromptPending) scheduleAutomaticUnlock(320L)
                },
            )
        } catch (error: RuntimeException) {
            appLock = appLock.failed(error.localizedMessage ?: "无法启动系统身份验证，请重试", retryAutomatically = false)
        }
    }
}
