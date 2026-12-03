package com.example.gate

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.FirestoreDatabaseProvider
import com.example.ui.attemptSilentGoogleSignIn
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.opticalSweepSheen
import com.example.ui.components.pulseLoading
import com.example.ui.components.shimmerLoading
import com.example.ui.components.tactilePressScale
import com.example.ui.components.uhdAmbientBackdrop
import com.example.ui.components.uhdGlassSurface
import com.example.ui.performGoogleSignIn
import com.example.ui.performGoogleSignOut
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class GateUiSnapshot(
    val deliveries: List<GateDelivery>,
    val selectedDelivery: GateDelivery?,
    val dispatches: List<GateDispatch>,
    val drivers: List<GateDriver>,
    val activeDispatchId: String?,
    val units: List<GateUnit>,
    val allUnits: List<GateUnit>,
    val photos: List<GatePhoto>,
    val photosByDelivery: Map<String, List<GatePhoto>>,
    val availableStagingUnits: List<GateUnit>,
    val activeDispatchUnits: List<GateDispatchUnitItem>,
    val reopenHistory: List<GateDispatchReopenEvent>,
    val allReopenHistory: List<GateDispatchReopenEvent>,
    val auditEvents: List<GateAuditEvent>,
    val stats: GateStats,
    val kpiMetrics: GateKpiMetrics,
    val registryUnits: List<GateUnit>
)

private enum class GateScannerTarget {
    RECEIVE_UNIT,
    DISPATCH_CREATE,
    DISPATCH_LOAD,
    REGISTRY_SEARCH
}

private enum class GateCameraAction {
    NONE,
    BARCODE_SCANNER,
    TAKE_PHOTO
}

