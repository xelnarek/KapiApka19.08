package com.example.data

import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

class FirestoreRepository {
    private val isFirebaseInitialized: Boolean by lazy {
        try {
            FirebaseApp.getInstance()
            true
        } catch (e: Throwable) {
            false
        }
    }

    fun isAvailable(): Boolean = isFirebaseInitialized

    private val db: FirebaseFirestore? by lazy { 
        if (isFirebaseInitialized) {
            try {
                val app = FirebaseApp.getInstance()
                val dbId = app.applicationContext.getString(com.example.R.string.firestore_database_id)
                FirebaseFirestore.getInstance(app, dbId)
            } catch (e: Throwable) { null }
        } else null 
    }
    private val packagesRef by lazy { db?.collection("packages") }
    private val usersRef by lazy { db?.collection("active_users") }
    private val logsRef by lazy { db?.collection("audit_logs") }

    suspend fun logAuditEntriesBatch(entries: List<WarehouseLogEntry>) {
        if (!isAvailable() || entries.isEmpty()) return
        runCatching {
            db?.runBatch { batch ->
                entries.forEach { entry ->
                    val docRef = logsRef?.document(entry.id)
                    if (docRef != null) {
                        batch.set(docRef, entry)
                    }
                }
            }?.await()
        }
    }

    fun getAuditLogsStream(): Flow<List<WarehouseLogEntry>> {
        return try {
            logsRef?.limit(150)?.snapshots()?.map { snapshot ->
                snapshot.toObjects(WarehouseLogEntry::class.java)
            }?.catch { emit(emptyList()) } ?: flowOf(emptyList())
        } catch (e: Throwable) {
            flowOf(emptyList())
        }
    }

    suspend fun updateUserPresence(username: String) {
        runCatching {
            if (username.isBlank()) return
            val cleanId = username.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val data = mapOf(
                "username" to username,
                "lastActive" to System.currentTimeMillis()
            )
            usersRef?.document(cleanId)?.set(data)?.await()
        }
    }

    fun getActiveUsersCount(): Flow<Int> {
        return try {
            usersRef?.snapshots()?.map { snapshot ->
                val now = System.currentTimeMillis()
                val activeThreshold = 90_000L // 90 seconds threshold
                val activeList = snapshot.documents.filter { doc ->
                    val lastActive = doc.getLong("lastActive") ?: 0L
                    (now - lastActive) < activeThreshold
                }
                maxOf(1, activeList.size)
            }?.catch { emit(1) } ?: flowOf(1)
        } catch (e: Throwable) {
            flowOf(1)
        }
    }

    fun getAllPackages(): Flow<List<PackageModel>> {
        return try {
            packagesRef?.snapshots()?.map { snapshot ->
                snapshot.toObjects(PackageModel::class.java)
            }?.catch { emit(emptyList()) } ?: flowOf(emptyList())
        } catch (e: Throwable) {
            flowOf(emptyList())
        }
    }

