package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AwbValidator
import com.example.data.AwbValidationResult
import com.example.data.FirestoreRepository
import com.example.data.GateUserRoleEntry
import com.example.data.PackageModel
import com.example.data.PackageOfflineSnapshotMerger
import com.example.data.StagedItem
import com.example.data.WarehouseLogEntry
import com.example.data.sync.FirestoreWriteOpEntity
import com.example.data.sync.RoomFirestoreSyncQueueRepository
import com.example.service.TextToSpeechHelper
import com.example.util.FileImportHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScanStatus(
    val title: String = "CZEKAM NA SKAN",
    val detail: String = "Zeskanuj kod kreskowy AWB lub wpisz go ręcznie.",
    val dest: String = "",
    val isError: Boolean = false,
    val timestamp: String = "",
    val colliScanned: Int = 0,
    val colliTotal: Int = 0,
    val awb: String = "",
    val actionType: String = "NONE"
)

data class ScanHistoryEntry(
    val awb: String,
    val dest: String,
    val time: String,
    val type: String
)

data class SystemTestResult(
    val name: String,
    val status: String, // "PASS", "FAIL", "RUNNING"
    val detail: String
)

/**
 * Presence heartbeat is scoped to an active warehouse operator session, not merely
 * to a persisted Firebase device session.
 */
internal fun shouldSendPresenceHeartbeat(
    operatorLoggedIn: Boolean,
    networkOnline: Boolean,
    cloudSessionActive: Boolean,
    firestoreAvailable: Boolean
): Boolean = operatorLoggedIn && networkOnline && cloudSessionActive && firestoreAvailable

/**
 * A Google account is accepted as an operator identity only when the current Firebase user
 * is non-anonymous, has the Google provider, has a verified email, and matches the supplied
 * email. A display name containing "Google" is never an authentication credential.
 */