@Composable
fun GateScreen(
    onLogout: () -> Unit = {},
    activeUser: String = "Użytkownik",
    isAdmin: Boolean = false,
    canReceive: Boolean = false,
    canDispatch: Boolean = false,
    canManage: Boolean = false,
    users: List<String> = emptyList(),
    roleAssignments: Map<String, Set<String>> = emptyMap(),
    onAssignRoles: (String, Set<String>) -> Boolean = { _, _ -> false },
    showStandaloneHeader: Boolean = true,
    activeUsersCount: Int = 0,
    isNetworkOnline: Boolean = true,
    cloudConnectionStatus: String = "OFFLINE",
    onlineUsers: List<com.example.data.ActiveUserPresence> = emptyList(),
    zebraIp: String = "",
    audioEnabled: Boolean = true,
    onToggleAudio: (() -> Unit)? = null,
    onPlayTone: ((String) -> Unit)? = null,
    onSpeak: ((String) -> Unit)? = null,
    onOpenPrinterConfig: () -> Unit = {},
    onPrintUnitLabel: (code: String, unitType: String, sector: String, weightKg: Double?, note: String) -> Unit = { _, _, _, _, _ -> },
    onPrintDispatchManifest: (dispatch: GateDispatch, units: List<GateDispatchUnitItem>) -> Unit = { _, _ -> },
    onCloudAccountConnected: (String?) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val store = remember(context) { GateStore(context) }
    val syncRepo = remember(context) { GateCloudSyncRepository(context) }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(GateTab.DASHBOARD) }
    var deliveryModeFilter by remember { mutableStateOf(GateDeliveryModeFilter.ALL) }
    var registryViewMode by remember { mutableStateOf(GateRegistryViewMode.STOCK_TABLE) }

    var deliveries by remember { mutableStateOf(emptyList<GateDelivery>()) }
    var selectedDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var units by remember { mutableStateOf(emptyList<GateUnit>()) }
    var allUnits by remember { mutableStateOf(emptyList<GateUnit>()) }
    var photos by remember { mutableStateOf(emptyList<GatePhoto>()) }
    var photosByDelivery by remember { mutableStateOf<Map<String, List<GatePhoto>>>(emptyMap()) }
    var dispatches by remember { mutableStateOf(emptyList<GateDispatch>()) }
    var drivers by remember { mutableStateOf(emptyList<GateDriver>()) }
    var availableStagingUnits by remember { mutableStateOf(emptyList<GateUnit>()) }
    var activeDispatchId by remember { mutableStateOf<String?>(null) }
    var activeDispatchUnits by remember { mutableStateOf(emptyList<GateDispatchUnitItem>()) }
    var reopenHistory by remember { mutableStateOf(emptyList<GateDispatchReopenEvent>()) }
    var allReopenHistory by remember { mutableStateOf(emptyList<GateDispatchReopenEvent>()) }
    var auditEvents by remember { mutableStateOf(emptyList<GateAuditEvent>()) }
    var stats by remember { mutableStateOf(GateStats()) }
    var kpiMetrics by remember { mutableStateOf(GateKpiMetrics()) }

    val signedInCloudAccount by syncRepo.authStateFlow().collectAsState(initial = syncRepo.currentSignedInEmail())
    var isSyncingCloud by remember { mutableStateOf(false) }
    var isConnectingCloud by remember { mutableStateOf(false) }
    var isRealtimeConnected by remember { mutableStateOf(false) }
    var hasPermissionError by remember { mutableStateOf(false) }
    var requiresGoogleConnectForSync by remember { mutableStateOf(false) }
    var syncReconnectNonce by remember { mutableIntStateOf(0) }
    var lastRealtimeEventAt by remember { mutableStateOf<Long?>(null) }
    var lastCloudSyncAt by remember { mutableStateOf<Long?>(null) }
    var lastCloudSyncError by remember { mutableStateOf<String?>(null) }
    var showGateOnlineUsersDialog by remember { mutableStateOf(false) }

    var registryQuery by remember { mutableStateOf("") }
    var registryFilter by remember { mutableStateOf(GateUnitFilter.ALL) }
    var registryUnits by remember { mutableStateOf(emptyList<GateUnit>()) }

    var message by remember {
        mutableStateOf(
            if (syncRepo.hasAuthenticatedSession()) "KapiKluska Global ONLINE — łączenie synchronizacji w czasie rzeczywistym..."
            else "KapiKluska Global gotowy — oczekiwanie na sesję Firebase."
        )
    }
    var isErrorMessage by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    // Camera scanner, categorized photo capture, quarantine block & trace dialogs
    var scannerTarget by remember { mutableStateOf<GateScannerTarget?>(null) }
    var scannerFeedback by remember { mutableStateOf<GateScannerFeedback?>(null) }
    var lastDispatchScanOutcome by remember { mutableStateOf<GateDispatchScanOutcome?>(null) }
    var scannedReceiveCode by remember { mutableStateOf("") }
    var scannedDispatchCreateCode by remember { mutableStateOf("") }
    var scannedDispatchLoadCode by remember { mutableStateOf("") }
    var previewPhoto by remember { mutableStateOf<GatePhoto?>(null) }
    var inspectedTrace by remember { mutableStateOf<GateUnitTrace?>(null) }
    var blockDialogUnit by remember { mutableStateOf<GateUnit?>(null) }

    var pendingPhotoCategory by remember { mutableStateOf(GatePhotoCategory.OTHER) }
    var photoSourceDialogCategory by remember { mutableStateOf<GatePhotoCategory?>(null) }

    // KapiKluska Global CFS Operational Dialogs
    var editDossierDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var adminReportDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var cirDialogDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var adrDialogDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var relocateDialogDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var sealDialogUnit by remember { mutableStateOf<GateUnit?>(null) }

    var pendingCameraAction by remember { mutableStateOf(GateCameraAction.NONE) }
    var pendingCameraTarget by remember { mutableStateOf<GateScannerTarget?>(null) }
    var pendingCameraPhotoFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val canModifyBlock = isAdmin || canReceive || canManage

    fun postStatus(text: String, isError: Boolean = false) {
        message = text
        isErrorMessage = isError
    }

    fun emitAudioFeedback(toneKind: String?, speech: String? = null) {
        when (toneKind?.uppercase(java.util.Locale.US)) {
            "ERROR", "DUPLICATE" -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            "COMPLETE", "SUCCESS" -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (!audioEnabled) return
        if (!toneKind.isNullOrBlank()) onPlayTone?.invoke(toneKind)
        if (!speech.isNullOrBlank()) onSpeak?.invoke(speech)
    }

    fun speakDispatchOutcome(outcome: GateDispatchScanOutcome) {
        when (outcome.verdict) {
            GateDispatchScanVerdict.LOADED_OK -> {
                val isAllLoaded = outcome.totalCount > 0 && outcome.loadedCount >= outcome.totalCount
                val toneKind = if (isAllLoaded) "COMPLETE" else "SUCCESS"
                val ttsMsg = if (isAllLoaded) {
                    "Załadowano komplet, ${outcome.loadedCount} z ${outcome.totalCount} sztuk. Gotowe do zamknięcia."
                } else {
                    "Załadowano ${outcome.loadedCount} z ${outcome.totalCount}."
                }
                emitAudioFeedback(toneKind, ttsMsg)
            }
            GateDispatchScanVerdict.DUPLICATE_LOADED -> {
                emitAudioFeedback("DUPLICATE", "Duplikat. Kod już załadowany.")
            }
            GateDispatchScanVerdict.WRONG_DISPATCH -> {
                val otherRef = outcome.conflictingDispatchRef ?: "innego wydania"
                emitAudioFeedback("ERROR", "Uwaga! Błędny załadunek. Kod należy do wydania $otherRef.")
            }
            GateDispatchScanVerdict.UNASSIGNED_IN_STAGING -> {
                emitAudioFeedback("DUPLICATE", "Kod nieprzypisany do tego załadunku. Pozostaje w strefie.")
            }
            GateDispatchScanVerdict.BLOCKED -> {
                emitAudioFeedback("ERROR", "Uwaga! Jednostka zablokowana.")
            }
            GateDispatchScanVerdict.UNKNOWN_CODE -> {
                emitAudioFeedback("ERROR", "Nieznany kod E-Bramy.")
            }
        }
    }

    var refreshJob by remember { mutableStateOf<Job?>(null) }

    fun refresh(overrideActiveDispatchId: String? = activeDispatchId) {
        refreshJob?.cancel()
        val stateEnum = when (registryFilter) {
            GateUnitFilter.ALL -> null
            GateUnitFilter.IN_STAGING -> GateUnitState.IN_STAGING
            GateUnitFilter.ASSIGNED_TO_LOAD -> GateUnitState.ASSIGNED_TO_LOAD
            GateUnitFilter.LOADED -> GateUnitState.LOADED
            GateUnitFilter.BLOCKED -> GateUnitState.BLOCKED
        }
        val prevSelectedId = selectedDelivery?.id
        val querySnapshot = registryQuery
        refreshJob = scope.launch {
            val snap = withContext(Dispatchers.IO) {
                val loadedDeliveries = store.listDeliveries()
                val loadedDispatches = store.listDispatches()
                val currentDelivery = prevSelectedId?.let { oldId -> loadedDeliveries.firstOrNull { it.id == oldId } }
                val effectiveActiveDispatchId = overrideActiveDispatchId?.takeIf { id ->
                    loadedDispatches.any { it.id == id && it.completedAt == null }
                } ?: loadedDispatches.firstOrNull { it.completedAt == null }?.id

                GateUiSnapshot(
                    deliveries = loadedDeliveries,
                    selectedDelivery = currentDelivery,
                    dispatches = loadedDispatches,
                    drivers = store.listDrivers(),
                    activeDispatchId = effectiveActiveDispatchId,
                    units = if (currentDelivery == null) emptyList() else store.listUnits(currentDelivery.id),
                    allUnits = store.listAllUnits(1500),
                    photos = if (currentDelivery == null) emptyList() else store.listDeliveryPhotos(currentDelivery.id),
                    photosByDelivery = store.listPhotosByDeliveryMap(),
                    availableStagingUnits = store.listAvailableStagingUnits(),
                    activeDispatchUnits = if (effectiveActiveDispatchId == null) emptyList() else store.listDispatchUnits(effectiveActiveDispatchId),
                    reopenHistory = if (effectiveActiveDispatchId == null) emptyList() else store.listDispatchReopenHistory(effectiveActiveDispatchId),
                    allReopenHistory = store.listRecentDispatchReopenHistory(),
                    auditEvents = store.listAudit(),
                    stats = store.getStats(),
                    kpiMetrics = store.getKpiMetrics(),
                    registryUnits = store.searchUnits(querySnapshot, stateEnum)
                )
            }

            deliveries = snap.deliveries
            selectedDelivery = snap.selectedDelivery
            dispatches = snap.dispatches
            drivers = snap.drivers
            activeDispatchId = snap.activeDispatchId
            units = snap.units
            allUnits = snap.allUnits
            photos = snap.photos
            photosByDelivery = snap.photosByDelivery
            availableStagingUnits = snap.availableStagingUnits
            activeDispatchUnits = snap.activeDispatchUnits
            reopenHistory = snap.reopenHistory
            allReopenHistory = snap.allReopenHistory
            auditEvents = snap.auditEvents
            stats = snap.stats
            kpiMetrics = snap.kpiMetrics
            registryUnits = snap.registryUnits
        }
    }

    fun selectAndFocusDelivery(delivery: GateDelivery) {
        selectedDelivery = delivery
        selectedTab = GateTab.DELIVERIES
        scope.launch {
            val (loadedUnits, loadedPhotos) = withContext(Dispatchers.IO) {
                store.listUnits(delivery.id) to store.listDeliveryPhotos(delivery.id)
            }
            units = loadedUnits
            photos = loadedPhotos
        }
    }

    fun syncCloudNow(silentIfNotSignedIn: Boolean = false) {
        if (isSyncingCloud) return
        if (!syncRepo.hasAuthenticatedSession()) {
            if (!silentIfNotSignedIn) {
                postStatus("Brak sesji Firebase — włącz połączenie z chmurą, aby synchronizować KapiKluska Global.", isError = true)
            }
            return
        }
        scope.launch {
            isSyncingCloud = true
            lastCloudSyncError = null
            val res = if (silentIfNotSignedIn && isRealtimeConnected) {
                syncRepo.flushOutboxAndPhotos(store)
            } else {
                syncRepo.refreshSessionAndSync(store)
            }
            isSyncingCloud = false
            when (res) {
                is GateResult.Success -> {
                    lastCloudSyncAt = System.currentTimeMillis()
                    lastCloudSyncError = null
                    hasPermissionError = false
                    requiresGoogleConnectForSync = false
                    if (!silentIfNotSignedIn) {
                        postStatus(res.value)
                        emitAudioFeedback("SYNC", "Synchronizacja chmury KapiKluska Global zakończona.")
                    }
                    refresh()
                }
                is GateResult.Error -> {
                    lastCloudSyncError = res.message
                    val permDenied = res.message.contains("Brak uprawnień", ignoreCase = true)
                    hasPermissionError = permDenied
                    requiresGoogleConnectForSync = permDenied && syncRepo.isAnonymousSession()
                    if (!silentIfNotSignedIn) {
                        postStatus(res.message, isError = true)
                        emitAudioFeedback("ERROR", res.message)
                    }
                    refresh()
                }
            }
        }
    }

    fun triggerGoogleCloudConnect() {
        if (isConnectingCloud) return
        isConnectingCloud = true
        scope.launch {
            performGoogleSignIn(
                context = context,
                onSuccess = { _, email ->
                    isConnectingCloud = false
                    if (!email.isNullOrBlank()) onCloudAccountConnected(email)
                    postStatus("Połączono konto Google LIVE: ${email ?: "aktywne"}")
                    emitAudioFeedback("SYNC", "Połączono z chmurą na żywo.")
                },
                onError = { err ->
                    isConnectingCloud = false
                    postStatus(err, isError = true)
                    emitAudioFeedback("ERROR", err)
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        refresh()
        if (!syncRepo.hasAuthenticatedSession()) {
            attemptSilentGoogleSignIn(
                context = context,
                onSuccess = { _, email ->
                    if (!email.isNullOrBlank()) onCloudAccountConnected(email)
                    postStatus("Automatycznie połączono z chmurą LIVE: ${email ?: "konto Google"}")
                },
                onUnauthenticated = { /* User can connect via 1-tap LIVE banner */ }
            )
        }
    }

    DisposableEffect(context, signedInCloudAccount) {
        val connectivityManager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            private var lastAvailable = false
            override fun onAvailable(network: android.net.Network) {
                if (!lastAvailable && !signedInCloudAccount.isNullOrBlank()) {
                    syncCloudNow(silentIfNotSignedIn = true)
                }
                lastAvailable = true
            }
            override fun onLost(network: android.net.Network) {
                lastAvailable = false
                isRealtimeConnected = false
            }
        }
        try {
            connectivityManager?.registerDefaultNetworkCallback(callback)
        } catch (e: Exception) {
            android.util.Log.w("GateScreen", "Failed to register network callback", e)
        }
        onDispose {
            try {
                connectivityManager?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(signedInCloudAccount, syncReconnectNonce) {
        if (signedInCloudAccount.isNullOrBlank()) {
            isRealtimeConnected = false
            hasPermissionError = false
            requiresGoogleConnectForSync = false
            lastRealtimeEventAt = null
            return@LaunchedEffect
        }
        syncRepo.currentGoogleEmail()?.let { verifiedEmail ->
            onCloudAccountConnected(verifiedEmail)
        }

        // 1. Push any queued local outbox operations and photos before listening;
        //    realtime snapshot listeners immediately deliver the initial cloud state without duplicate .get() reads.
        isSyncingCloud = true
        val outboxFlush = syncRepo.flushOutboxAndPhotos(store)
        isSyncingCloud = false
        when (outboxFlush) {
            is GateResult.Success -> {
                lastCloudSyncAt = System.currentTimeMillis()
                lastCloudSyncError = null
                hasPermissionError = false
                requiresGoogleConnectForSync = false
            }
            is GateResult.Error -> {
                lastCloudSyncError = outboxFlush.message
                val permDenied = outboxFlush.message.contains("Brak uprawnień", ignoreCase = true)
                hasPermissionError = permDenied
                requiresGoogleConnectForSync = permDenied && syncRepo.isAnonymousSession()
                postStatus(outboxFlush.message, isError = true)
            }
        }

        // 2. Attach bounded real-time Firestore snapshot listeners with automatic token refresh & backoff recovery
        var announcedLive = false
        syncRepo.observeRealtimeUpdates(store).collect { update ->
            isRealtimeConnected = update.isConnected
            if (update.isConnected) {
                lastRealtimeEventAt = update.timestamp
                lastCloudSyncAt = update.timestamp
                lastCloudSyncError = null
                hasPermissionError = false
                requiresGoogleConnectForSync = false
                if (!announcedLive || isErrorMessage) {
                    announcedLive = true
                    postStatus("KapiKluska Global ONLINE • Synchronizacja LIVE w czasie rzeczywistym aktywna.")
                }
            } else if (!update.errorMessage.isNullOrBlank()) {
                lastCloudSyncError = update.errorMessage
                hasPermissionError = update.isPermissionDenied
                requiresGoogleConnectForSync = update.requiresGoogleSignIn
                postStatus(update.errorMessage, isError = update.source != "reconnect")
            }
            if (update.dataChanged) {
                refresh()
            }
        }
    }

    LaunchedEffect(registryQuery, registryFilter) {
        val stateEnum = when (registryFilter) {
            GateUnitFilter.ALL -> null
            GateUnitFilter.IN_STAGING -> GateUnitState.IN_STAGING
            GateUnitFilter.ASSIGNED_TO_LOAD -> GateUnitState.ASSIGNED_TO_LOAD
            GateUnitFilter.LOADED -> GateUnitState.LOADED
            GateUnitFilter.BLOCKED -> GateUnitState.BLOCKED
        }
        registryUnits = withContext(Dispatchers.IO) { store.searchUnits(registryQuery, stateEnum) }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        val deliveryId = selectedDelivery?.id
        val chosenCat = pendingPhotoCategory
        if (uri != null && deliveryId != null) {
            scope.launch {
                busy = true
                val result = withContext(Dispatchers.IO) {
                    val relativePath = copyGatePhotoToPrivateStorage(context, uri)
                    if (relativePath == null) GateResult.Error("Nie udało się zapisać skompresowanego zdjęcia.")
                    else store.addDeliveryPhoto(deliveryId, relativePath, chosenCat.label, activeUser, chosenCat)
                }
                busy = false
                when (result) {
                    is GateResult.Success -> {
                        postStatus("Dodano dokumentację (${chosenCat.label}).")
                        refresh()
                        syncCloudNow(silentIfNotSignedIn = true)
                    }
                    is GateResult.Error -> {
                        postStatus(result.message, isError = true)
                        refresh()
                    }
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val deliveryId = selectedDelivery?.id
        val chosenCat = pendingPhotoCategory
        val capturedUri = pendingCameraPhotoUri
        val tempFile = pendingCameraPhotoFile
        pendingCameraPhotoUri = null
        pendingCameraPhotoFile = null
        if (saved && deliveryId != null && capturedUri != null) {
            scope.launch {
                busy = true
                val result = withContext(Dispatchers.IO) {
                    val relativePath = copyGatePhotoToPrivateStorage(context, capturedUri)
                    runCatching { tempFile?.delete() }
                    if (relativePath == null) GateResult.Error("Nie udało się zapisać zdjęcia z aparatu.")
                    else store.addDeliveryPhoto(deliveryId, relativePath, chosenCat.label, activeUser, chosenCat)
                }
                busy = false
                when (result) {
                    is GateResult.Success -> {
                        postStatus("Zapisano zdjęcie (${chosenCat.label}).")
                        refresh()
                        syncCloudNow(silentIfNotSignedIn = true)
                    }
                    is GateResult.Error -> {
                        postStatus(result.message, isError = true)
                        refresh()
                    }
                }
            }
        } else {
            runCatching { tempFile?.delete() }
        }
    }

    fun launchCameraPhotoInternal() {
        val pair = createGateCameraTempUri(context)
        if (pair == null) {
            postStatus("Nie udało się przygotować pliku zdjęcia.", isError = true)
            return
        }
        pendingCameraPhotoUri = pair.first
        pendingCameraPhotoFile = pair.second
        takePictureLauncher.launch(pair.first)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = pendingCameraAction
        val target = pendingCameraTarget
        pendingCameraAction = GateCameraAction.NONE
        pendingCameraTarget = null
        if (!granted) {
            postStatus("Brak uprawnienia do aparatu — użyj wpisu ręcznego lub galerii.", isError = true)
            return@rememberLauncherForActivityResult
        }
        when (action) {
            GateCameraAction.BARCODE_SCANNER -> {
                scannerFeedback = null
                scannerTarget = target
            }
            GateCameraAction.TAKE_PHOTO -> launchCameraPhotoInternal()
            GateCameraAction.NONE -> Unit
        }
    }

    fun requestCameraBarcodeScanner(target: GateScannerTarget) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            scannerFeedback = null
            scannerTarget = target
        } else {
            pendingCameraAction = GateCameraAction.BARCODE_SCANNER
            pendingCameraTarget = target
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestCameraPhotoCapture(category: GatePhotoCategory = pendingPhotoCategory) {
        pendingPhotoCategory = category
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraPhotoInternal()
        } else {
            pendingCameraAction = GateCameraAction.TAKE_PHOTO
            pendingCameraTarget = null
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun openUnitTrace(unit: GateUnit) {
        scope.launch {
            inspectedTrace = withContext(Dispatchers.IO) { store.getUnitTrace(unit.id) }
        }
    }

    fun handleUnblockUnit(unit: GateUnit) {
        busy = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { store.unblockUnit(unit.id, "Odblokowano w KapiKluska Global", activeUser) }
            busy = false
            when (res) {
                is GateResult.Success -> {
                    postStatus("Odblokowano jednostkę ${res.value.externalCode} do strefy.")
                    emitAudioFeedback("SUCCESS", "Odblokowano jednostkę ${res.value.externalCode}.")
                    inspectedTrace = inspectedTrace?.takeIf { it.unit.id == unit.id }?.let {
                        withContext(Dispatchers.IO) { store.getUnitTrace(unit.id) }
                    }
                    refresh()
                    syncCloudNow(silentIfNotSignedIn = true)
                }
                is GateResult.Error -> {
                    postStatus(res.message, isError = true)
                    emitAudioFeedback("ERROR", res.message)
                }
            }
        }
    }

    fun triggerPrintUnit(unit: GateUnit, delivery: GateDelivery?) {
        val sector = buildString {
            append(unit.location.ifBlank { delivery?.alley?.ifBlank { "GLOBAL" } ?: "GLOBAL" })
            delivery?.ramp?.takeIf { it.isNotBlank() }?.let { append(" R:$it") }
        }
        val weightVal = unit.grossWeightKg ?: delivery?.grossWeightKg
        val note = buildString {
            append("Jednostka ${unit.unitType} • Przesyłka ${delivery?.reference ?: unit.deliveryId.take(8)}")
            unit.formatDimensionsStar()?.let { append(" • $it") }
            if (unit.sealNumber.isNotBlank()) append(" • Plomba:${unit.sealNumber}")
        }
        onPrintUnitLabel(unit.externalCode, unit.unitType, sector, weightVal, note)
    }

    fun triggerPrintDispatchManifest(dispatch: GateDispatch) {
        scope.launch {
            val dispUnits = withContext(Dispatchers.IO) { store.listDispatchUnits(dispatch.id) }
            onPrintDispatchManifest(dispatch, dispUnits)
        }
    }

    val cloudSyncSummary = GateCloudSyncSummary(
        isSignedIn = !signedInCloudAccount.isNullOrBlank(),
        signedInEmail = signedInCloudAccount,
        isAnonymousSession = syncRepo.isAnonymousSession(),
        pendingOperations = stats.pendingSyncCount,
        pendingPhotos = photosByDelivery.values.flatten().count { it.syncStatus != GateSyncStatus.SYNCED },
        isSyncing = isSyncingCloud,
        isRealtimeActive = isRealtimeConnected,
        lastRealtimeEventAt = lastRealtimeEventAt,
        lastSyncedAt = lastCloudSyncAt,
        lastError = lastCloudSyncError,
        hasPermissionError = hasPermissionError
    )

    val hasAnyAccess = isAdmin || canReceive || canDispatch || canManage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (showStandaloneHeader) {
                    Modifier
                        .uhdAmbientBackdrop(primaryGlow = NeonZostaje, secondaryGlow = GlobalAmberGold)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showStandaloneHeader) {
            val effectivelyLive = isNetworkOnline && (isRealtimeConnected || cloudConnectionStatus == "LIVE") && !signedInCloudAccount.isNullOrBlank()
            val cloudAccent = when {
                !isNetworkOnline -> NeonError
                hasPermissionError -> NeonError
                isSyncingCloud -> NeonWc
                effectivelyLive -> NeonZostaje
                signedInCloudAccount != null -> NeonWc
                else -> NeonError
            }
            val isTrulyOnline = isNetworkOnline && !signedInCloudAccount.isNullOrBlank() && (isRealtimeConnected || cloudConnectionStatus == "LIVE") && !hasPermissionError
            val visibleOnlineCount = if (isTrulyOnline) activeUsersCount else 0
            val presenceAccent = if (isTrulyOnline && visibleOnlineCount > 0) NeonZostaje else NeonError

            @Composable
            fun CloudSyncActionButton(modifier: Modifier = Modifier) {
                OutlinedButton(
                    onClick = {
                        when {
                            signedInCloudAccount.isNullOrBlank() || requiresGoogleConnectForSync -> triggerGoogleCloudConnect()
                            hasPermissionError -> {
                                hasPermissionError = false
                                syncReconnectNonce++
                                syncCloudNow(silentIfNotSignedIn = false)
                            }
                            else -> syncCloudNow(silentIfNotSignedIn = false)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cloudAccent.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = modifier
                        .height(48.dp)
                        .shimmerLoading(isLoading = isSyncingCloud)
                        .testTag("gate_cloud_status_button")
                ) {
                    if (effectivelyLive && !isSyncingCloud) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(NeonZostaje, CircleShape)
                                .pulseLoading(isPulsing = true, minScale = 0.8f, maxScale = 1.3f, durationMillis = 900)
                        )
                        Spacer(Modifier.width(5.dp))
                    } else {
                        Icon(
                            imageVector = when {
                                isSyncingCloud -> Icons.Filled.Sync
                                hasPermissionError -> Icons.Filled.CloudOff
                                isNetworkOnline && signedInCloudAccount != null -> Icons.Filled.CloudDone
                                else -> Icons.Filled.CloudOff
                            },
                            contentDescription = "Status synchronizacji KapiKluska Global",
                            tint = cloudAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = when {
                            isSyncingCloud -> "SYNC"
                            !isNetworkOnline -> "OFFLINE"
                            hasPermissionError -> "PONÓW"
                            effectivelyLive -> "ONLINE"
                            signedInCloudAccount != null -> "ŁĄCZENIE"
                            else -> "OFFLINE"
                        },
                        color = cloudAccent,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactPhoneHeader = maxWidth < 600.dp
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "KapiKluska Global",
                                style = if (isCompactPhoneHeader) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                                fontSize = if (isCompactPhoneHeader) 18.sp else 21.sp,
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$activeUser • ${gateRoleLabel(isAdmin, canManage, canReceive, canDispatch)} • CFS",
                                color = NeonZostaje,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = if (isCompactPhoneHeader) 2 else 1,
                                lineHeight = 13.sp,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!isCompactPhoneHeader) {
                                CloudSyncActionButton()
                            }
                            if (onToggleAudio != null) {
                                IconButton(
                                    onClick = onToggleAudio,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, if (audioEnabled) NeonZostaje.copy(alpha = 0.55f) else BorderDark, RoundedCornerShape(12.dp))
                                        .testTag("gate_audio_toggle_button")
                                ) {
                                    Icon(
                                        imageVector = if (audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                        contentDescription = if (audioEnabled) "Wycisz głos TTS" else "Włącz głos TTS",
                                        tint = if (audioEnabled) NeonZostaje else TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (isCompactPhoneHeader) {
                                IconButton(
                                    onClick = onOpenPrinterConfig,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, if (zebraIp.isNotBlank()) NeonB25.copy(alpha = 0.55f) else BorderDark, RoundedCornerShape(12.dp))
                                        .testTag("gate_printer_config_button")
                                ) {
                                    Icon(Icons.Filled.Print, contentDescription = "Drukarka Zebra", tint = NeonB25, modifier = Modifier.size(18.dp))
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onOpenPrinterConfig,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, BorderDark),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("gate_printer_config_button")
                                ) {
                                    Icon(Icons.Filled.Print, contentDescription = "Drukarka Zebra", tint = NeonB25, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (zebraIp.isNotBlank()) "ZEBRA" else "IP", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            IconButton(
                                onClick = onLogout,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, NeonError.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                    .testTag("gate_logout_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Wyloguj", tint = NeonError, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Real-Time Network, Cloud & Active Online Users Strip in Standalone Mode
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(presenceAccent.copy(alpha = 0.12f))
                                .border(1.dp, presenceAccent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .clickable { showGateOnlineUsersDialog = true }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                                .testTag("gate_header_online_users_pill"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Filled.Group, contentDescription = "Użytkownicy online", tint = presenceAccent, modifier = Modifier.size(13.dp))
                            Text(
                                text = if (isTrulyOnline) "ONLINE: $visibleOnlineCount" else "OFFLINE • 0",
                                color = presenceAccent,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            GateStatusBadge(
                                text = when {
                                    !isNetworkOnline -> "BRAK SIECI (OFFLINE)"
                                    hasPermissionError -> "BRAK UPRAWNIEŃ"
                                    isTrulyOnline -> "FIRESTORE LIVE"
                                    signedInCloudAccount != null -> "ŁĄCZENIE CHMURY..."
                                    else -> "TRYB LOKALNY"
                                },
                                color = when {
                                    !isNetworkOnline -> NeonError
                                    hasPermissionError -> NeonError
                                    isTrulyOnline -> NeonZostaje
                                    else -> NeonWc
                                },
                                isPulsing = isTrulyOnline
                            )
                        }
                        if (isCompactPhoneHeader) {
                            CloudSyncActionButton()
                        }
                    }
                }
            }
        }

        // 1-Tap Online Cloud Connect Banner whenever KapiKluska Global is offline OR anonymous session hit permission error
        AnimatedVisibility(
            visible = signedInCloudAccount.isNullOrBlank() || requiresGoogleConnectForSync,
            enter = expandVertically() + fadeIn(tween(180)),
            exit = shrinkVertically() + fadeOut(tween(140))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NeonWc.copy(alpha = 0.12f))
                    .border(1.dp, NeonWc.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = NeonWc,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (requiresGoogleConnectForSync) {
                            "WYMAGANE KONTO GOOGLE DO SYNCHRONIZACJI"
                        } else {
                            "TRYB LOKALNY — BRAK SYNCHRONIZACJI LIVE"
                        },
                        color = NeonWc,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (requiresGoogleConnectForSync) {
                            "Sesja anonimowa nie ma dostępu do chmury. Połącz konto Google, aby wznowić LIVE."
                        } else {
                            "Połącz konto Google, aby włączyć chmurę KapiKluska Global w czasie rzeczywistym."
                        },
                        color = TextSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    enabled = !isConnectingCloud,
                    onClick = { triggerGoogleCloudConnect() },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gate_banner_connect_google")
                ) {
                    Text(
                        text = if (isConnectingCloud) "..." else "POŁĄCZ",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (!hasAnyAccess) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                GateSectionCard(
                    title = "BRAK UPRAWNIEŃ DO KAPIKLUSKA GLOBAL",
                    subtitle = "Konto $activeUser nie ma przypisanej roli operacyjnej.",
                    accent = NeonError
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = NeonError, modifier = Modifier.size(20.dp))
                        Text(
                            "Poproś administratora o przypisanie roli PRZYJĘCIE, WYDANIE lub KIEROWNIK.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (showStandaloneHeader) {
                        Button(
                            onClick = onLogout,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25, contentColor = DarkBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) { Text("WRÓĆ DO LOGOWANIA", fontWeight = FontWeight.Bold) }
                    }
                }
            }
            return@Column
        }

        // Operational KPI strip: readable 3×2 on phones and a single row on wide screens.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .uhdGlassSurface(shape = RoundedCornerShape(13.dp), accentColor = NeonB25)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val columns = GateLayoutBreakpoints.headerMetricColumnCount(maxWidth.value)
            val metrics = listOf(
                Triple("PRZES.", stats.openDeliveries, NeonWc),
                Triple("NA STANIE", stats.stagingUnits, NeonZostaje),
                Triple("KIEROWCY", stats.activeDrivers, NeonPaton),
                Triple("ALERTY", stats.agingAlertUnits + stats.delayedDeliveries, if (stats.agingAlertUnits + stats.delayedDeliveries > 0) NeonWc else TextMuted),
                Triple("ZABLOK.", stats.blockedUnits, if (stats.blockedUnits > 0) NeonError else TextMuted),
                Triple("ZAŁAD.", stats.openDispatches, NeonB10)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                metrics.chunked(columns).forEach { rowMetrics ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowMetrics.forEach { (label, value, color) ->
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                GateStatChip(label, value, color)
                            }
                        }
                        repeat(columns - rowMetrics.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Status Feedback Banner (HUD Reticle + Shimmer + AnimatedContent + Inline Live Telemetry)
        val bannerAccent = if (isErrorMessage) NeonError else if (isRealtimeConnected) NeonZostaje else NeonB25
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .uhdGlassSurface(
                    shape = RoundedCornerShape(11.dp),
                    accentColor = bannerAccent,
                    highlighted = isErrorMessage
                )
                .shimmerLoading(isLoading = isSyncingCloud || busy)
        ) {
            HudReticleCornerOverlay(
                accentColor = bannerAccent,
                cornerLength = 8.dp,
                strokeWidth = 1.25.dp,
                modifier = Modifier.matchParentSize()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = message to isErrorMessage,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(
                            initialScale = 0.98f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        )) togetherWith fadeOut(tween(120))
                    },
                    modifier = Modifier.weight(1f),
                    label = "gateStatusBannerText"
                ) { (msgText, isErr) ->
                    Text(
                        text = msgText,
                        color = if (isErr) NeonError else TextSecondary,
                        fontSize = 11.sp,
                        maxLines = if (isErr) 3 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isErrorMessage && (hasPermissionError || !lastCloudSyncError.isNullOrBlank()) && !signedInCloudAccount.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(
                        enabled = !isSyncingCloud,
                        onClick = {
                            hasPermissionError = false
                            syncReconnectNonce++
                            syncCloudNow(silentIfNotSignedIn = false)
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, NeonError.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("gate_banner_retry_sync")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Ponów synchronizację", tint = NeonError, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PONÓW", color = NeonError, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                if (!showStandaloneHeader) {
                    Spacer(Modifier.width(6.dp))
                    val inlineLive = isNetworkOnline && (isRealtimeConnected || cloudConnectionStatus == "LIVE") && !signedInCloudAccount.isNullOrBlank() && !hasPermissionError
                    val inlineCount = if (inlineLive) activeUsersCount else 0
                    GateStatusBadge(
                        text = when {
                            !isNetworkOnline -> "OFFLINE • 0"
                            hasPermissionError -> "BRAK UPRAWNIEŃ"
                            inlineLive -> "ONLINE • $inlineCount"
                            !signedInCloudAccount.isNullOrBlank() -> "ŁĄCZENIE • $inlineCount"
                            else -> "OFFLINE • 0"
                        },
                        color = if (inlineLive) NeonZostaje else if (isNetworkOnline && !signedInCloudAccount.isNullOrBlank() && !hasPermissionError) NeonWc else NeonError,
                        isPulsing = inlineLive
                    )
                }
                if (stats.pendingSyncCount > 0 || isSyncingCloud) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSyncingCloud) "SYNC..." else "OUTBOX:${stats.pendingSyncCount}",
                        color = if (signedInCloudAccount != null) NeonB25 else NeonWc,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (!showStandaloneHeader && onToggleAudio != null) {
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = onToggleAudio,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("gate_inline_audio_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (audioEnabled) "Wycisz głos TTS" else "Włącz głos TTS",
                            tint = if (audioEnabled) NeonZostaje else TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        BackHandler(
            enabled = selectedTab != GateTab.DASHBOARD &&
                scannerTarget == null &&
                previewPhoto == null &&
                inspectedTrace == null &&
                blockDialogUnit == null &&
                !showGateOnlineUsersDialog
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (audioEnabled) onPlayTone?.invoke("TAP")
            selectedTab = GateTab.DASHBOARD
        }

        // Luminous Golden-Amber Telemetry Header Bar (Obsidian + Gold Ultra-HD Finish)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(
                            GlobalAmberGold.copy(alpha = 0.25f),
                            GlobalAmberGold,
                            GlobalAmberBright,
                            GlobalAmberGold,
                            GlobalAmberGold.copy(alpha = 0.25f)
                        )
                    )
                )
                .opticalSweepSheen(enabled = true, accentColor = GlobalAmberBright, cycleDurationMillis = 5200)
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .uhdGlassSurface(shape = RoundedCornerShape(15.dp), accentColor = GlobalAmberGold)
                .padding(5.dp)
        ) {
            // Three readable columns on phones, six compact tabs on wide tablets.
            // This keeps every primary GATE destination visible without horizontal scrolling.
            val columns = GateLayoutBreakpoints.navigationColumnCount(maxWidth.value)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                GateTab.entries.chunked(columns).forEachIndexed { rowIndex, rowTabs ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        rowTabs.forEachIndexed { columnIndex, tab ->
                            val index = rowIndex * columns + columnIndex
                            val isSelected = selectedTab == tab
                            val tabInteraction = remember(tab) { MutableInteractionSource() }
                            val tabBgTop by animateColorAsState(
                                targetValue = if (isSelected) GlobalAmberBright else Color.Transparent,
                                animationSpec = tween(180),
                                label = "gateTabBgTop_${tab.name}"
                            )
                            val tabBgBottom by animateColorAsState(
                                targetValue = if (isSelected) GlobalAmberGold else Color.Transparent,
                                animationSpec = tween(180),
                                label = "gateTabBgBottom_${tab.name}"
                            )
                            val tabBorderColor by animateColorAsState(
                                targetValue = if (isSelected) GlobalAmberBright else Color.Transparent,
                                animationSpec = tween(180),
                                label = "gateTabBorder_${tab.name}"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .tactilePressScale(tabInteraction, pressedScale = 0.96f)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(
                                        androidx.compose.ui.graphics.Brush.verticalGradient(
                                            listOf(tabBgTop, tabBgBottom)
                                        )
                                    )
                                    .border(
                                        width = if (isSelected) 1.dp else 0.dp,
                                        color = tabBorderColor,
                                        shape = RoundedCornerShape(11.dp)
                                    )
                                    .clickable(
                                        interactionSource = tabInteraction,
                                        indication = androidx.compose.foundation.LocalIndication.current
                                    ) {
                                        if (selectedTab != tab) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (audioEnabled) onPlayTone?.invoke("TAP")
                                            selectedTab = tab
                                        }
                                    }
                                    .padding(horizontal = 7.dp, vertical = 5.dp)
                                    .testTag("gate_tab_${tab.name.lowercase()}"),
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "%02d".format(index + 1),
                                    color = if (isSelected) DarkBackground.copy(alpha = 0.72f) else TextMuted,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                Text(
                                    text = tab.title,
                                    color = if (isSelected) DarkBackground else TextPrimary,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                                    maxLines = 2,
                                    lineHeight = 12.sp,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat(columns - rowTabs.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Persistent section context prevents operators losing orientation after switching tabs.
        AnimatedContent(
            targetState = Triple(selectedTab, deliveryModeFilter, registryViewMode),
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(120))
            },
            label = "gateSectionContext"
        ) { (tabState, delivFilter, regViewMode) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(shape = RoundedCornerShape(13.dp), accentColor = GlobalAmberGold)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = tabState.title,
                    color = GlobalAmberGold,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.4.sp
                )
                Text(
                    text = when (tabState) {
                        GateTab.DASHBOARD -> "Podsumowanie operacji • alerty • priorytety zmiany"
                        GateTab.DELIVERIES -> when (delivFilter) {
                            GateDeliveryModeFilter.EXPORT_CFS -> "EKSPORT CFS • przyjęcie, dokumenty i jednostki"
                            GateDeliveryModeFilter.IMPORT_DEVANNING -> "ROZFORMOWANIA • rozładunek i rejestracja jednostek"
                            GateDeliveryModeFilter.ALL -> "Rejestr dostaw • eksport i rozformowania"
                        }
                        GateTab.DISPATCHES -> "ZAŁADUNKI / WYDANIA • kompletacja, skanowanie i zamknięcie"
                        GateTab.REGISTRY -> when (regViewMode) {
                            GateRegistryViewMode.STOCK_TABLE -> "STANY MAGAZYNOWE • lokalizacja i status każdej jednostki"
                            GateRegistryViewMode.MOVEMENT_SCHEDULE -> "HARMONOGRAM • rampy, sloty i obciążenie"
                            GateRegistryViewMode.UNIT_CARDS -> "KARTOTEKA E-BRAMY • szczegóły i identyfikowalność"
                        }
                        GateTab.DRIVERS -> "KIEROWCY • odprawa, obecność i obsługa ramp"
                        GateTab.TEAM_AND_LOG -> "ZESPÓŁ I AUDYT • role, zdarzenia i historia operacji"
                    },
                    color = TextSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = {
                val forward = targetState.ordinal >= initialState.ordinal
                (fadeIn(tween(190)) + slideInHorizontally(tween(210)) { fullW ->
                    if (forward) (fullW / 18).coerceAtLeast(16) else -(fullW / 18).coerceAtLeast(16)
                }) togetherWith (fadeOut(tween(130)) + slideOutHorizontally(tween(150)) { fullW ->
                    if (forward) -(fullW / 24).coerceAtLeast(12) else (fullW / 24).coerceAtLeast(12)
                })
            },
            modifier = Modifier.weight(1f),
            label = "gateTabContentTransition"
        ) { currentTab ->
            when (currentTab) {
                GateTab.DASHBOARD -> GateDashboardTab(
                    deliveries = deliveries,
                    dispatches = dispatches,
                    allUnits = allUnits,
                    onOpenExportDeliveries = {
                        deliveryModeFilter = GateDeliveryModeFilter.EXPORT_CFS
                        selectedTab = GateTab.DELIVERIES
                    },
                    onOpenImportDevanning = {
                        deliveryModeFilter = GateDeliveryModeFilter.IMPORT_DEVANNING
                        selectedTab = GateTab.DELIVERIES
                    },
                    onOpenDispatches = {
                        selectedTab = GateTab.DISPATCHES
                    },
                    onOpenStockTable = {
                        registryViewMode = GateRegistryViewMode.STOCK_TABLE
                        selectedTab = GateTab.REGISTRY
                    },
                    onOpenSchedule = {
                        registryViewMode = GateRegistryViewMode.MOVEMENT_SCHEDULE
                        selectedTab = GateTab.REGISTRY
                    },
                    onSelectDelivery = { delivery ->
                        deliveryModeFilter = if (delivery.kind == GateDeliveryKind.EXPORT) {
                            GateDeliveryModeFilter.EXPORT_CFS
                        } else {
                            GateDeliveryModeFilter.IMPORT_DEVANNING
                        }
                        selectAndFocusDelivery(delivery)
                    }
                )

                GateTab.DELIVERIES -> GateDeliveriesTab(
                    deliveries = deliveries,
                    dispatches = dispatches,
                    allUnits = allUnits,
                    selectedDelivery = selectedDelivery,
                    units = units,
                    photos = photos,
                    photosByDelivery = photosByDelivery,
                    modeFilter = deliveryModeFilter,
                    onModeFilterChange = { deliveryModeFilter = it },
                    canReceive = canReceive,
                    canModifyBlock = canModifyBlock,
                    busy = busy,
                    scannedCodeInput = scannedReceiveCode,
                    onScannedCodeConsumed = { scannedReceiveCode = "" },
                    onSelectDelivery = { delivery ->
                        selectedDelivery = delivery
                        scope.launch {
                            units = withContext(Dispatchers.IO) { store.listUnits(delivery.id) }
                            photos = withContext(Dispatchers.IO) { store.listDeliveryPhotos(delivery.id) }
                        }
                    },
                    onCreateDelivery = { ref, kind, supplier, plannedUnits, weightKg, alley, notes, plannedAt, ramp, slotStart, slotEnd,
                                         principal, bookingRef, fileHbl, shipper, consignee, etd, originKind, adrUnCode, sealNumbers ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                store.createDelivery(
                                    reference = ref,
                                    kind = kind,
                                    supplier = supplier,
                                    plannedUnits = plannedUnits,
                                    grossWeightKg = weightKg,
                                    alley = alley,
                                    notes = notes,
                                    plannedAt = plannedAt,
                                    operatorName = activeUser,
                                    ramp = ramp,
                                    slotStartTime = slotStart,
                                    slotEndTime = slotEnd,
                                    principal = principal,
                                    bookingRef = bookingRef,
                                    fileHbl = fileHbl,
                                    shipper = shipper,
                                    consignee = consignee,
                                    etd = etd,
                                    originKind = originKind,
                                    adrUnCode = adrUnCode,
                                    sealNumbers = sealNumbers
                                )
                            }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    selectedDelivery = result.value
                                    postStatus("Zapisano przesyłkę ${result.value.reference}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
                            }
                        }
                    },
                    onAssignDeliverySlot = { deliveryId, ramp, slotStart, slotEnd ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.assignDeliverySlot(deliveryId, ramp, slotStart, slotEnd, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    selectedDelivery = res.value
                                    postStatus("Zarezerwowano slot na rampie $ramp.")
                                    emitAudioFeedback("SUCCESS", "Zarezerwowano slot na rampie $ramp.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(res.message, isError = true)
                                    emitAudioFeedback("ERROR", res.message)
                                }
                            }
                        }
                    },
                    onConfirmArrival = { deliveryId, ramp ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.confirmArrival(deliveryId, ramp, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    postStatus("Potwierdzono podstawienie • Rampa: $ramp")
                                    emitAudioFeedback("SUCCESS", "Potwierdzono podstawienie na rampę $ramp.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onCloseDelivery = { deliveryId ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.closeDelivery(deliveryId, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    postStatus("Zakończono obsługę przesyłki ${result.value.reference}.")
                                    emitAudioFeedback("COMPLETE", "Zamknięto przesyłkę ${result.value.reference}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onAddUnit = { deliveryId, code, type, len, wid, hei, origin, pkgCount, grossKg, loc, seal ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                store.addUnit(
                                    deliveryId = deliveryId,
                                    scannedExternalCode = code,
                                    unitType = type,
                                    lengthCm = len,
                                    widthCm = wid,
                                    heightCm = hei,
                                    operatorName = activeUser,
                                    origin = origin,
                                    packageCount = pkgCount,
                                    grossWeightKg = grossKg,
                                    location = loc,
                                    sealNumber = seal
                                )
                            }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    val locLabel = result.value.location.ifBlank { "strefa" }
                                    postStatus("Zarejestrowano jednostkę ${result.value.externalCode} ($locLabel).")
                                    emitAudioFeedback("SUCCESS", "Przyjęto kod ${result.value.externalCode}, alejka $locLabel.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    val isDup = result.message.contains("już", ignoreCase = true)
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback(if (isDup) "DUPLICATE" else "ERROR", result.message)
                                }
                            }
                        }
                    },
                    onRemoveUnit = { unitId ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.removeStagingUnit(unitId, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    postStatus("Usunięto jednostkę z bufora przesyłki.")
                                    emitAudioFeedback("SUCCESS", "Usunięto jednostkę z bufora.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onBlockUnit = { unit -> blockDialogUnit = unit },
                    onUnblockUnit = { unit -> handleUnblockUnit(unit) },
                    onScanUnitCode = { requestCameraBarcodeScanner(GateScannerTarget.RECEIVE_UNIT) },
                    onPhotoTileClick = { category ->
                        val cur = selectedDelivery
                        if (cur == null) return@GateDeliveriesTab
                        if (cur.closedAt != null || !canReceive) {
                            val existingPhoto = photos.firstOrNull { it.category == category }
                            if (existingPhoto != null) previewPhoto = existingPhoto
                            else postStatus("Przesyłka jest zamknięta lub brak uprawnień do dodawania zdjęć.", isError = true)
                        } else if (cur.arrivedAt == null) {
                            postStatus("Najpierw potwierdź podstawienie auta na rampę, aby dodać zdjęcie (${category.label}).", isError = true)
                        } else {
                            photoSourceDialogCategory = category
                        }
                    },
                    onOpenEditDossier = { editDossierDelivery = it },
                    onOpenAdminReport = { adminReportDelivery = it },
                    onOpenCirReport = { cirDialogDelivery = it },
                    onOpenAdrDialog = { adrDialogDelivery = it },
                    onOpenRelocateDialog = { relocateDialogDelivery = it },
                    onOpenUnitSealDialog = { sealDialogUnit = it },
                    onPreviewPhoto = { previewPhoto = it },
                    onInspectUnit = { openUnitTrace(it) },
                    onPrintUnitLabel = { unit, delivery -> triggerPrintUnit(unit, delivery) }
                )

                GateTab.DISPATCHES -> GateDispatchesTab(
                    dispatches = dispatches,
                    deliveries = deliveries,
                    allUnits = allUnits,
                    availableStagingUnits = availableStagingUnits,
                    activeDispatchId = activeDispatchId,
                    activeDispatchUnits = activeDispatchUnits,
                    lastLoadOutcome = lastDispatchScanOutcome,
                    reopenHistory = reopenHistory,
                    allReopenHistory = allReopenHistory,
                    canDispatch = canDispatch,
                    canManage = canManage,
                    busy = busy,
                    scannedCreateCode = scannedDispatchCreateCode,
                    scannedLoadCode = scannedDispatchLoadCode,
                    onScannedCreateCodeConsumed = { scannedDispatchCreateCode = "" },
                    onScannedLoadCodeConsumed = { scannedDispatchLoadCode = "" },
                    onSelectActiveDispatch = { id ->
                        activeDispatchId = id
                        lastDispatchScanOutcome = null
                        scope.launch {
                            activeDispatchUnits = if (id == null) emptyList() else withContext(Dispatchers.IO) { store.listDispatchUnits(id) }
                        }
                    },
                    onCreateDispatch = { ref, vehicle, driver, codes, ramp, slotStart, slotEnd ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                store.createDispatch(ref, vehicle, driver, codes, activeUser, ramp, slotStart, slotEnd)
                            }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    postStatus("Utworzono wydanie ${result.value.reference} (${result.value.unitCount} jedn.).")
                                    emitAudioFeedback("SUCCESS", "Utworzono wydanie ${result.value.reference}, ${result.value.unitCount} jednostek.")
                                    refresh(overrideActiveDispatchId = result.value.id)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onScanForDispatch = { dispatchId, code ->
                        busy = true
                        scope.launch {
                            val outcome = withContext(Dispatchers.IO) { store.verifyAndLoadForDispatch(dispatchId, code, activeUser) }
                            busy = false
                            lastDispatchScanOutcome = outcome
                            postStatus(outcome.message, isError = !outcome.isSuccess)
                            speakDispatchOutcome(outcome)
                            if (outcome.isSuccess) {
                                refresh(overrideActiveDispatchId = dispatchId)
                                syncCloudNow(silentIfNotSignedIn = true)
                            }
                        }
                    },
                    onCompleteDispatch = { dispatchId ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.completeDispatch(dispatchId, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    lastDispatchScanOutcome = null
                                    postStatus("Zamknięto wydanie — załadunek kompletny.")
                                    emitAudioFeedback("COMPLETE", "Zamknięto wydanie. Załadunek kontenera kompletny.")
                                    refresh(overrideActiveDispatchId = null)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onPrintDispatchManifest = { disp -> triggerPrintDispatchManifest(disp) },
                    onSelectReopenDispatch = { dispatch ->
                        scope.launch {
                            reopenHistory = if (dispatch == null) emptyList() else withContext(Dispatchers.IO) { store.listDispatchReopenHistory(dispatch.id) }
                        }
                    },
                    onReopenDispatch = { dispatchId, reason ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.reopenDispatch(dispatchId, reason, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    postStatus("Wydanie ponownie otwarte — wymagane ponowne skanowanie.")
                                    emitAudioFeedback("DUPLICATE", "Wydanie ponownie otwarte. Wymagane ponowne skanowanie.")
                                    refresh(overrideActiveDispatchId = dispatchId)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> {
                                    postStatus(result.message, isError = true)
                                    emitAudioFeedback("ERROR", result.message)
                                }
                            }
                        }
                    },
                    onRequestScanForCreate = { requestCameraBarcodeScanner(GateScannerTarget.DISPATCH_CREATE) },
                    onRequestScanForLoad = { requestCameraBarcodeScanner(GateScannerTarget.DISPATCH_LOAD) }
                )

                GateTab.REGISTRY -> GateRegistryTab(
                    viewMode = registryViewMode,
                    onViewModeChange = { registryViewMode = it },
                    deliveries = deliveries,
                    dispatches = dispatches,
                    allUnits = allUnits,
                    units = registryUnits,
                    photosByDelivery = photosByDelivery,
                    searchQuery = registryQuery,
                    unitFilter = registryFilter,
                    canModifyBlock = canModifyBlock,
                    busy = busy,
                    zebraIp = zebraIp,
                    onSearchQueryChange = { registryQuery = it },
                    onUnitFilterChange = { registryFilter = it },
                    onScanForSearch = { requestCameraBarcodeScanner(GateScannerTarget.REGISTRY_SEARCH) },
                    onInspectUnit = { openUnitTrace(it) },
                    onSelectDelivery = { selectAndFocusDelivery(it) },
                    onSelectDispatch = { disp ->
                        activeDispatchId = disp.id
                        selectedTab = GateTab.DISPATCHES
                        scope.launch {
                            activeDispatchUnits = withContext(Dispatchers.IO) { store.listDispatchUnits(disp.id) }
                        }
                    },
                    onPreviewPhoto = { previewPhoto = it },
                    onBlockUnit = { unit -> blockDialogUnit = unit },
                    onUnblockUnit = { unit -> handleUnblockUnit(unit) },
                    onPrintUnitLabel = { unit, delivery -> triggerPrintUnit(unit, delivery) },
                    onOpenPrinterConfig = onOpenPrinterConfig,
                    onExportCsv = {
                        busy = true
                        scope.launch {
                            val exportResult = withContext(Dispatchers.IO) {
                                runCatching { GateCsvExporter.exportReportCsv(context, store) }
                            }
                            busy = false
                            exportResult.onSuccess { file ->
                                val shareIntent = GateCsvExporter.buildShareIntent(context, file)
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Eksport raportu KapiKluska Global CSV"))
                                }.onFailure {
                                    postStatus("Zapisano raport CSV w pamięci cache: ${file.name}")
                                }
                                postStatus("Wygenerowano raport CSV: ${file.name}")
                            }.onFailure { err ->
                                postStatus("Błąd eksportu CSV: ${err.message}", isError = true)
                            }
                        }
                    },
                    onExportPdf = {
                        busy = true
                        scope.launch {
                            val exportResult = withContext(Dispatchers.IO) {
                                runCatching { GatePdfExporter.exportReportPdf(context, store, activeUser) }
                            }
                            busy = false
                            exportResult.onSuccess { file ->
                                val shareIntent = GatePdfExporter.buildShareIntent(context, file)
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, "Eksport raportu KapiKluska Global PDF"))
                                }.onFailure {
                                    postStatus("Zapisano raport PDF w pamięci cache: ${file.name}")
                                }
                                postStatus("Wygenerowano raport PDF: ${file.name}")
                            }.onFailure { err ->
                                postStatus("Błąd eksportu PDF: ${err.message}", isError = true)
                            }
                        }
                    }
                )

                GateTab.DRIVERS -> GateDriversTab(
                    drivers = drivers,
                    deliveries = deliveries,
                    dispatches = dispatches,
                    canReceive = canReceive,
                    busy = busy,
                    onCheckInDriver = { name, comp, plate, phone, badge, delId, dispId, notes ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.checkInDriver(name, comp, plate, phone, badge, delId, dispId, notes, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    postStatus("Zameldowano kierowcę ${res.value.name} (${res.value.licensePlate}).")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onAssignDriverToRamp = { driverId, ramp, delId ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.assignDriverToRamp(driverId, ramp, delId, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    postStatus("Kierowca skierowany na rampę $ramp.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onBlockDriver = { driverId, reason ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                store.blockDriver(driverId, reason, activeUser)
                            }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    postStatus("Zablokowano kierowcę.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onCheckOutDriver = { driverId ->
                        busy = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) { store.checkOutDriver(driverId, activeUser) }
                            busy = false
                            when (res) {
                                is GateResult.Success -> {
                                    postStatus("Zatwierdzono wyjście kierowcy.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
                            }
                        }
                    },
                    onMessage = { postStatus(it) }
                )

                GateTab.TEAM_AND_LOG -> GateTeamAndLogTab(
                    isAdmin = isAdmin,
                    users = users,
                    roleAssignments = roleAssignments,
                    auditEvents = auditEvents,
                    kpiMetrics = kpiMetrics,
                    cloudSyncSummary = cloudSyncSummary,
                    onConnectGoogleAccount = { triggerGoogleCloudConnect() },
                    onDisconnectGoogleAccount = {
                        scope.launch {
                            performGoogleSignOut(context)
                            isRealtimeConnected = false
                            lastRealtimeEventAt = null
                            postStatus("Rozłączono konto Google — KapiKluska Global działa w trybie lokalnym.")
                        }
                    },
                    onSyncCloudNow = { syncCloudNow(silentIfNotSignedIn = false) },
                    onAssignRoles = onAssignRoles,
                    onMessage = { postStatus(it) }
                )
            }
        }
    }

    // Categorized Photo Capture Chooser Dialog (Aparat vs Galeria)
    val chosenPhotoCategory = photoSourceDialogCategory
    if (chosenPhotoCategory != null) {
        val existingInCategory = photos.firstOrNull { it.category == chosenPhotoCategory }
        AlertDialog(
            onDismissRequest = { photoSourceDialogCategory = null },
            containerColor = SurfaceDark,
            title = {
                Text(chosenPhotoCategory.label.uppercase(), color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Wybierz źródło zdjęcia dla przesyłki ${selectedDelivery?.reference.orEmpty()}:",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Button(
                        onClick = {
                            photoSourceDialogCategory = null
                            requestCameraPhotoCapture(chosenPhotoCategory)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_take_photo_button")
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("ZRÓB ZDJĘCIE APARATEM", fontWeight = FontWeight.ExtraBold)
                    }
                    OutlinedButton(
                        onClick = {
                            photoSourceDialogCategory = null
                            pendingPhotoCategory = chosenPhotoCategory
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_pick_photo_button")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = NeonB25, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("WYBIERZ Z GALERII", color = NeonB25, fontWeight = FontWeight.Bold)
                    }
                    if (existingInCategory != null) {
                        TextButton(
                            onClick = {
                                photoSourceDialogCategory = null
                                previewPhoto = existingInCategory
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("PODGLĄD OSTATNIEGO ZDJĘCIA W TEJ KATEGORII", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { photoSourceDialogCategory = null }) { Text("ANULUJ", color = TextMuted) }
            }
        )
    }

    // KapiKluska Global Operational Dialogs
    editDossierDelivery?.let { target ->
        GateEditDossierDialog(
            delivery = target,
            onDismiss = { editDossierDelivery = null },
            onSave = { principal, bookingRef, fileHbl, shipper, consignee, etd, originKind, sealNumbers, supplier, plannedUnits, grossWeightKg, notes ->
                editDossierDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.updateDeliveryDossier(
                            deliveryId = target.id,
                            principal = principal,
                            bookingRef = bookingRef,
                            fileHbl = fileHbl,
                            shipper = shipper,
                            consignee = consignee,
                            etd = etd,
                            originKind = originKind,
                            sealNumbers = sealNumbers,
                            supplier = supplier,
                            plannedUnits = plannedUnits,
                            grossWeightKg = grossWeightKg,
                            notes = notes,
                            operatorName = activeUser
                        )
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus("Zaktualizowano kartotekę przesyłki ${res.value.reference}.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> postStatus(res.message, isError = true)
                    }
                }
            }
        )
    }

    adrDialogDelivery?.let { target ->
        GateAdrDialog(
            delivery = target,
            onDismiss = { adrDialogDelivery = null },
            onSaveAdr = { unCode, adrClass, packingGroup, adrNotes ->
                adrDialogDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.updateDeliveryAdr(target.id, unCode, adrClass, packingGroup, adrNotes, activeUser)
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus(if (res.value.hasAdr) "Zapisano dane ADR (${res.value.formatAdrBadge()})." else "Usunięto oznaczenie ADR.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> postStatus(res.message, isError = true)
                    }
                }
            }
        )
    }

    cirDialogDelivery?.let { target ->
        GateCirReportDialog(
            delivery = target,
            onDismiss = { cirDialogDelivery = null },
            onSaveCir = { cirStatus, cirNotes ->
                cirDialogDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.updateDeliveryCir(target.id, cirStatus, cirNotes, activeUser)
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus("Zapisano raport C.I.R. dla ${res.value.reference}.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> postStatus(res.message, isError = true)
                    }
                }
            }
        )
    }

    adminReportDelivery?.let { target ->
        GateAdminReportDialog(
            delivery = target,
            units = units,
            photos = photos,
            onDismiss = { adminReportDelivery = null },
            onConfirmSendReport = { reportNote ->
                adminReportDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.sendDeliveryAdminReport(target.id, activeUser, reportNote)
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus("Raport przekazany do administracji. 100.00 % (${res.value.reference})")
                            emitAudioFeedback("COMPLETE", "Raport 100 procent przekazany do administracji.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            emitAudioFeedback("ERROR", res.message)
                        }
                    }
                }
            }
        )
    }

    relocateDialogDelivery?.let { target ->
        val stagingCount = units.count { it.state == GateUnitState.IN_STAGING }
        GateRelocateDeliveryDialog(
            delivery = target,
            stagingUnitsCount = stagingCount,
            onDismiss = { relocateDialogDelivery = null },
            onConfirmRelocate = { newLocation, applyToUnits ->
                relocateDialogDelivery = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.relocateDeliveryAndUnits(target.id, newLocation, applyToUnits, activeUser)
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            selectedDelivery = res.value
                            postStatus("Zmieniono lokację przesyłki ${res.value.reference} na ${res.value.alley}.")
                            emitAudioFeedback("SUCCESS", "Zmieniono strefę na ${res.value.alley}.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            emitAudioFeedback("ERROR", res.message)
                        }
                    }
                }
            }
        )
    }

    sealDialogUnit?.let { targetUnit ->
        GateUnitSealDialog(
            unit = targetUnit,
            defaultLocation = selectedDelivery?.alley.orEmpty(),
            onDismiss = { sealDialogUnit = null },
            onSave = { sealNumber, location, packageCount, grossWeightKg, origin ->
                sealDialogUnit = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        store.updateUnitSealAndLocation(
                            unitId = targetUnit.id,
                            sealNumber = sealNumber,
                            location = location,
                            packageCount = packageCount,
                            grossWeightKg = grossWeightKg,
                            origin = origin,
                            operatorName = activeUser
                        )
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            postStatus("Zapisano plombę i parametry palety ${res.value.externalCode}.")
                            emitAudioFeedback("SUCCESS", "Zapisano plombę i parametry.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            emitAudioFeedback("ERROR", res.message)
                        }
                    }
                }
            }
        )
    }

    val activeScannerTarget = scannerTarget
    if (activeScannerTarget != null) {
        val activeDispatchForProgress = dispatches.firstOrNull { it.id == activeDispatchId }
        val progressBadgeText = when (activeScannerTarget) {
            GateScannerTarget.DISPATCH_LOAD -> activeDispatchForProgress?.let { "${it.loadedCount}/${it.unitCount}" }
            GateScannerTarget.RECEIVE_UNIT -> selectedDelivery?.let { "${it.actualUnits}/${it.plannedUnits}" }
            else -> null
        }
        GateScannerDialog(
            title = "SKANER E-BRAMY • KAPIKLUSKA GLOBAL",
            subtitle = when (activeScannerTarget) {
                GateScannerTarget.RECEIVE_UNIT -> "Zeskanuj kod E-Bramy (1 kod = 1 paleta / karton)"
                GateScannerTarget.DISPATCH_CREATE -> "Dodaj kolejne kody E-Bramy do nowego wydania"
                GateScannerTarget.DISPATCH_LOAD -> "Skanuj i weryfikuj załadunek na kontener / TIR"
                GateScannerTarget.REGISTRY_SEARCH -> "Wyszukaj jednostkę w rejestrze E-Bramy"
            },
            continuousCapable = activeScannerTarget != GateScannerTarget.REGISTRY_SEARCH,
            defaultContinuousMode = activeScannerTarget == GateScannerTarget.DISPATCH_LOAD || activeScannerTarget == GateScannerTarget.DISPATCH_CREATE,
            feedback = scannerFeedback,
            progressBadge = progressBadgeText,
            onCodeScanned = { code, isContinuous ->
                val clean = code.trim()
                if (clean.isBlank()) return@GateScannerDialog
                when (activeScannerTarget) {
                    GateScannerTarget.RECEIVE_UNIT -> {
                        val curDel = selectedDelivery
                        if (isContinuous && curDel != null && curDel.arrivedAt != null && curDel.closedAt == null) {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    store.addUnit(
                                        deliveryId = curDel.id,
                                        scannedExternalCode = clean,
                                        unitType = "PALETA",
                                        lengthCm = null,
                                        widthCm = null,
                                        heightCm = null,
                                        operatorName = activeUser,
                                        location = curDel.alley
                                    )
                                }
                                when (res) {
                                    is GateResult.Success -> {
                                        scannerFeedback = GateScannerFeedback(
                                            code = clean,
                                            status = GateScannerStatus.OK,
                                            message = "Dodano paletę w alejce ${curDel.alley}",
                                            progressLabel = "${curDel.actualUnits + 1}/${curDel.plannedUnits}"
                                        )
                                        postStatus("Zarejestrowano ${res.value.externalCode} (${curDel.alley}).")
                                        emitAudioFeedback("SUCCESS", "Dodano kod $clean, alejka ${curDel.alley}.")
                                        refresh()
                                        syncCloudNow(silentIfNotSignedIn = true)
                                    }
                                    is GateResult.Error -> {
                                        val isDup = res.message.contains("już", ignoreCase = true)
                                        scannerFeedback = GateScannerFeedback(
                                            code = clean,
                                            status = if (isDup) GateScannerStatus.DUPLICATE else GateScannerStatus.ERROR,
                                            message = res.message
                                        )
                                        emitAudioFeedback(if (isDup) "DUPLICATE" else "ERROR", res.message)
                                    }
                                }
                            }
                        } else {
                            scannedReceiveCode = clean
                            scannerTarget = null
                            emitAudioFeedback("SUCCESS", "Zeskanowano kod $clean")
                        }
                    }

                    GateScannerTarget.DISPATCH_CREATE -> {
                        scannedDispatchCreateCode = if (scannedDispatchCreateCode.isBlank()) {
                            clean
                        } else {
                            "$scannedDispatchCreateCode,$clean"
                        }
                        scannerFeedback = GateScannerFeedback(
                            code = clean,
                            status = GateScannerStatus.OK,
                            message = "Dodano kod E-Bramy do listy nowego wydania"
                        )
                        emitAudioFeedback("SUCCESS", "Dodano kod $clean")
                        if (!isContinuous) scannerTarget = null
                    }

                    GateScannerTarget.DISPATCH_LOAD -> {
                        val dispId = activeDispatchId
                        if (dispId == null) {
                            scannedDispatchLoadCode = clean
                            scannerTarget = null
                            emitAudioFeedback("ERROR", "Wybierz aktywne wydanie przed skanowaniem.")
                        } else {
                            scope.launch {
                                val outcome = withContext(Dispatchers.IO) {
                                    store.verifyAndLoadForDispatch(dispId, clean, activeUser)
                                }
                                lastDispatchScanOutcome = outcome
                                scannerFeedback = GateScannerFeedback(
                                    code = clean,
                                    status = when (outcome.verdict) {
                                        GateDispatchScanVerdict.LOADED_OK -> GateScannerStatus.OK
                                        GateDispatchScanVerdict.DUPLICATE_LOADED,
                                        GateDispatchScanVerdict.UNASSIGNED_IN_STAGING -> GateScannerStatus.DUPLICATE
                                        GateDispatchScanVerdict.WRONG_DISPATCH,
                                        GateDispatchScanVerdict.BLOCKED,
                                        GateDispatchScanVerdict.UNKNOWN_CODE -> GateScannerStatus.ERROR
                                    },
                                    message = outcome.message,
                                    progressLabel = if (outcome.totalCount > 0) "${outcome.loadedCount}/${outcome.totalCount}" else ""
                                )
                                postStatus(outcome.message, isError = !outcome.isSuccess)
                                speakDispatchOutcome(outcome)
                                if (outcome.isSuccess) {
                                    refresh(overrideActiveDispatchId = dispId)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                if (!isContinuous) scannerTarget = null
                            }
                        }
                    }

                    GateScannerTarget.REGISTRY_SEARCH -> {
                        registryQuery = clean
                        emitAudioFeedback("SUCCESS", "Wyszukano kod $clean")
                        scannerTarget = null
                    }
                }
            },
            onDismiss = {
                scannerFeedback = null
                scannerTarget = null
            }
        )
    }

    val currentPreviewPhoto = previewPhoto
    if (currentPreviewPhoto != null) {
        val deliveryForPhoto = deliveries.firstOrNull { it.id == currentPreviewPhoto.deliveryId }
        val canDeletePhoto = canReceive && deliveryForPhoto?.closedAt == null
        GatePhotoPreviewDialog(
            photo = currentPreviewPhoto,
            canDelete = canDeletePhoto,
            onEnsureLocalFile = { photoToFetch -> syncRepo.ensurePhotoLocalFile(store, photoToFetch) },
            onDelete = {
                previewPhoto = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        val deleted = store.deleteDeliveryPhoto(currentPreviewPhoto.id, activeUser)
                        if (deleted is GateResult.Success) {
                            deleteGatePhotoFile(context, deleted.value.relativePath)
                        }
                        deleted
                    }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            postStatus("Usunięto zdjęcie dokumentacji.")
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            refresh()
                        }
                    }
                }
            },
            onDismiss = { previewPhoto = null }
        )
    }

    val currentTrace = inspectedTrace
    if (currentTrace != null) {
        val deliveryForTrace = deliveries.firstOrNull { it.id == currentTrace.unit.deliveryId }
        GateUnitTraceDialog(
            trace = currentTrace,
            canModifyBlock = canModifyBlock,
            onToggleBlockUnit = {
                if (currentTrace.unit.state == GateUnitState.BLOCKED) {
                    handleUnblockUnit(currentTrace.unit)
                } else {
                    blockDialogUnit = currentTrace.unit
                }
            },
            onPreviewPhoto = { photo -> previewPhoto = photo },
            onPrintLabel = {
                inspectedTrace = null
                triggerPrintUnit(currentTrace.unit, deliveryForTrace)
            },
            onOpenDelivery = {
                inspectedTrace = null
                if (deliveryForTrace != null) {
                    selectAndFocusDelivery(deliveryForTrace)
                }
            },
            onDismiss = { inspectedTrace = null }
        )
    }

    val currentBlockTarget = blockDialogUnit
    if (currentBlockTarget != null) {
        GateBlockUnitDialog(
            unit = currentBlockTarget,
            onConfirmBlock = { reason ->
                blockDialogUnit = null
                busy = true
                scope.launch {
                    val res = withContext(Dispatchers.IO) { store.blockUnit(currentBlockTarget.id, reason, activeUser) }
                    busy = false
                    when (res) {
                        is GateResult.Success -> {
                            postStatus("Zablokowano jednostkę ${res.value.externalCode}.")
                            emitAudioFeedback("DUPLICATE", "Zablokowano jednostkę ${res.value.externalCode}.")
                            if (inspectedTrace?.unit?.id == currentBlockTarget.id) {
                                inspectedTrace = withContext(Dispatchers.IO) { store.getUnitTrace(currentBlockTarget.id) }
                            }
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> {
                            postStatus(res.message, isError = true)
                            emitAudioFeedback("ERROR", res.message)
                        }
                    }
                }
            },
            onDismiss = { blockDialogUnit = null }
        )
    }

    if (showGateOnlineUsersDialog) {
        val isTrulyOnline = isNetworkOnline && !signedInCloudAccount.isNullOrBlank() && (isRealtimeConnected || cloudConnectionStatus == "LIVE") && !hasPermissionError
        val activeDbName = remember(context) {
            runCatching { FirestoreDatabaseProvider.getActiveDatabaseName(context) }.getOrDefault("—")
        }
        AlertDialog(
            onDismissRequest = { showGateOnlineUsersDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Group, contentDescription = null, tint = if (isTrulyOnline) NeonZostaje else NeonError)
                    Text("STATUS SIECI I DIAGNOSTYKA CHMURY", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isNetworkOnline) "Sieć urządzenia: ONLINE" else "Sieć urządzenia: OFFLINE (Brak połączenia)",
                        color = if (isNetworkOnline) NeonZostaje else NeonError,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Sesja Firebase: ${syncRepo.currentAuthDiagnosticLabel()}",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "Baza Firestore: $activeDbName",
                        color = TextMuted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    )
                    if (!lastCloudSyncError.isNullOrBlank()) {
                        Text(
                            text = "Ostatni komunikat: $lastCloudSyncError",
                            color = NeonError,
                            fontSize = 10.5.sp
                        )
                    }
                    Text(
                        text = "Użytkowników online: ${if (isTrulyOnline) activeUsersCount else 0}",
                        color = NeonB25,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    if (!isTrulyOnline || onlineUsers.isEmpty()) {
                        Text(
                            text = if (!isNetworkOnline) "Brak internetu — praca w trybie offline SQLite."
                            else "Brak aktywnych sesji w chmurze lub oczekiwanie na synchronizację.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    } else {
                        val now = System.currentTimeMillis()
                        onlineUsers.forEach { u ->
                            val agoSec = ((now - u.lastActive) / 1000L).coerceAtLeast(0L)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SurfaceVariantDark, RoundedCornerShape(8.dp))
                                    .border(1.dp, NeonZostaje.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(u.username, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(if (agoSec <= 5L) "teraz" else "${agoSec}s temu", color = NeonZostaje, fontSize = 10.sp)
                            }
                        }
                    }
                }
            },
            dismissButton = {
                if (syncRepo.isAnonymousSession() || !syncRepo.hasAuthenticatedSession()) {
                    TextButton(onClick = {
                        showGateOnlineUsersDialog = false
                        triggerGoogleCloudConnect()
                    }) {
                        Text("POŁĄCZ GOOGLE", color = NeonZostaje, fontWeight = FontWeight.Bold)
                    }
                } else {
                    TextButton(onClick = {
                        showGateOnlineUsersDialog = false
                        hasPermissionError = false
                        syncReconnectNonce++
                        syncCloudNow(silentIfNotSignedIn = false)
                    }) {
                        Text("ODŚWIEŻ SYNC", color = NeonZostaje, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGateOnlineUsersDialog = false }) {
                    Text("ZAMKNIJ", color = NeonB25, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }
}

@Composable
internal fun GateStatChip(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(label, color = TextMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun GateStatChip(label: String, count: Int, color: Color) {
    val animatedCount by animateIntAsState(
        targetValue = count,
        animationSpec = tween(durationMillis = 280),
        label = "gateStatChip_$label"
    )
    GateStatChip(label = label, value = animatedCount.toString(), color = color)
}

private fun gateRoleLabel(
    isAdmin: Boolean,
    canManage: Boolean,
    canReceive: Boolean,
    canDispatch: Boolean
): String = when {
    isAdmin -> "ADMINISTRATOR"
    canManage -> "KIEROWNIK"
    canReceive && canDispatch -> "PRZYJĘCIE + WYDANIE"
    canReceive -> "PRZYJĘCIE"
    canDispatch -> "WYDANIE"
    else -> "BRAK RÓL"
}