    fun getPackagesInbound(): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            list.filter { it.historyTime.isNullOrBlank() }
        }
    }

    fun getPackagesHistory(): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            list.filter { !it.historyTime.isNullOrBlank() }
        }
    }

    // Isolated Inventory Status Queries
    fun getPhysicalStockPackages(): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            list.filter { it.status == "ZOSTAJE" && it.historyTime.isNullOrBlank() }
        }
    }

    fun getPendingIncomingPackages(): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            list.filter { it.status == "OCZEKIWANIE" && it.historyTime.isNullOrBlank() }
        }
    }

    // Isolated Sector Registry Queries
    fun getPackagesBySector(sector: String): Flow<List<PackageModel>> {
        return getAllPackages().map { list ->
            val normSector = AwbValidator.normalizeSectorName(sector)
            list.filter { it.dest == normSector }
        }
    }

    suspend fun getPackageById(id: String): PackageModel? {
        if (!isAvailable()) return null
        val cleanId = AwbValidator.cleanAwb(id)
        val targetId = if (cleanId.isNotEmpty()) cleanId else id
        return runCatching {
            packagesRef?.document(targetId)?.get()?.await()?.toObject(PackageModel::class.java)
        }.getOrNull()
    }

    suspend fun insertPackage(pkg: PackageModel) {
        if (!isAvailable()) return
        runCatching {
            val sanitized = AwbValidator.sanitizePackageForIngestion(pkg) ?: return@runCatching
            packagesRef?.document(sanitized.id)?.set(sanitized)?.await()
        }
    }

    suspend fun insertPackagesBatch(packages: List<PackageModel>) {
        if (!isAvailable() || packages.isEmpty()) return
        runCatching {
            val validPackages = packages.mapNotNull { AwbValidator.sanitizePackageForIngestion(it) }
            if (validPackages.isEmpty()) return@runCatching
            db?.runBatch { batch ->
                validPackages.forEach { pkg ->
                    val docRef = packagesRef?.document(pkg.id)
                    if (docRef != null) {
                        batch.set(docRef, pkg)
                    }
                }
            }?.await()
        }
    }

    suspend fun updatePackage(pkg: PackageModel) {
        if (!isAvailable()) return
        runCatching {
            val sanitized = AwbValidator.sanitizePackageForIngestion(pkg) ?: return@runCatching
            packagesRef?.document(sanitized.id)?.set(sanitized)?.await()
        }
    }

    suspend fun updatePackageStatus(id: String, scanned: Int, status: String, dest: String) {
        if (!isAvailable()) return
        runCatching {
            val cleanId = AwbValidator.cleanAwb(id).ifEmpty { id }
            val cleanDest = AwbValidator.normalizeSectorName(dest)
            val cleanStatus = AwbValidator.normalizePackageStatus(status)
            val updates = mutableMapOf<String, Any>(
                "scanned" to scanned,
                "status" to cleanStatus,
                "dest" to cleanDest
            )
            if (cleanStatus == "WYDANE") {
                val currentTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
                updates["historyTime"] = currentTime
            } else {
                updates["historyTime"] = ""
            }
            packagesRef?.document(cleanId)?.update(updates)?.await()
        }
    }
    
    suspend fun issuePackage(id: String, time: String, dest: String) {
        if (!isAvailable()) return
        runCatching {
            val cleanId = AwbValidator.cleanAwb(id).ifEmpty { id }
            val cleanDest = AwbValidator.normalizeSectorName(dest)
            packagesRef?.document(cleanId)?.update(
                "historyTime", time,
                "dest", cleanDest,
                "status", "WYDANE"
            )?.await()
        }
    }

    suspend fun deletePackage(id: String) {
        if (!isAvailable()) return
        runCatching {
            val cleanId = AwbValidator.cleanAwb(id)
            val targetId = if (cleanId.isNotEmpty()) cleanId else id
            packagesRef?.document(targetId)?.delete()?.await()
        }
    }
    
    suspend fun clearDatabase() {
        if (!isAvailable()) return
        runCatching {
            val result = packagesRef?.get()?.await() ?: return@runCatching
            // Firestore batch write supports up to 500 operations per batch
            val docs = result.documents
            for (chunk in docs.chunked(400)) {
                db?.runBatch { batch ->
                    chunk.forEach { doc ->
                        batch.delete(doc.reference)
                    }
                }?.await()
            }
        }
    }

    suspend fun wipeEntireFirestoreDatabase() {
        if (!isAvailable()) return
        runCatching {
            clearDatabase()
            // Also wipe audit logs
            val logs = logsRef?.get()?.await()
            logs?.documents?.chunked(400)?.forEach { chunk ->
                db?.runBatch { batch ->
                    chunk.forEach { doc ->
                        batch.delete(doc.reference)
                    }
                }?.await()
            }
            // Clear offline persistence cache in Firestore SDK
            runCatching { db?.clearPersistence()?.await() }
        }
    }
}
