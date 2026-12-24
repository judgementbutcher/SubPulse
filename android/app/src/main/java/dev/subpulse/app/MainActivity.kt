package dev.subpulse.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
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
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.subpulse.app.data.model.FxTableDto
import dev.subpulse.app.data.model.SubscriptionDto
import dev.subpulse.app.data.model.SyncedSettingsDto
import dev.subpulse.app.data.sync.PairingParser
import dev.subpulse.app.data.sync.SyncResult
import dev.subpulse.app.data.sync.SyncWorker
import dev.subpulse.app.reminder.ReminderScheduler
import dev.subpulse.app.security.BiometricGuard
import dev.subpulse.app.ui.components.LocalServerUrl
import dev.subpulse.app.ui.components.NavRoute
import dev.subpulse.app.ui.components.QrScannerOverlay
import dev.subpulse.app.ui.components.SearchPaletteDialog
import dev.subpulse.app.ui.components.SubPulseSidebarContent
import dev.subpulse.app.ui.components.UpdateDialog
import dev.subpulse.app.ui.components.decodeQrFromUri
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private var pendingDeepLink by mutableStateOf<String?>(null)
    private var pendingSubId by mutableStateOf<String?>(null)
    private var locked by mutableStateOf(false)
    private var lockCycle by mutableIntStateOf(0)
    private var windowHasFocus by mutableStateOf(false)

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        windowHasFocus = hasFocus
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SubPulseApp
        locked = app.secureStore.biometricLockEnabled
        pendingDeepLink = intent?.dataString
        pendingSubId = intent?.getStringExtra(ReminderScheduler.EXTRA_SUB_ID)

        setContent {
            val scope = rememberCoroutineScope()
            val lifecycleOwner = LocalLifecycleOwner.current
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

            var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
            var showUpdateDialog by remember { mutableStateOf(false) }
            var checkingUpdate by remember { mutableStateOf(false) }
            var updateCheckedUpToDate by remember { mutableStateOf(false) }

            var currentRoute by remember { mutableStateOf(NavRoute.OVERVIEW) }
            var showEditor by remember { mutableStateOf(false) }
            var editingSub by remember { mutableStateOf<SubscriptionDto?>(null) }
            var detailSubId by remember { mutableStateOf<String?>(null) }
            var showSearch by remember { mutableStateOf(false) }
            var showQr by remember { mutableStateOf(false) }
            var hasCameraPerm by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
                )
            }

            var isResumed by remember { mutableStateOf(false) }
            var promptedLockCycle by remember { mutableIntStateOf(-1) }
            var promptInFlight by remember { mutableStateOf(false) }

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

            // Register ActivityResultLaunchers at top level of Activity composition (never conditionally!)
            val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                hasCameraPerm = granted
            }
            val qrGalleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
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

            // Track Activity ON_RESUME / ON_PAUSE
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> isResumed = true
                        Lifecycle.Event.ON_PAUSE -> isResumed = false
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

            val triggerBiometric: (allowAutoRetry: Boolean) -> Unit = { allowAutoRetry ->
                if (!promptInFlight) {
                    if (BiometricGuard.canAuthenticate(this@MainActivity)) {
                        promptInFlight = true
                        BiometricGuard.prompt(
                            activity = this@MainActivity,
                            onSuccess = {
                                promptInFlight = false
                                locked = false
                            },
                            onError = { errorCode, _ ->
                                promptInFlight = false
                                // On cold launch, Android may emit ERROR_CANCELED (5) while splash exits; retry once automatically.
                                if (allowAutoRetry && errorCode == BiometricPrompt.ERROR_CANCELED && locked) {
                                    scope.launch {
                                        delay(320L)
                                        if (locked && isResumed && windowHasFocus) {
                                            promptedLockCycle = -1
                                        }
                                    }
                                }
                            },
                        )
                    } else {
                        locked = false
                    }
                }
            }

            // Wait for BOTH ON_RESUME AND onWindowFocusChanged(true) so cold launch auto-triggers reliably!
            LaunchedEffect(locked, isResumed, windowHasFocus, lockCycle, promptedLockCycle) {
                if (locked && isResumed && windowHasFocus && promptedLockCycle != lockCycle && !promptInFlight) {
                    promptedLockCycle = lockCycle
                    delay(120L)
                    if (locked && isResumed && windowHasFocus) {
                        triggerBiometric(true)
                    }
                }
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

            SubPulseTheme(
                themeMode = themeMode,
                redGain = settings.gainColor == "red",
            ) {
                CompositionLocalProvider(LocalServerUrl provides serverUrl) {
                    if (locked) {
                        PrivacyLockOverlay(onUnlock = { triggerBiometric(false) })
                    } else if (showQr) {
                        QrScannerOverlay(
                            hasCameraPermission = hasCameraPerm,
                            onRequestCameraPermission = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                            onPickFromGallery = { qrGalleryLauncher.launch("image/*") },
                            onResult = { raw ->
                                showQr = false
                                handlePairingUri(raw)
                            },
                            onDismiss = { showQr = false },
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
                                    fx = fx,
                                    isPaired = isPaired,
                                    pendingOutboxCount = pendingCount,
                                    availableUpdate = availableUpdate,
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
                                    onOpenUpdate = { showUpdateDialog = true },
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
                                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
                                                    snackbar.showSnackbar("支付方式已保存")
                                                }
                                            },
                                            onDeleteMethod = { id ->
                                                scope.launch {
                                                    app.repository.deleteMethodOffline(id)
                                                    if (app.secureStore.isPaired) SyncWorker.enqueueImmediate(this@MainActivity)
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
                                            checkingUpdate = checkingUpdate,
                                            availableUpdate = availableUpdate,
                                            updateCheckedUpToDate = updateCheckedUpToDate,
                                            themeMode = themeMode,
                                            showOriginalCurrency = showOriginalCurrency,
                                            biometricEnabled = biometricEnabled,
                                            widgetHideAmounts = hideAmounts,
                                            onOpenDrawer = openDrawer,
                                            onScanQr = {
                                                hasCameraPerm = ContextCompat.checkSelfPermission(
                                                    this@MainActivity,
                                                    Manifest.permission.CAMERA,
                                                ) == PackageManager.PERMISSION_GRANTED
                                                showQr = true
                                            },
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
    }

    override fun onStop() {
        super.onStop()
        val app = application as SubPulseApp
        if (app.secureStore.biometricLockEnabled) {
            locked = true
            lockCycle++
        }
    }
}
