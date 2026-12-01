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
 * Independent T1/MRN state store. Standard parcel scanning and AWB flows are
 * intentionally not injected here and cannot be changed by this module.
 */
class AtypicalViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val repository = AtypicalRepository()
    val isCloudAuthenticated: StateFlow<Boolean> = repository.authStateFlow().stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        repository.isAvailable()
    )
    private val syncMutex = Mutex()
    private val connectivity = application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _records = MutableStateFlow(loadRecords())
    val records: StateFlow<List<AtypicalRecord>> = _records.asStateFlow()

    private val _pending = MutableStateFlow(loadPendingOperations())
    private val _pendingCount = MutableStateFlow(_pending.value.size)
    val pendingCount: StateFlow<Int> = _pendingCount.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncState = MutableStateFlow(
        if (repository.isAvailable()) "OCZEKUJE NA SERWER" else "TYLKO LOKALNIE"
    )
    val syncState: StateFlow<String> = _syncState.asStateFlow()

    private val _syncError = MutableStateFlow("")
    val syncError: StateFlow<String> = _syncError.asStateFlow()

    @Volatile
    private var cloudEnabled = true

    @Volatile
    private var serverSnapshotConfirmed = false

    init {
        // Start observing before Google auth is restored. The repository waits for a
        // valid session and reattaches automatically after sign-in.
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
                    // Cache can render immediately, but it is not proof of a server sync.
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
        viewModelScope.launch { synchronizePending() }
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
        // The URI is persisted locally; the Firestore serializer omits it.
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

        val queue = _pending.value.filterNot { it.recordId in groupRecords.map { item -> item.id } }.toMutableList()
        queue.add(
            AtypicalPendingOperation(
                operationId = UUID.randomUUID().toString(),
                kind = AtypicalRepository.OP_DELETE,
                recordId = recordId,
                record = null
            )
        )
        remainingInGroup.forEach { record ->
            queue.add(
                AtypicalPendingOperation(
                    operationId = UUID.randomUUID().toString(),
                    kind = AtypicalRepository.OP_UPSERT,
                    recordId = record.id,
                    record = record
                )
            )
        }
        _pending.value = queue
        persistState()
        return true
    }

    private fun enqueueUpserts(updatedRecords: List<AtypicalRecord>) {
        if (updatedRecords.isEmpty()) return
        val byId = updatedRecords.associateBy { it.id }
        _records.value = (_records.value.filterNot { it.id in byId.keys } + byId.values)
            .sortedByDescending { it.createdAt }

        // Keep only the newest pending operation for each physical package.
        val queue = _pending.value.toMutableList()
        updatedRecords.forEach { record ->
            queue.removeAll { it.recordId == record.id }
            queue.add(
                AtypicalPendingOperation(
                    operationId = UUID.randomUUID().toString(),
                    kind = AtypicalRepository.OP_UPSERT,
                    recordId = record.id,
                    record = record
                )
            )
        }
        _pending.value = queue
        persistState()
    }

    private fun mergeConfirmedRemoteSnapshot(remoteRecords: List<AtypicalRecord>) {
        val localById = _records.value.associateBy { it.id }
        val merged = remoteRecords.associate { remote ->
            remote.id to remote.copy(photoUri = localById[remote.id]?.photoUri.orEmpty())
        }.toMutableMap()

        _pending.value.forEach { operation ->
            when (operation.kind) {
                AtypicalRepository.OP_DELETE -> merged.remove(operation.recordId)
                AtypicalRepository.OP_UPSERT -> operation.record?.let { merged[it.id] = it }
            }
        }

        _records.value = merged.values.sortedByDescending { it.createdAt }
        persistState()
        _syncState.value = "ONLINE"
    }

    private suspend fun synchronizePending() {
        if (!cloudEnabled) {
            _syncState.value = "TRYB LOKALNY"
            return
        }
        if (!repository.isAvailable()) {
            _syncState.value = "TYLKO LOKALNIE"
            return
        }
        if (!hasInternet()) {
            _syncState.value = "OFFLINE — KOLEJKA ZACHOWANA"
            return
        }

        syncMutex.withLock {
            if (_pending.value.isEmpty()) {
                _syncError.value = ""
                _syncState.value = if (serverSnapshotConfirmed) "ONLINE" else "OCZEKUJE NA SERWER"
                return@withLock
            }

            _isSyncing.value = true
            _syncState.value = "SYNCHRONIZACJA"
            try {
                while (_pending.value.isNotEmpty()) {
                    val batch = _pending.value.take(AtypicalRepository.MAX_BATCH_OPERATIONS)
                    repository.applyPendingOperations(batch)

                    // Remove only operations confirmed by Firestore. Newer edits
                    // queued while this batch was in flight remain untouched.
                    val confirmedIds = batch.map { it.operationId }.toSet()
                    _pending.value = _pending.value.filterNot { it.operationId in confirmedIds }
                    persistState()
                }
                _syncError.value = ""
                _syncState.value = "ONLINE"
            } catch (error: Exception) {
                _syncError.value = error.message ?: "Nie udało się zsynchronizować rejestru T1."
                _syncState.value = "BŁĄD — OPERACJE ZACHOWANE"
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

    private fun persistState() {
        _pendingCount.value = _pending.value.size
        val recordsJson = json.encodeToString(_records.value)
        val pendingJson = json.encodeToString(_pending.value)
        prefs.edit()
            .putString(KEY_RECORDS, recordsJson)
            .putString(KEY_PENDING, pendingJson)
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
