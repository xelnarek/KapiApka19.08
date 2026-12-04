package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AtypicalPendingOperation
import com.example.data.AtypicalRecord
import com.example.data.AtypicalRepository
import com.example.data.sync.FirestoreWriteOpEntity
import com.example.data.sync.RoomFirestoreSyncQueueRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Independent T1/MRN state store backed by Room persistent write queue for bulletproof
 * offline durability and multi-device synchronization.
 */
class AtypicalViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val repository = AtypicalRepository()
    private val syncQueueRepository = RoomFirestoreSyncQueueRepository(application)

    val isCloudAuthenticated: StateFlow<Boolean> = repository.authStateFlow().stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        repository.isAvailable()
    )
    private val syncMutex = Mutex()
    private val connectivity = application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _records = MutableStateFlow(loadRecords())
    val records: StateFlow<List<AtypicalRecord>> = _records.asStateFlow()

    private val _pendingCount = MutableStateFlow(0)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncState = MutableStateFlow(
        if (repository.isAvailable()) "OCZEKUJE NA SERWER" else "WYMAGA LOGOWANIA GOOGLE"
    )
    val syncState: StateFlow<String> = _syncState.asStateFlow()

    private val _syncError = MutableStateFlow("")
    val syncError: StateFlow<String> = _syncError.asStateFlow()

    @Volatile
    private var cloudEnabled = true

    @Volatile
    private var serverSnapshotConfirmed = false

    @Volatile
    private var networkCallbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        private var lastAvailable = false
        override fun onAvailable(network: android.net.Network) {
            if (!lastAvailable && cloudEnabled) {
                viewModelScope.launch {
                    syncQueueRepository.resetCollectionBackoffForReconnect(FirestoreWriteOpEntity.COLLECTION_ATYPICAL)
                    synchronizePending()
                }
            }
            lastAvailable = true
        }
        override fun onLost(network: android.net.Network) {
            lastAvailable = false
        }
    }

    init {
        // Migrate legacy SharedPreferences pending operations into Room queue if empty
        viewModelScope.launch {
            val legacy = loadPendingOperations()
            if (legacy.isNotEmpty()) {
                syncQueueRepository.migrateLegacyAtypicalPendingIfEmpty(legacy)
                // Clear legacy prefs once migrated to Room
                prefs.edit().remove(KEY_PENDING).apply()
            }
        }

        // Observe Room queue pending count
        viewModelScope.launch {
            syncQueueRepository.atypicalPendingCount.collect { count ->
                _pendingCount.value = count
            }
        }

        // Register connectivity callback for instant retry on network reconnection
        try {
            connectivity?.registerDefaultNetworkCallback(networkCallback)
            networkCallbackRegistered = connectivity != null
        } catch (_: Exception) {
            networkCallbackRegistered = false
        }

        // Keep T1's auth state explicit: anonymous terminal sessions are not a Google operator.
        // On Google sign-in/out, update the status immediately and resume the persistent outbox.
        viewModelScope.launch {
            isCloudAuthenticated.collect { googleAuthenticated ->
                if (!googleAuthenticated) {
                    serverSnapshotConfirmed = false
                    _syncError.value = ""
                    if (cloudEnabled) {
                        _syncState.value = "WYMAGA LOGOWANIA GOOGLE — kolejka lokalna zachowana"
                    }
                } else if (cloudEnabled) {
                    _syncError.value = ""
                    _syncState.value = "ŁĄCZENIE Z FIRESTORE"
                    synchronizePending()
                }
            }
        }

        // Start observing before Google auth is restored. The repository waits for a
        // valid Google session and reattaches automatically after sign-in.
        viewModelScope.launch {
            repository.observeRecords()
                .catch { error ->
                    _syncError.value = error.message ?: "Błąd połączenia z Firestore."
                    _syncState.value = "PONAWIANIE POŁĄCZENIA"
                }
                .collect { snapshot ->
                    if (!cloudEnabled) return@collect
                    if (!snapshot.isConnected) {
                        _syncError.value = snapshot.errorMessage.orEmpty()
                        _syncState.value = if (hasInternet()) "PONAWIANIE POŁĄCZENIA" else "OFFLINE — KOLEJKA ZACHOWANA"
                        return@collect
                    }

                    _syncError.value = ""
                    if (snapshot.isFromCache) {
                        if (!serverSnapshotConfirmed) _syncState.value = "OCZEKUJE NA SERWER"
                    } else {
                        serverSnapshotConfirmed = true
                        mergeConfirmedRemoteSnapshot(snapshot.records)
                        synchronizePending()
                    }
                }
        }

        // Retry the local outbox periodically; it is retained until Firestore confirms writes.
        viewModelScope.launch {
            while (isActive) {
                if (cloudEnabled) synchronizePending()
                delay(SYNC_INTERVAL_MS)
            }
        }
    }

    fun setCloudEnabled(enabled: Boolean) {
        cloudEnabled = enabled
        if (!enabled) {
            _syncState.value = "TRYB LOKALNY"
        } else {
            synchronizeNow()
        }
    }

    fun synchronizeNow() {
        viewModelScope.launch {
            syncQueueRepository.resetCollectionBackoffForReconnect(FirestoreWriteOpEntity.COLLECTION_ATYPICAL)
            synchronizePending()
        }
    }

    fun addDocument(
        documentNumberInput: String,
        packageCount: Int,
        documentType: String,
        carrierSide: String,
        notes: String,
        operator: String
    ): Boolean {
        val documentNumber = documentNumberInput.trim().uppercase(Locale.ROOT)
        if (documentNumber.isBlank() || packageCount !in 1..MAX_PACKAGES_PER_DOCUMENT) return false

        val now = System.currentTimeMillis()
        val groupId = UUID.randomUUID().toString()
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))
        val created = (1..packageCount).map { index ->
            val suffix = UUID.randomUUID().toString().replace("-", "").take(8).uppercase(Locale.US)
            AtypicalRecord(
                id = "KK-NST-$datePart-$suffix",
                documentGroupId = groupId,
                documentNumber = documentNumber,
                documentType = documentType.trim().uppercase(Locale.ROOT).ifBlank { "T1" },
                carrierSide = carrierSide.trim().uppercase(Locale.ROOT).ifBlank { "DHL" },
                packageIndex = index,
                packageTotal = packageCount,
                status = STATUS_IN_WAREHOUSE,
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
                createdBy = operator.trim().ifBlank { "Użytkownik" }
            )
        }

        enqueueUpserts(created)
        return true
    }

    fun updateDocumentGroup(
        groupId: String,
        documentNumberInput: String,
        documentType: String,
        carrierSide: String,
        notes: String
    ): Boolean {
        val documentNumber = documentNumberInput.trim().uppercase(Locale.ROOT)
        if (groupId.isBlank() || documentNumber.isBlank()) return false

        val now = System.currentTimeMillis()
        val updated = _records.value
            .filter { it.documentGroupId == groupId }
            .map {
                it.copy(
                    documentNumber = documentNumber,
                    documentType = documentType.trim().uppercase(Locale.ROOT),
                    carrierSide = carrierSide.trim().uppercase(Locale.ROOT),
                    notes = notes.trim(),
                    updatedAt = now
                )
            }

        if (updated.isEmpty()) return false
        enqueueUpserts(updated)
        return true
    }

    fun updatePackageStatus(recordId: String, status: String) {
        if (status !in setOf(STATUS_IN_WAREHOUSE, STATUS_RELEASED)) return
        val now = System.currentTimeMillis()
        val updated = _records.value.find { it.id == recordId }?.copy(
            status = status,
            updatedAt = now
        ) ?: return
        enqueueUpserts(listOf(updated))
    }

    fun attachPhoto(recordId: String, photoUri: String) {
        if (photoUri.isBlank()) return
        val updated = _records.value.find { it.id == recordId }?.copy(
            photoUri = photoUri,
            updatedAt = System.currentTimeMillis()
        ) ?: return
        enqueueUpserts(listOf(updated))
    }

    fun deletePackage(recordId: String, isAdmin: Boolean): Boolean {
        if (!isAdmin || recordId.isBlank()) return false
        val removed = _records.value.find { it.id == recordId } ?: return false
        val groupRecords = _records.value.filter { it.documentGroupId == removed.documentGroupId }
        val remainingIds = groupRecords.map { it.id }.filterNot { it == recordId }.toSet()
        val now = System.currentTimeMillis()
        val remainingInGroup = groupRecords
            .filterNot { it.id == recordId }
            .sortedBy { it.packageIndex }
            .mapIndexed { index, record ->
                record.copy(
                    packageIndex = index + 1,
                    packageTotal = remainingIds.size,
                    updatedAt = now
                )
            }

        val unaffected = _records.value.filter { it.documentGroupId != removed.documentGroupId }
        _records.value = (unaffected + remainingInGroup).sortedByDescending { it.createdAt }

        viewModelScope.launch {
            syncQueueRepository.enqueueAtypicalDelete(recordId)
            syncQueueRepository.enqueueAtypicalUpserts(remainingInGroup)
            if (cloudEnabled && hasInternet() && repository.isAvailable()) {
                synchronizePending()
            }
        }
        persistRecordsLocally()
        return true
    }

    private fun enqueueUpserts(updatedRecords: List<AtypicalRecord>) {
        if (updatedRecords.isEmpty()) return
        val byId = updatedRecords.associateBy { it.id }
        _records.value = (_records.value.filterNot { it.id in byId.keys } + byId.values)
            .sortedByDescending { it.createdAt }

        viewModelScope.launch {
            syncQueueRepository.enqueueAtypicalUpserts(updatedRecords)
            if (cloudEnabled && hasInternet() && repository.isAvailable()) {
                synchronizePending()
            }
        }
        persistRecordsLocally()
    }

    private suspend fun mergeConfirmedRemoteSnapshot(remoteRecords: List<AtypicalRecord>) {
        syncMutex.withLock {
            val localById = _records.value.associateBy { it.id }
            val merged = remoteRecords.associate { remote ->
                val local = localById[remote.id]
                val preservedPhoto = local?.photoUri.orEmpty()
                val chosen = if (local != null && local.updatedAt > remote.updatedAt) {
                    local
                } else {
                    remote.copy(photoUri = preservedPhoto)
                }
                remote.id to chosen
            }.toMutableMap()

            // Apply any pending offline overlay from Room queue so queued edits/deletes always win
            val pendingOps = syncQueueRepository.getAllAtypicalOperations()
            pendingOps.forEach { (_, op) ->
                when (op.kind) {
                    AtypicalRepository.OP_DELETE -> merged.remove(op.recordId)
                    AtypicalRepository.OP_UPSERT -> op.record?.let { pendingRecord ->
                        val existing = merged[pendingRecord.id]
                        if (existing == null || pendingRecord.updatedAt >= existing.updatedAt) {
                            merged[pendingRecord.id] = pendingRecord
                        }
                    }
                }
            }

            val nextSorted = merged.values.sortedByDescending { it.createdAt }
            if (_records.value != nextSorted) {
                _records.value = nextSorted
                persistRecordsLocally()
            }
            _syncState.value = "ONLINE"
        }
    }

    private suspend fun synchronizePending() {
        if (!cloudEnabled) {
            _syncState.value = "TRYB LOKALNY"
            return
        }
        if (!repository.isAvailable()) {
            _syncState.value = "WYMAGA LOGOWANIA GOOGLE — kolejka lokalna zachowana"
            return
        }
        if (!hasInternet()) {
            _syncState.value = "OFFLINE — KOLEJKA ZACHOWANA"
            return
        }

        syncMutex.withLock {
            val readyOps = syncQueueRepository.getReadyAtypicalOperations()
            if (readyOps.isEmpty()) {
                _syncError.value = ""
                _syncState.value = if (serverSnapshotConfirmed) "ONLINE" else "OCZEKUJE NA SERWER"
                return@withLock
            }

            _isSyncing.value = true
            _syncState.value = "SYNCHRONIZACJA"
            try {
                val batch = readyOps.take(AtypicalRepository.MAX_BATCH_OPERATIONS)
                val atypicalOps = batch.map { it.second }
                repository.applyPendingOperations(atypicalOps)

                val confirmedPairs = batch.map { (entity, _) -> entity.opKey to entity.revisionId }
                syncQueueRepository.markConfirmed(confirmedPairs)

                _syncError.value = ""
                _syncState.value = "ONLINE"
            } catch (error: Exception) {
                _syncError.value = error.message ?: "Nie udało się zsynchronizować rejestru T1."
                _syncState.value = "BŁĄD — OPERACJE ZACHOWANE"
                val failedEntities = readyOps.take(AtypicalRepository.MAX_BATCH_OPERATIONS).map { it.first }
                syncQueueRepository.markBatchFailed(failedEntities, error.localizedMessage ?: "Błąd sieci")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun hasInternet(): Boolean {
        val manager = connectivity ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun persistRecordsLocally() {
        val recordsJson = json.encodeToString(_records.value)
        prefs.edit()
            .putString(KEY_RECORDS, recordsJson)
            .apply()
    }

    private fun loadRecords(): List<AtypicalRecord> {
        val value = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AtypicalRecord>>(value) }
            .getOrDefault(emptyList())
    }

    private fun loadPendingOperations(): List<AtypicalPendingOperation> {
        val value = prefs.getString(KEY_PENDING, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<AtypicalPendingOperation>>(value) }
            .getOrDefault(emptyList())
    }

    internal fun dispose() {
        if (networkCallbackRegistered) {
            runCatching { connectivity?.unregisterNetworkCallback(networkCallback) }
            networkCallbackRegistered = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        dispose()
    }

    companion object {
        const val STATUS_IN_WAREHOUSE = "W MAGAZYNIE"
        const val STATUS_RELEASED = "WYDANA"
        const val MAX_PACKAGES_PER_DOCUMENT = 999
        private const val PREFS_NAME = "kapi_t1_register_v4"
        private const val KEY_RECORDS = "records_json"
        private const val KEY_PENDING = "pending_operations_json"
        private const val SYNC_INTERVAL_MS = 10_000L
    }
}