internal fun hasMatchingGoogleFirebaseSession(
    isAnonymous: Boolean,
    emailVerified: Boolean,
    providerIds: List<String>,
    firebaseEmail: String?,
    requestedEmail: String?
): Boolean {
    val currentEmail = firebaseEmail?.trim()?.takeIf { it.isNotBlank() } ?: return false
    val requested = requestedEmail?.trim()?.takeIf { it.isNotBlank() } ?: return false
    return !isAnonymous &&
        emailVerified &&
        providerIds.any { it == "google.com" } &&
        currentEmail.equals(requested, ignoreCase = true)
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FirestoreRepository()
    private val syncQueueRepository = RoomFirestoreSyncQueueRepository(application)
    private val packageSyncMutex = Mutex()
    private val auxiliarySyncMutex = Mutex()
    private val ttsHelper = TextToSpeechHelper(application)
    private val connectivityManager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _networkAvailable = MutableStateFlow(checkNetworkAvailable())
    private var connectivityCallbackRegistered = false
    private val connectivityCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val wasAvailable = _networkAvailable.value
            val nowAvailable = checkNetworkAvailable()
            _networkAvailable.value = nowAvailable
            if (!wasAvailable && nowAvailable) {
                viewModelScope.launch {
                    syncQueueRepository.resetBackoffForReconnect()
                    if (isCloudActive()) {
                        repository.refreshAuthToken(forceRefresh = true)
                        restoreVerifiedGoogleSession(forceTokenRefresh = true, autoEnterIfLoggedOut = false)
                        pushCurrentDevicePresence()
                    }
                    syncPendingLocalPackages()
                    flushAuxiliaryQueues()
                }
            }
        }
        override fun onLost(network: Network) {
            val nowAvailable = checkNetworkAvailable()
            _networkAvailable.value = nowAvailable
            if (!nowAvailable) {
                _firestoreServerConfirmed.value = false
                onlineUsersList.value = emptyList()
                activeUsersCount.value = 0
            }
        }
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val wasAvailable = _networkAvailable.value
            val nowAvailable = checkNetworkAvailable()
            _networkAvailable.value = nowAvailable
            if (!nowAvailable) {
                _firestoreServerConfirmed.value = false
                onlineUsersList.value = emptyList()
                activeUsersCount.value = 0
            } else if (!wasAvailable) {
                viewModelScope.launch {
                    syncQueueRepository.resetBackoffForReconnect()
                    if (isCloudActive()) {
                        repository.refreshAuthToken(forceRefresh = true)
                        restoreVerifiedGoogleSession(forceTokenRefresh = true, autoEnterIfLoggedOut = false)
                        pushCurrentDevicePresence()
                    }
                    syncPendingLocalPackages()
                    flushAuxiliaryQueues()
                }
            }
        }
    }

    private fun checkNetworkAvailable(): Boolean {
        val manager = connectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun refreshNetworkStatus(): Boolean {
        val online = checkNetworkAvailable()
        _networkAvailable.value = online
        if (!online) {
            _firestoreServerConfirmed.value = false
            onlineUsersList.value = emptyList()
            activeUsersCount.value = 0
        }
        return online
    }

    // User & Cloud Status
    val isNetworkOnline: StateFlow<Boolean> = _networkAvailable.asStateFlow()
    private val _firestoreServerConfirmed = MutableStateFlow(false)
    val isFirestoreServerConfirmed: StateFlow<Boolean> = _firestoreServerConfirmed.asStateFlow()

    val activeUser = MutableStateFlow("Użytkownik")
    val userEmail = MutableStateFlow<String?>(null)
    val isLoggedIn = MutableStateFlow(false)
    val isAdminState = MutableStateFlow(false)
    val allowedUsers = MutableStateFlow<Set<String>>(setOf("Użytkownik", "Użytkownik2", "Uzytkownik", "Uzytkownik2", "MAG-01"))
    val isCloudOnline = MutableStateFlow(application.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE).getBoolean("is_cloud_online", true))
    val onlineUsersList = MutableStateFlow<List<com.example.data.ActiveUserPresence>>(emptyList())
    val activeUsersCount = MutableStateFlow(0)
    val isSyncing = MutableStateFlow(false)
    val packageSyncStatus = MutableStateFlow("Gotowe")
    private var packageSyncScheduled = false
    val gateRolesRevision = MutableStateFlow(0)
    val carrierScanFilter = MutableStateFlow("ALL") // "ALL", "DHL", "FEDEX"

    fun setCarrierScanFilter(filter: String) {
        carrierScanFilter.value = filter
        speak(when (filter) {
            "DHL" -> "Filtr DHL aktywny"
            "FEDEX" -> "Filtr FedEx aktywny"
            else -> "Tryb automatyczny"
        })
    }

    fun setUserEmail(email: String?) {
        userEmail.value = email
        prefs.edit().putString("active_user_email", email ?: "").apply()
    }

    suspend fun restoreVerifiedGoogleSession(
        forceTokenRefresh: Boolean = true,
        autoEnterIfLoggedOut: Boolean = true,
        preferredOperatorAlias: String? = null
    ): Boolean {
        val evaluation = com.example.data.DeviceAuthManager.evaluateCurrentSession(
            firestore = repository.db,
            forceTokenRefresh = forceTokenRefresh
        )
        if (!evaluation.isVerifiedGoogle) {
            return false
        }

        val email = evaluation.email?.trim().orEmpty()
        if (email.isNotBlank()) {
            setUserEmail(email)
        }

        val explicitLogout = prefs.getBoolean("explicit_logout", false)
        if (autoEnterIfLoggedOut && explicitLogout) {
            isAdminState.value = evaluation.isAdmin
            return false
        }

        val resolvedName = preferredOperatorAlias?.trim()?.takeIf { it.isNotBlank() }
            ?: evaluation.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: prefs.getString("active_user", null)?.trim()?.takeIf {
                it.isNotBlank() && !it.equals("Użytkownik", ignoreCase = true)
            }
            ?: email.substringBefore("@").ifBlank { "Operator" }

        activeUser.value = resolvedName
        isAdminState.value = evaluation.isAdmin
        isLoggedIn.value = true
        prefs.edit()
            .putString("active_user", resolvedName)
            .putString("active_user_email", email)
            .putBoolean("is_logged_in", true)
            .putBoolean("explicit_logout", false)
            .apply()

        if (isCloudActive() && _networkAvailable.value) {
            pushCurrentDevicePresence()
        }
        return true
    }

    fun isExplicitlyLoggedOut(): Boolean = prefs.getBoolean("explicit_logout", false)

    fun enterWorkspaceWithVerifiedGoogle(operatorAlias: String? = null): String? {
        val user = com.example.data.DeviceAuthManager.currentGoogleUser()
            ?: return "Wymagane logowanie zweryfikowanym kontem Google (Firebase Authentication)."

        val email = user.email?.trim().orEmpty()
        setUserEmail(email)
        val cleanAlias = operatorAlias?.trim()?.takeIf { it.isNotBlank() }
        val allowed = allowedUsers.value
        val displayOperator = when {
            cleanAlias != null && allowed.any { it.equals(cleanAlias, ignoreCase = true) } ->
                allowed.first { it.equals(cleanAlias, ignoreCase = true) }
            cleanAlias != null -> cleanAlias
            !user.displayName.isNullOrBlank() -> user.displayName!!.trim()
            else -> email.substringBefore("@").ifBlank { "Operator" }
        }

        val primaryAdmin = com.example.data.DeviceAuthManager.isPrimaryAdminEmail(
            email = email,
            emailVerified = user.isEmailVerified,
            providerIds = user.providerData.mapNotNull { it.providerId },
            isAnonymous = user.isAnonymous
        )

        activeUser.value = displayOperator
        isAdminState.value = primaryAdmin
        isLoggedIn.value = true
        prefs.edit()
            .putString("active_user", displayOperator)
            .putString("active_user_email", email)
            .putBoolean("is_logged_in", true)
            .putBoolean("explicit_logout", false)
            .apply()

        addAuditLog("LOGIN", "Zalogowano konto Google: $email (operator: $displayOperator)")
        speak("Zalogowano, $displayOperator")
        viewModelScope.launch {
            restoreVerifiedGoogleSession(
                forceTokenRefresh = _networkAvailable.value,
                autoEnterIfLoggedOut = false,
                preferredOperatorAlias = displayOperator
            )
        }
        return null
    }

    fun onAppForegroundResume() {
        val online = refreshNetworkStatus()
        viewModelScope.launch {
            val user = com.example.data.DeviceAuthManager.currentGoogleUser() ?: return@launch
            if (online) {
                repository.refreshAuthToken(forceRefresh = true)
                restoreVerifiedGoogleSession(forceTokenRefresh = false, autoEnterIfLoggedOut = false)
                syncQueueRepository.resetBackoffForReconnect()
                pushCurrentDevicePresence()
                syncPendingLocalPackages()
                flushAuxiliaryQueues()
            } else if (!isExplicitlyLoggedOut()) {
                isLoggedIn.value = true
                if (!user.email.isNullOrBlank()) setUserEmail(user.email)
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun establishTestSessionForUnitTests(
        username: String,
        email: String = DEFAULT_WORKSPACE_EMAIL,
        isAdmin: Boolean = false
    ) {
        val cleanName = username.trim().ifBlank { "Operator" }
        if (email.isNotBlank()) setUserEmail(email)
        activeUser.value = cleanName
        isAdminState.value = isAdmin
        isLoggedIn.value = true
        prefs.edit()
            .putString("active_user", cleanName)
            .putBoolean("is_logged_in", true)
            .putBoolean("explicit_logout", false)
            .apply()
    }

    fun addAllowedUser(newUser: String): Boolean {
        if (!isAdmin()) return false
        val clean = newUser.trim()
        if (clean.isBlank()) return false
        val updated = allowedUsers.value + clean
        allowedUsers.value = updated
        prefs.edit().putString("allowed_users", updated.joinToString(",")).apply()
        addAuditLog("ADMIN_USER_MGMT", "Dodano użytkownika do systemu: $clean")
        if (isCloudActive()) {
            val currentRoles = gateRolesFor(clean)
            viewModelScope.launch {
                syncQueueRepository.enqueueGateUserRole(clean, currentRoles, devicePresenceId)
                if (_networkAvailable.value) {
                    flushAuxiliaryQueues()
                }
            }
        }
        return true
    }

    fun removeAllowedUser(userToRemove: String): Boolean {
        if (!isAdmin()) return false
        val updated = allowedUsers.value.filter { !it.equals(userToRemove, ignoreCase = true) }.toSet()
        allowedUsers.value = updated
        prefs.edit().putString("allowed_users", updated.joinToString(",")).apply()
        addAuditLog("ADMIN_USER_MGMT", "Usunięto użytkownika z systemu: $userToRemove")
        return true
    }

    // Track Firebase authentication independently from the local warehouse operator login.
    // Switching Google accounts (or signing out) restarts PACZKI listeners without an app restart.
    private val cloudAuthUid: StateFlow<String?> = repository.authStateFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.currentAuthenticatedUid())

    private fun isCloudActive(): Boolean = isCloudOnline.value && !cloudAuthUid.value.isNullOrBlank()

    // State Flows
    // PACZKI local state is persisted separately from the Firestore SDK cache. This protects
    // operator changes made while the app is explicitly in local-only mode across process death.
    private val localPackagesPrefs = application.getSharedPreferences("dta_warehouse_packages", Context.MODE_PRIVATE)
    private val _localInbound = MutableStateFlow(readStoredLocalPackages("local_inbound_packages_v1"))
    private val _localHistory = MutableStateFlow(readStoredLocalPackages("local_history_packages_v1"))
    // Keep a separate last-server-acknowledged snapshot: local cache rows remain available
    // when the operator switches back to explicit offline mode.
    private val _localAcknowledged = MutableStateFlow(readStoredLocalPackages("local_acknowledged_packages_v1"))

    private val allPackages: StateFlow<List<PackageModel>> = combine(_localInbound, _localHistory) { inbound, history ->
        inbound + history
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        _localInbound.value + _localHistory.value
    )

    val inboundPackages: StateFlow<List<PackageModel>> = allPackages
        .map { packages -> packages.filter { it.historyTime.isNullOrBlank() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, _localInbound.value)

    val historyPackages: StateFlow<List<PackageModel>> = allPackages
        .map { packages -> packages.filter { !it.historyTime.isNullOrBlank() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, _localHistory.value)

    val pendingLocalPackageSyncCount: StateFlow<Int> = combine(
        syncQueueRepository.packagesPendingCount,
        _localInbound,
        _localHistory,
        _localAcknowledged
    ) { queuedOps, inbound, history, acknowledged ->
        val current = (inbound + history).associateBy { it.id }
        val serverBaseline = acknowledged.associateBy { it.id }
        val baselineDiff = current.count { (id, pkg) -> serverBaseline[id] != pkg } + serverBaseline.keys.count { it !in current }
        maxOf(queuedOps, baselineDiff)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private fun readStoredLocalPackages(key: String): List<PackageModel> {
        val raw = localPackagesPrefs.getString(key, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(PackageModel(
                        id = item.optString("id", ""),
                        awb = item.optString("awb", ""),
                        colli = if (item.has("colli") && !item.isNull("colli")) item.optInt("colli") else null,
                        weight = if (item.has("weight") && !item.isNull("weight")) item.optDouble("weight") else null,
                        scanned = item.optInt("scanned", 0),
                        status = item.optString("status", "ZOSTAJE"),
                        dest = item.optString("dest", "BRAK"),
                        dateIn = item.optString("dateIn", ""),
                        historyTime = if (item.has("historyTime") && !item.isNull("historyTime")) item.optString("historyTime") else null,
                        source = item.optString("source", "MANUAL"),
                        colliSource = item.optString("colliSource", "NONE"),
                        weightSource = item.optString("weightSource", "NONE")
                    ))
                }
            }
        } catch (error: Exception) {
            Log.e("PackageLocalStore", "Nie udało się odczytać lokalnej bazy PACZKI ($key)", error)
            emptyList()
        }
    }

    private fun encodeStoredLocalPackages(packages: List<PackageModel>): String = JSONArray().apply {
        packages.forEach { pkg ->
            put(JSONObject().apply {
                put("id", pkg.id)
                put("awb", pkg.awb)
                put("colli", pkg.colli ?: JSONObject.NULL)
                put("weight", pkg.weight ?: JSONObject.NULL)
                put("scanned", pkg.scanned)
                put("status", pkg.status)
                put("dest", pkg.dest)
                put("dateIn", pkg.dateIn)
                put("historyTime", pkg.historyTime ?: JSONObject.NULL)
                put("source", pkg.source)
                put("colliSource", pkg.colliSource)
                put("weightSource", pkg.weightSource)
            })
        }
    }.toString()
    // Staging list for imports/OCR
    private val _stagingList = MutableStateFlow<List<StagedItem>>(emptyList())
    val stagingList: StateFlow<List<StagedItem>> = _stagingList.asStateFlow()

    // Scan Status & History
    private val _scanStatus = MutableStateFlow(ScanStatus())
    val scanStatus: StateFlow<ScanStatus> = _scanStatus.asStateFlow()

    private val _recentScanHistory = MutableStateFlow<List<ScanHistoryEntry>>(emptyList())
    val recentScanHistory: StateFlow<List<ScanHistoryEntry>> = _recentScanHistory.asStateFlow()

    // Processing animations state flows for visual feedback
    val isScanProcessing = MutableStateFlow(false)
    val isReportProcessing = MutableStateFlow(false)
    val isGeneratingAuditPdf = MutableStateFlow(false)
    val isSendingReportEmail = MutableStateFlow(false)

    // Audit Logs Stream for Warehouse Verification & Background Buffer
    private val _auditLogs = MutableStateFlow<List<WarehouseLogEntry>>(emptyList())
    val auditLogs: StateFlow<List<WarehouseLogEntry>> = _auditLogs.asStateFlow()
    private val auditLogBuffer = java.util.concurrent.ConcurrentLinkedQueue<WarehouseLogEntry>()

    // API Key & Cloud Diagnostics Status
    val apiKeyStatus: StateFlow<String> = combine(isCloudOnline, cloudAuthUid) { cloudEnabled, uid ->
        when {
            !cloudEnabled -> "TYLKO LOKALNIE"
            uid.isNullOrBlank() -> "WYMAGA SESJI FIREBASE"
            else -> "SESJA FIREBASE AKTYWNA"
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        if (!isCloudOnline.value) "TYLKO LOKALNIE"
        else if (repository.isAvailable()) "SESJA FIREBASE AKTYWNA" else "WYMAGA SESJI FIREBASE"
    )

    val cloudConnectionStatus: StateFlow<String> = combine(
        isCloudOnline,
        cloudAuthUid,
        _networkAvailable,
        _firestoreServerConfirmed
    ) { enabled, uid, network, serverConfirmed ->
        when {
            !enabled -> "OFFLINE"
            !network -> "NO_NETWORK"
            uid.isNullOrBlank() -> "AUTH_REQUIRED"
            !serverConfirmed -> "RECONNECTING"
            else -> "LIVE"
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        when {
            !isCloudOnline.value -> "OFFLINE"
            !_networkAvailable.value -> "NO_NETWORK"
            cloudAuthUid.value.isNullOrBlank() -> "AUTH_REQUIRED"
            else -> "RECONNECTING"
        }
    )

    // SharedPreferences Persistence for API Keys & Settings
    private val prefs = application.getSharedPreferences("dta_warehouse_settings", Context.MODE_PRIVATE)
    private val credentialVault = com.example.util.CredentialVault(application)
    private val secureVault = com.example.util.SecureVault(application)
    val installationIdentity: com.example.data.InstallationIdentitySnapshot by lazy {
        com.example.data.DeviceInstallationIdentity.getSnapshot(application)
    }
    val devicePresenceId: String by lazy {
        installationIdentity.installationId
    }
    private suspend fun pushCurrentDevicePresence() {
        repository.updateUserPresence(
            username = activeUser.value,
            deviceId = devicePresenceId,
            identity = installationIdentity,
            connectionState = cloudConnectionStatus.value,
            syncState = packageSyncStatus.value,
            pendingCount = pendingLocalPackageSyncCount.value
        )
    }
    val allowOpenAiVisionFallback = MutableStateFlow(prefs.getBoolean("allow_openai_vision_fallback", false))

    // Toggles & Settings
    val audioEnabled = MutableStateFlow(true)
    val voiceMode = MutableStateFlow("short") // "short" or "long"
    val ttsMode = MutableStateFlow("AUTO")    // "AUTO", "ONLINE", "OFFLINE"
    val multiColliStepByStep = MutableStateFlow(prefs.getBoolean("multi_colli_step_by_step", true))
    val openAiKey = MutableStateFlow("")
    val openAiModel = MutableStateFlow("tts-1")
    val openAiVoice = MutableStateFlow("nova")
    val geminiApiKey = MutableStateFlow("")
    val isTestingGeminiKey = MutableStateFlow(false)
    val geminiTestResult = MutableStateFlow<String?>(null)
    val isTestingOpenAiKey = MutableStateFlow(false)
    val openAiTestResult = MutableStateFlow<String?>(null)

    // IMAP Mailbox Automated Sync Settings
    val imapHost = MutableStateFlow("imap.gmail.com")
    val imapPort = MutableStateFlow(993)
    val imapUser = MutableStateFlow("Xelnarek@gmail.com")
    val imapPassword = MutableStateFlow("")
    val imapSubjectFilter = MutableStateFlow("")
    val isTestingImap = MutableStateFlow(false)
    val imapTestResult = MutableStateFlow<String?>(null)
    val lastSyncSummary = MutableStateFlow<String?>(null)
    val showImapConfigDialog = MutableStateFlow(false)

    // In-App Update Manager (GitHub Releases / Custom Manifest APK Download + Confirmed Upgrade)
    val updateSourceUrl = MutableStateFlow(
        prefs.getString("app_update_source_url", com.example.service.AppUpdateService.DEFAULT_GITHUB_RELEASES_URL)
            ?.trim()
            ?.ifBlank { com.example.service.AppUpdateService.DEFAULT_GITHUB_RELEASES_URL }
            ?: com.example.service.AppUpdateService.DEFAULT_GITHUB_RELEASES_URL
    )
    val appUpdateState = MutableStateFlow<com.example.service.AppUpdateUiState>(com.example.service.AppUpdateUiState.Idle)

    // Embedded Local Web Server (Port 8080, with automatic fallback) for LAN PC / Laptop access
    val localWebServerPort = 8080
    val activeWebServerPort = MutableStateFlow(localWebServerPort)
    val isLocalWebServerRunning = MutableStateFlow(false)
    private var localWebServer: com.example.service.LocalWebServer? = null

    // Shared T1/MRN & Gate CFS Web Control Tower Facade
    val atypicalViewModel = AtypicalViewModel(application)
    val gateWebRevision = MutableStateFlow(0L)
    private val gateStore = com.example.gate.GateStore(application)
    private val gateCloudSyncRepo by lazy { com.example.gate.GateCloudSyncRepository(application) }
    private val gateWebFacade by lazy {
        com.example.gate.GateWebFacade(
            context = getApplication(),
            store = gateStore,
            syncRepository = gateCloudSyncRepo,
            operatorNameProvider = { activeUser.value },
            isAdminProvider = { isAdmin() },
            onAfterGateMutation = { action, details -> notifyGateWebMutation(action, details) }
        )
    }

    // OCR Multi-Stage Parser Debug Report
    val lastOcrDebugReport = MutableStateFlow<com.example.data.OcrParsingDebugReport?>(null)
    val isOcrDebugDialogOpen = MutableStateFlow(false)

    // Zebra ZM600 Printer & Label Studio State
    private val zebraJson = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    val zebraConfig = MutableStateFlow(com.example.data.ZebraPrinterConfig())
    val labelTemplates = MutableStateFlow(com.example.data.ZebraDefaultTemplates.builtInTemplates)
    val printerStatus = MutableStateFlow(com.example.data.PrinterConnectionState())
    val activePrintDraft = MutableStateFlow<com.example.data.PrintLabelDraft?>(null)
    val showPrinterConfigDialog = MutableStateFlow(false)

    fun setAllowOpenAiVisionFallback(enabled: Boolean) {
        allowOpenAiVisionFallback.value = enabled
        prefs.edit().putBoolean("allow_openai_vision_fallback", enabled).apply()
        addAuditLog("AI_SETTINGS", "Zmieniono zapasowy OCR OpenAI Vision", if (enabled) "Włączony" else "Wyłączony")
    }

    fun testGeminiKey() {
        viewModelScope.launch {
            isTestingGeminiKey.value = true
            geminiTestResult.value = null
            val (success, message) = com.example.service.testGeminiApiKey(geminiApiKey.value)
            isTestingGeminiKey.value = false
            geminiTestResult.value = if (success) "🟢 $message" else "🔴 $message"
            speak(if (success) "Połączenie z Gemini API działa prawidłowo" else "Błąd połączenia z Gemini API")
        }
    }

    fun testOpenAiKey() {
        viewModelScope.launch {
            isTestingOpenAiKey.value = true
            openAiTestResult.value = null
            val (success, message) = com.example.service.testOpenAiApiKey(openAiKey.value)
            isTestingOpenAiKey.value = false
            openAiTestResult.value = if (success) "🟢 $message" else "🔴 $message"
            speak(if (success) "Połączenie z OpenAI API działa prawidłowo" else "Błąd połączenia z OpenAI API")
        }
    }

    fun testImapConnection() {
        viewModelScope.launch {
            isTestingImap.value = true
            imapTestResult.value = null
            val config = com.example.service.ImapConfig(
                host = imapHost.value.trim(),
                port = imapPort.value,
                user = imapUser.value.trim(),
                pass = imapPassword.value.trim(),
                subjectFilter = imapSubjectFilter.value.trim()
            )
            val (success, msg) = com.example.service.ImapMailService.testConnection(config)
            isTestingImap.value = false
            imapTestResult.value = if (success) "🟢 $msg" else "🔴 $msg"
            speak(if (success) "Połączono ze skrzynką pocztową" else "Błąd połączenia z pocztą")
        }
    }

    private fun secureVaultKeyFor(key: String): String? = when (key) {
        "gemini_api_key" -> com.example.util.SecureVault.KEY_GEMINI_API
        "openai_api_key" -> com.example.util.SecureVault.KEY_OPENAI_API
        "imap_pass" -> com.example.util.SecureVault.KEY_IMAP_PASS
        else -> null
    }

    private fun readStoredSecret(key: String): String {
        val svKey = secureVaultKeyFor(key)
        val fromSecure = svKey?.let { secureVault.getSecret(it) }.orEmpty()
        val fromCredential = credentialVault.get(key).orEmpty()
        val encryptedValue = fromSecure.ifBlank { fromCredential }
        if (encryptedValue.isNotBlank()) {
            if (svKey != null && fromSecure.isBlank()) {
                secureVault.putSecret(svKey, encryptedValue)
            }
            if (fromCredential.isBlank()) {
                credentialVault.put(key, encryptedValue)
            }
            prefs.edit().remove(key).commit()
            return encryptedValue
        }

        // One-time migration from older app versions that used plaintext SharedPreferences.
        val legacyValue = prefs.getString(key, "") ?: ""
        if (legacyValue.isNotBlank() && storeSecret(key, legacyValue)) {
            prefs.edit().remove(key).commit()
        }
        return legacyValue
    }

    private fun storeSecret(key: String, value: String): Boolean {
        val svKey = secureVaultKeyFor(key)
        val storedCredential = credentialVault.put(key, value)
        val storedSecure = svKey?.let { secureVault.putSecret(it, value) } ?: false
        if (!storedCredential && !storedSecure) return false
        return prefs.edit().remove(key).commit()
    }

    private fun migrateLegacyCredentialFile() {
        val legacyFile = File(getApplication<Application>().filesDir, "kapi_credentials_vault.json")
        if (!legacyFile.isFile) return

        val legacyJson = runCatching { JSONObject(legacyFile.readText()) }.getOrNull() ?: return
        var migrationSucceeded = true

        listOf(
            "imap_pass" to "imap_pass",
            "gemini_api_key" to "gemini_api_key",
            "openai_api_key" to "openai_api_key"
        ).forEach { (storageKey, jsonKey) ->
            val legacyValue = legacyJson.optString(jsonKey, "")
            if (credentialVault.get(storageKey).isNullOrBlank() && legacyValue.isNotBlank()) {
                if (!credentialVault.put(storageKey, legacyValue)) migrationSucceeded = false
            }
        }

        // Do not delete the old file unless every secret that was present was migrated.
        if (!migrationSucceeded) return

        val editor = prefs.edit()
        val legacyHost = legacyJson.optString("imap_host", "")
        val legacyUser = legacyJson.optString("imap_user", "")
        val legacyFilter = legacyJson.optString("imap_filter", "")
        val legacyPort = legacyJson.optInt("imap_port", 0)

        if (legacyHost.isNotBlank() && prefs.getString("imap_host", "imap.gmail.com") == "imap.gmail.com") {
            editor.putString("imap_host", legacyHost)
        }
        if (legacyUser.isNotBlank() && prefs.getString("imap_user", "Xelnarek@gmail.com") == "Xelnarek@gmail.com") {
            editor.putString("imap_user", legacyUser)
        }
        if (legacyPort > 0 && prefs.getInt("imap_port", 993) == 993) {
            editor.putInt("imap_port", legacyPort)
        }
        if (legacyFilter.isNotBlank() && (prefs.getString("imap_filter", "") ?: "").isBlank()) {
            editor.putString("imap_filter", legacyFilter)
        }
        val legacyEmail = legacyJson.optString("active_user_email", "")
        if (legacyEmail.isNotBlank() && (prefs.getString("active_user_email", "") ?: "").isBlank()) {
            editor.putString("active_user_email", legacyEmail)
        }
        editor.commit()

        // Delete the legacy plaintext file only after the encrypted copies are safely persisted.
        legacyFile.delete()
    }

    init {
        // Move old secrets out of plaintext storage before loading app settings.
        migrateLegacyCredentialFile()

        val savedGemini = readStoredSecret("gemini_api_key")
        val savedOpenAi = readStoredSecret("openai_api_key")
        val savedAudio = prefs.getBoolean("audio_enabled", true)
        val savedVoiceMode = prefs.getString("voice_mode", "short") ?: "short"
        val savedTtsMode = prefs.getString("tts_mode", "AUTO") ?: "AUTO"
        val savedUser = prefs.getString("active_user", "Użytkownik") ?: "Użytkownik"
        val savedEmail = prefs.getString("active_user_email", null)
        val savedAllowed = prefs.getString("allowed_users", "Użytkownik,Użytkownik2,MAG-01") ?: "Użytkownik,Użytkownik2,MAG-01"

        val savedImapHost = prefs.getString("imap_host", "imap.gmail.com") ?: "imap.gmail.com"
        val savedImapPort = prefs.getInt("imap_port", 993)
        val savedImapUser = prefs.getString("imap_user", "Xelnarek@gmail.com") ?: "Xelnarek@gmail.com"
        val savedImapPass = readStoredSecret("imap_pass")
        val savedImapFilter = prefs.getString("imap_filter", "") ?: ""

        imapHost.value = savedImapHost
        imapPort.value = savedImapPort
        imapUser.value = savedImapUser
        imapPassword.value = savedImapPass
        imapSubjectFilter.value = savedImapFilter

        val parsedSet = savedAllowed.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
        allowedUsers.value = parsedSet + setOf("Użytkownik", "Użytkownik2")

        val defaultKey = try {
            val k = com.example.BuildConfig.GEMINI_API_KEY.trim()
            if (k.isNotBlank() && !com.example.service.isPlaceholderKey(k)) k else ""
        } catch (_: Throwable) { "" }

        val defaultOpenAiKey = try {
            val k = com.example.BuildConfig.OPENAI_API_KEY.trim()
            if (k.isNotBlank() && !com.example.service.isPlaceholderKey(k)) k else ""
        } catch (_: Throwable) { "" }

        val effectiveGeminiKey = if (savedGemini.isNotBlank()) {
            savedGemini
        } else if (defaultKey.isNotBlank()) {
            storeSecret("gemini_api_key", defaultKey)
            defaultKey
        } else {
            ""
        }

        val effectiveOpenAiKey = if (savedOpenAi.isNotBlank()) {
            savedOpenAi
        } else if (defaultOpenAiKey.isNotBlank()) {
            storeSecret("openai_api_key", defaultOpenAiKey)
            defaultOpenAiKey
        } else {
            ""
        }

        val effectiveEmail = savedEmail?.trim()?.ifBlank { null } ?: DEFAULT_WORKSPACE_EMAIL
        if (savedEmail.isNullOrBlank() || !prefs.contains("imap_user")) {
            prefs.edit()
                .putString("active_user_email", effectiveEmail)
                .putString("imap_user", savedImapUser.ifBlank { DEFAULT_WORKSPACE_EMAIL })
                .apply()
        }

        val cachedGoogleUser = com.example.data.DeviceAuthManager.currentGoogleUser()
        val explicitLogout = prefs.getBoolean("explicit_logout", false)
        val autoRestoredSession = cachedGoogleUser != null && !explicitLogout
        val verifiedPrimaryAdmin = cachedGoogleUser != null && com.example.data.DeviceAuthManager.isPrimaryAdminEmail(
            email = cachedGoogleUser.email,
            emailVerified = cachedGoogleUser.isEmailVerified,
            providerIds = cachedGoogleUser.providerData.mapNotNull { it.providerId },
            isAnonymous = cachedGoogleUser.isAnonymous
        )

        geminiApiKey.value = effectiveGeminiKey
        openAiKey.value = effectiveOpenAiKey
        audioEnabled.value = savedAudio
        voiceMode.value = savedVoiceMode
        ttsMode.value = savedTtsMode
        activeUser.value = if (autoRestoredSession && savedUser == "Użytkownik") {
            cachedGoogleUser?.displayName?.takeIf { it.isNotBlank() }
                ?: cachedGoogleUser?.email?.substringBefore("@")
                ?: savedUser
        } else {
            savedUser
        }
        userEmail.value = cachedGoogleUser?.email ?: effectiveEmail
        isLoggedIn.value = autoRestoredSession
        isAdminState.value = autoRestoredSession && verifiedPrimaryAdmin


        // Load persisted Zebra ZM600 config & custom label templates
        loadZebraPrinterSettings()

        // Start embedded HTTP web server for local network PCs and laptops in background
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                startLocalWebServer()
            }
        }
    }

    fun logout() {
        val currentUserName = activeUser.value
        // Clear ONLY this installation's presence entry; other devices sharing the same Google account remain untouched.
        val shouldClearPresence = refreshNetworkStatus() && isCloudActive() && repository.isAvailable()
        isLoggedIn.value = false
        isAdminState.value = false
        prefs.edit()
            .putBoolean("is_logged_in", false)
            .putBoolean("explicit_logout", true)
            .apply()
        if (shouldClearPresence) {
            viewModelScope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    runCatching {
                        repository.clearUserPresence(currentUserName, devicePresenceId, installationIdentity)
                    }
                }
            }
        }
        addAuditLog("LOGOUT", "Wylogowano lokalną instancję: $currentUserName (inne urządzenia zachowane)")
    }

    fun disconnectGoogleCloud() {
        val currentOp = activeUser.value
        userEmail.value = DEFAULT_WORKSPACE_EMAIL
        isLoggedIn.value = false
        isAdminState.value = false
        _firestoreServerConfirmed.value = false
        onlineUsersList.value = emptyList()
        activeUsersCount.value = 0
        prefs.edit()
            .putString("active_user_email", DEFAULT_WORKSPACE_EMAIL)
            .putBoolean("is_logged_in", false)
            .putBoolean("explicit_logout", true)
            .apply()
        addAuditLog("CLOUD_DISCONNECT", "Odłączono konto Google na tym urządzeniu")
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                runCatching {
                    repository.clearUserPresence(currentOp, devicePresenceId, installationIdentity)
                }
                runCatching {
                    androidx.credentials.CredentialManager.create(getApplication())
                        .clearCredentialState(androidx.credentials.ClearCredentialStateRequest())
                }
                runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().signOut() }
            }
        }
    }

    fun setGeminiApiKey(key: String) {
        geminiApiKey.value = key
        if (!storeSecret("gemini_api_key", key)) {
            Toast.makeText(getApplication(), "Nie udało się bezpiecznie zapisać klucza Gemini.", Toast.LENGTH_LONG).show()
        }
    }

    fun setOpenAiKey(key: String) {
        openAiKey.value = key
        if (!storeSecret("openai_api_key", key)) {
            Toast.makeText(getApplication(), "Nie udało się bezpiecznie zapisać klucza OpenAI.", Toast.LENGTH_LONG).show()
        }
    }

    fun saveImapConfig(host: String, port: Int, user: String, pass: String, filter: String) {
        imapHost.value = host
        imapPort.value = port
        imapUser.value = user
        imapPassword.value = pass
        imapSubjectFilter.value = filter

        prefs.edit()
            .putString("imap_host", host)
            .putInt("imap_port", port)
            .putString("imap_user", user)
            .putString("imap_filter", filter)
            .apply()

        val passwordStored = storeSecret("imap_pass", pass)
        Toast.makeText(
            getApplication(),
            if (passwordStored) "Zapisano konfigurację poczty IMAP." else "Konfiguracja IMAP zapisana, ale hasło nie zostało bezpiecznie utrwalone.",
            Toast.LENGTH_LONG
        ).show()
    }

    fun saveSettings() {
        prefs.edit()
            .putBoolean("audio_enabled", audioEnabled.value)
            .putString("voice_mode", voiceMode.value)
            .putString("tts_mode", ttsMode.value)
            .putBoolean("multi_colli_step_by_step", multiColliStepByStep.value)
            .putString("active_user", activeUser.value)
            .putString("active_user_email", userEmail.value ?: "")
            .putString("imap_host", imapHost.value)
            .putInt("imap_port", imapPort.value)
            .putString("imap_user", imapUser.value)
            .putString("imap_filter", imapSubjectFilter.value)
            .apply()
        val geminiStored = storeSecret("gemini_api_key", geminiApiKey.value)
        val openAiStored = storeSecret("openai_api_key", openAiKey.value)
        val imapStored = storeSecret("imap_pass", imapPassword.value)
        val secretsStored = geminiStored && openAiStored && imapStored
        addAuditLog("SETTINGS", "Zapisano ustawienia aplikacji")
        Toast.makeText(
            getApplication(),
            if (secretsStored) "Ustawienia zapisane, a dane dostępowe zaszyfrowane." else "Ustawienia zapisane, ale nie udało się bezpiecznie utrwalić wszystkich sekretów.",
            Toast.LENGTH_LONG
        ).show()
    }

    fun testBeepSuccess() {
        ttsHelper.playBeepSuccess()
        speak("Zostaje")
    }

    fun testBeepDuplicate() {
        ttsHelper.playBeepDuplicate()
        speak("Uwaga, duplikat")
    }

    fun testBeepError() {
        ttsHelper.playBeepError()
        speak("Błąd skanu")
    }

    fun toggleAudio() {
        audioEnabled.value = !audioEnabled.value
        saveSettings()
        if (audioEnabled.value) {
            ttsHelper.playBeepSync()
            speak("Audio włączone")
        }
    }

    fun toggleMultiColliMode() {
        multiColliStepByStep.value = !multiColliStepByStep.value
        saveSettings()
        speak(if (multiColliStepByStep.value) "Tryb skanowania wielopaczek krok po kroku" else "Tryb pojedynczego skanu całości")
    }

    fun setMultiColliStepByStep(enabled: Boolean) {
        multiColliStepByStep.value = enabled
        saveSettings()
        speak(if (enabled) "Tryb skanowania wielopaczek krok po kroku" else "Tryb pojedynczego skanu całości")
    }

    fun setVoiceMode(mode: String) {
        voiceMode.value = mode
        saveSettings()
        speak(if (mode == "long") "Tryb głosu pełny" else "Tryb głosu krótki")
    }

    fun setTtsMode(mode: String) {
        ttsMode.value = mode
        saveSettings()
        speak("Tryb lektora $mode")
    }

    fun setActiveUser(username: String) {
        if (username.isNotBlank()) {
            activeUser.value = username
            prefs.edit().putString("active_user", username).apply()
        }
    }

    fun isAdmin(): Boolean {
        return isAdminState.value
    }

    fun getSavedWorkspaceModule(): String {
        val raw = prefs.getString("selected_workspace_module", "GATE") ?: "GATE"
        return if (raw == "PACZKI") "PACZKI" else "GATE"
    }

    fun setSavedWorkspaceModule(module: String) {
        val clean = if (module == "PACZKI") "PACZKI" else "GATE"
        prefs.edit().putString("selected_workspace_module", clean).apply()
    }

    private fun gateRoleAssignments(): JSONObject {
        return runCatching { JSONObject(prefs.getString("gate_user_roles", "{}") ?: "{}") }
            .getOrElse { JSONObject() }
    }

    private fun applyRemoteGateUserRoles(remoteEntries: List<GateUserRoleEntry>) {
        if (remoteEntries.isEmpty()) return
        val assignments = gateRoleAssignments()
        var rolesChanged = false
        val nextAllowed = allowedUsers.value.toMutableSet()
        var usersChanged = false

        remoteEntries.forEach { entry ->
            val cleanName = entry.username.trim()
            if (cleanName.isBlank()) return@forEach
            val sortedRoles = entry.roles.distinct().sorted()
            val newArray = JSONArray(sortedRoles)
            val existingArray = assignments.optJSONArray(cleanName)
            val existingList = buildList {
                if (existingArray != null) {
                    for (i in 0 until existingArray.length()) add(existingArray.optString(i))
                }
            }
            if (!assignments.has(cleanName) || existingList != sortedRoles) {
                assignments.put(cleanName, newArray)
                rolesChanged = true
            }
            if (!cleanName.equals("Admin Piotr", ignoreCase = true) &&
                !cleanName.equals("Piotr (ADMIN)", ignoreCase = true) &&
                !cleanName.equals("Piotr", ignoreCase = true) &&
                nextAllowed.none { it.equals(cleanName, ignoreCase = true) }
            ) {
                nextAllowed.add(cleanName)
                usersChanged = true
            }
        }

        if (usersChanged) {
            allowedUsers.value = nextAllowed
            prefs.edit().putString("allowed_users", nextAllowed.joinToString(",")).apply()
        }
        if (rolesChanged) {
            prefs.edit().putString("gate_user_roles", assignments.toString()).apply()
            gateRolesRevision.value += 1
        }
    }

    fun gateRolesFor(username: String = activeUser.value): Set<String> {
        if (isAdminState.value && username.equals(activeUser.value, ignoreCase = true)) {
            return setOf("RECEIVING", "DISPATCH", "MANAGER")
        }
        val assignments = gateRoleAssignments()
        if (assignments.has(username)) {
            val roles = assignments.optJSONArray(username) ?: return emptySet()
            return buildSet {
                for (index in 0 until roles.length()) {
                    roles.optString(index).takeIf { it in setOf("RECEIVING", "DISPATCH", "MANAGER") }?.let(::add)
                }
            }
        }
        val signedInFirebaseUser = com.example.data.DeviceAuthManager.currentGoogleUser()
        val isSignedInAdminEmail = signedInFirebaseUser?.email.equals(DEFAULT_WORKSPACE_EMAIL, ignoreCase = true) &&
            (username.equals(activeUser.value, ignoreCase = true) ||
                username.equals(signedInFirebaseUser?.displayName, ignoreCase = true) ||
                username.equals(signedInFirebaseUser?.email, ignoreCase = true))
        if (isSignedInAdminEmail) {
            return setOf("RECEIVING", "DISPATCH", "MANAGER")
        }
        val isCloudAuthenticatedUser = signedInFirebaseUser != null && (
            username.equals(activeUser.value, ignoreCase = true) ||
                username.equals(signedInFirebaseUser.displayName, ignoreCase = true) ||
                username.equals(signedInFirebaseUser.email, ignoreCase = true)
            )
        return if (isCloudAuthenticatedUser) setOf("RECEIVING", "DISPATCH") else emptySet()
    }

    fun hasGateAccess(username: String = activeUser.value): Boolean = gateRolesFor(username).isNotEmpty()
    fun canReceiveGate(username: String = activeUser.value): Boolean {
        val roles = gateRolesFor(username)
        return "RECEIVING" in roles || "MANAGER" in roles
    }
    fun canDispatchGate(username: String = activeUser.value): Boolean {
        val roles = gateRolesFor(username)
        return "DISPATCH" in roles || "MANAGER" in roles
    }
    fun canManageGate(username: String = activeUser.value): Boolean = "MANAGER" in gateRolesFor(username)

    fun assignGateRoles(username: String, roles: Set<String>): Boolean {
        if (!isAdmin()) return false
        val cleanName = username.trim()
        if (cleanName.isBlank()) return false
        val validRoles = roles.intersect(setOf("RECEIVING", "DISPATCH", "MANAGER"))
        val assignments = gateRoleAssignments()
        assignments.put(cleanName, JSONArray(validRoles.sorted()))
        prefs.edit().putString("gate_user_roles", assignments.toString()).apply()
        gateRolesRevision.value += 1
        addAuditLog("GATE_ROLE_CHANGE", "Zmieniono uprawnienia GATE użytkownika: $cleanName", validRoles.sorted().joinToString(","))
        if (isCloudActive()) {
            viewModelScope.launch {
                syncQueueRepository.enqueueGateUserRole(cleanName, validRoles, devicePresenceId)
                if (_networkAvailable.value) {
                    flushAuxiliaryQueues()
                }
            }
        }
        return true
    }

    fun addAuditLog(type: String, message: String, details: String = "") {
        val entry = WarehouseLogEntry(
            timestamp = currentTimeString(),
            type = type,
            message = message,
            details = details,
            user = activeUser.value
        )
        _auditLogs.value = listOf(entry) + _auditLogs.value.take(250)
        auditLogBuffer.offer(entry)
        viewModelScope.launch {
            syncQueueRepository.enqueueAuditLog(entry, devicePresenceId)
        }
    }

    fun exportAuditLogsText(): String {
        val logs = _auditLogs.value
        if (logs.isEmpty()) return "--- BRAK REJESTRU ZDARZEŃ MAGAZYNOWYCH ---"
        val sb = StringBuilder()
        sb.appendLine("=============================================")
        sb.appendLine("  REJESTR AUDYTOWY ZDARZEŃ MAGAZYNOWYCH (DTA)")
        sb.appendLine("  Wygenerowano: ${currentDateString()} ${currentTimeString()}")
        sb.appendLine("  Operator: ${activeUser.value}")
        sb.appendLine("  Baza danych: ${if (isCloudOnline.value) "FIRESTORE ONLINE" else "LOKALNA OFFLINE"}")
        sb.appendLine("  Liczba wpisów: ${logs.size}")
        sb.appendLine("=============================================\n")
        logs.forEach { log ->
            sb.appendLine("[${log.timestamp}] [${log.type}] [Operator: ${log.user}]")
            sb.appendLine("  Zdarzenie: ${log.message}")
            if (log.details.isNotBlank()) {
                sb.appendLine("  Info: ${log.details}")
            }
            sb.appendLine("---------------------------------------------")
        }
        return sb.toString()
    }

    fun clearAuditLogs() {
        _auditLogs.value = emptyList()
        addAuditLog("SYSTEM", "Wyczyszczono historię rejestru zdarzeń audytowych.")
    }

    fun playUiTap() {
        if (!audioEnabled.value) return
        ttsHelper.playBeepTap()
    }

    fun playGateTone(kind: String) {
        if (!audioEnabled.value) return
        when (kind.uppercase(Locale.US)) {
            "SUCCESS" -> ttsHelper.playBeepSuccess()
            "DUPLICATE" -> ttsHelper.playBeepDuplicate()
            "ERROR" -> ttsHelper.playBeepError()
            "COMPLETE" -> ttsHelper.playBeepComplete()
            "SYNC" -> ttsHelper.playBeepSync()
            "TAP" -> ttsHelper.playBeepTap()
        }
    }

    fun toggleCloudOnlineMode() {
        val turningOn = !isCloudOnline.value
        isCloudOnline.value = turningOn
        prefs.edit().putBoolean("is_cloud_online", turningOn).apply()
        if (!turningOn) {
            _firestoreServerConfirmed.value = false
            onlineUsersList.value = emptyList()
            activeUsersCount.value = 0
            val opName = activeUser.value
            viewModelScope.launch {
                runCatching { repository.clearUserPresence(opName, devicePresenceId, installationIdentity) }
            }
        }
        if (audioEnabled.value) {
            if (turningOn) ttsHelper.playBeepSync() else ttsHelper.playBeepDuplicate()
        }
        speak(if (turningOn) "Połączono z chmurą LIVE" else "Tryb lokalny offline")

        if (turningOn) {
            refreshNetworkStatus()
            viewModelScope.launch {
                repository.refreshAuthToken(forceRefresh = true)
                if (isCloudActive() && _networkAvailable.value) {
                    pushCurrentDevicePresence()
                }
            }
            syncPendingLocalPackages()
        }
    }

    /**
     * Retries the queues against the one configured Firestore database.
     * It never changes database: named/default failover would split the warehouse data.
     */
    fun retryCloudSync() {
        refreshNetworkStatus()
        _firestoreServerConfirmed.value = false
        viewModelScope.launch {
            syncQueueRepository.resetBackoffForReconnect()
            if (!isCloudOnline.value) {
                packageSyncStatus.value = "Tryb lokalny — synchronizacja Firebase jest wyłączona"
                return@launch
            }
            if (!_networkAvailable.value) {
                packageSyncStatus.value = "Brak sieci — kolejka Room PACZKI pozostaje zachowana"
                return@launch
            }
            if (cloudAuthUid.value.isNullOrBlank()) {
                packageSyncStatus.value = "Wymagane logowanie Google — lokalna kolejka Room jest zachowana"
                return@launch
            }
            repository.refreshAuthToken(forceRefresh = true)
            pushCurrentDevicePresence()
            syncPendingLocalPackages()
            flushAuxiliaryQueues()
        }
    }

    fun getActiveFirestoreDatabaseName(): String {
        return com.example.data.FirestoreDatabaseProvider.getActiveDatabaseName(getApplication())
    }

    private suspend fun enqueueAndSyncPackages(
        upserts: List<PackageModel> = emptyList(),
        deleteIds: Set<String> = emptySet()
    ) {
        if (upserts.isNotEmpty()) {
            syncQueueRepository.enqueuePackageUpserts(upserts, devicePresenceId)
        }
        deleteIds.forEach { targetId ->
            syncQueueRepository.enqueuePackageDelete(targetId, devicePresenceId)
        }
        if (isCloudActive() && _networkAvailable.value) {
            syncPendingLocalPackages()
        }
    }

    private suspend fun flushAuxiliaryQueues() {
        if (!isCloudActive() || !_networkAvailable.value || !repository.isAvailable()) return
        auxiliarySyncMutex.withLock {
            // 1. Flush Room-backed audit log queue
            val readyAuditOps = syncQueueRepository.getReadyAuditLogs()
            if (readyAuditOps.isNotEmpty()) {
                val entries = readyAuditOps.map { it.second }
                val res = repository.logAuditEntriesBatchChecked(entries)
                if (res.isSuccess) {
                    val confirmedIds = res.getOrDefault(emptySet())
                    val confirmedPairs = mutableListOf<Pair<String, String>>()
                    val failedOps = mutableListOf<FirestoreWriteOpEntity>()
                    readyAuditOps.forEach { (op, entry) ->
                        if (entry.id in confirmedIds) {
                            confirmedPairs.add(op.opKey to op.revisionId)
                        } else {
                            failedOps.add(op)
                        }
                    }
                    if (confirmedPairs.isNotEmpty()) syncQueueRepository.markConfirmed(confirmedPairs)
                    if (failedOps.isNotEmpty()) {
                        syncQueueRepository.markBatchFailed(failedOps, "Brak potwierdzenia zapisu audytu")
                    }
                } else {
                    val errMsg = res.exceptionOrNull()?.localizedMessage ?: "Błąd zapisu audytu"
                    syncQueueRepository.markBatchFailed(readyAuditOps.map { it.first }, errMsg)
                }
            }

            // Drain any in-memory auditLogBuffer entries missed before Room persistence
            while (auditLogBuffer.poll() != null) {
                // Handled durably via Room syncQueueRepository
            }

            // 2. Flush Room-backed GATE user role queue
            val readyRoles = syncQueueRepository.getReadyGateUserRoles()
            if (readyRoles.isNotEmpty()) {
                val confirmedPairs = mutableListOf<Pair<String, String>>()
                readyRoles.forEach { roleOp ->
                    val roleRes = repository.upsertGateUserRole(roleOp.username, roleOp.roles)
                    if (roleRes.isSuccess) {
                        confirmedPairs.add(roleOp.opKey to roleOp.revisionId)
                    } else {
                        val errMsg = roleRes.exceptionOrNull()?.localizedMessage ?: "Brak uprawnień administratora"
                        syncQueueRepository.markSingleFailed(roleOp.opKey, roleOp.revisionId, roleOp.retryCount, errMsg)
                    }
                }
                if (confirmedPairs.isNotEmpty()) {
                    syncQueueRepository.markConfirmed(confirmedPairs)
                }
            }
        }
    }

    private fun syncPendingLocalPackages() {
        if (!isCloudActive() || packageSyncScheduled) return
        if (!_networkAvailable.value) {
            packageSyncStatus.value = "Brak sieci — lokalna kolejka Room PACZKI zachowana"
            return
        }
        packageSyncScheduled = true
        viewModelScope.launch {
            isSyncing.value = true
            packageSyncStatus.value = "Wysyłanie lokalnej kolejki Room PACZKI…"
            var shouldContinue = false
            try {
                if (!repository.isAvailable()) {
                    packageSyncStatus.value = "Oczekuje na zalogowanie do chmury — lokalne dane są zachowane"
                } else {
                    packageSyncMutex.withLock {
                        val readyOps = syncQueueRepository.getReadyPackageOperations()
                        val clearOp = readyOps.firstOrNull { it.operationType == FirestoreWriteOpEntity.OP_CLEAR_COLLECTION }

                        if (clearOp != null) {
                            val clearResult = withTimeoutOrNull(45_000L) {
                                repository.clearPackagesCollectionResult()
                            } ?: Result.failure(IllegalStateException("Przekroczono limit czasu czyszczenia kolekcji"))
                            if (clearResult.isSuccess) {
                                syncQueueRepository.markConfirmed(listOf(clearOp.opKey to clearOp.revisionId))
                                _localAcknowledged.value = emptyList()
                            } else {
                                val errMsg = clearResult.exceptionOrNull()?.localizedMessage ?: "Błąd czyszczenia Firestore"
                                syncQueueRepository.markBatchFailed(listOf(clearOp), errMsg)
                            }
                        }

                        val remainingReadyOps = syncQueueRepository.getReadyPackageOperations()
                            .filter { it.operationType != FirestoreWriteOpEntity.OP_CLEAR_COLLECTION }
                        val upsertOps = remainingReadyOps.filter { it.operationType == FirestoreWriteOpEntity.OP_UPSERT }
                        val deleteOps = remainingReadyOps.filter { it.operationType == FirestoreWriteOpEntity.OP_DELETE }

                        val opsUpserts = upsertOps.mapNotNull { syncQueueRepository.decodePackagePayload(it.payloadJson) }
                        val opsDeletes = deleteOps.map { it.documentId }.toSet()

                        // Keep baseline diff fallback for any changes not originating from Room queue
                        val inboundSnapshot = _localInbound.value.toList()
                        val historySnapshot = _localHistory.value.toList()
                        val uploadSnapshot = (inboundSnapshot + historySnapshot)
                            .asReversed()
                            .distinctBy { it.id }
                            .asReversed()
                        val acknowledgedSnapshot = _localAcknowledged.value.toList()
                        val baseline = acknowledgedSnapshot.associateBy { it.id }
                        val current = uploadSnapshot.associateBy { it.id }
                        val diffUpserts = if (clearOp == null) {
                            uploadSnapshot.filter { baseline[it.id] != it && it.id !in opsDeletes }
                        } else emptyList()
                        val diffDeletes = if (clearOp == null) {
                            baseline.keys.filterNot { it in current }.toSet()
                        } else emptySet()

                        val changedPackages = (opsUpserts + diffUpserts)
                            .asReversed()
                            .distinctBy { it.id }
                            .asReversed()
                        val deletedIds = opsDeletes + diffDeletes

                        val acknowledgement = if (changedPackages.isNotEmpty() || deletedIds.isNotEmpty()) {
                            withTimeoutOrNull(45_000L) {
                                repository.syncPackagesBatch(changedPackages, deletedIds)
                            } ?: com.example.data.PackageSyncAcknowledgement()
                        } else {
                            com.example.data.PackageSyncAcknowledgement()
                        }

                        val confirmedPairs = mutableListOf<Pair<String, String>>()
                        val failedOps = mutableListOf<FirestoreWriteOpEntity>()

                        upsertOps.forEach { op ->
                            val decoded = syncQueueRepository.decodePackagePayload(op.payloadJson)
                            val docId = decoded?.id ?: op.documentId
                            if (docId in acknowledgement.uploadedIds) {
                                confirmedPairs.add(op.opKey to op.revisionId)
                            } else if (changedPackages.any { it.id == docId }) {
                                failedOps.add(op)
                            }
                        }
                        deleteOps.forEach { op ->
                            if (op.documentId in acknowledgement.deletedIds) {
                                confirmedPairs.add(op.opKey to op.revisionId)
                            } else if (op.documentId in deletedIds) {
                                failedOps.add(op)
                            }
                        }

                        if (confirmedPairs.isNotEmpty()) {
                            syncQueueRepository.markConfirmed(confirmedPairs)
                        }
                        if (failedOps.isNotEmpty()) {
                            syncQueueRepository.markBatchFailed(failedOps, "Brak potwierdzenia serwera Firestore")
                        }

                        val nextBaseline = baseline.toMutableMap()
                        acknowledgement.deletedIds.forEach { nextBaseline.remove(it) }
                        changedPackages
                            .filter { it.id in acknowledgement.uploadedIds }
                            .forEach { nextBaseline[it.id] = it }
                        _localAcknowledged.value = nextBaseline.values.toList()

                        val allRemainingOps = syncQueueRepository.getAllPackageOperations().size
                        val latestLocal = (_localInbound.value + _localHistory.value).associateBy { it.id }
                        val latestBaseline = _localAcknowledged.value.associateBy { it.id }
                        val diffPending = latestLocal.count { (id, pkg) -> latestBaseline[id] != pkg } +
                            latestBaseline.keys.count { it !in latestLocal }
                        val pending = maxOf(allRemainingOps, diffPending)
                        val acknowledgedCount = acknowledgement.uploadedIds.size + acknowledgement.deletedIds.size +
                            if (clearOp != null && syncQueueRepository.getAllPackageOperations().none { it.opKey == clearOp.opKey }) 1 else 0

                        packageSyncStatus.value = when {
                            pending == 0 -> "PACZKI: wszystkie zmiany z kolejki Room potwierdzone przez Firestore"
                            acknowledgedCount == 0 -> "PACZKI: $pending zmian w kolejce Room oczekuje na synchronizację"
                            else -> "PACZKI: potwierdzono $acknowledgedCount; pozostało $pending w kolejce Room"
                        }
                        shouldContinue = acknowledgedCount > 0 && syncQueueRepository.getReadyPackageOperations().isNotEmpty()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("PackageLocalStore", "Błąd synchronizacji lokalnych PACZEK", error)
                packageSyncStatus.value = "Błąd synchronizacji PACZKI: " + (error.localizedMessage ?: "sprawdź połączenie")
            } finally {
                isSyncing.value = false
                packageSyncScheduled = false
            }
            if (shouldContinue) {
                kotlinx.coroutines.delay(500L)
                syncPendingLocalPackages()
            }
        }
    }

    // Easter Egg & Mode
    val easterEggActive = MutableStateFlow(false)
    private var easterEggClickCount = 0

    // System Diagnostics Tests
    private val _testResults = MutableStateFlow<List<SystemTestResult>>(emptyList())
    val testResults: StateFlow<List<SystemTestResult>> = _testResults.asStateFlow()

    init {
        addAuditLog("SYSTEM", "Inicjalizacja modułu magazynowego DTA", "Stan chmury: ${if (repository.isAvailable()) "AKTYWNA" else "OFFLINE"}")

        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(connectivityCallback)
            connectivityCallbackRegistered = connectivityManager != null
            _networkAvailable.value = checkNetworkAvailable()
        }.onFailure { Log.w("CloudConnectivity", "Nie udało się podłączyć obserwatora sieci", it) }

        // Check verified Google session & refresh admin claims when network is available
        viewModelScope.launch {
            if (com.example.data.DeviceAuthManager.isDeviceSessionActive()) {
                restoreVerifiedGoogleSession(
                    forceTokenRefresh = _networkAvailable.value,
                    autoEnterIfLoggedOut = true
                )
            }
        }

        // Persist every local-only mutation so the pending state survives app/process restarts.
        viewModelScope.launch(Dispatchers.IO) {
            _localInbound.collect { packages ->
                if (!localPackagesPrefs.edit()
                        .putString("local_inbound_packages_v1", encodeStoredLocalPackages(packages))
                        .commit()) {
                    Log.e("PackageLocalStore", "Nie udało się utrwalić listy PACZKI / inbound")
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _localHistory.collect { packages ->
                if (!localPackagesPrefs.edit()
                        .putString("local_history_packages_v1", encodeStoredLocalPackages(packages))
                        .commit()) {
                    Log.e("PackageLocalStore", "Nie udało się utrwalić historii PACZKI")
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _localAcknowledged.collect { packages ->
                if (!localPackagesPrefs.edit()
                        .putString("local_acknowledged_packages_v1", encodeStoredLocalPackages(packages))
                        .commit()) {
                    Log.e("PackageLocalStore", "Nie udało się utrwalić potwierdzonej migawki PACZKI")
                }
            }
        }

        // Real-time synchronization of remote packages into durable local cache when cloud is active.
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            combine(isCloudOnline, cloudAuthUid) { online, uid ->
                online && !uid.isNullOrBlank()
            }.flatMapLatest { cloudActive ->
                if (cloudActive) repository.getAllPackagesWithMetadata() else emptyFlow()
            }.collect { snapshot ->
                if (snapshot.serverConfirmed && isCloudActive()) {
                    _firestoreServerConfirmed.value = true
                    val pendingOverlay = syncQueueRepository.getPendingPackageOverlay()
                    val merged = PackageOfflineSnapshotMerger.mergeWithPendingQueue(
                        localInbound = _localInbound.value,
                        localHistory = _localHistory.value,
                        acknowledged = _localAcknowledged.value,
                        remote = snapshot.packages,
                        pendingOverlay = pendingOverlay
                    )
                    if (_localInbound.value != merged.inbound) {
                        _localInbound.value = merged.inbound
                    }
                    if (_localHistory.value != merged.history) {
                        _localHistory.value = merged.history
                    }
                    if (_localAcknowledged.value != merged.acknowledged) {
                        _localAcknowledged.value = merged.acknowledged
                    }
                }
            }
        }

        // Resume persisted PACZKI & auxiliary Room queues after sign-in, cloud toggle, or reconnect.
        viewModelScope.launch {
            combine(isCloudOnline, cloudAuthUid, _networkAvailable) { online, uid, network ->
                online && !uid.isNullOrBlank() && network
            }.collect { cloudReady ->
                val currentFirebaseEmail = com.example.data.DeviceAuthManager.currentGoogleEmail()
                if (!currentFirebaseEmail.isNullOrBlank() && userEmail.value != currentFirebaseEmail) {
                    setUserEmail(currentFirebaseEmail)
                }
                if (cloudReady) {
                    syncQueueRepository.resetBackoffForReconnect()
                    pushCurrentDevicePresence()
                    syncPendingLocalPackages()
                    flushAuxiliaryQueues()
                } else if (isCloudOnline.value && !cloudAuthUid.value.isNullOrBlank() && !_networkAvailable.value) {
                    _firestoreServerConfirmed.value = false
                    packageSyncStatus.value = "Brak sieci — lokalna kolejka Room PACZKI zachowana"
                } else if (isCloudOnline.value && cloudAuthUid.value.isNullOrBlank()) {
                    _firestoreServerConfirmed.value = false
                    packageSyncStatus.value = "Wymagane logowanie Google — lokalne dane są zachowane"
                } else {
                    _firestoreServerConfirmed.value = false
                }
            }
        }

        // Retry transient Firestore failures even when authentication/network state did not change.
        viewModelScope.launch {
            while (isActive) {
                kotlinx.coroutines.delay(15_000L)
                if (isCloudActive() && _networkAvailable.value && pendingLocalPackageSyncCount.value > 0) {
                    syncPendingLocalPackages()
                }
            }
        }

        // Collect real-time active online users ONLY when network + Google Auth + Cloud mode are active
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            combine(isCloudOnline, cloudAuthUid, _networkAvailable) { online, uid, network ->
                online && !uid.isNullOrBlank() && network
            }.flatMapLatest { cloudReady ->
                if (cloudReady) {
                    repository.observeActiveUsersWithMetadata()
                } else {
                    flowOf(com.example.data.ActiveUsersSnapshot(emptyList(), serverConfirmed = false))
                }
            }.collect { snapshot ->
                if (!_networkAvailable.value || !isCloudActive()) {
                    if (onlineUsersList.value.isNotEmpty()) onlineUsersList.value = emptyList()
                    if (activeUsersCount.value != 0) activeUsersCount.value = 0
                } else {
                    if (snapshot.serverConfirmed) {
                        _firestoreServerConfirmed.value = true
                    }
                    if ((snapshot.serverConfirmed || snapshot.users.isNotEmpty()) && onlineUsersList.value != snapshot.users) {
                        onlineUsersList.value = snapshot.users
                        activeUsersCount.value = snapshot.users.size
                    }
                }
            }
        }

        // Sync GATE operator roles across devices in real time when signed in with Google
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            combine(isCloudOnline, cloudAuthUid, _networkAvailable) { online, uid, network ->
                online && !uid.isNullOrBlank() && network
            }.flatMapLatest { cloudReady ->
                if (cloudReady) {
                    repository.observeGateUserRoles()
                } else {
                    flowOf(emptyList())
                }
            }.collect { remoteRoles ->
                if (remoteRoles.isNotEmpty()) {
                    applyRemoteGateUserRoles(remoteRoles)
                }
            }
        }

        // Keep GateStore & Control Tower Gate revision updated in real time across tabs and LAN server
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch {
            combine(isCloudOnline, cloudAuthUid, _networkAvailable) { online, uid, network ->
                online && !uid.isNullOrBlank() && network
            }.flatMapLatest { cloudReady ->
                if (cloudReady) {
                    gateCloudSyncRepo.observeRealtimeUpdates(gateStore)
                } else {
                    emptyFlow()
                }
            }.collect { update ->
                if (update.dataChanged) {
                    gateWebRevision.value = gateWebRevision.value + 1L
                }
            }
        }

        // Background auxiliary queue flusher (audit_logs & gate_user_roles from Room) every 5 seconds
        viewModelScope.launch {
            while (isActive) {
                kotlinx.coroutines.delay(5000L)
                flushAuxiliaryQueues()
            }
        }

        // Heartbeat presence loop + stale user pruning (10s interval)
        viewModelScope.launch {
            while (isActive) {
                val onlineNow = refreshNetworkStatus()
                val cloudActive = isCloudActive()
                val firestoreAvailable = repository.isAvailable()
                if (shouldSendPresenceHeartbeat(
                        operatorLoggedIn = isLoggedIn.value,
                        networkOnline = onlineNow,
                        cloudSessionActive = cloudActive,
                        firestoreAvailable = firestoreAvailable
                    )
                ) {
                    pushCurrentDevicePresence()
                }

                // Keep other devices visible after this local operator logs out.
                if (onlineNow && cloudActive && firestoreAvailable) {
                    val now = System.currentTimeMillis()
                    val freshUsers = onlineUsersList.value.filter { (now - it.lastActive) in 0..60_000L }
                    if (freshUsers.size != onlineUsersList.value.size) {
                        onlineUsersList.value = freshUsers
                        activeUsersCount.value = freshUsers.size
                    }
                } else {
                    if (onlineUsersList.value.isNotEmpty()) onlineUsersList.value = emptyList()
                    if (activeUsersCount.value != 0) activeUsersCount.value = 0
                }
                kotlinx.coroutines.delay(10_000) // 10 second heartbeat
            }
        }

        // Clean start - no hardcoded mock packages
        viewModelScope.launch {
            // Keep clean local state
        }
    }

    private fun currentDateString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    fun currentTimeString(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    }

    fun toggleVoiceMode() {
        voiceMode.value = if (voiceMode.value == "short") "long" else "short"
        saveSettings()
        speak(if (voiceMode.value == "long") "Tryb głosu pełny" else "Tryb głosu krótki")
    }

    fun registerEasterEggClick() {
        easterEggClickCount++
        if (easterEggClickCount >= 7) {
            easterEggActive.value = !easterEggActive.value
            easterEggClickCount = 0
            if (easterEggActive.value) {
                speak("DTA do boju! Na pier do lamy!")
            } else {
                speak("Tryb bojowy wyłączony")
            }
        }
    }

    fun speak(text: String) {
        if (audioEnabled.value) {
            ttsHelper.speak(
                text = text,
                voiceMode = voiceMode.value,
                ttsMode = ttsMode.value,
                openAiKey = openAiKey.value,
                openAiModel = openAiModel.value,
                openAiVoice = openAiVoice.value
            )
        }
    }

    private fun triggerHapticSuccess() {
        try {
            val vibrator = androidx.core.content.ContextCompat.getSystemService(getApplication(), android.os.Vibrator::class.java)
            if (vibrator != null && vibrator.hasVibrator()) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    vibrator.vibrate(android.os.VibrationEffect.createOneShot(70, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(70)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun triggerHapticDuplicate() {
        try {
            val vibrator = androidx.core.content.ContextCompat.getSystemService(getApplication(), android.os.Vibrator::class.java)
            if (vibrator != null && vibrator.hasVibrator()) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    vibrator.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 90, 70, 160), -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(250)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun triggerHapticError() {
        try {
            val vibrator = androidx.core.content.ContextCompat.getSystemService(getApplication(), android.os.Vibrator::class.java)
            if (vibrator != null && vibrator.hasVibrator()) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    vibrator.vibrate(android.os.VibrationEffect.createOneShot(350, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(350)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Core Scan Logic (Single AWB or multi-AWB list)
    fun processScan(rawCode: String, mode: String = "scan") {
        viewModelScope.launch {
            isScanProcessing.value = true
            try {
                // Micro-yield to present clear visual feedback (shimmer & pulse)
                kotlinx.coroutines.delay(120L)
                executeCoreScan(rawCode, mode)
            } finally {
                kotlinx.coroutines.delay(200L)
                isScanProcessing.value = false
            }
        }
    }

    private fun executeCoreScan(rawCode: String, mode: String) {
        if (carrierScanFilter.value == "DHL") {
            val dhlClean = AwbValidator.cleanDhlOnly(rawCode)
            if (dhlClean == null) {
                val clean = AwbValidator.cleanAwb(rawCode)
                _scanStatus.value = ScanStatus(
                    title = "FILTR DHL: BŁĘDNY KOD!",
                    detail = "Aktywny filtr DHL wymaga 10-cyfrowego AWB (Twój skan: [$clean]). Przełącz filtr na AUTO lub popraw kod.",
                    dest = "ERROR",
                    isError = true,
                    timestamp = currentTimeString()
                )
                addAuditLog("ERROR", "Odrzucono skan przez filtr DHL", "Kod '$rawCode' [$clean] nie pasuje do DHL 10 cyfr")
                triggerHapticError()
                if (audioEnabled.value) ttsHelper.playBeepError()
                speak("Błąd. To nie jest kod DHL")
                return
            }
            processSingleScan(dhlClean)
            return
        } else if (carrierScanFilter.value == "FEDEX") {
            val clean = AwbValidator.cleanAwb(rawCode)
            if (!AwbValidator.isFedEx(clean)) {
                _scanStatus.value = ScanStatus(
                    title = "FILTR FEDEX: BŁĘDNY KOD!",
                    detail = "Aktywny filtr FedEx wymaga 12/15/20/22 cyfr (Twój skan: [$clean]).",
                    dest = "ERROR",
                    isError = true,
                    timestamp = currentTimeString()
                )
                addAuditLog("ERROR", "Odrzucono skan przez filtr FedEx", "Kod '$rawCode' [$clean] nie pasuje do FedEx")
                triggerHapticError()
                if (audioEnabled.value) ttsHelper.playBeepError()
                speak("Błąd. To nie jest kod FedEx")
                return
            }
            processSingleScan(clean)
            return
        }

        val extracted = AwbValidator.extractPackageEntriesFromText(rawCode)
        if (extracted.isEmpty()) {
            val validation = validateAwbCarrier(rawCode)
            val cleanAwb = validation.cleanedAwb
            _scanStatus.value = ScanStatus(
                title = "BŁĘDNA DŁUGOŚĆ AWB!",
                detail = "Wykryto nieprawidłowy format (DHL: 10 cyfr, FedEx: 12/15/20/22 cyfr). Twój skan: [$cleanAwb]",
                dest = "ERROR",
                isError = true,
                timestamp = currentTimeString()
            )
            addAuditLog("ERROR", "Błąd formatu AWB", "Skanowany kod '$rawCode' [$cleanAwb] - nieprawidłowy format AWB")
            triggerHapticError()
            if (audioEnabled.value) ttsHelper.playBeepError()
            speak("Błąd formatu AWB")
            return
        }

        extracted.forEach { entry ->
            processSingleScan(entry.awb)
        }
    }

    private fun processSingleScan(cleanAwb: String) {
        val currentTime = currentTimeString()

        // 1. Check if package was ALREADY ISSUED / DISPATCHED
        val histList = historyPackages.value.ifEmpty { _localHistory.value }
        val alreadyIssued = histList.find { it.awb == cleanAwb || it.id == cleanAwb || it.awb.equals(cleanAwb, ignoreCase = true) }
        if (alreadyIssued != null) {
            val total = maxOf(1, alreadyIssued.colli ?: 1)
            _scanStatus.value = ScanStatus(
                title = "DUPLIKAT! PACZKA JUŻ WYDANA",
                detail = "AWB: $cleanAwb została już wydana do sektora ${alreadyIssued.dest} o godz. ${alreadyIssued.historyTime ?: "-"}!",
                dest = alreadyIssued.dest,
                isError = true,
                timestamp = currentTime,
                colliScanned = total,
                colliTotal = total,
                awb = cleanAwb
            )
            addRecentHistory(cleanAwb, "DUPLIKAT (${alreadyIssued.dest})", currentTime, "scan")
            addAuditLog("DUPLICATE", "Próba ponownego skanowania wydanej paczki", "AWB: $cleanAwb wydana do ${alreadyIssued.dest}")
            triggerHapticDuplicate()
            if (audioEnabled.value) ttsHelper.playBeepDuplicate()
            speak("Duplikat. Paczka już wydana do sektora ${alreadyIssued.dest}")
            return
        }

        // 2. Check inbound packages database
        val pkgList = inboundPackages.value.ifEmpty { _localInbound.value }
        val existing = pkgList.find { it.awb == cleanAwb || it.id == cleanAwb || it.awb.equals(cleanAwb, ignoreCase = true) }

        if (existing == null) {
            // Filtr: Paczki brak w wykazie awizacji (OCZEKIWANIE) ani na stanie -> Odrzucenie
            _scanStatus.value = ScanStatus(
                title = "BRAK PACZKI W BAZIE AWIZACJI!",
                detail = "AWB: $cleanAwb nie figuruje w wykazie przesyłek (brak w OCZEKIWANIU). Aby przyjąć, zaimportuj listę lub dodaj awizację w bazie.",
                dest = "ERROR",
                isError = true,
                timestamp = currentTime,
                colliScanned = 0,
                colliTotal = 0,
                awb = cleanAwb
            )
            addRecentHistory(cleanAwb, "BRAK W BAZIE", currentTime, "scan")
            addAuditLog("ERROR", "Odrzucono nieznaną przesyłkę", "AWB: $cleanAwb - brak w bazie awizacji (OCZEKIWANIE)")
            triggerHapticError()
            if (audioEnabled.value) ttsHelper.playBeepError()
            speak("Brak paczki w bazie awizacji")
            return
        } else {
            val total = maxOf(1, existing.colli ?: 1)
            val normDest = AwbValidator.normalizeSectorName(existing.dest)
            val isMultiStep = multiColliStepByStep.value && total > 1

            if (existing.status == "OCZEKIWANIE") {
                // KROK 1: Skan paczki z awizacji/maila -> ZJAZD Z TIRA (status zmienia się na ZOSTAJE)
                if (isMultiStep) {
                    val nextScanned = minOf(total, existing.scanned + 1)
                    if (nextScanned < total) {
                        // Skan częściowy: np. 1 z 3 szt.
                        viewModelScope.launch {
                            val updatedPkg = existing.copy(scanned = nextScanned, status = "OCZEKIWANIE", colli = existing.colli)
                            _localInbound.value = _localInbound.value.map {
                                if (it.id == existing.id || it.awb == existing.awb) updatedPkg else it
                            }
                            enqueueAndSyncPackages(upserts = listOf(updatedPkg))

                            val sectorDetail = if (normDest != "BRAK" && normDest.isNotBlank() && normDest != "ZOSTAJE") " • Sektor: $normDest" else ""
                            _scanStatus.value = ScanStatus(
                                title = "SKAN ZJAZDU ($nextScanned/$total)",
                                detail = "AWB: $cleanAwb • Zeskanowano $nextScanned z $total pod-paczek$sectorDetail (W toku zjazdu)",
                                dest = "ZOSTAJE",
                                isError = false,
                                timestamp = currentTime,
                                colliScanned = nextScanned,
                                colliTotal = total,
                                awb = cleanAwb,
                                actionType = "INBOUND"
                            )
                            addRecentHistory(cleanAwb, "ZJAZD ($nextScanned/$total)", currentTime, "scan")
                            addAuditLog("SCAN", "Skan częściowy zjazdu ($nextScanned/$total)", "AWB: $cleanAwb [$nextScanned/$total szt.]")
                            triggerHapticSuccess()
                            if (audioEnabled.value) ttsHelper.playBeepSuccess()
                            speak("$nextScanned z $total")
                        }
                    } else {
                        // Ostatnia pod-paczka zeskanowana -> komplet N/N przechodzi na ZOSTAJE
                        viewModelScope.launch {
                            val updatedPkg = existing.copy(scanned = total, status = "ZOSTAJE", colli = existing.colli)
                            _localInbound.value = _localInbound.value.map {
                                if (it.id == existing.id || it.awb == existing.awb) updatedPkg else it
                            }
                            enqueueAndSyncPackages(upserts = listOf(updatedPkg))

                            val sectorDetail = if (normDest != "BRAK" && normDest.isNotBlank() && normDest != "ZOSTAJE") " • Sektor docelowy: $normDest" else ""
                            _scanStatus.value = ScanStatus(
                                title = "ZJAZD PACZKI: ZOSTAJE (KOMPLET $total/$total)",
                                detail = "AWB: $cleanAwb • Przyjęto komplet $total/$total pod-paczek na stan magazynowy (ZOSTAJE).$sectorDetail",
                                dest = "ZOSTAJE",
                                isError = false,
                                timestamp = currentTime,
                                colliScanned = total,
                                colliTotal = total,
                                awb = cleanAwb,
                                actionType = "NONE"
                            )
                            addRecentHistory(cleanAwb, "ZOSTAJE ($total/$total)", currentTime, "scan")
                            addAuditLog("STATUS_CHANGE", "Zjazd z tira komplet (OCZEKIWANIE -> ZOSTAJE)", "AWB: $cleanAwb ($total/$total szt.)")
                            triggerHapticSuccess()
                            if (audioEnabled.value) ttsHelper.playBeepSuccess()
                            speak("Komplet, zostaje")
                        }
                    }
                } else {
                    // Tryb 1 skanu akceptuje całość (1/1)
                    viewModelScope.launch {
                        val updatedPkg = existing.copy(scanned = total, status = "ZOSTAJE", colli = existing.colli)
                        _localInbound.value = _localInbound.value.map {
                            if (it.id == existing.id || it.awb == existing.awb) updatedPkg else it
                        }
                        enqueueAndSyncPackages(upserts = listOf(updatedPkg))

                        val sectorDetail = if (normDest != "BRAK" && normDest.isNotBlank() && normDest != "ZOSTAJE") " • Sektor docelowy: $normDest" else ""
                        _scanStatus.value = ScanStatus(
                            title = "ZJAZD PACZKI: ZOSTAJE",
                            detail = "AWB: $cleanAwb • Przyjęto na stan magazynowy (ZOSTAJE).$sectorDetail",
                            dest = "ZOSTAJE",
                            isError = false,
                            timestamp = currentTime,
                            colliScanned = total,
                            colliTotal = total,
                            awb = cleanAwb,
                            actionType = "NONE"
                        )
                        addRecentHistory(cleanAwb, "ZOSTAJE ($total/$total)", currentTime, "scan")
                        addAuditLog("STATUS_CHANGE", "Zjazd z tira (OCZEKIWANIE -> ZOSTAJE)", "AWB: $cleanAwb przyjęta na stan")
                        triggerHapticSuccess()
                        if (audioEnabled.value) ttsHelper.playBeepSuccess()
                        speak("Zostaje")
                    }
                }
            } else if (existing.status == "ZOSTAJE") {
                // KROK 2: Skan paczki będącej już na stanie -> Informacja lub WYDANIE DO SEKTORA DOCELOWEGO
                if (normDest != "BRAK" && normDest.isNotBlank() && normDest != "ZOSTAJE") {
                    // Ma przypisany sektor docelowy (np. PATON, B25, B10, WC)
                    if (isMultiStep) {
                        val currentDispatch = if (existing.scanned >= total) 1 else minOf(total, existing.scanned + 1)
                        if (currentDispatch < total) {
                            // Skan częściowy wydania do sektora
                            viewModelScope.launch {
                                val updatedPkg = existing.copy(scanned = currentDispatch, status = "ZOSTAJE", colli = existing.colli)
                                _localInbound.value = _localInbound.value.map {
                                    if (it.id == existing.id || it.awb == existing.awb) updatedPkg else it
                                }
                                enqueueAndSyncPackages(upserts = listOf(updatedPkg))

                                _scanStatus.value = ScanStatus(
                                    title = "WYDANIE DO $normDest ($currentDispatch/$total)",
                                    detail = "AWB: $cleanAwb ➔ SEKTOR $normDest (Zeskanowano $currentDispatch z $total pod-paczek)",
                                    dest = normDest,
                                    isError = false,
                                    timestamp = currentTime,
                                    colliScanned = currentDispatch,
                                    colliTotal = total,
                                    awb = cleanAwb,
                                    actionType = "DISPATCH"
                                )
                                addRecentHistory(cleanAwb, "$normDest ($currentDispatch/$total)", currentTime, "scan")
                                addAuditLog("SCAN", "Skan częściowy wydania ($currentDispatch/$total)", "AWB: $cleanAwb ➔ $normDest")
                                triggerHapticSuccess()
                                if (audioEnabled.value) ttsHelper.playBeepSuccess()
                                speak("$currentDispatch z $total do $normDest")
                            }
                        } else {
                            // Komplet wydany do sektora docelowego
                            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                            viewModelScope.launch {
                                val issuedPkg = existing.copy(scanned = total, status = "WYDANE", dest = normDest, historyTime = timeStr, colli = existing.colli)
                                _localInbound.value = _localInbound.value.filter { it.id != existing.id && it.awb != existing.awb }
                                _localHistory.value = listOf(issuedPkg) + _localHistory.value.filter { it.id != existing.id && it.awb != existing.awb }
                                enqueueAndSyncPackages(upserts = listOf(issuedPkg))

                                _scanStatus.value = ScanStatus(
                                    title = "WYDANIE DO SEKTORA: $normDest (KOMPLET $total/$total)",
                                    detail = "AWB: $cleanAwb ➔ SEKTOR $normDest (Komplet $total/$total pod-paczek wydany do sektora)",
                                    dest = normDest,
                                    isError = false,
                                    timestamp = currentTime,
                                    colliScanned = total,
                                    colliTotal = total,
                                    awb = cleanAwb,
                                    actionType = "NONE"
                                )
                                addRecentHistory(cleanAwb, normDest, currentTime, "scan")
                                addAuditLog("DISPATCH", "Wydanie paczki do sektora $normDest", "AWB: $cleanAwb ($total/$total szt.)")
                                triggerHapticSuccess()
                                if (audioEnabled.value) ttsHelper.playBeepSuccess()
                                speak("Komplet do $normDest")
                            }
                        }
                    } else {
                        // 1 skan wydaje całość (1/1) do sektora docelowego
                        val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                        viewModelScope.launch {
                            val issuedPkg = existing.copy(scanned = total, status = "WYDANE", dest = normDest, historyTime = timeStr, colli = existing.colli)
                            _localInbound.value = _localInbound.value.filter { it.id != existing.id && it.awb != existing.awb }
                            _localHistory.value = listOf(issuedPkg) + _localHistory.value.filter { it.id != existing.id && it.awb != existing.awb }
                            enqueueAndSyncPackages(upserts = listOf(issuedPkg))

                            _scanStatus.value = ScanStatus(
                                title = "WYDANIE DO SEKTORA: $normDest",
                                detail = "AWB: $cleanAwb ➔ SEKTOR $normDest (Wydano $total/$total szt.)",
                                dest = normDest,
                                isError = false,
                                timestamp = currentTime,
                                colliScanned = total,
                                colliTotal = total,
                                awb = cleanAwb,
                                actionType = "NONE"
                            )
                            addRecentHistory(cleanAwb, normDest, currentTime, "scan")
                            addAuditLog("DISPATCH", "Wydanie paczki do sektora $normDest", "AWB: $cleanAwb ($total/$total szt.)")
                            triggerHapticSuccess()
                            if (audioEnabled.value) ttsHelper.playBeepSuccess()
                            speak("Komplet do $normDest")
                        }
                    }
                } else {
                    // Paczka jest na stanie (ZOSTAJE), ale nie przypisano jej jeszcze sektora docelowego
                    _scanStatus.value = ScanStatus(
                        title = "STAN MAGAZYNOWY (ZOSTAJE)",
                        detail = "AWB: $cleanAwb • Paczka znajduje się już na stanie magazynowym (ZOSTAJE). Wybierz sektor wywozu poniżej.",
                        dest = "ZOSTAJE",
                        isError = false,
                        timestamp = currentTime,
                        colliScanned = total,
                        colliTotal = total,
                        awb = cleanAwb,
                        actionType = "NONE"
                    )
                    addRecentHistory(cleanAwb, "ZOSTAJE (STAN)", currentTime, "scan")
                    addAuditLog("SCAN_INFO", "Odczyt stanu magazynowego (ZOSTAJE)", "AWB: $cleanAwb [Stan magazynowy, bez sektora]")
                    triggerHapticSuccess()
                    if (audioEnabled.value) ttsHelper.playBeepSuccess()
                    speak("Stan magazynowy, zostaje")
                }
            } else {
                // Jeśli paczka ma status WYDANE lub inny
                val destStr = if (existing.dest.isNotBlank() && existing.dest != "BRAK") existing.dest else "ARCHIWUM"
                _scanStatus.value = ScanStatus(
                    title = "DUPLIKAT! PACZKA JUŻ WYDANA",
                    detail = "AWB: $cleanAwb została już wcześniej wydana ($destStr).",
                    dest = destStr,
                    isError = true,
                    timestamp = currentTime,
                    colliScanned = total,
                    colliTotal = total,
                    awb = cleanAwb
                )
                addRecentHistory(cleanAwb, "DUPLIKAT ($destStr)", currentTime, "scan")
                addAuditLog("DUPLICATE", "Próba ponownego skanowania wydanej paczki", "AWB: $cleanAwb status=${existing.status}")
                triggerHapticDuplicate()
                if (audioEnabled.value) ttsHelper.playBeepDuplicate()
                speak("Duplikat. Paczka już wydana")
            }
        }
    }

    fun undoLastScan() {
        val last = _recentScanHistory.value.firstOrNull() ?: return
        // Scan history does not retain the complete before-image needed for a true rollback.
        // Never delete a shipment as a substitute for restoring its previous state.
        _scanStatus.value = ScanStatus(
            title = "COFNIĘCIE WYMAGA WERYFIKACJI",
            detail = "Nie zmieniono rekordu AWB: ${last.awb}. Brak zapisanego stanu sprzed skanu — sprawdź przesyłkę w bazie i popraw jej status ręcznie.",
            dest = last.dest,
            isError = true,
            timestamp = currentTimeString(),
            awb = last.awb
        )
        addAuditLog("UNDO_BLOCKED", "Zablokowano niebezpieczne cofnięcie skanu", "AWB: ${last.awb}; rekord magazynowy pozostawiono bez zmian")
        speak("Nie cofnięto skanu. Rekord przesyłki pozostał bez zmian.")
    }

    // Smart & Flexible Parser (Separatory: spacja, przecinek, średnik, tabulator, pipe, nowa linia; Paczki wirtualne/oczekujące vs Sektory)
    fun parseAndImportFlexible(text: String, importTarget: String = "auto", directToDb: Boolean = false, defaultStatus: String = "OCZEKIWANIE") {
        val parsedEntries = AwbValidator.extractPackageEntriesFromText(text, defaultStatus)
        if (parsedEntries.isEmpty()) return

        val newStaged = mutableListOf<StagedItem>()
        val directPackages = mutableListOf<PackageModel>()
        var sectorUpdateCount = 0

        parsedEntries.forEach { entry ->
            val rawAwb = entry.awb
            if (importTarget == "sector") {
                val sectorName = entry.dest
                if (sectorName != "BRAK") {
                    if (directToDb) {
                        updateDestination(rawAwb, sectorName)
                        sectorUpdateCount++
                    } else {
                        newStaged.add(
                            StagedItem(
                                id = rawAwb,
                                type = "sector",
                                awb = rawAwb,
                                dest = sectorName,
                                sourceKind = "flexible",
                                status = "ok"
                            )
                        )
                    }
                }
            } else {
                if (directToDb) {
                    directPackages.add(
                        PackageModel(
                            id = rawAwb,
                            awb = rawAwb,
                            colli = entry.colli,
                            weight = entry.weight,
                            scanned = 0,
                            status = entry.status,
                            dest = entry.dest,
                            dateIn = currentDateString(),
                            source = "AUTO_IMPORT"
                        )
                    )
                } else {
                    newStaged.add(
                        StagedItem(
                            id = rawAwb,
                            type = "inbound",
                            awb = rawAwb,
                            colli = entry.colli,
                            weight = entry.weight,
                            dest = entry.dest,
                            sourceKind = "flexible",
                            flowStatus = entry.status,
                            status = "ok"
                        )
                    )
                }
            }
        }

        if (directToDb) {
            if (directPackages.isNotEmpty()) {
                viewModelScope.launch {
                    val pkgList = inboundPackages.value.ifEmpty { _localInbound.value }
                    val toSave = directPackages.map { newPkg ->
                        val existing = pkgList.find { it.id == newPkg.id || it.awb == newPkg.awb }
                        if (existing != null) {
                            existing.copy(
                                colli = newPkg.colli,
                                weight = newPkg.weight,
                                status = newPkg.status,
                                dest = if (newPkg.dest != "BRAK") newPkg.dest else existing.dest,
                                source = "AUTO_IMPORT"
                            )
                        } else newPkg
                    }

                    val updated = _localInbound.value.toMutableList()
                    toSave.forEach { item ->
                        val idx = updated.indexOfFirst { it.id == item.id || it.awb == item.awb }
                        if (idx >= 0) updated[idx] = item else updated.add(0, item)
                    }
                    _localInbound.value = updated
                    enqueueAndSyncPackages(upserts = toSave)
                    val msg = if (defaultStatus == "OCZEKIWANIE") {
                        "Dodano ${toSave.size} przesyłek na oczekiwanie"
                    } else {
                        "Dodano ${toSave.size} przesyłek na stan do bazy"
                    }
                    speak(msg)
                }
            } else if (sectorUpdateCount > 0) {
                speak("Zaktualizowano sektory dla $sectorUpdateCount przesyłek")
            }
        } else {
            if (newStaged.isNotEmpty()) {
                _stagingList.value = _stagingList.value + newStaged
                val count = newStaged.size
                val msg = if (importTarget == "sector") {
                    "Wczytano $count sektorów do bufora"
                } else {
                    if (count == 1) "Dodano 1 przesyłkę do bufora" else "Dodano $count przesyłek do bufora"
                }
                speak(msg)
            }
        }
    }

    fun parseSmartPaste(text: String, importTarget: String = "auto", defaultStatus: String = "OCZEKIWANIE") {
        parseAndImportFlexible(text, importTarget, directToDb = false, defaultStatus = defaultStatus)
    }

    // Automatic Inbox Sync / Fetcher (Real IMAP + Smart Parser)
    fun syncFromInbox(directToDb: Boolean = true, defaultStatus: String = "OCZEKIWANIE") {
        viewModelScope.launch {
            if (imapPassword.value.isBlank()) {
                showImapConfigDialog.value = true
                speak("Wprowadź hasło poczty IMAP lub Hasło Aplikacji Google")
                Toast.makeText(getApplication(), "⚙️ Skonfiguruj hasło do skrzynki pocztowej w ustawieniach IMAP", Toast.LENGTH_LONG).show()
                return@launch
            }

            isSyncing.value = true
            val config = com.example.service.ImapConfig(
                host = imapHost.value.trim(),
                port = imapPort.value,
                user = imapUser.value.trim(),
                pass = imapPassword.value.trim(),
                subjectFilter = imapSubjectFilter.value.trim(),
                maxEmailsToFetch = 15
            )

            val fetchResult = com.example.service.ImapMailService.fetchRecentEmails(config)
            isSyncing.value = false

            fetchResult.onSuccess { emails ->
                if (emails.isEmpty()) {
                    lastSyncSummary.value = "Brak nowych wiadomości z awizacją w skrzynce (${config.user})."
                    speak("Brak nowych wiadomości w skrzynce")
                    Toast.makeText(getApplication(), "Brak nowych wiadomości w skrzynce", Toast.LENGTH_SHORT).show()
                    return@launch
                }

                val allEmailContent = StringBuilder()
                emails.forEach { email ->
                    allEmailContent.append(email.subject).append("\n")
                    allEmailContent.append(email.content).append("\n\n")
                }

                val combinedContent = allEmailContent.toString()
                val parsed = AwbValidator.extractPackageEntriesFromText(combinedContent, defaultStatus)

                if (parsed.isEmpty()) {
                    lastSyncSummary.value = "Odebrano ${emails.size} wiadomości, ale nie wykryto poprawnych numerów AWB."
                    speak("Wiadomości nie zawierały numerów paczek")
                    Toast.makeText(getApplication(), "Wiadomości nie zawierały kodów AWB", Toast.LENGTH_SHORT).show()
                } else {
                    parseAndImportFlexible(combinedContent, "auto", directToDb = directToDb, defaultStatus = defaultStatus)
                    val statusLabel = if (defaultStatus == "OCZEKIWANIE") "oczekiwanie" else "stan magazynowy"
                    val summary = "Odebrano ${emails.size} wiadomości. Wykryto ${parsed.size} paczek (status: $statusLabel)."
                    lastSyncSummary.value = summary
                    addAuditLog("INBOX_SYNC", "Pobrano maile z ${config.user}", summary)
                }
            }.onFailure { err ->
                val errMsg = err.localizedMessage ?: "Błąd połączenia IMAP"
                lastSyncSummary.value = "Błąd IMAP: $errMsg"
                speak("Błąd pobierania poczty. Sprawdź ustawienia")
                Toast.makeText(getApplication(), "Błąd IMAP: $errMsg", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun toggleStagingItemStatus(id: String) {
        _stagingList.value = _stagingList.value.map { item ->
            if (item.id == id && item.type != "sector") {
                val newStatus = if (item.flowStatus == "OCZEKIWANIE") "ZOSTAJE" else "OCZEKIWANIE"
                item.copy(flowStatus = newStatus, status = "ok", issues = emptyList())
            } else item
        }
    }

    fun setAllStagingStatus(status: String) {
        _stagingList.value = _stagingList.value.map { item ->
            if (item.type != "sector") {
                item.copy(flowStatus = status, status = "ok", issues = emptyList())
            } else item
        }
        val label = if (status == "OCZEKIWANIE") "Oczekiwanie" else "Zostaje"
        speak("Zmieniono status bufora na $label")
    }

    fun addParsedImagePackages(
        list: List<Map<String, String>>,
        defaultStatus: String = "OCZEKIWANIE",
        debugReport: com.example.data.OcrParsingDebugReport? = null
    ) {
        if (debugReport != null) {
            lastOcrDebugReport.value = debugReport
        }

        val newStaging = list.mapNotNull { item ->
            val rawAwb = item["awb"] ?: ""
            val cleanAwb = AwbValidator.cleanAwb(rawAwb)
            val carrierCheck = AwbValidator.validateAwbCarrier(cleanAwb)

            if (carrierCheck.valid) {
                val candidate = com.example.data.TrackingCandidate(
                    carrier = carrierCheck.carrier ?: "UNKNOWN",
                    trackingNumber = cleanAwb,
                    confidence = item["confidence"]?.toDoubleOrNull() ?: 0.9,
                    score = item["score"]?.toIntOrNull() ?: 85,
                    source = item["awbSource"] ?: "OCR",
                    isValid = true
                )
                val isValid = AwbValidator.validateTrackingCandidate(candidate)
                val isReview = item["status"] == "WYMAGA POTWIERDZENIA" || !isValid

                val colli = item["colli"]?.toIntOrNull()
                val weight = item["weight"]?.toDoubleOrNull()
                val rawSector = item["sector"] ?: ""
                val dest = AwbValidator.normalizeSectorName(rawSector)
                val isSectorOnly = defaultStatus == "SEKTOR"
                val flowStatus = if (isReview) "WYMAGA POTWIERDZENIA" else if (isSectorOnly) "ZOSTAJE" else (item["status"]?.let { AwbValidator.normalizePackageStatus(it) } ?: defaultStatus)

                StagedItem(
                    id = cleanAwb,
                    type = if (isSectorOnly) "sector" else "inbound",
                    awb = cleanAwb,
                    colli = colli,
                    weight = weight,
                    dest = dest,
                    sourceKind = item["awbSource"] ?: "ocr",
                    flowStatus = flowStatus,
                    status = if (isReview) "review" else "ok",
                    issues = if (isReview) listOf(item["rejectionReason"] ?: "Wymaga weryfikacji operatora") else emptyList()
                )
            } else null
        }

        _stagingList.value = _stagingList.value + newStaging
        val reviewCount = newStaging.count { it.flowStatus == "WYMAGA POTWIERDZENIA" }
        if (reviewCount > 0) {
            speak("Wykryto ${newStaging.size} przesyłek. $reviewCount wymaga potwierdzenia.")
        } else {
            speak("Wykryto ${newStaging.size} przesyłek")
        }
    }

    fun acceptStagingItem(id: String) {
        val item = _stagingList.value.find { it.id == id } ?: return
        viewModelScope.launch {
            if (item.type == "sector") {
                val sec = normalizeSectorName(item.dest)
                updateDestination(item.awb, sec)
            } else {
                val pkgList = inboundPackages.value.ifEmpty { _localInbound.value }
                val existing = pkgList.find { it.awb == item.awb || it.id == item.awb }
                val cleanDest = normalizeSectorName(item.dest).takeIf { it != "BRAK" } ?: (existing?.dest ?: "BRAK")

                val pkg = if (existing != null) {
                    existing.copy(
                        colli = item.colli,
                        weight = item.weight,
                        status = item.flowStatus,
                        dest = cleanDest,
                        source = item.sourceKind
                    )
                } else {
                    PackageModel(
                        id = item.awb,
                        awb = item.awb,
                        colli = item.colli,
                        weight = item.weight,
                        scanned = 0,
                        status = item.flowStatus,
                        dest = cleanDest,
                        dateIn = currentDateString(),
                        source = item.sourceKind
                    )
                }
                val updated = _localInbound.value.filter { it.id != pkg.id && it.awb != pkg.awb }.toMutableList()
                updated.add(0, pkg)
                _localInbound.value = updated
                enqueueAndSyncPackages(upserts = listOf(pkg))
                if (audioEnabled.value) ttsHelper.playBeepSuccess()
                speak("Zaakceptowano przesyłkę")
            }

            _stagingList.value = _stagingList.value.filter { it.id != id }
        }
    }

    fun acceptAllStaging() {
        viewModelScope.launch {
            val current = _stagingList.value
            val pkgList = (inboundPackages.value.ifEmpty { _localInbound.value }).toMutableList()
            val toInsert = mutableListOf<PackageModel>()

            current.forEach { item ->
                if (item.type == "sector") {
                    updateDestination(item.awb, normalizeSectorName(item.dest))
                } else {
                    val cleanDest = normalizeSectorName(item.dest)
                    val existing = pkgList.find { it.awb == item.awb || it.id == item.awb }
                    val pkg = if (existing != null) {
                        existing.copy(
                            colli = item.colli,
                            weight = item.weight,
                            status = item.flowStatus,
                            dest = if (cleanDest != "BRAK") cleanDest else existing.dest,
                            source = item.sourceKind
                        )
                    } else {
                        PackageModel(
                            id = item.awb,
                            awb = item.awb,
                            colli = item.colli,
                            weight = item.weight,
                            scanned = 0,
                            status = item.flowStatus,
                            dest = cleanDest,
                            dateIn = currentDateString(),
                            source = item.sourceKind
                        )
                    }
                    toInsert.add(pkg)
                }
            }

            val updated = _localInbound.value.toMutableList()
            toInsert.forEach { newPkg ->
                val idx = updated.indexOfFirst { it.id == newPkg.id || it.awb == newPkg.awb }
                if (idx >= 0) {
                    updated[idx] = newPkg
                } else {
                    updated.add(0, newPkg)
                }
            }
            _localInbound.value = updated
            enqueueAndSyncPackages(upserts = toInsert)
            _stagingList.value = emptyList()
            if (audioEnabled.value) ttsHelper.playBeepComplete()
            speak("Zaakceptowano wszystkie")
        }
    }

    fun rejectStagingItem(id: String) {
        _stagingList.value = _stagingList.value.filter { it.id != id }
    }

    fun clearStaging() {
        _stagingList.value = emptyList()
    }

    fun addManualPackage(awb: String, colli: Int, weight: Double, dest: String, status: String) {
        viewModelScope.launch {
            val normalizedStatus = AwbValidator.normalizePackageStatus(status)
            val cleanDest = AwbValidator.normalizeSectorName(dest)
            val parsedEntries = AwbValidator.extractPackageEntriesFromText(awb, normalizedStatus)
            val entries = if (parsedEntries.isNotEmpty()) {
                parsedEntries
            } else {
                val clean = AwbValidator.cleanAwb(awb).ifBlank { awb.trim() }
                if (clean.length >= 3) {
                    listOf(
                        com.example.data.ParsedPackageEntry(
                            awb = clean,
                            colli = colli,
                            weight = weight,
                            dest = cleanDest,
                            status = normalizedStatus,
                            carrier = if (clean.startsWith("JJD")) "DHL" else if (clean.startsWith("7949")) "FEDEX" else "DHL"
                        )
                    )
                } else emptyList()
            }
            if (entries.isEmpty()) {
                speak("Błąd formatu AWB")
                return@launch
            }
            val pkgList = inboundPackages.value.ifEmpty { _localInbound.value }

            val toSave = entries.map { entry ->
                val clean = entry.awb
                val finalDest = if (cleanDest != "BRAK") cleanDest else AwbValidator.normalizeSectorName(entry.dest)
                val finalStatus = AwbValidator.normalizePackageStatus(normalizedStatus)
                val existing = pkgList.find { it.awb == clean || it.id == clean }
                if (existing != null) {
                    existing.copy(
                        colli = colli,
                        weight = weight,
                        status = finalStatus,
                        dest = if (finalDest != "BRAK") finalDest else existing.dest,
                        source = "MANUAL"
                    )
                } else {
                    PackageModel(
                        id = clean,
                        awb = clean,
                        colli = colli,
                        weight = weight,
                        scanned = 0,
                        status = finalStatus,
                        dest = finalDest,
                        dateIn = currentDateString(),
                        source = "MANUAL"
                    )
                }
            }

            val updated = _localInbound.value.toMutableList()
            toSave.forEach { item ->
                val idx = updated.indexOfFirst { it.id == item.id || it.awb == item.awb }
                if (idx >= 0) updated[idx] = item else updated.add(0, item)
            }
            _localInbound.value = updated
            enqueueAndSyncPackages(upserts = toSave)
            addAuditLog("MANUAL_ADD", "Dodano ręcznie / Web (${toSave.size} szt.)", "AWB: ${toSave.firstOrNull()?.awb ?: ""} • Status: $normalizedStatus")

            if (normalizedStatus == "OCZEKIWANIE") {
                speak("Dodano ${toSave.size} przesyłek na oczekiwanie")
            } else {
                speak("Dodano ${toSave.size} przesyłek na stan do bazy")
            }
        }
    }

    fun acceptFullPackage(awb: String) {
        val clean = cleanAwb(awb)
        val pkgList = inboundPackages.value.ifEmpty { _localInbound.value }
        val pkg = pkgList.find { it.awb == clean || clean.contains(it.awb) } ?: return

        val totalColli = maxOf(1, pkg.colli ?: 1)
        val normDest = AwbValidator.normalizeSectorName(pkg.dest)
        val currentTime = currentTimeString()

        viewModelScope.launch {
            if (pkg.status == "ZOSTAJE" && normDest != "BRAK" && normDest.isNotBlank()) {
                // Wydanie całej przesyłki do sektora docelowego
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                val issuedPkg = pkg.copy(scanned = totalColli, status = "WYDANE", dest = normDest, historyTime = timeStr, colli = pkg.colli)
                _localInbound.value = _localInbound.value.filter { it.id != pkg.id && it.awb != pkg.awb }
                _localHistory.value = listOf(issuedPkg) + _localHistory.value.filter { it.id != pkg.id && it.awb != pkg.awb }
                enqueueAndSyncPackages(upserts = listOf(issuedPkg))

                _scanStatus.value = ScanStatus(
                    title = "WYDANO CAŁOŚĆ DO $normDest (KOMPLET)",
                    detail = "AWB: $clean ➔ SEKTOR $normDest (Zatwierdzono całość $totalColli/$totalColli szt.)",
                    dest = normDest,
                    isError = false,
                    timestamp = currentTime,
                    colliScanned = totalColli,
                    colliTotal = totalColli,
                    awb = clean,
                    actionType = "NONE"
                )
                addRecentHistory(clean, normDest, currentTime, "scan")
                addAuditLog("DISPATCH", "Zatwierdzenie całości do sektora $normDest", "AWB: $clean ($totalColli/$totalColli szt.)")
                triggerHapticSuccess()
                if (audioEnabled.value) ttsHelper.playBeepSuccess()
                speak("Wydano całość $totalColli z $totalColli do $normDest")
            } else {
                // Przyjęcie całej przesyłki na stan magazynowy (ZOSTAJE)
                val updatedPkg = pkg.copy(scanned = totalColli, status = "ZOSTAJE", colli = pkg.colli)
                _localInbound.value = _localInbound.value.map {
                    if (it.id == pkg.id || it.awb == pkg.awb) updatedPkg else it
                }
                enqueueAndSyncPackages(upserts = listOf(updatedPkg))

                val sectorDetail = if (normDest != "BRAK" && normDest.isNotBlank()) " • Sektor wywozu: $normDest" else ""
                _scanStatus.value = ScanStatus(
                    title = "PRZYJĘTO CAŁOŚĆ: ZOSTAJE (KOMPLET)",
                    detail = "AWB: $clean • Zatwierdzono całość $totalColli/$totalColli szt. Status ➔ ZOSTAJE$sectorDetail",
                    dest = "ZOSTAJE",
                    isError = false,
                    timestamp = currentTime,
                    colliScanned = totalColli,
                    colliTotal = totalColli,
                    awb = clean,
                    actionType = "NONE"
                )
                addRecentHistory(clean, "ZOSTAJE ($totalColli/$totalColli)", currentTime, "receipt")
                addAuditLog("STATUS_CHANGE", "Zatwierdzenie całości colli ($totalColli/$totalColli)", "AWB: $clean -> ZOSTAJE")
                triggerHapticSuccess()
                if (audioEnabled.value) ttsHelper.playBeepSuccess()
                speak("Zatwierdzono całość $totalColli z $totalColli")
            }
        }
    }

    fun deletePackage(id: String) {
        viewModelScope.launch {
            if (!isAdmin()) {
                addAuditLog("ACCESS_DENIED", "Zablokowano usunięcie przesyłki", "AWB: $id; użytkownik: ${activeUser.value}")
                speak("Usuwanie przesyłek wymaga administratora")
                return@launch
            }
            val matchingIds = (_localInbound.value + _localHistory.value)
                .filter { it.id == id || it.awb == id }
                .map { it.id }
                .toSet() + setOf(id)
            _localInbound.value = _localInbound.value.filter { it.id != id && it.awb != id }
            _localHistory.value = _localHistory.value.filter { it.id != id && it.awb != id }
            enqueueAndSyncPackages(deleteIds = matchingIds)
            addAuditLog("DELETE", "Usunięto przesyłkę $id", "Wykonane przez ${activeUser.value}")
            if (audioEnabled.value) ttsHelper.playBeepSuccess()
            speak("Usunięto przesyłkę")
        }
    }

    fun updateDestination(id: String, newDest: String) {
        viewModelScope.launch {
            val normalizedDest = AwbValidator.normalizeSectorName(newDest)
            val pkg = (inboundPackages.value.ifEmpty { _localInbound.value }).find { it.id == id || it.awb == id }
            if (pkg != null) {
                val updatedPkg = pkg.copy(dest = normalizedDest)
                _localInbound.value = _localInbound.value.map { if (it.id == pkg.id || it.awb == pkg.awb) updatedPkg else it }
                enqueueAndSyncPackages(upserts = listOf(updatedPkg))
            }
            if (audioEnabled.value) ttsHelper.playBeepSuccess()
            speak("Przeniesiono do $normalizedDest")
        }
    }

    fun updatePackageStatusAndDest(id: String, newStatus: String, newDest: String) {
        viewModelScope.launch {
            val allPackages = (inboundPackages.value + historyPackages.value + _localInbound.value + _localHistory.value).distinctBy { it.id }
            val pkg = allPackages.find { it.id == id || it.awb == id }
            if (pkg != null) {
                val effectiveStatus = if (newStatus.isNotBlank()) {
                    AwbValidator.normalizePackageStatus(newStatus)
                } else {
                    AwbValidator.normalizePackageStatus(pkg.status)
                }
                val normalizedDest = AwbValidator.normalizeSectorName(newDest)
                val effectiveDest = if (normalizedDest != "BRAK") normalizedDest else AwbValidator.normalizeSectorName(pkg.dest)
                val updatedPkg = pkg.copy(
                    status = effectiveStatus,
                    dest = effectiveDest,
                    historyTime = if (effectiveStatus == "WYDANE") {
                        pkg.historyTime?.ifBlank { null } ?: currentTimeString()
                    } else null
                )
                if (effectiveStatus == "WYDANE") {
                    _localInbound.value = _localInbound.value.filter { it.id != pkg.id && it.awb != pkg.awb }
                    val histList = _localHistory.value.filter { it.id != pkg.id && it.awb != pkg.awb }.toMutableList()
                    histList.add(0, updatedPkg)
                    _localHistory.value = histList
                } else {
                    _localHistory.value = _localHistory.value.filter { it.id != pkg.id && it.awb != pkg.awb }
                    val inList = _localInbound.value.filter { it.id != pkg.id && it.awb != pkg.awb }.toMutableList()
                    inList.add(0, updatedPkg)
                    _localInbound.value = inList
                }
                enqueueAndSyncPackages(upserts = listOf(updatedPkg))
                addAuditLog("UPDATE", "Zmieniono ${pkg.awb} -> $effectiveStatus ($effectiveDest)", "Wykonane przez ${activeUser.value}")
                val target = if (normalizedDest != "BRAK") normalizedDest else effectiveStatus
                speak("Zaktualizowano $target")
            }
        }
    }

    fun clearDatabase() {
        viewModelScope.launch {
            if (!isAdmin()) {
                addAuditLog("ACCESS_DENIED", "Zablokowano czyszczenie bazy", "Użytkownik: ${activeUser.value}")
                speak("Czyszczenie bazy wymaga administratora")
                return@launch
            }
            _localInbound.value = emptyList()
            _localHistory.value = emptyList()
            _localAcknowledged.value = emptyList()
            _stagingList.value = emptyList()
            _recentScanHistory.value = emptyList()
            _scanStatus.value = ScanStatus()
            syncQueueRepository.enqueueClearPackages(devicePresenceId)
            if (isCloudActive() && _networkAvailable.value) {
                syncPendingLocalPackages()
            }
            addAuditLog("CLEAR_DB", "Wyczyszczono bazę przesyłek i bufor", "Wykonane przez ${activeUser.value}")
            speak("Wyczyszczono bazę danych")
        }
    }

    /**
     * Complete Wipe: Deletes all inbounds, history, staging items, scan histories,
     * audit logs, and fully clears local state as well as remote Firestore collections.
     */
    /**
     * Removes only disposable TTS and temporary export artifacts older than maxAgeMs.
     * Gate camera photos are intentionally protected because they may be waiting for upload.
     */
    fun pruneTempCacheFiles(maxAgeMs: Long = 24L * 60L * 60L * 1000L): Int {
        val cacheDir = getApplication<Application>().cacheDir
        val cutoff = System.currentTimeMillis() - maxAgeMs.coerceAtLeast(0L)
        var deletedFiles = 0

        fun pruneExportTree(directory: File, insideExports: Boolean) {
            directory.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    // Never inspect or delete Gate photos, and do not walk unrelated SDK caches.
                    val isExportsDirectory = child.name.equals("exports", ignoreCase = true)
                    if (child.name != "gate_camera_cache" && (insideExports || isExportsDirectory)) {
                        pruneExportTree(child, insideExports = true)
                        if (isExportsDirectory && child.listFiles().isNullOrEmpty()) child.delete()
                    }
                } else {
                    val extension = child.extension.lowercase(Locale.ROOT)
                    val isRootTempReport = directory == cacheDir && extension in setOf("csv", "pdf", "html")
                    val isTemporaryExport = insideExports && extension in setOf("csv", "pdf", "html")
                    val isTemporaryTts = directory == cacheDir &&
                        child.name.startsWith("tts_openai_") && extension == "mp3"
                    if ((isRootTempReport || isTemporaryExport || isTemporaryTts) &&
                        child.lastModified() <= cutoff) {
                        if (child.delete()) deletedFiles++
                    }
                }
            }
        }

        pruneExportTree(cacheDir, insideExports = false)
        return deletedFiles
    }

    fun refreshAppAndTempCache() {
        viewModelScope.launch(Dispatchers.IO) {
            // Preserve Gate camera cache, databases, app files and Firestore's own persistence.
            val removed = pruneTempCacheFiles()
            withContext(Dispatchers.Main) {
                addAuditLog("CACHE_REFRESH", "Odświeżono pamięć tymczasową aplikacji", "Usunięte pliki: $removed")
                Toast.makeText(getApplication(), "Odświeżono cache tymczasowy. Zdjęcia GATE i dane robocze zachowano.", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun wipeAllSessionAndCache() {
        viewModelScope.launch {
            if (!isAdmin()) {
                addAuditLog("ACCESS_DENIED", "Zablokowano pełne czyszczenie systemu", "Użytkownik: ${activeUser.value}")
                speak("Pełne czyszczenie systemu wymaga administratora")
                return@launch
            }
            _localInbound.value = emptyList()
            _localHistory.value = emptyList()
            _localAcknowledged.value = emptyList()
            _stagingList.value = emptyList()
            _recentScanHistory.value = emptyList()
            _scanStatus.value = ScanStatus()
            _auditLogs.value = emptyList()
            auditLogBuffer.clear()
            syncQueueRepository.enqueueClearPackages(devicePresenceId)

            if (repository.isAvailable() && _networkAvailable.value) {
                repository.wipeEntireFirestoreDatabase()
                val clearOps = syncQueueRepository.getAllPackageOperations()
                    .filter { it.operationType == FirestoreWriteOpEntity.OP_CLEAR_COLLECTION }
                    .map { it.opKey to it.revisionId }
                if (clearOps.isNotEmpty()) {
                    syncQueueRepository.markConfirmed(clearOps)
                }
            }
            speak("Wyczyszczono pamięć podręczną i bazę danych")
        }
    }

    // Live System Diagnostics Engine
    fun runSystemTests() {
        if (_testResults.value.any { it.status == "RUNNING" }) return
        viewModelScope.launch {
            val tests = mutableListOf(
                SystemTestResult("Baza Room / SQLite GATE", "RUNNING", "Weryfikacja kolejki zapisu i SQLite..."),
                SystemTestResult("Chmura Firestore / Auth", "RUNNING", "Sprawdzanie sesji i połączenia..."),
                SystemTestResult("Lektor TTS PL / Audio PCM", "RUNNING", "Testowanie silnika mowy i tonów..."),
                SystemTestResult("Silnik AI (Firebase AI Logic)", "RUNNING", "Weryfikacja modelu i konfiguracji..."),
                SystemTestResult("Walidator AWB / CSV / Sektory", "RUNNING", "Test formatów DHL, FedEx i parsera..."),
                SystemTestResult("Serwer Web Admin LAN", "RUNNING", "Sprawdzanie gniazda HTTP LAN...")
            )
            _testResults.value = tests

            // 1. Real Room Sync Queue + SQLite GATE probe
            tests[0] = withContext(Dispatchers.IO) {
                runCatching {
                    val pkgOps = syncQueueRepository.getAllPackageOperations().size
                    val t1Ops = syncQueueRepository.getAllAtypicalOperations().size
                    val gateStore = com.example.gate.GateStore(getApplication())
                    val gateStats = try {
                        gateStore.getStats()
                    } finally {
                        gateStore.close()
                    }
                    SystemTestResult(
                        "Baza Room / SQLite GATE",
                        "PASS",
                        "Room OK (kolejka: $pkgOps/$t1Ops) • Brama SQLite OK (otwarte: ${gateStats.openDeliveries}, jednostki: ${gateStats.stagingUnits})"
                    )
                }.getOrElse { err ->
                    SystemTestResult("Baza Room / SQLite GATE", "FAIL", "Błąd odczytu bazy: ${err.message ?: "nieznany"}")
                }
            }
            _testResults.value = ArrayList(tests)

            // 2. Real Firestore & Auth check
            val firebaseReady = runCatching {
                com.google.firebase.FirebaseApp.getApps(getApplication()).isNotEmpty()
            }.getOrDefault(false)
            val cloudAuthReady = repository.isAvailable()
            val networkOnline = refreshNetworkStatus()
            tests[1] = when {
                firebaseReady && cloudAuthReady && isCloudOnline.value && networkOnline -> SystemTestResult(
                    "Chmura Firestore / Auth",
                    "PASS",
                    "ONLINE LIVE połączono (${userEmail.value ?: "Google"}) • Aktywnych: ${activeUsersCount.value}"
                )
                firebaseReady && cloudAuthReady && !networkOnline -> SystemTestResult(
                    "Chmura Firestore / Auth",
                    "PASS",
                    "OFFLINE (Brak sieci) • Kolejka Room gotowa"
                )
                firebaseReady && !cloudAuthReady -> SystemTestResult(
                    "Chmura Firestore / Auth",
                    "PASS",
                    if (networkOnline) "Tryb lokalny aktywny • Zaloguj Google dla chmury LIVE"
                    else "OFFLINE (Brak sieci) • Tryb lokalny aktywny"
                )
                else -> SystemTestResult(
                    "Chmura Firestore / Auth",
                    "FAIL",
                    "FirebaseApp niezainicjalizowany"
                )
            }
            _testResults.value = ArrayList(tests)

            // 3. Real TTS + PCM Audio check
            val ttsReady = ttsHelper.isEngineReady()
            val pcmReady = ttsHelper.isPcmAudioAvailable()
            val normSample = ttsHelper.normalizeSpeechForTest("B25", "short")
            val phoneticOk = normSample.contains("dwadzieścia pięć", ignoreCase = true)
            tests[2] = if ((ttsReady || pcmReady) && phoneticOk) {
                val engineNote = if (ttsReady) "Natywny TTS PL gotowy" else "Sygnały PCM 44.1 kHz aktywne (TTS w inicjalizacji)"
                SystemTestResult(
                    "Lektor TTS PL / Audio PCM",
                    "PASS",
                    "$engineNote • Tryb: ${ttsMode.value}"
                )
            } else {
                SystemTestResult(
                    "Lektor TTS PL / Audio PCM",
                    "FAIL",
                    "Silnik TTS niegotowy • sprawdź ustawienia mowy Android"
                )
            }
            _testResults.value = ArrayList(tests)

            // 4. Real Firebase AI Logic / custom key check
            val customAiKey = geminiApiKey.value.isNotBlank() ||
                com.example.BuildConfig.GEMINI_API_KEY.isNotBlank() ||
                (allowOpenAiVisionFallback.value && openAiKey.value.isNotBlank())
            tests[3] = when {
                firebaseReady && customAiKey -> SystemTestResult(
                    "Silnik AI (Firebase AI Logic)",
                    "PASS",
                    "Firebase AI Logic + klucz zapasowy gotowe"
                )
                firebaseReady -> SystemTestResult(
                    "Silnik AI (Firebase AI Logic)",
                    "PASS",
                    "Firebase AI Logic gotowy (bez klucza API)"
                )
                customAiKey -> SystemTestResult(
                    "Silnik AI (Firebase AI Logic)",
                    "PASS",
                    "Wykryto własny klucz API"
                )
                else -> SystemTestResult(
                    "Silnik AI (Firebase AI Logic)",
                    "FAIL",
                    "Brak inicjalizacji Firebase AI Logic i klucza API"
                )
            }
            _testResults.value = ArrayList(tests)

            // 5. Real AWB + CSV + Sector validation execution
            tests[4] = withContext(Dispatchers.Default) {
                val dhlOk = AwbValidator.validateAwbCarrier("1234567890").let { it.valid && it.carrier == "DHL" }
                val fedexOk = AwbValidator.validateAwbCarrier("794801750851").let { it.valid && it.carrier == "FEDEX" }
                val sectorOk = AwbValidator.normalizeSectorName("B25") == "B25" &&
                    AwbValidator.normalizePackageStatus("ZOSTAJE") == "ZOSTAJE" &&
                    AwbValidator.normalizePackageStatus("DOSTARCZONA") == "OCZEKIWANIE"
                val csvOk = AwbValidator.parseSingleStructuredLine("1234567890;2;5.5;PATON")
                    ?.let { it.awb == "1234567890" && it.dest == "PATON" } == true
                if (dhlOk && fedexOk && sectorOk && csvOk) {
                    SystemTestResult(
                        "Walidator AWB / CSV / Sektory",
                        "PASS",
                        "DHL(10), FedEx(12), parser CSV i sektory zweryfikowane"
                    )
                } else {
                    SystemTestResult(
                        "Walidator AWB / CSV / Sektory",
                        "FAIL",
                        "Niezgodność testu walidacji ($dhlOk/$fedexOk/$sectorOk/$csvOk)"
                    )
                }
            }
            _testResults.value = ArrayList(tests)

            // 6. Real LAN Web Admin server state
            tests[5] = if (isLocalWebServerRunning.value) {
                SystemTestResult(
                    "Serwer Web Admin LAN",
                    "PASS",
                    "Aktywny na porcie ${activeWebServerPort.value}"
                )
            } else {
                SystemTestResult(
                    "Serwer Web Admin LAN",
                    "PASS",
                    "Gotowy do uruchomienia na porcie $localWebServerPort (wstrzymany)"
                )
            }
            _testResults.value = ArrayList(tests)

            val failedCount = tests.count { it.status == "FAIL" }
            speak(if (failedCount == 0) "Testy systemowe zakończone pomyślnie" else "Testy wykryły $failedCount błędy")
        }
    }

    // Report and JSON Export
    fun generateReportText(): String {
        val inbound = inboundPackages.value.ifEmpty { _localInbound.value }
        val history = historyPackages.value.ifEmpty { _localHistory.value }
        val physicalBaseStock = inbound.filter { it.status == "ZOSTAJE" }
        val virtualPendingStock = inbound.filter { it.status == "OCZEKIWANIE" }
        val sb = StringBuilder()

        val dateStr = currentDateString()
        sb.append("=== DTA KAPIKLUSKA - RAPORT MAGAZYNOWY ===\n")
        sb.append("Data i czas generowania: ").append(dateStr).append("\n\n")

        sb.append("=========================================\n")
        sb.append("1. PACZKI BAZOWE (Stan Fizyczny - ZOSTAJE)\n")
        sb.append("-----------------------------------------\n")
        sb.append("Suma przesyłek na stanie fizycznym: ").append(physicalBaseStock.size)
            .append(" szt. | Masa: ").append(String.format(Locale.US, "%.1f", physicalBaseStock.sumOf { it.weight ?: 0.0 })).append(" kg\n\n")
        if (physicalBaseStock.isEmpty()) {
            sb.append("  (Brak przesyłek w bazie fizycznej)\n\n")
        } else {
            physicalBaseStock.forEachIndexed { index, p ->
                val colliDisplay = p.colli?.toString() ?: "—"
                val colliStr = if (p.scanned > 0) "${p.scanned}/$colliDisplay" else colliDisplay
                val sectorStr = if (p.dest != "BRAK") " | Sektor: ${p.dest}" else ""
                val weightStr = p.weight?.let { "${it}kg" } ?: "—"
                sb.append("  ${index + 1}. AWB: ${p.awb} | Colli: $colliStr | Masa: $weightStr | Przyjęcie: ${p.dateIn}$sectorStr\n")
            }
            sb.append("\n")
        }

        sb.append("=========================================\n")
        sb.append("2. PACZKI OCZEKUJĄCE (Stan Wirtualny - OCZEKIWANIE)\n")
        sb.append("-----------------------------------------\n")
        sb.append("Suma przesyłek oczekujących: ").append(virtualPendingStock.size)
            .append(" szt. | Masa: ").append(String.format(Locale.US, "%.1f", virtualPendingStock.sumOf { it.weight ?: 0.0 })).append(" kg\n\n")
        if (virtualPendingStock.isEmpty()) {
            sb.append("  (Brak przesyłek w strefie oczekiwania)\n\n")
        } else {
            virtualPendingStock.forEachIndexed { index, p ->
                val colliStr = p.colli?.toString() ?: "—"
                val weightStr = p.weight?.let { "${it}kg" } ?: "—"
                sb.append("  ${index + 1}. AWB: ${p.awb} | Colli: $colliStr | Masa: $weightStr | Data wpisu: ${p.dateIn}\n")
            }
            sb.append("\n")
        }

        sb.append("=========================================\n")
        sb.append("3. SEKTORY (Paczki Wydane w Sektorach Wywozu)\n")
        sb.append("-----------------------------------------\n")
        sb.append("Łącznie wydano dzisiaj: ").append(history.size)
            .append(" przesyłek | Masa: ").append(String.format(Locale.US, "%.1f", history.sumOf { it.weight ?: 0.0 })).append(" kg\n\n")

        val sectors = listOf("PATON", "B25", "B10", "WC")
        val sectorGrouped = history.groupBy { it.dest.uppercase() }

        sectors.forEach { sector ->
            val sectorPkgs = sectorGrouped[sector] ?: emptyList()
            sb.append("--- SEKTOR $sector (${sectorPkgs.size} paczek) ---\n")
            if (sectorPkgs.isEmpty()) {
                sb.append("  (Brak przesyłek w sektorze $sector)\n")
            } else {
                sectorPkgs.forEachIndexed { idx, h ->
                    val time = h.historyTime ?: "--:--"
                    val colliDisplay = h.colli?.toString() ?: "—"
                    val weightDisplay = h.weight?.let { "${it}kg" } ?: "—"
                    sb.append("  ${idx + 1}. AWB: ${h.awb} | Colli: $colliDisplay | Masa: $weightDisplay | Czas wywozu: $time\n")
                }
            }
            sb.append("\n")
        }

        val otherHistory = history.filter { it.dest.uppercase() !in sectors }
        if (otherHistory.isNotEmpty()) {
            sb.append("--- INNE SEKTORY / BEZ SEKTORA (${otherHistory.size} paczek) ---\n")
            otherHistory.forEachIndexed { idx, h ->
                val time = h.historyTime ?: "--:--"
                val colliDisplay = h.colli?.toString() ?: "—"
                val weightDisplay = h.weight?.let { "${it}kg" } ?: "—"
                sb.append("  ${idx + 1}. AWB: ${h.awb} | Colli: $colliDisplay | Masa: $weightDisplay | Sektor: ${h.dest} | Czas: $time\n")
            }
            sb.append("\n")
        }

        sb.append("=========================================\n")
        sb.append("Automatyczny raport wygenerowany w systemie DTA Kapikluska.\n")

        return sb.toString()
    }

    fun exportBackupJSON(): String {
        val inbound = inboundPackages.value.ifEmpty { _localInbound.value }
        val history = historyPackages.value.ifEmpty { _localHistory.value }

        val root = JSONObject()
        val inArray = JSONArray()
        inbound.forEach { pkg ->
            inArray.put(JSONObject().apply {
                put("awb", pkg.awb)
                if (pkg.colli != null) put("colli", pkg.colli) else put("colli", JSONObject.NULL)
                if (pkg.weight != null) put("weight", pkg.weight) else put("weight", JSONObject.NULL)
                put("scanned", pkg.scanned)
                put("status", pkg.status)
                put("dest", pkg.dest)
                put("dateIn", pkg.dateIn)
            })
        }
        val histArray = JSONArray()
        history.forEach { h ->
            histArray.put(JSONObject().apply {
                put("awb", h.awb)
                if (h.colli != null) put("colli", h.colli) else put("colli", JSONObject.NULL)
                if (h.weight != null) put("weight", h.weight) else put("weight", JSONObject.NULL)
                put("dest", h.dest)
                put("historyTime", h.historyTime)
            })
        }
        root.put("inbound", inArray)
        root.put("history", histArray)
        return root.toString(2)
    }

    fun importBackupJSON(jsonStr: String) {
        try {
            val root = JSONObject(jsonStr)
            val inArray = root.optJSONArray("inbound") ?: JSONArray()
            val newIn = mutableListOf<PackageModel>()
            for (i in 0 until inArray.length()) {
                val obj = inArray.getJSONObject(i)
                val colliVal = if (obj.has("colli") && !obj.isNull("colli")) obj.getInt("colli") else null
                val weightVal = if (obj.has("weight") && !obj.isNull("weight")) obj.getDouble("weight") else null
                newIn.add(
                    PackageModel(
                        id = obj.getString("awb"),
                        awb = obj.getString("awb"),
                        colli = colliVal,
                        weight = weightVal,
                        scanned = obj.optInt("scanned", 0),
                        status = obj.optString("status", "ZOSTAJE"),
                        dest = obj.optString("dest", "ZOSTAJE"),
                        dateIn = obj.optString("dateIn", currentDateString())
                    )
                )
            }
            _localInbound.value = newIn
            viewModelScope.launch {
                enqueueAndSyncPackages(upserts = newIn)
            }
            speak("Zaimportowano kopię zapasową")
        } catch (e: Exception) {
            speak("Błąd pliku kopii zapasowej")
        }
    }

    fun copyReportToClipboard(context: Context) {
        val text = generateReportText()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Raport KapiKluska", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Raport skopiowany do schowka!", Toast.LENGTH_SHORT).show()
    }

    fun generateCsvContent(): String {
        val inbounds = inboundPackages.value.ifEmpty { _localInbound.value }
        val history = historyPackages.value.ifEmpty { _localHistory.value }
        val combined = (inbounds + history).distinctBy { it.id }

        val sb = java.lang.StringBuilder()
        sb.append("AWB;KURIER;COLLI;WAGA_KG;STATUS;SEKTOR;DATA;CZAS\n")
        combined.forEach { p ->
            val carrier = if (AwbValidator.isFedEx(p.awb)) "FEDEX" else if (AwbValidator.isDhl(p.awb)) "DHL" else "INNY"
            val colli = p.colli ?: 1
            val weightStr = p.weight?.let { String.format(Locale.US, "%.2f", it) } ?: ""
            val status = p.status
            val dest = p.dest
            val date = p.dateIn
            val time = p.historyTime ?: ""
            sb.append("${p.awb};$carrier;$colli;$weightStr;$status;$dest;$date;$time\n")
        }
        return sb.toString()
    }

    fun sendWarehouseReportViaEmail(context: Context, customRecipient: String? = null) {
        viewModelScope.launch {
            isSendingReportEmail.value = true
            isReportProcessing.value = true
            val targetEmail = customRecipient?.trim()?.ifBlank { null }
                ?: userEmail.value?.trim()?.ifBlank { null }
                ?: imapUser.value.trim().ifBlank { null }
                ?: "Xelnarek@gmail.com"

            val reportText = kotlinx.coroutines.withContext(Dispatchers.Default) {
                generateReportText()
            }
            val date = currentDateString()
            val subject = "DTA KapiKluska - Raport Magazynowy ($date)"

            try {
                val mailtoUri = Uri.parse("mailto:" + Uri.encode(targetEmail))
                val intent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(targetEmail))
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, reportText)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "Wyślij raport e-mail ($targetEmail)"))
                addAuditLog("EMAIL_REPORT", "Otwarto wysyłkę raportu do $targetEmail")
                speak("Otwieram klienta poczty z gotowym raportem")
            } catch (e: Exception) {
                try {
                    val fallback = Intent(Intent.ACTION_SEND).apply {
                        type = "message/rfc822"
                        putExtra(Intent.EXTRA_EMAIL, arrayOf(targetEmail))
                        putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, reportText)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(fallback, "Wyślij raport e-mail"))
                    speak("Otwieram klienta poczty z raportem")
                } catch (err: Exception) {
                    Toast.makeText(context, "Brak aplikacji pocztowej w systemie", Toast.LENGTH_LONG).show()
                    speak("Brak aplikacji pocztowej w systemie")
                }
            } finally {
                kotlinx.coroutines.delay(200L)
                isSendingReportEmail.value = false
                isReportProcessing.value = false
            }
        }
    }

    fun sendCsvExportViaEmail(context: Context, customRecipient: String? = null) {
        viewModelScope.launch {
            isSendingReportEmail.value = true
            isReportProcessing.value = true
            val targetEmail = customRecipient?.trim()?.ifBlank { null }
                ?: userEmail.value?.trim()?.ifBlank { null }
                ?: imapUser.value.trim().ifBlank { null }
                ?: "Xelnarek@gmail.com"

            val csvText = kotlinx.coroutines.withContext(Dispatchers.Default) {
                generateCsvContent()
            }
            val date = currentDateString()
            val subject = "DTA KapiKluska - Wykaz Paczek CSV ($date)"

            try {
                val mailtoUri = Uri.parse("mailto:" + Uri.encode(targetEmail))
                val intent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(targetEmail))
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, "W załączeniu przesyłam zestawienie paczek z systemu magazynowego KapiKluska WMS ($date).\n\nDane CSV:\n\n$csvText")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "Wyślij CSV na e-mail ($targetEmail)"))
                addAuditLog("EMAIL_CSV", "Otwarto wysyłkę CSV do $targetEmail")
                speak("Otwieram klienta poczty z wykazem CSV")
            } catch (e: Exception) {
                try {
                    val fallback = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_EMAIL, arrayOf(targetEmail))
                        putExtra(Intent.EXTRA_SUBJECT, subject)
                        putExtra(Intent.EXTRA_TEXT, csvText)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(fallback, "Wyślij CSV na e-mail"))
                } catch (err: Exception) {
                    Toast.makeText(context, "Brak aplikacji pocztowej w systemie", Toast.LENGTH_LONG).show()
                }
            } finally {
                kotlinx.coroutines.delay(200L)
                isSendingReportEmail.value = false
                isReportProcessing.value = false
            }
        }
    }

    fun generateFullDecryptedAppCodeAndDataReport(): String {
        val inbound = inboundPackages.value.ifEmpty { _localInbound.value }
        val history = historyPackages.value.ifEmpty { _localHistory.value }
        val user = activeUser.value

        val sb = StringBuilder()
        sb.appendLine("=========================================================================")
        sb.appendLine("   KAPIKLUSKA ARCHITECTURE & SOURCE CODE MANIFEST - DECRYPTED FOR PIOTR")
        sb.appendLine("   Wygenerowano: ${currentDateString()} ${currentTimeString()}")
        sb.appendLine("   Operator / Admin: $user (Administrator Piotr - Dostęp Odblokowany)")
        sb.appendLine("=========================================================================\n")

        sb.appendLine("--- 1. INFORMACJE ARCHITEKTONICZNE I KONFIGURACJA APLIKACJI ---")
        sb.appendLine("Nazwa Aplikacji: KapiKluska Warehouse Manager")
        sb.appendLine("Pakiet Główny Namespace: com.example")
        sb.appendLine("Application ID: ${com.example.BuildConfig.APPLICATION_ID}")
        sb.appendLine("Stan Chmury Firestore: ${if (isCloudOnline.value) "ONLINE (Połączono z bazą)" else "OFFLINE (Tryb Lokalny)"}")
        sb.appendLine("Liczba Aktywnych Skanerów: ${activeUsersCount.value}")
        sb.appendLine("Klucz Gemini API Vision/OCR: ${if (geminiApiKey.value.isNotBlank()) "SKONFIGUROWANY (UKRYTY)" else "DOMYŚLNY LOKALNY"}")
        sb.appendLine("Klucz OpenAI TTS API: ${if (openAiKey.value.isNotBlank()) "SKONFIGUROWANY (UKRYTY)" else "BRAK (KORZYSTA Z SILNIKA ANDROID TTS PL)"}")
        sb.appendLine("Tryb Głosu TTS: ${voiceMode.value.uppercase()} (${ttsMode.value})")
        sb.appendLine()

        sb.appendLine("--- 2. OPIS ARCHITEKTURY KODU APKI (KOD DEWELOPERSKI I MODUŁY) ---")
        sb.appendLine("[MODULE 1] MainActivity.kt -> Główny kontener Android, viewport Jetpack Compose, obsługa kamery i nawigacji tabów.")
        sb.appendLine("[MODULE 2] AppViewModel.kt -> ViewModel stanu aplikacji, silnik synchronizacji Firestore, transakcje statusów OCZEKIWANIE -> ZOSTAJE -> WYDANE, synteza TTS PL.")
        sb.appendLine("[MODULE 3] ScanTab.kt -> Skaner barwnych sektorów (Wydania: PATON/B25/B10/WC, Przyjęcie: ZOSTAJE, Oczekiwanie: Stan Wirtualny), wsparcie skanera wizyjnego MLKit z podglądem na żywo.")
        sb.appendLine("[MODULE 4] DatabaseTab.kt -> Baza danych z filtrami sektorów i statusów OCZEKIWANIE / ZOSTAJE, wyszukiwarka AWB, szybka zmiana statusu i usuwanie dla Admina Piotra.")
        sb.appendLine("[MODULE 5] ImportTab.kt -> Smart Paste 3-kolumnowy, skaner OCR z kamery (Gemini/MLKit), bufor staging i masowe przypisywanie sektorów.")
        sb.appendLine("[MODULE 6] SummaryTab.kt -> Panel wskaźników KPI, diagnostyka systemu, zapis i odczyt kopii JSON, Odszyfrowanie i Kopiowanie Kodu dla Admina Piotra.")
        sb.appendLine("[MODULE 7] FirestoreRepository.kt -> Repozytorium chmury Google Firestore, kolejkowanie zdarzeń audytowych i synchronizacja stanu offline.")
        sb.appendLine()

        sb.appendLine("--- 3. PEŁNA BAZA DANYCH W CZASIE RZECZYWISTYM (STATUS OCZEKIWANIE I ZOSTAJE) ---")
        sb.appendLine("W Buforze (Przychodzące / Oczekujące): ${inbound.size} szt. (Masa: ${String.format(Locale.US, "%.1f", inbound.sumOf { it.weight ?: 0.0 })} kg)")
        sb.appendLine(" - Podział statusów w buforze: OCZEKIWANIE: ${inbound.count { it.status == "OCZEKIWANIE" }} szt. | ZOSTAJE: ${inbound.count { it.status == "ZOSTAJE" }} szt.")
        sb.appendLine("Wydane Dzisiaj: ${history.size} szt. (Masa: ${String.format(Locale.US, "%.1f", history.sumOf { it.weight ?: 0.0 })} kg)")
        sb.appendLine()

        sb.appendLine("--- 4. PEŁNY DUMP BAZY DANYCH (JSON FORMAT) ---")
        sb.appendLine(exportBackupJSON())
        sb.appendLine()

        sb.appendLine("--- 5. DUMP REJESTRU AUDYTOWEGO ZDARZEŃ (AUDIT LOGS) ---")
        sb.appendLine(exportAuditLogsText())

        return sb.toString()
    }

    fun copySingleAwb(context: Context, awb: String) {
        if (!isAdmin()) {
            Toast.makeText(context, "Kopiowanie numerów paczek dozwolone tylko dla Administratora (Piotr)", Toast.LENGTH_SHORT).show()
            speak("Dostęp zablokowany. Wymagany Administrator Piotr.")
            return
        }
        val clean = cleanAwb(awb).ifBlank { awb.trim() }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("AWB", clean)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "📋 Skopiowano AWB: $clean (Piotr Admin)", Toast.LENGTH_SHORT).show()
        addAuditLog("ADMIN_COPY", "Skopiowano AWB $clean", "Piotr Admin")
    }

    fun copyAwbListToClipboard(context: Context, packages: List<PackageModel>, includeDetails: Boolean = false) {
        if (!isAdmin()) {
            Toast.makeText(context, "Kopiowanie numerów paczek dozwolone tylko dla Administratora (Piotr)", Toast.LENGTH_SHORT).show()
            speak("Dostęp zablokowany. Wymagany Administrator Piotr.")
            return
        }
        if (packages.isEmpty()) {
            Toast.makeText(context, "Brak przesyłek na wybranej liście.", Toast.LENGTH_SHORT).show()
            return
        }
        val payload = if (includeDetails) {
            packages.joinToString("\n") { "${it.awb};${it.dest};${it.status};${it.colli};${it.weight}" }
        } else {
            packages.joinToString("\n") { it.awb }
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("AWB List", payload)
        clipboard.setPrimaryClip(clip)
        val msg = "📋 Skopiowano ${packages.size} numerów AWB do schowka! (Piotr Admin)"
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        speak("Skopiowano ${packages.size} numerów paczek")
        addAuditLog("ADMIN_COPY", "Skopiowano listę ${packages.size} numerów AWB", "Piotr Admin")
    }

    fun copyFullAppCodeAndDataToClipboard(context: Context) {
        if (!isAdmin()) {
            Toast.makeText(context, "Dostęp zablokowany. Wymagany Admin Piotr.", Toast.LENGTH_SHORT).show()
            speak("Dostęp zablokowany. Wymagane uprawnienia administratora.")
            return
        }
        val decryptedPayload = generateFullDecryptedAppCodeAndDataReport()
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("KapiKluska Code & Data Manifest", decryptedPayload)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Kod i baza danych zdekodowane i skopiowane do schowka!", Toast.LENGTH_LONG).show()
        speak("Kod aplikacji i baza danych zdekodowane i skopiowane do schowka.")
        addAuditLog("ADMIN_DECRYPT", "Odszyfrowanie i skopiowanie kodu oraz bazy danych", "Wykonane przez Admina ${activeUser.value}")
    }

    private fun addRecentHistory(awb: String, dest: String, time: String, type: String) {
        val entry = ScanHistoryEntry(awb, dest, time, type)
        _recentScanHistory.value = (listOf(entry) + _recentScanHistory.value).take(20)
    }

    fun cleanAwb(raw: String?): String = AwbValidator.cleanAwb(raw)

    fun normalizeSectorName(raw: String?): String = AwbValidator.normalizeSectorName(raw)

    fun normalizePackageStatus(rawStatus: String?): String = AwbValidator.normalizePackageStatus(rawStatus)

    fun validateAwbCarrier(rawAwb: String?): AwbValidationResult = AwbValidator.validateAwbCarrier(rawAwb)

    fun startLocalWebServer() {
        try {
            if (localWebServer?.isRunning == true) return
            if (localWebServer == null) {
                localWebServer = com.example.service.LocalWebServer(
                    context = getApplication(),
                    port = localWebServerPort,
                    packagesJsonProvider = { getPackagesJson() },
                    logsJsonProvider = { getAuditLogsJson() },
                    onUpdateStatus = { id, status, dest ->
                        updatePackageStatusAndDest(id, status, dest)
                    },
                    onDeletePackage = { id ->
                        deletePackage(id)
                    },
                    onAddPackage = { awb, colli, weight, dest, status ->
                        addManualPackage(awb, colli, weight, dest, status)
                    },
                    onStateChanged = { running, boundPort ->
                        val wasRunning = isLocalWebServerRunning.value
                        isLocalWebServerRunning.value = running
                        activeWebServerPort.value = boundPort
                        if (running && !wasRunning) {
                            addAuditLog("WEB_SERVER", "Uruchomiono lokalny serwer HTTP na porcie $boundPort")
                        }
                    },
                    gateStateJsonProvider = { getGateStateJson() },
                    gatePhotoBytesProvider = { photoId -> gateWebFacade.resolvePhotoBytes(photoId) },
                    gateCsvProvider = { getGateCsv() },
                    onGateAction = { action, payloadJson -> executeGateActionJson(action, payloadJson) },
                    t1StateJsonProvider = { getT1StateJson() },
                    onT1Action = { action, payloadJson -> executeT1ActionJson(action, payloadJson) },
                    isAdminProvider = { isAdmin() }
                )
            }
            localWebServer?.start()
        } catch (e: Throwable) {
            android.util.Log.e("AppViewModel", "Błąd startu serwera lokalnego", e)
        }
    }

    fun getLocalServerToken(): String? = localWebServer?.sessionToken

    fun stopLocalWebServer() {
        localWebServer?.stop()
        isLocalWebServerRunning.value = false
    }

    fun getGateStateJson(): String = gateWebFacade.buildGateStateJson()

    fun getGatePhotoDataUrl(photoId: String): String = gateWebFacade.getPhotoDataUrl(photoId)

    fun getGateCsv(): String = gateWebFacade.buildGateCsv()

    fun executeGateActionJson(action: String, payloadJson: String): Pair<Int, String> {
        val payload = runCatching { JSONObject(payloadJson.ifBlank { "{}" }) }.getOrNull() ?: JSONObject()
        val result = gateWebFacade.executeGateAction(action, payload)
        return result.httpStatus to result.toJsonString()
    }

    fun getT1StateJson(): String = com.example.gate.GateWebFacade.buildT1StateJson(atypicalViewModel)

    fun executeT1ActionJson(action: String, payloadJson: String): Pair<Int, String> {
        val payload = runCatching { JSONObject(payloadJson.ifBlank { "{}" }) }.getOrNull() ?: JSONObject()
        val result = com.example.gate.GateWebFacade.executeT1Action(
            t1ViewModel = atypicalViewModel,
            action = action,
            payload = payload,
            defaultOperator = activeUser.value,
            isAdmin = isAdmin(),
            onAfterMutation = { act, details ->
                addAuditLog(act, details, "Control Tower Web")
            }
        )
        return result.httpStatus to result.toJsonString()
    }

    private fun notifyGateWebMutation(action: String, details: String) {
        gateWebRevision.value = gateWebRevision.value + 1L
        addAuditLog(action, details, "Control Tower Web (Gate CFS)")
        if (isCloudOnline.value) {
            viewModelScope.launch(Dispatchers.IO) {
                if (gateCloudSyncRepo.hasAuthenticatedSession()) {
                    gateCloudSyncRepo.flushOutboxAndPhotos(gateStore)
                    gateWebRevision.value = gateWebRevision.value + 1L
                }
            }
        }
    }

    fun getPackagesJson(): String {
        return try {
            val inbounds = inboundPackages.value.ifEmpty { _localInbound.value }
            val history = historyPackages.value.ifEmpty { _localHistory.value }
            val combined = (inbounds + history).distinctBy { it.id }
            val array = JSONArray()
            combined.forEach { p ->
                val obj = JSONObject()
                obj.put("id", p.id)
                obj.put("awb", p.awb)
                obj.put("colli", p.colli ?: 1)
                obj.put("weight", p.weight ?: 0.0)
                obj.put("dest", p.dest)
                obj.put("status", p.status)
                obj.put("scanned", p.scanned)
                obj.put("carrier", if (AwbValidator.isFedEx(p.awb)) "FEDEX" else "DHL")
                obj.put("historyTime", p.historyTime ?: "")
                obj.put("operator", activeUser.value)
                obj.put("createdAt", p.dateIn)
                array.put(obj)
            }
            array.toString()
        } catch (e: Exception) {
            "[]"
        }
    }

    fun getAuditLogsJson(): String {
        return try {
            val logs = auditLogs.value
            val array = JSONArray()
            logs.take(100).forEach { l ->
                val obj = JSONObject()
                obj.put("id", l.id)
                obj.put("action", l.type)
                obj.put("operator", l.user)
                obj.put("timestamp", l.timestamp)
                obj.put("details", if (l.details.isNotBlank()) "${l.message} - ${l.details}" else l.message)
                array.put(obj)
            }
            array.toString()
        } catch (e: Exception) {
            "[]"
        }
    }

    fun sendAdminPanelHtmlViaEmail(context: Context, customRecipient: String? = null) {
        val targetEmail = customRecipient?.trim()?.ifBlank { null }
            ?: userEmail.value?.trim()?.ifBlank { null }
            ?: imapUser.value.trim().ifBlank { null }
            ?: "Xelnarek@gmail.com"

        try {
            val assetContent = context.assets.open("admin_panel.html").bufferedReader().use { it.readText() }
            val exportFile = File(context.cacheDir, "KapiKluska_ControlTower_Web.html")
            exportFile.writeText(assetContent)
            val uri = androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                exportFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/html"
                putExtra(Intent.EXTRA_EMAIL, arrayOf(targetEmail))
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "KapiKluska WMS - Plik Panelu Dyspozytorskiego HTML")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "W załączeniu przesyłam samodzielny plik panelu dyspozytorskiego KapiKluska Control Tower (KapiKluska_ControlTower_Web.html).\n\nMożesz go otworzyć bezpośrednio na dowolnym komputerze w przeglądarce Chrome lub Edge (wystarczy podwójne kliknięcie).\n\nPozdrawiamy,\nKapiKluska WMS Engine"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Wyślij panel HTML na e-mail ($targetEmail)"))
            addAuditLog("EMAIL_HTML", "Wysłano plik panelu web do $targetEmail")
            speak("Otwieram klienta poczty z plikiem panelu web")
        } catch (e: Exception) {
            Toast.makeText(context, "Błąd wysyłki pliku: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun generateAndOpenAuditPdf(context: Context) {
        viewModelScope.launch {
            isGeneratingAuditPdf.value = true
            isReportProcessing.value = true
            try {
                val pdfFile = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    com.example.util.AuditReportPdfGenerator.generateAuditReportPdf(context)
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    pdfFile
                )
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val chooser = Intent.createChooser(viewIntent, "Otwórz lub pobierz Audyt Techniczny PDF").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                addAuditLog("AUDIT_PDF", "Wygenerowano raport audytu technicznego PDF")
                speak("Wygenerowano raport audytu technicznego PDF")
            } catch (e: Exception) {
                try {
                    val pdfFile = File(context.cacheDir, "Audyt_Techniczny_KapiKluska_WMS.pdf")
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        pdfFile
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "Audyt Techniczny & Wycena - KapiKluska WMS")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Pobierz lub zapisz Audyt PDF"))
                } catch (ex: Exception) {
                    Toast.makeText(context, "Błąd generowania PDF: ${e.message}", Toast.LENGTH_LONG).show()
                }
            } finally {
                kotlinx.coroutines.delay(200L)
                isGeneratingAuditPdf.value = false
                isReportProcessing.value = false
            }
        }
    }

    fun sendAuditPdfViaEmail(context: Context, customRecipient: String? = null) {
        viewModelScope.launch {
            isGeneratingAuditPdf.value = true
            isSendingReportEmail.value = true
            isReportProcessing.value = true
            val targetEmail = customRecipient?.trim()?.ifBlank { null }
                ?: userEmail.value?.trim()?.ifBlank { null }
                ?: imapUser.value.trim().ifBlank { null }
                ?: "Xelnarek@gmail.com"

            try {
                val pdfFile = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    com.example.util.AuditReportPdfGenerator.generateAuditReportPdf(context)
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    pdfFile
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(targetEmail))
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "KapiKluska WMS & Global - Master Audyt Techniczny & Wycena (Wrocław Q4 2026)")
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Szanowni Państwo,\n\nW załączeniu przesyłam aktualny, szczegółowy audyt techniczny i architektoniczny platformy KapiKluska WMS & Global (Audyt_Techniczny_KapiKluska_WMS.pdf - 15 stron).\n\nDokument (~53 150 LOC Kotlin, 77 plików) zawiera:\n1. Pełną analizę trzech filarów operacyjnych: KapiKluska Global (Gate CFS Export/Import, alejki, wagi sumaryczne, E-Brama, rampy), Moduł Paczki (Room SyncQueue + AwbValidator + Dual-AI OCR Gemini/App Check) oraz izolowany Rejestr T1/MRN (KK-NST).\n2. Warstwę wydajności, audio i bezpieczeństwa: silnik GPU Compose 120 Hz (drawWithCache/HDR), 6-waveform AudioTrack PCM (tanh + playBeepTap) + TTS PL, CredentialVault & SecureVault (Android Keystore AES-256-GCM), Google Sign-In z auto-odświeżaniem tokena, wbudowany serwer HTTP :8080 i Control Tower offline.\n3. Sterownik przemysłowy drukarki Zebra ZM600 (ZPL II, TCP 9100, telemetria ~HS, 7 kodów 1D/2D, manifesty).\n4. Benchmark rynkowy 2026 (Comarch, Asseco, Zebra, SAP), weryfikację QA (80 testów Robolectric/JUnit + 9/9 reguł emulatora Firestore) oraz kosztorys WBS (1 240 roboczogodzin) wg stawek Software House we Wrocławiu (205 - 265 PLN/h netto, średnia wycena: 291 400 PLN netto, TCO 3 lata: 305 tys. zł, ROI < 3.8 mies.).\n\nPozdrawiamy,\nKapiKluska WMS Engineering Team"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(intent, "Wyślij audyt PDF na e-mail ($targetEmail)"))
                addAuditLog("EMAIL_AUDIT_PDF", "Wysłano audyt techniczny PDF do $targetEmail")
                speak("Otwieram klienta poczty z załącznikiem audytu PDF")
            } catch (e: Exception) {
                Toast.makeText(context, "Błąd wysyłki audytu PDF: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                kotlinx.coroutines.delay(200L)
                isGeneratingAuditPdf.value = false
                isSendingReportEmail.value = false
                isReportProcessing.value = false
            }
        }
    }

    // =========================================================================
    // Zebra ZM600 Label Printer (TCP/IP 9100, ZPL II 100x150 mm 203 DPI)
    // =========================================================================

    private fun loadZebraPrinterSettings() {
        runCatching {
            val rawConfig = prefs.getString("zebra_printer_config", null)
            if (!rawConfig.isNullOrBlank()) {
                val decoded = zebraJson.decodeFromString<com.example.data.ZebraPrinterConfig>(rawConfig)
                zebraConfig.value = decoded
                printerStatus.value = if (decoded.ipAddress.isNotBlank()) {
                    com.example.data.PrinterConnectionState(
                        status = com.example.data.PrinterStatusKind.IDLE,
                        message = "Gotowa: ${decoded.ipAddress}:${decoded.port}",
                        details = "Kliknij TEST ~HS aby sprawdzić status głowicy i papieru"
                    )
                } else {
                    com.example.data.PrinterConnectionState()
                }
            }
            val rawTemplates = prefs.getString("zebra_custom_templates", null)
            if (!rawTemplates.isNullOrBlank()) {
                val customList = zebraJson.decodeFromString<List<com.example.data.LabelTemplateConfig>>(rawTemplates)
                    .filter { !it.isBuiltIn }
                labelTemplates.value = com.example.data.ZebraDefaultTemplates.builtInTemplates + customList
            }
        }
    }

    private fun persistZebraConfig(config: com.example.data.ZebraPrinterConfig) {
        runCatching {
            prefs.edit().putString("zebra_printer_config", zebraJson.encodeToString(config)).apply()
        }
    }

    private fun persistCustomTemplates(allTemplates: List<com.example.data.LabelTemplateConfig>) {
        runCatching {
            val customOnly = allTemplates.filter { !it.isBuiltIn }
            prefs.edit().putString("zebra_custom_templates", zebraJson.encodeToString(customOnly)).apply()
        }
    }

    fun openPrinterConfigDialog() {
        showPrinterConfigDialog.value = true
    }

    fun closePrinterConfigDialog() {
        showPrinterConfigDialog.value = false
    }

    fun saveZebraConfig(newConfig: com.example.data.ZebraPrinterConfig) {
        val updatedProfiles = newConfig.profiles.map { profile ->
            if (profile.id == newConfig.activeProfileId) {
                profile.copy(
                    name = newConfig.printerName,
                    ipAddress = newConfig.ipAddress,
                    port = newConfig.port
                )
            } else {
                profile
            }
        }
        val finalConfig = newConfig.copy(profiles = updatedProfiles)
        zebraConfig.value = finalConfig
        persistZebraConfig(finalConfig)

        printerStatus.value = if (finalConfig.ipAddress.isNotBlank()) {
            com.example.data.PrinterConnectionState(
                status = com.example.data.PrinterStatusKind.IDLE,
                message = "Zapisano: ${finalConfig.ipAddress}:${finalConfig.port}",
                details = "${finalConfig.printerName} • ${finalConfig.labelWidthMm}×${finalConfig.labelHeightMm} mm (${finalConfig.dpi} DPI)"
            )
        } else {
            com.example.data.PrinterConnectionState()
        }
    }

    fun addZebraProfile(name: String, ip: String, port: Int) {
        val cleanName = name.trim().ifBlank { "Zebra ZM600 (${zebraConfig.value.profiles.size + 1})" }
        val newProfile = com.example.data.ZebraPrinterProfile(
            id = "zm_${System.currentTimeMillis()}",
            name = cleanName,
            ipAddress = ip.trim(),
            port = port.coerceIn(1, 65535)
        )
        val updated = zebraConfig.value.copy(
            activeProfileId = newProfile.id,
            printerName = newProfile.name,
            ipAddress = newProfile.ipAddress,
            port = newProfile.port,
            profiles = zebraConfig.value.profiles + newProfile
        )
        zebraConfig.value = updated
        persistZebraConfig(updated)
        Toast.makeText(getApplication(), "Dodano profil drukarki: $cleanName", Toast.LENGTH_SHORT).show()
    }

    fun selectZebraProfile(profile: com.example.data.ZebraPrinterProfile) {
        val updated = zebraConfig.value.copy(
            activeProfileId = profile.id,
            printerName = profile.name,
            ipAddress = profile.ipAddress,
            port = profile.port
        )
        zebraConfig.value = updated
        persistZebraConfig(updated)
    }

    fun deleteZebraProfile(profileId: String) {
        val current = zebraConfig.value
        val remaining = current.profiles.filter { it.id != profileId }
        if (remaining.isEmpty()) return
        val nextActive = if (current.activeProfileId == profileId) remaining.first() else remaining.find { it.id == current.activeProfileId } ?: remaining.first()
        val updated = current.copy(
            activeProfileId = nextActive.id,
            printerName = nextActive.name,
            ipAddress = nextActive.ipAddress,
            port = nextActive.port,
            profiles = remaining
        )
        zebraConfig.value = updated
        persistZebraConfig(updated)
    }

    fun testZebraConnection(ip: String = zebraConfig.value.ipAddress, port: Int = zebraConfig.value.port) {
        viewModelScope.launch {
            printerStatus.value = com.example.data.PrinterConnectionState(
                status = com.example.data.PrinterStatusKind.CHECKING,
                message = "Łączenie z $ip:$port...",
                details = "Wysyłam zapytanie diagnostyczne ~HS do Zebra ZM600"
            )
            val result = com.example.service.ZebraSocketService.queryHostStatus(ip, port)
            val nowTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            result.onSuccess { hostStatus ->
                printerStatus.value = com.example.data.PrinterConnectionState(
                    status = if (hostStatus.hasBlockingAlert) {
                        com.example.data.PrinterStatusKind.ERROR
                    } else {
                        com.example.data.PrinterStatusKind.ONLINE
                    },
                    message = if (hostStatus.hasBlockingAlert) {
                        "UWAGA DRUKARKI ($ip:$port)"
                    } else {
                        "POŁĄCZONO ($ip:$port)"
                    },
                    details = hostStatus.summaryMessage,
                    lastCheckedAt = nowTime
                )
                addAuditLog("ZEBRA_TEST", "Test połączenia Zebra ($ip:$port): ${hostStatus.summaryMessage}")
                speak(if (hostStatus.hasBlockingAlert) "Uwaga stan drukarki Zebra" else "Drukarka Zebra połączona")
            }.onFailure { err ->
                printerStatus.value = com.example.data.PrinterConnectionState(
                    status = com.example.data.PrinterStatusKind.ERROR,
                    message = "BŁĄD POŁĄCZENIA ($ip:$port)",
                    details = err.message ?: "Brak odpowiedzi z portu 9100",
                    lastCheckedAt = nowTime
                )
                addAuditLog("ZEBRA_ERROR", "Błąd testu Zebra ($ip:$port): ${err.message}")
                speak("Błąd połączenia z drukarką")
            }
        }
    }

    fun printTestZebraLabel(configOverride: com.example.data.ZebraPrinterConfig = zebraConfig.value) {
        viewModelScope.launch {
            val zpl = com.example.service.ZebraZplService.buildTestLabelZpl(configOverride)
            printerStatus.value = com.example.data.PrinterConnectionState(
                status = com.example.data.PrinterStatusKind.PRINTING,
                message = "Wysyłanie etykiety testowej...",
                details = "${configOverride.ipAddress}:${configOverride.port}"
            )
            val res = com.example.service.ZebraSocketService.sendZpl(
                ip = configOverride.ipAddress,
                port = configOverride.port,
                zpl = zpl,
                useUtf8Polish = configOverride.useUtf8Polish
            )
            val nowTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            res.onSuccess { job ->
                printerStatus.value = com.example.data.PrinterConnectionState(
                    status = com.example.data.PrinterStatusKind.ONLINE,
                    message = "WYDRUK TESTOWY WYSŁANY",
                    details = "Przesłano ${job.bytesSent} B ZPL w ${job.durationMs} ms do ${job.ip}:${job.port}",
                    lastCheckedAt = nowTime
                )
                Toast.makeText(getApplication(), "✅ Wysłano etykietę testową (${job.bytesSent} B • ${job.durationMs} ms)", Toast.LENGTH_SHORT).show()
                addAuditLog("ZEBRA_PRINT", "Wydruk testowy Zebra ZM600 (${job.ip}:${job.port}, ${job.bytesSent} B, ${job.durationMs} ms)")
            }.onFailure { err ->
                printerStatus.value = com.example.data.PrinterConnectionState(
                    status = com.example.data.PrinterStatusKind.ERROR,
                    message = "BŁĄD DRUKU TESTOWEGO",
                    details = err.message ?: "Błąd gniazda TCP 9100",
                    lastCheckedAt = nowTime
                )
                Toast.makeText(getApplication(), "❌ ${err.message}", Toast.LENGTH_LONG).show()
                addAuditLog("ZEBRA_ERROR", "Błąd wydruku testowego Zebra: ${err.message}")
            }
        }
    }

    private fun detectCarrierLabel(awb: String): String {
        return when {
            AwbValidator.isDhl(awb) -> "DHL"
            AwbValidator.isFedEx(awb) -> "FEDEX"
            else -> "KURIER"
        }
    }

    fun openPrintEditorFromScan() {
        val status = scanStatus.value
        val awb = status.awb.trim()
        val matchedPkg = inboundPackages.value.find { it.awb == awb } ?: historyPackages.value.find { it.awb == awb }
        val defaultTpl = if (status.dest == "ZOSTAJE") {
            labelTemplates.value.find { it.id == "zostaje_buffer_100x150" } ?: labelTemplates.value.first()
        } else if (status.colliTotal > 1) {
            labelTemplates.value.find { it.id == "multi_colli_100x150" } ?: labelTemplates.value.first()
        } else {
            labelTemplates.value.first()
        }
        val nowTime = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        activePrintDraft.value = com.example.data.PrintLabelDraft(
            awb = awb,
            carrier = detectCarrierLabel(awb),
            sector = status.dest.ifBlank { matchedPkg?.dest ?: "BRAK" },
            colliIndex = maxOf(1, status.colliScanned),
            colliTotal = maxOf(1, status.colliTotal.takeIf { it > 0 } ?: (matchedPkg?.colli ?: 1)),
            weightKg = matchedPkg?.weight,
            operatorName = activeUser.value,
            timestamp = nowTime,
            note = defaultTpl.defaultNote,
            locationSlot = defaultTpl.defaultLocationSlot,
            isPriority = defaultTpl.defaultPriority,
            isFragile = defaultTpl.defaultFragile,
            headerText = defaultTpl.headerText,
            copies = 1,
            printAllMultiColliSeries = false,
            templateId = defaultTpl.id,
            layoutStyle = defaultTpl.layoutStyle,
            barcodeType = defaultTpl.barcodeType,
            showCarrierBadge = defaultTpl.showCarrierBadge,
            showSectorBanner = defaultTpl.showSectorBanner,
            showColliBox = defaultTpl.showColliBox,
            showWeightBox = defaultTpl.showWeightBox,
            showTimestamp = defaultTpl.showTimestamp,
            useCustomRawZpl = defaultTpl.customRawZplOverride.isNotBlank(),
            rawZplOverride = defaultTpl.customRawZplOverride,
            isCustomBlockMode = defaultTpl.isCustomBlockMode,
            customDesign = defaultTpl.customDesign ?: com.example.data.ZebraDefaultTemplates.defaultCustomDesign()
        )
    }

    fun openPrintEditorForPackage(pkg: PackageModel) {
        val defaultTpl = when {
            pkg.status == "ZOSTAJE" && (pkg.dest == "BRAK" || pkg.dest == "ZOSTAJE") ->
                labelTemplates.value.find { it.id == "zostaje_buffer_100x150" } ?: labelTemplates.value.first()
            (pkg.colli ?: 1) > 1 ->
                labelTemplates.value.find { it.id == "multi_colli_100x150" } ?: labelTemplates.value.first()
            else -> labelTemplates.value.first()
        }
        val nowTime = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        activePrintDraft.value = com.example.data.PrintLabelDraft(
            awb = pkg.awb,
            carrier = detectCarrierLabel(pkg.awb),
            sector = pkg.dest.ifBlank { pkg.status },
            colliIndex = maxOf(1, pkg.scanned.takeIf { it > 0 } ?: 1),
            colliTotal = maxOf(1, pkg.colli ?: 1),
            weightKg = pkg.weight,
            operatorName = activeUser.value,
            timestamp = nowTime,
            note = defaultTpl.defaultNote,
            locationSlot = defaultTpl.defaultLocationSlot,
            isPriority = defaultTpl.defaultPriority,
            isFragile = defaultTpl.defaultFragile,
            headerText = defaultTpl.headerText,
            copies = 1,
            printAllMultiColliSeries = false,
            templateId = defaultTpl.id,
            layoutStyle = defaultTpl.layoutStyle,
            barcodeType = defaultTpl.barcodeType,
            showCarrierBadge = defaultTpl.showCarrierBadge,
            showSectorBanner = defaultTpl.showSectorBanner,
            showColliBox = defaultTpl.showColliBox,
            showWeightBox = defaultTpl.showWeightBox,
            showTimestamp = defaultTpl.showTimestamp,
            useCustomRawZpl = defaultTpl.customRawZplOverride.isNotBlank(),
            rawZplOverride = defaultTpl.customRawZplOverride,
            isCustomBlockMode = defaultTpl.isCustomBlockMode,
            customDesign = defaultTpl.customDesign ?: com.example.data.ZebraDefaultTemplates.defaultCustomDesign()
        )
    }

    fun openManualPrintEditor() {
        val defaultTpl = labelTemplates.value.first()
        val nowTime = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        activePrintDraft.value = com.example.data.PrintLabelDraft(
            awb = scanStatus.value.awb,
            carrier = if (scanStatus.value.awb.isNotBlank()) detectCarrierLabel(scanStatus.value.awb) else "DHL",
            sector = scanStatus.value.dest.takeIf { it.isNotBlank() && it != "ERROR" } ?: "PATON",
            colliIndex = 1,
            colliTotal = 1,
            weightKg = null,
            operatorName = activeUser.value,
            timestamp = nowTime,
            note = defaultTpl.defaultNote,
            locationSlot = defaultTpl.defaultLocationSlot,
            isPriority = defaultTpl.defaultPriority,
            isFragile = defaultTpl.defaultFragile,
            headerText = defaultTpl.headerText,
            copies = 1,
            templateId = defaultTpl.id,
            layoutStyle = defaultTpl.layoutStyle,
            barcodeType = defaultTpl.barcodeType,
            showCarrierBadge = defaultTpl.showCarrierBadge,
            showSectorBanner = defaultTpl.showSectorBanner,
            showColliBox = defaultTpl.showColliBox,
            showWeightBox = defaultTpl.showWeightBox,
            showTimestamp = defaultTpl.showTimestamp,
            useCustomRawZpl = defaultTpl.customRawZplOverride.isNotBlank(),
            rawZplOverride = defaultTpl.customRawZplOverride,
            isCustomBlockMode = defaultTpl.isCustomBlockMode,
            customDesign = defaultTpl.customDesign ?: com.example.data.ZebraDefaultTemplates.defaultCustomDesign()
        )
    }

    fun openPrintEditorForGate(
        code: String,
        unitType: String,
        sector: String,
        weightKg: Double?,
        note: String
    ) {
        val defaultTpl = labelTemplates.value.first()
        val nowTime = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        activePrintDraft.value = com.example.data.PrintLabelDraft(
            awb = code.trim(),
            carrier = unitType.trim().ifBlank { "GATE" },
            sector = sector.trim().ifBlank { "GATE" },
            colliIndex = 1,
            colliTotal = 1,
            weightKg = weightKg,
            operatorName = activeUser.value,
            timestamp = nowTime,
            note = note.trim(),
            locationSlot = sector.trim(),
            isPriority = defaultTpl.defaultPriority,
            isFragile = defaultTpl.defaultFragile,
            headerText = "GATE / E-BRAMA",
            copies = 1,
            templateId = defaultTpl.id,
            layoutStyle = defaultTpl.layoutStyle,
            barcodeType = defaultTpl.barcodeType,
            showCarrierBadge = true,
            showSectorBanner = true,
            showColliBox = false,
            showWeightBox = weightKg != null,
            showTimestamp = true,
            useCustomRawZpl = defaultTpl.customRawZplOverride.isNotBlank(),
            rawZplOverride = defaultTpl.customRawZplOverride,
            isCustomBlockMode = defaultTpl.isCustomBlockMode,
            customDesign = defaultTpl.customDesign ?: com.example.data.ZebraDefaultTemplates.defaultCustomDesign()
        )
    }

    fun openPrintEditorForGateDispatch(
        dispatch: com.example.gate.GateDispatch,
        units: List<com.example.gate.GateDispatchUnitItem>
    ) {
        val nowTime = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        val codesList = units.map { item ->
            val mark = if (item.loadedAt != null) "[OK]" else "[  ]"
            "$mark ${item.unit.externalCode} (${item.unit.unitType})"
        }
        val manifestQr = buildString {
            append("GATE|WYD:${dispatch.reference}|POJ:${dispatch.vehicle}")
            if (dispatch.carrier.isNotBlank()) append("|PRZEW:${dispatch.carrier}")
            append("|SZT:${dispatch.loadedCount}/${dispatch.unitCount}|")
            append(units.joinToString(",") { it.unit.externalCode }.take(180))
        }
        val blocks = mutableListOf(
            com.example.data.LabelBlock(
                id = "gd_hdr",
                type = com.example.data.LabelBlockType.HEADER_BANNER,
                text = "ETYKIETA ZBIORCZA WYDANIA GATE",
                align = com.example.data.LabelTextAlign.LEFT,
                fontSize = com.example.data.LabelFontSize.S,
                bannerStyle = com.example.data.BannerVisualStyle.PLAIN_BOLD
            ),
            com.example.data.LabelBlock(
                id = "gd_ref",
                type = com.example.data.LabelBlockType.HEADER_BANNER,
                text = "{{AWB}}",
                align = com.example.data.LabelTextAlign.CENTER,
                fontSize = com.example.data.LabelFontSize.L,
                bannerStyle = com.example.data.BannerVisualStyle.INVERTED_SOLID
            ),
            com.example.data.LabelBlock(
                id = "gd_kv1",
                type = com.example.data.LabelBlockType.KEY_VALUE_ROW,
                text = "POJAZD / KONTENER",
                secondaryLabel = "{{SECTOR}}",
                secondaryValue = "PRZEWOŹNIK | ${dispatch.carrier.ifBlank { "---" }}"
            ),
            com.example.data.LabelBlock(
                id = "gd_kv2",
                type = com.example.data.LabelBlockType.KEY_VALUE_ROW,
                text = "ZAŁADUNEK",
                secondaryLabel = "${dispatch.loadedCount}/${dispatch.unitCount} szt.",
                secondaryValue = "STATUS | ${if (dispatch.completedAt != null) "ZAMKNIĘTE" else "AKTYWNE"}"
            ),
            com.example.data.LabelBlock(
                id = "gd_qr",
                type = com.example.data.LabelBlockType.BARCODE,
                secondaryLabel = "MANIFEST WYDANIA (QR)",
                barcodeSymbology = com.example.service.BarcodeSymbology.QR_CODE,
                barcodeData = manifestQr,
                barcodeModuleWidth = 4,
                align = com.example.data.LabelTextAlign.CENTER,
                barcodeShowHumanText = false
            )
        )
        codesList.chunked(2).take(5).forEachIndexed { idx, chunk ->
            blocks += com.example.data.LabelBlock(
                id = "gd_u_$idx",
                type = com.example.data.LabelBlockType.TEXT,
                text = chunk.joinToString("  •  "),
                align = com.example.data.LabelTextAlign.LEFT,
                fontSize = com.example.data.LabelFontSize.XS
            )
        }
        if (codesList.size > 10) {
            blocks += com.example.data.LabelBlock(
                id = "gd_more",
                type = com.example.data.LabelBlockType.TEXT,
                text = "... oraz ${codesList.size - 10} kolejnych jednostek",
                align = com.example.data.LabelTextAlign.LEFT,
                fontSize = com.example.data.LabelFontSize.XS
            )
        }
        blocks += com.example.data.LabelBlock(
            id = "gd_meta",
            type = com.example.data.LabelBlockType.TEXT,
            text = "OP: {{OPERATOR}} • {{TIME}}",
            align = com.example.data.LabelTextAlign.LEFT,
            fontSize = com.example.data.LabelFontSize.XS
        )

        val customDesign = com.example.data.CustomLabelDesign(
            borderStyle = com.example.data.LabelBorderStyle.THIN,
            marginDots = 22,
            density = com.example.data.LabelDensityPreset.COMPACT,
            blocks = blocks
        )
        activePrintDraft.value = com.example.data.PrintLabelDraft(
            awb = dispatch.reference,
            carrier = "WYDANIE",
            sector = dispatch.vehicle,
            colliIndex = maxOf(1, dispatch.loadedCount),
            colliTotal = maxOf(1, dispatch.unitCount),
            weightKg = null,
            operatorName = activeUser.value,
            timestamp = nowTime,
            note = "Pojazd: ${dispatch.vehicle} • ${dispatch.loadedCount}/${dispatch.unitCount} jedn.",
            locationSlot = dispatch.vehicle,
            referenceCode = dispatch.reference,
            headerText = "GATE • WYDANIE ZBIORCZE",
            copies = 1,
            templateId = "custom_barcode_studio",
            isCustomBlockMode = true,
            customDesign = customDesign
        )
    }

    fun closePrintEditor() {
        activePrintDraft.value = null
    }

    fun updatePrintDraft(updated: com.example.data.PrintLabelDraft) {
        activePrintDraft.value = updated
    }

    fun applyTemplateToDraft(template: com.example.data.LabelTemplateConfig) {
        val current = activePrintDraft.value ?: return
        activePrintDraft.value = current.copy(
            templateId = template.id,
            layoutStyle = template.layoutStyle,
            headerText = template.headerText,
            showCarrierBadge = template.showCarrierBadge,
            showSectorBanner = template.showSectorBanner,
            barcodeType = template.barcodeType,
            showColliBox = template.showColliBox,
            showWeightBox = template.showWeightBox,
            showTimestamp = template.showTimestamp,
            note = template.defaultNote.ifBlank { current.note },
            locationSlot = template.defaultLocationSlot.ifBlank { current.locationSlot },
            isPriority = template.defaultPriority,
            isFragile = template.defaultFragile,
            useCustomRawZpl = template.customRawZplOverride.isNotBlank(),
            rawZplOverride = template.customRawZplOverride,
            isCustomBlockMode = template.isCustomBlockMode,
            customDesign = template.customDesign
                ?: if (template.isCustomBlockMode) com.example.data.ZebraDefaultTemplates.defaultCustomDesign() else current.customDesign
        )
    }

    fun saveCurrentDraftAsTemplate(templateName: String) {
        val draft = activePrintDraft.value ?: return
        val newId = "custom_${System.currentTimeMillis()}"
        val newTpl = com.example.data.LabelTemplateConfig(
            id = newId,
            name = templateName.trim(),
            isBuiltIn = false,
            layoutStyle = draft.layoutStyle,
            headerText = draft.headerText,
            showCarrierBadge = draft.showCarrierBadge,
            showSectorBanner = draft.showSectorBanner,
            barcodeType = draft.barcodeType,
            showColliBox = draft.showColliBox,
            showWeightBox = draft.showWeightBox,
            showTimestamp = draft.showTimestamp,
            defaultNote = draft.note,
            defaultLocationSlot = draft.locationSlot,
            defaultPriority = draft.isPriority,
            defaultFragile = draft.isFragile,
            customRawZplOverride = if (draft.useCustomRawZpl) draft.rawZplOverride else "",
            isCustomBlockMode = draft.isCustomBlockMode,
            customDesign = if (draft.isCustomBlockMode) draft.customDesign else null
        )
        val updatedList = labelTemplates.value + newTpl
        labelTemplates.value = updatedList
        persistCustomTemplates(updatedList)
        activePrintDraft.value = draft.copy(templateId = newId)
        Toast.makeText(getApplication(), "💾 Zapisano szablon etykiety: ${newTpl.name}", Toast.LENGTH_SHORT).show()
    }

    fun deleteLabelTemplate(templateId: String) {
        val updatedList = labelTemplates.value.filter { it.isBuiltIn || it.id != templateId }
        labelTemplates.value = updatedList
        persistCustomTemplates(updatedList)
        val draft = activePrintDraft.value
        if (draft != null && draft.templateId == templateId) {
            activePrintDraft.value = draft.copy(templateId = updatedList.first().id)
        }
    }

    fun printCurrentLabelDraft() {
        val draft = activePrintDraft.value ?: return
        val cfg = zebraConfig.value
        viewModelScope.launch {
            val zpl = com.example.service.ZebraZplService.buildBatchZpl(draft, cfg)
            printerStatus.value = com.example.data.PrinterConnectionState(
                status = com.example.data.PrinterStatusKind.PRINTING,
                message = "Drukowanie ${draft.awb.ifBlank { "etykiety" }}...",
                details = "${cfg.ipAddress}:${cfg.port}"
            )
            val result = com.example.service.ZebraSocketService.sendZpl(
                ip = cfg.ipAddress,
                port = cfg.port,
                zpl = zpl,
                useUtf8Polish = cfg.useUtf8Polish
            )
            val nowTime = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            result.onSuccess { job ->
                printerStatus.value = com.example.data.PrinterConnectionState(
                    status = com.example.data.PrinterStatusKind.ONLINE,
                    message = "WYDRUKOWANO NA ZEBRA",
                    details = "AWB ${draft.awb.ifBlank { "RĘCZNA" }} • ${draft.sector} (${job.bytesSent} B • ${job.durationMs} ms)",
                    lastCheckedAt = nowTime
                )
                addAuditLog(
                    "ZEBRA_PRINT",
                    "Wydrukowano etykietę ${cfg.labelWidthMm}×${cfg.labelHeightMm} mm (${draft.sector})",
                    "AWB: ${draft.awb} • Kopie: ${draft.copies} • Seria: ${draft.printAllMultiColliSeries} • ${job.bytesSent} B w ${job.durationMs} ms"
                )
                Toast.makeText(getApplication(), "🖨️ Wysłano etykietę na Zebra ZM600 (${job.durationMs} ms)", Toast.LENGTH_SHORT).show()
                speak("Wydrukowano etykietę")
            }.onFailure { err ->
                printerStatus.value = com.example.data.PrinterConnectionState(
                    status = com.example.data.PrinterStatusKind.ERROR,
                    message = "BŁĄD DRUKARKI ZEBRA",
                    details = err.message ?: "Sprawdź IP oraz czy drukarka jest w sieci Wi-Fi/LAN",
                    lastCheckedAt = nowTime
                )
                addAuditLog("ZEBRA_ERROR", "Błąd wydruku etykiety ${draft.awb}: ${err.message}")
                Toast.makeText(getApplication(), "❌ ${err.message}", Toast.LENGTH_LONG).show()
                speak("Błąd wydruku na drukarce Zebra")
            }
        }
    }

    fun printFilteredPackagesBatch(packages: List<PackageModel>, expandMultiColli: Boolean) {
        if (packages.isEmpty()) return
        val cfg = zebraConfig.value
        if (cfg.ipAddress.isBlank()) {
            openPrinterConfigDialog()
            Toast.makeText(getApplication(), "Skonfiguruj adres IP drukarki Zebra ZM600", Toast.LENGTH_SHORT).show()
            return
        }
        val nowTime = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date())
        val baseTpl = labelTemplates.value.first()
        val drafts = packages.map { pkg ->
            val totalColli = maxOf(1, pkg.colli ?: 1)
            com.example.data.PrintLabelDraft(
                awb = pkg.awb,
                carrier = detectCarrierLabel(pkg.awb),
                sector = pkg.dest.ifBlank { pkg.status },
                colliIndex = maxOf(1, pkg.scanned.takeIf { it > 0 } ?: 1),
                colliTotal = totalColli,
                weightKg = pkg.weight,
                operatorName = activeUser.value,
                timestamp = nowTime,
                note = baseTpl.defaultNote,
                locationSlot = baseTpl.defaultLocationSlot,
                headerText = baseTpl.headerText,
                copies = 1,
                printAllMultiColliSeries = expandMultiColli && totalColli > 1,
                templateId = baseTpl.id,
                layoutStyle = baseTpl.layoutStyle,
                barcodeType = baseTpl.barcodeType,
                showCarrierBadge = baseTpl.showCarrierBadge,
                showSectorBanner = baseTpl.showSectorBanner,
                showColliBox = baseTpl.showColliBox,
                showWeightBox = baseTpl.showWeightBox,
                showTimestamp = baseTpl.showTimestamp
            )
        }

        viewModelScope.launch {
            val zplBatch = com.example.service.ZebraZplService.buildMultiPackageBatchZpl(drafts, cfg)
            printerStatus.value = com.example.data.PrinterConnectionState(
                status = com.example.data.PrinterStatusKind.PRINTING,
                message = "Drukowanie serii (${packages.size} paczek)...",
                details = "${cfg.ipAddress}:${cfg.port}"
            )
            val result = com.example.service.ZebraSocketService.sendZpl(
                ip = cfg.ipAddress,
                port = cfg.port,
                zpl = zplBatch,
                useUtf8Polish = cfg.useUtf8Polish
            )
            val checkedAt = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            result.onSuccess { job ->
                printerStatus.value = com.example.data.PrinterConnectionState(
                    status = com.example.data.PrinterStatusKind.ONLINE,
                    message = "WYDRUKOWANO SERIĘ (${packages.size} PACZEK)",
                    details = "Przesłano ${job.bytesSent} B ZPL w ${job.durationMs} ms do ${job.ip}:${job.port}",
                    lastCheckedAt = checkedAt
                )
                addAuditLog(
                    "ZEBRA_PRINT",
                    "Wydruk seryjny ${packages.size} etykiet (${cfg.labelWidthMm}×${cfg.labelHeightMm} mm)",
                    "Rozwinięcie Colli: $expandMultiColli • Rozmiar: ${job.bytesSent} B • Czas: ${job.durationMs} ms"
                )
                Toast.makeText(getApplication(), "🖨️ Wysłano serię ${packages.size} etykiet na Zebra", Toast.LENGTH_SHORT).show()
                speak("Wysłano serię etykiet")
            }.onFailure { err ->
                printerStatus.value = com.example.data.PrinterConnectionState(
                    status = com.example.data.PrinterStatusKind.ERROR,
                    message = "BŁĄD DRUKU SERYJNEGO",
                    details = err.message ?: "Sprawdź połączenie z Zebra ZM600",
                    lastCheckedAt = checkedAt
                )
                addAuditLog("ZEBRA_ERROR", "Błąd druku seryjnego (${packages.size}): ${err.message}")
                Toast.makeText(getApplication(), "❌ ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // --- In-App Update Engine (Check -> Download -> Confirmed In-Place Upgrade) ---

    fun setUpdateSourceUrl(url: String) {
        val clean = url.trim().ifBlank { com.example.service.AppUpdateService.DEFAULT_GITHUB_RELEASES_URL }
        updateSourceUrl.value = clean
        prefs.edit().putString("app_update_source_url", clean).apply()
    }

    fun resetUpdateState() {
        appUpdateState.value = com.example.service.AppUpdateUiState.Idle
    }

    fun checkForAppUpdates() {
        if (appUpdateState.value is com.example.service.AppUpdateUiState.Checking ||
            appUpdateState.value is com.example.service.AppUpdateUiState.Downloading
        ) {
            return
        }
        val isOnline = refreshNetworkStatus()
        if (!isOnline) {
            appUpdateState.value = com.example.service.AppUpdateUiState.Error(
                "Brak połączenia z internetem (tryb OFFLINE). Połącz sieć Wi-Fi lub LTE, aby sprawdzić aktualizacje."
            )
            return
        }
        appUpdateState.value = com.example.service.AppUpdateUiState.Checking
        viewModelScope.launch {
            val result = com.example.service.AppUpdateService.checkForUpdates(updateSourceUrl.value)
            appUpdateState.value = result
            when (result) {
                is com.example.service.AppUpdateUiState.UpdateAvailable -> {
                    addAuditLog("UPDATE_CHECK", "Znaleziono nową wersję aplikacji: v${result.release.versionName}")
                    speak("Dostępna aktualizacja wersji ${result.release.versionName}")
                }
                is com.example.service.AppUpdateUiState.UpToDate -> {
                    addAuditLog("UPDATE_CHECK", "Aplikacja aktualna: v${result.currentVersion}")
                }
                is com.example.service.AppUpdateUiState.Error -> {
                    addAuditLog("UPDATE_CHECK_ERR", result.message)
                }
                else -> {}
            }
        }
    }

    fun downloadAvailableUpdate() {
        val current = appUpdateState.value
        val release = when (current) {
            is com.example.service.AppUpdateUiState.UpdateAvailable -> current.release
            is com.example.service.AppUpdateUiState.ReadyToInstall -> current.release
            else -> return
        }
        if (!refreshNetworkStatus()) {
            appUpdateState.value = com.example.service.AppUpdateUiState.Error(
                "Brak połączenia z internetem — przerwano pobieranie aktualizacji."
            )
            return
        }

        appUpdateState.value = com.example.service.AppUpdateUiState.Downloading(
            release = release,
            progressPercent = 0,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes ?: -1L
        )
        viewModelScope.launch {
            val res = com.example.service.AppUpdateService.downloadApk(
                context = getApplication(),
                release = release,
                onProgress = { pct, downloaded, total ->
                    appUpdateState.value = com.example.service.AppUpdateUiState.Downloading(
                        release = release,
                        progressPercent = pct,
                        downloadedBytes = downloaded,
                        totalBytes = total
                    )
                }
            )
            res.onSuccess { (file, shaShort) ->
                appUpdateState.value = com.example.service.AppUpdateUiState.ReadyToInstall(
                    release = release,
                    apkFilePath = file.absolutePath,
                    sha256Short = shaShort
                )
                addAuditLog("UPDATE_DOWNLOADED", "Pobrano aktualizację v${release.versionName} (${shaShort})")
                speak("Pobrano aktualizację. Zatwierdź instalację.")
            }.onFailure { err ->
                appUpdateState.value = com.example.service.AppUpdateUiState.Error(
                    err.localizedMessage ?: "Błąd pobierania pliku APK."
                )
                addAuditLog("UPDATE_DOWNLOAD_ERR", err.localizedMessage ?: "Nieznany błąd pobierania")
            }
        }
    }

    fun launchConfirmedApkInstall(activityContext: Context): String? {
        val ready = appUpdateState.value as? com.example.service.AppUpdateUiState.ReadyToInstall
            ?: return "Najpierw pobierz paczkę aktualizacji APK."
        val apkFile = File(ready.apkFilePath)
        if (!apkFile.exists() || apkFile.length() < 1024L) {
            appUpdateState.value = com.example.service.AppUpdateUiState.UpdateAvailable(ready.release)
            return "Plik instalacyjny nie istnieje w pamięci podręcznej — pobierz go ponownie."
        }
        if (!com.example.service.AppUpdateService.canInstallPackages(activityContext)) {
            runCatching {
                activityContext.startActivity(
                    com.example.service.AppUpdateService.buildUnknownSourcesSettingsIntent(activityContext)
                )
            }
            return "Zezwól Androidowi na instalację aktualizacji z tej aplikacji w Ustawieniach, a następnie kliknij ponownie ZATWIERDŹ I ZAINSTALUJ."
        }
        return try {
            val installIntent = com.example.service.AppUpdateService.buildInstallApkIntent(activityContext, apkFile)
            activityContext.startActivity(installIntent)
            addAuditLog("UPDATE_INSTALL_STARTED", "Uruchomiono instalator aktualizacji v${ready.release.versionName}")
            null
        } catch (e: Exception) {
            "Nie udało się uruchomić instalatora systemu: ${e.localizedMessage ?: "brak obsługi"}"
        }
    }

    fun openReleasePageInBrowser(context: Context, url: String) {
        val clean = url.trim().ifBlank { com.example.service.AppUpdateService.DEFAULT_RELEASES_PAGE_URL }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Nie można otworzyć przeglądarki: ${it.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCleared() {
        super.onCleared()
        ttsHelper.shutdown()
        stopLocalWebServer()
        atypicalViewModel.dispose()
        runCatching { gateStore.close() }
        if (connectivityCallbackRegistered) {
            runCatching { connectivityManager?.unregisterNetworkCallback(connectivityCallback) }
            connectivityCallbackRegistered = false
        }
    }

    companion object {
        const val DEFAULT_WORKSPACE_EMAIL = "Xelnarek@gmail.com"
    }
}
