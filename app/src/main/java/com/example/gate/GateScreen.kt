package com.example.gate

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.attemptSilentGoogleSignIn
import com.example.ui.performGoogleSignIn
import com.example.ui.performGoogleSignOut
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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
    zebraIp: String = "",
    onOpenPrinterConfig: () -> Unit = {},
    onPrintUnitLabel: (code: String, unitType: String, sector: String, weightKg: Double?, note: String) -> Unit = { _, _, _, _, _ -> },
    onPrintDispatchManifest: (dispatch: GateDispatch, units: List<GateDispatchUnitItem>) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val store = remember(context) { GateStore(context) }
    val syncRepo = remember(context) { GateCloudSyncRepository(context) }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(GateTab.DELIVERIES) }
    var deliveries by remember { mutableStateOf(emptyList<GateDelivery>()) }
    var selectedDelivery by remember { mutableStateOf<GateDelivery?>(null) }
    var units by remember { mutableStateOf(emptyList<GateUnit>()) }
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
    var lastRealtimeEventAt by remember { mutableStateOf<Long?>(null) }
    var lastCloudSyncAt by remember { mutableStateOf<Long?>(null) }
    var lastCloudSyncError by remember { mutableStateOf<String?>(null) }

    var registryQuery by remember { mutableStateOf("") }
    var registryFilter by remember { mutableStateOf(GateUnitFilter.ALL) }
    var registryUnits by remember { mutableStateOf(emptyList<GateUnit>()) }

    var message by remember {
        mutableStateOf(
            if (syncRepo.isSignedInNonAnonymous()) "GATE ONLINE — łączenie synchronizacji w czasie rzeczywistym..."
            else "GATE gotowy — połącz konto Google, aby włączyć tryb LIVE w czasie rzeczywistym."
        )
    }
    var isErrorMessage by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    // Camera scanner, photo preview, quarantine block & trace dialogs
    var scannerTarget by remember { mutableStateOf<GateScannerTarget?>(null) }
    var scannedReceiveCode by remember { mutableStateOf("") }
    var scannedDispatchCreateCode by remember { mutableStateOf("") }
    var scannedDispatchLoadCode by remember { mutableStateOf("") }
    var previewPhoto by remember { mutableStateOf<GatePhoto?>(null) }
    var inspectedTrace by remember { mutableStateOf<GateUnitTrace?>(null) }
    var blockDialogUnit by remember { mutableStateOf<GateUnit?>(null) }

    var pendingCameraAction by remember { mutableStateOf(GateCameraAction.NONE) }
    var pendingCameraTarget by remember { mutableStateOf<GateScannerTarget?>(null) }
    var pendingCameraPhotoFile by remember { mutableStateOf<File?>(null) }
    var pendingCameraPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val canModifyBlock = isAdmin || canReceive || canManage

    fun postStatus(text: String, isError: Boolean = false) {
        message = text
        isErrorMessage = isError
    }

    fun refresh(overrideActiveDispatchId: String? = activeDispatchId) {
        scope.launch {
            val loadedDeliveries = withContext(Dispatchers.IO) { store.listDeliveries() }
            val loadedDispatches = withContext(Dispatchers.IO) { store.listDispatches() }
            val currentDelivery = selectedDelivery?.let { old -> loadedDeliveries.firstOrNull { it.id == old.id } }
            val effectiveActiveDispatchId = overrideActiveDispatchId?.takeIf { id ->
                loadedDispatches.any { it.id == id && it.completedAt == null }
            } ?: loadedDispatches.firstOrNull { it.completedAt == null }?.id

            val stateEnum = when (registryFilter) {
                GateUnitFilter.ALL -> null
                GateUnitFilter.IN_STAGING -> GateUnitState.IN_STAGING
                GateUnitFilter.ASSIGNED_TO_LOAD -> GateUnitState.ASSIGNED_TO_LOAD
                GateUnitFilter.LOADED -> GateUnitState.LOADED
                GateUnitFilter.BLOCKED -> GateUnitState.BLOCKED
            }

            deliveries = loadedDeliveries
            selectedDelivery = currentDelivery
            dispatches = loadedDispatches
            drivers = withContext(Dispatchers.IO) { store.listDrivers() }
            activeDispatchId = effectiveActiveDispatchId
            units = if (currentDelivery == null) emptyList() else withContext(Dispatchers.IO) { store.listUnits(currentDelivery.id) }
            photos = if (currentDelivery == null) emptyList() else withContext(Dispatchers.IO) { store.listDeliveryPhotos(currentDelivery.id) }
            photosByDelivery = withContext(Dispatchers.IO) { store.listPhotosByDeliveryMap() }
            availableStagingUnits = withContext(Dispatchers.IO) { store.listAvailableStagingUnits() }
            activeDispatchUnits = if (effectiveActiveDispatchId == null) emptyList() else withContext(Dispatchers.IO) { store.listDispatchUnits(effectiveActiveDispatchId) }
            reopenHistory = if (effectiveActiveDispatchId == null) emptyList() else withContext(Dispatchers.IO) { store.listDispatchReopenHistory(effectiveActiveDispatchId) }
            allReopenHistory = withContext(Dispatchers.IO) { store.listRecentDispatchReopenHistory() }
            auditEvents = withContext(Dispatchers.IO) { store.listAudit() }
            stats = withContext(Dispatchers.IO) { store.getStats() }
            kpiMetrics = withContext(Dispatchers.IO) { store.getKpiMetrics() }
            registryUnits = withContext(Dispatchers.IO) { store.searchUnits(registryQuery, stateEnum) }
        }
    }

    fun syncCloudNow(silentIfNotSignedIn: Boolean = false) {
        if (isSyncingCloud) return
        if (!syncRepo.isSignedInNonAnonymous()) {
            if (!silentIfNotSignedIn) {
                postStatus("Połącz konto Google, aby włączyć synchronizację chmurową GATE.", isError = true)
            }
            return
        }
        scope.launch {
            isSyncingCloud = true
            lastCloudSyncError = null
            val res = if (silentIfNotSignedIn && isRealtimeConnected) {
                syncRepo.flushOutboxAndPhotos(store)
            } else {
                syncRepo.syncNow(store)
            }
            isSyncingCloud = false
            when (res) {
                is GateResult.Success -> {
                    lastCloudSyncAt = System.currentTimeMillis()
                    lastCloudSyncError = null
                    if (!silentIfNotSignedIn) postStatus(res.value)
                    refresh()
                }
                is GateResult.Error -> {
                    lastCloudSyncError = res.message
                    if (!silentIfNotSignedIn) postStatus(res.message, isError = true)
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
                    postStatus("Połączono konto Google LIVE: ${email ?: "aktywne"}")
                },
                onError = { err ->
                    isConnectingCloud = false
                    postStatus(err, isError = true)
                }
            )
        }
    }

    LaunchedEffect(Unit) {
        refresh()
        if (!syncRepo.isSignedInNonAnonymous()) {
            attemptSilentGoogleSignIn(
                context = context,
                onSuccess = { _, email ->
                    postStatus("Automatycznie połączono z chmurą LIVE: ${email ?: "konto Google"}")
                },
                onUnauthenticated = { /* User can connect via 1-tap LIVE banner */ }
            )
        }
    }

    LaunchedEffect(signedInCloudAccount) {
        if (signedInCloudAccount.isNullOrBlank()) {
            isRealtimeConnected = false
            lastRealtimeEventAt = null
            return@LaunchedEffect
        }

        // 1. Flush any offline outbox changes and perform initial FK-ordered pull
        isSyncingCloud = true
        val initialSync = syncRepo.syncNow(store)
        isSyncingCloud = false
        when (initialSync) {
            is GateResult.Success -> {
                lastCloudSyncAt = System.currentTimeMillis()
                lastCloudSyncError = null
                refresh()
            }
            is GateResult.Error -> {
                lastCloudSyncError = initialSync.message
                postStatus(initialSync.message, isError = true)
                refresh()
            }
        }

        // 2. Attach real-time Firestore snapshot listeners across all 8 GATE collections
        var announcedLive = false
        syncRepo.observeRealtimeUpdates(store).collect { update ->
            isRealtimeConnected = update.isConnected
            if (update.isConnected) {
                lastRealtimeEventAt = update.timestamp
                lastCloudSyncAt = update.timestamp
                lastCloudSyncError = null
                if (!announcedLive) {
                    announcedLive = true
                    postStatus("GATE ONLINE • Synchronizacja LIVE w czasie rzeczywistym aktywna.")
                }
            } else if (!update.errorMessage.isNullOrBlank()) {
                lastCloudSyncError = update.errorMessage
                postStatus(update.errorMessage, isError = true)
            }
            refresh()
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
        if (uri != null && deliveryId != null) {
            scope.launch {
                busy = true
                val result = withContext(Dispatchers.IO) {
                    val relativePath = copyGatePhotoToPrivateStorage(context, uri)
                    if (relativePath == null) GateResult.Error("Nie udało się zapisać skompresowanego zdjęcia.")
                    else store.addDeliveryPhoto(deliveryId, relativePath, "Zdjęcie z galerii", activeUser)
                }
                busy = false
                when (result) {
                    is GateResult.Success -> {
                        postStatus("Dodano skompresowane zdjęcie do dokumentacji.")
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
                    else store.addDeliveryPhoto(deliveryId, relativePath, "Zdjęcie z aparatu", activeUser)
                }
                busy = false
                when (result) {
                    is GateResult.Success -> {
                        postStatus("Zapisano skompresowane zdjęcie JPEG z aparatu.")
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
            postStatus("Brak uprawnienia do aparatu — użyj wpisu ręcznego lub zezwól w ustawieniach.", isError = true)
            return@rememberLauncherForActivityResult
        }
        when (action) {
            GateCameraAction.BARCODE_SCANNER -> scannerTarget = target
            GateCameraAction.TAKE_PHOTO -> launchCameraPhotoInternal()
            GateCameraAction.NONE -> Unit
        }
    }

    fun requestCameraBarcodeScanner(target: GateScannerTarget) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            scannerTarget = target
        } else {
            pendingCameraAction = GateCameraAction.BARCODE_SCANNER
            pendingCameraTarget = target
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestCameraPhotoCapture() {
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
            val res = withContext(Dispatchers.IO) { store.unblockUnit(unit.id, "Odblokowano w GATE", activeUser) }
            busy = false
            when (res) {
                is GateResult.Success -> {
                    postStatus("Odblokowano jednostkę ${res.value.externalCode} do strefy.")
                    inspectedTrace = inspectedTrace?.takeIf { it.unit.id == unit.id }?.let {
                        withContext(Dispatchers.IO) { store.getUnitTrace(unit.id) }
                    }
                    refresh()
                    syncCloudNow(silentIfNotSignedIn = true)
                }
                is GateResult.Error -> postStatus(res.message, isError = true)
            }
        }
    }

    fun triggerPrintUnit(unit: GateUnit, delivery: GateDelivery?) {
        val sector = buildString {
            append(delivery?.alley?.ifBlank { "GATE" } ?: "GATE")
            delivery?.ramp?.takeIf { it.isNotBlank() }?.let { append(" R:$it") }
        }
        val note = "Jednostka ${unit.unitType} • Dostawa ${delivery?.reference ?: unit.deliveryId.take(8)} • ${formatUnitDimensions(unit)}"
        onPrintUnitLabel(unit.externalCode, unit.unitType, sector, delivery?.grossWeightKg, note)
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
        pendingOperations = stats.pendingSyncCount,
        pendingPhotos = photosByDelivery.values.flatten().count { it.syncStatus != GateSyncStatus.SYNCED },
        isSyncing = isSyncingCloud,
        isRealtimeActive = isRealtimeConnected,
        lastRealtimeEventAt = lastRealtimeEventAt,
        lastSyncedAt = lastCloudSyncAt,
        lastError = lastCloudSyncError
    )

    val hasAnyAccess = isAdmin || canReceive || canDispatch || canManage

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .then(if (showStandaloneHeader) Modifier.windowInsetsPadding(WindowInsets.safeDrawing) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showStandaloneHeader) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("GATE / BRAMA", style = MaterialTheme.typography.titleLarge, color = TextPrimary, fontWeight = FontWeight.Black)
                    Text(
                        text = "$activeUser • ${gateRoleLabel(isAdmin, canManage, canReceive, canDispatch)}",
                        color = NeonZostaje,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    val cloudAccent = when {
                        isRealtimeConnected -> NeonZostaje
                        signedInCloudAccount != null -> NeonB25
                        else -> NeonWc
                    }
                    OutlinedButton(
                        onClick = {
                            if (signedInCloudAccount.isNullOrBlank()) triggerGoogleCloudConnect()
                            else syncCloudNow(silentIfNotSignedIn = false)
                        },
                        border = BorderStroke(1.dp, cloudAccent.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("gate_cloud_status_button")
                    ) {
                        if (isRealtimeConnected && !isSyncingCloud) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(NeonZostaje, CircleShape)
                            )
                            Spacer(Modifier.width(5.dp))
                        } else {
                            Icon(
                                imageVector = when {
                                    isSyncingCloud -> Icons.Filled.Sync
                                    signedInCloudAccount != null -> Icons.Filled.CloudDone
                                    else -> Icons.Filled.CloudOff
                                },
                                contentDescription = "Status synchronizacji GATE",
                                tint = cloudAccent,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = when {
                                isSyncingCloud -> "SYNC"
                                isRealtimeConnected -> "LIVE"
                                signedInCloudAccount != null -> "ONLINE"
                                else -> "OFFLINE"
                            },
                            color = cloudAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenPrinterConfig,
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "Drukarka Zebra", tint = NeonB25, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (zebraIp.isNotBlank()) "ZEBRA" else "IP", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onLogout,
                        border = BorderStroke(1.dp, NeonError.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("gate_logout_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Wyloguj", tint = NeonError, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // 1-Tap Online Cloud Connect Banner whenever GATE is running without Google Cloud session
        if (signedInCloudAccount.isNullOrBlank()) {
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
                        text = "TRYB LOKALNY — BRAK SYNCHRONIZACJI LIVE",
                        color = NeonWc,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Połącz konto Google, aby włączyć chmurę w czasie rzeczywistym.",
                        color = TextSecondary,
                        fontSize = 10.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    enabled = !isConnectingCloud,
                    onClick = { triggerGoogleCloudConnect() },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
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
                    title = "BRAK UPRAWNIEŃ DO MODUŁU GATE",
                    subtitle = "Konto $activeUser nie ma przypisanej roli bramowej.",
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

        // Compact KPI Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            GateStatChip("DOST.", stats.openDeliveries, NeonWc)
            GateStatChip("W STREFIE", stats.stagingUnits, NeonZostaje)
            GateStatChip("KIEROWCY", stats.activeDrivers, NeonPaton)
            GateStatChip("ALERTY", stats.agingAlertUnits + stats.delayedDeliveries, if (stats.agingAlertUnits + stats.delayedDeliveries > 0) NeonWc else TextMuted)
            GateStatChip("ZABLOK.", stats.blockedUnits, if (stats.blockedUnits > 0) NeonError else TextMuted)
            GateStatChip("WYDANIA", stats.openDispatches, NeonB10)
        }

        // Status Feedback Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (isErrorMessage) NeonError.copy(alpha = 0.14f) else SurfaceVariantDark)
                .border(1.dp, if (isErrorMessage) NeonError.copy(alpha = 0.55f) else BorderDark, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message,
                    color = if (isErrorMessage) NeonError else TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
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
            }
        }

        // 4 Internal GATE Sub-Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(DarkBackgroundElevated)
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GateTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) SurfaceCardHighlight else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) BorderLight else Color.Transparent,
                            shape = RoundedCornerShape(9.dp)
                        )
                        .clickable { selectedTab = tab }
                        .testTag("gate_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.title,
                        color = if (isSelected) TextPrimary else TextMuted,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (selectedTab) {
                GateTab.DELIVERIES -> GateDeliveriesTab(
                    deliveries = deliveries,
                    dispatches = dispatches,
                    selectedDelivery = selectedDelivery,
                    units = units,
                    photos = photos,
                    photosByDelivery = photosByDelivery,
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
                    onCreateDelivery = { ref, kind, supplier, plannedUnits, weightKg, alley, notes, plannedAt, ramp, slotStart, slotEnd ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                store.createDelivery(
                                    ref, kind, supplier, plannedUnits, weightKg, alley, notes, plannedAt, activeUser, ramp, slotStart, slotEnd
                                )
                            }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    selectedDelivery = result.value
                                    postStatus("Zapisano awizację ${result.value.reference}.")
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
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(res.message, isError = true)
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
                                    postStatus("Potwierdzono przyjazd • Rampa: $ramp")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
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
                                    postStatus("Zamknięto dostawę ${result.value.reference}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
                            }
                        }
                    },
                    onAddUnit = { deliveryId, code, type, len, wid, hei ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                store.addUnit(deliveryId, code, type, len, wid, hei, activeUser)
                            }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    postStatus("Dodano jednostkę ${result.value.externalCode}.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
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
                                    postStatus("Usunięto jednostkę z bufora dostawy.")
                                    refresh()
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
                            }
                        }
                    },
                    onBlockUnit = { unit -> blockDialogUnit = unit },
                    onUnblockUnit = { unit -> handleUnblockUnit(unit) },
                    onScanUnitCode = { requestCameraBarcodeScanner(GateScannerTarget.RECEIVE_UNIT) },
                    onTakePhoto = { requestCameraPhotoCapture() },
                    onPickPhoto = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onPreviewPhoto = { previewPhoto = it },
                    onInspectUnit = { openUnitTrace(it) },
                    onPrintUnitLabel = { unit, delivery -> triggerPrintUnit(unit, delivery) }
                )

                GateTab.DISPATCHES -> GateDispatchesTab(
                    dispatches = dispatches,
                    deliveries = deliveries,
                    availableStagingUnits = availableStagingUnits,
                    activeDispatchId = activeDispatchId,
                    activeDispatchUnits = activeDispatchUnits,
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
                                    refresh(overrideActiveDispatchId = result.value.id)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
                            }
                        }
                    },
                    onScanForDispatch = { dispatchId, code ->
                        busy = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { store.scanForDispatch(dispatchId, code, activeUser) }
                            busy = false
                            when (result) {
                                is GateResult.Success -> {
                                    postStatus("Potwierdzono załadunek: ${result.value.externalCode}")
                                    refresh(overrideActiveDispatchId = dispatchId)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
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
                                    postStatus("Zamknięto wydanie — załadunek kompletny.")
                                    refresh(overrideActiveDispatchId = null)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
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
                                    refresh(overrideActiveDispatchId = dispatchId)
                                    syncCloudNow(silentIfNotSignedIn = true)
                                }
                                is GateResult.Error -> postStatus(result.message, isError = true)
                            }
                        }
                    },
                    onRequestScanForCreate = { requestCameraBarcodeScanner(GateScannerTarget.DISPATCH_CREATE) },
                    onRequestScanForLoad = { requestCameraBarcodeScanner(GateScannerTarget.DISPATCH_LOAD) }
                )

                GateTab.REGISTRY -> GateRegistryTab(
                    deliveries = deliveries,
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
                                    context.startActivity(Intent.createChooser(shareIntent, "Eksport raportu GATE CSV"))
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
                                    context.startActivity(Intent.createChooser(shareIntent, "Eksport raportu GATE PDF"))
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
                            postStatus("Rozłączono konto Google — GATE działa w trybie lokalnym.")
                        }
                    },
                    onSyncCloudNow = { syncCloudNow(silentIfNotSignedIn = false) },
                    onAssignRoles = onAssignRoles,
                    onMessage = { postStatus(it) }
                )
            }
        }
    }

    val activeScannerTarget = scannerTarget
    if (activeScannerTarget != null) {
        GateScannerDialog(
            title = "SKANER KODU E-BRAMY",
            subtitle = when (activeScannerTarget) {
                GateScannerTarget.RECEIVE_UNIT -> "Zeskanuj kod przyjmowanej jednostki"
                GateScannerTarget.DISPATCH_CREATE -> "Dodaj kod do nowego wydania"
                GateScannerTarget.DISPATCH_LOAD -> "Potwierdź fizyczny załadunek"
                GateScannerTarget.REGISTRY_SEARCH -> "Wyszukaj jednostkę w rejestrze"
            },
            onCodeScanned = { code ->
                val clean = code.trim()
                when (activeScannerTarget) {
                    GateScannerTarget.RECEIVE_UNIT -> scannedReceiveCode = clean
                    GateScannerTarget.DISPATCH_CREATE -> scannedDispatchCreateCode = clean
                    GateScannerTarget.DISPATCH_LOAD -> scannedDispatchLoadCode = clean
                    GateScannerTarget.REGISTRY_SEARCH -> registryQuery = clean
                }
                scannerTarget = null
            },
            onDismiss = { scannerTarget = null }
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
                    selectedDelivery = deliveryForTrace
                    selectedTab = GateTab.DELIVERIES
                    scope.launch {
                        units = withContext(Dispatchers.IO) { store.listUnits(deliveryForTrace.id) }
                        photos = withContext(Dispatchers.IO) { store.listDeliveryPhotos(deliveryForTrace.id) }
                    }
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
                            if (inspectedTrace?.unit?.id == currentBlockTarget.id) {
                                inspectedTrace = withContext(Dispatchers.IO) { store.getUnitTrace(currentBlockTarget.id) }
                            }
                            refresh()
                            syncCloudNow(silentIfNotSignedIn = true)
                        }
                        is GateResult.Error -> postStatus(res.message, isError = true)
                    }
                }
            },
            onDismiss = { blockDialogUnit = null }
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
    GateStatChip(label = label, value = count.toString(), color = color)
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
