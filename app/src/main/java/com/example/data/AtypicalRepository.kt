package com.example.data

import com.google.firebase.FirebaseApp
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await

/**
 * Isolated repository for the T1 / MRN register.
 * It never reads or writes the standard "packages" collection.
 */
class AtypicalRepository {
    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            val app = FirebaseApp.getInstance()
            val dbId = app.applicationContext.getString(com.example.R.string.firestore_database_id)
            FirebaseFirestore.getInstance(app, dbId)
        }.getOrNull()
    }

    private val recordsRef by lazy { firestore?.collection(COLLECTION) }

    /** Emits whether a non-anonymous Firebase account is currently authenticated. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun authStateFlow(): Flow<Boolean> = callbackFlow {
        val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
        if (auth == null) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            trySend(user != null && !user.isAnonymous && user.uid.isNotBlank())
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * Cloud mode requires an active Firebase Authentication session.
     * Local-only operator sessions remain usable and keep their outbox locally.
     */
    fun isAvailable(): Boolean {
        if (firestore == null) return false
        return runCatching {
            FirebaseAuth.getInstance().currentUser?.let { !it.isAnonymous && it.uid.isNotBlank() } == true
        }.getOrDefault(false)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRecords(): Flow<AtypicalRemoteSnapshot> {
        val collection = recordsRef
            ?: return flowOf(AtypicalRemoteSnapshot(emptyList(), isFromCache = true, isConnected = false,
                errorMessage = "Firestore nie jest dostępny."))

        val retryDelaysMs = longArrayOf(2000L, 5000L, 10000L, 30000L)
        return flow {
            var retryAttempt = 0
            var lastRecords = emptyList<AtypicalRecord>()

            // Keep the stream alive while auth is being restored. This allows T1/MRN
            // to reconnect after Google sign-in without requiring an app restart.
            while (currentCoroutineContext().isActive) {
                if (!isAvailable()) {
                    delay(5000L)
                    continue
                }

                var serverConfirmed = false
                try {
                    callbackFlow {
                        val registration = collection.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                            if (error != null) {
                                close(error)
                            } else if (snapshot != null) {
                                val records = snapshot.documents.mapNotNull { it.toAtypicalRecord() }
                                trySend(
                                    AtypicalRemoteSnapshot(
                                        records = records,
                                        isFromCache = snapshot.metadata.isFromCache,
                                        isConnected = true
                                    )
                                )
                            }
                        }
                        awaitClose { registration.remove() }
                    }.collect { snapshot ->
                        lastRecords = snapshot.records
                        emit(snapshot)
                        if (!snapshot.isFromCache) {
                            serverConfirmed = true
                            retryAttempt = 0
                        }
                    }

                    if (!currentCoroutineContext().isActive) break
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.e("AtypicalRealtime", "T1/MRN listener failed; reconnecting", error)
                    emit(
                        AtypicalRemoteSnapshot(
                            records = lastRecords,
                            isFromCache = true,
                            isConnected = false,
                            errorMessage = error.localizedMessage ?: "Utracono połączenie z rejestrem T1/MRN."
                        )
                    )
                    if (serverConfirmed) retryAttempt = 0
                }

                val waitMs = retryDelaysMs[minOf(retryAttempt, retryDelaysMs.lastIndex)]
                retryAttempt++
                delay(waitMs)
            }
        }.flowOn(Dispatchers.IO)
    }

    /**
     * Applies at most 450 operations atomically. The ViewModel coalesces
     * pending operations by record ID before sending them.
     */
    suspend fun applyPendingOperations(operations: List<AtypicalPendingOperation>) {
        if (operations.isEmpty()) return
        require(operations.size <= MAX_BATCH_OPERATIONS) {
            "Batch T1 przekracza bezpieczny limit $MAX_BATCH_OPERATIONS operacji."
        }

        if (!isAvailable()) error("Zaloguj się przez konto Google, aby synchronizować T1.")
        val db = firestore ?: error("Firebase Firestore nie jest dostępny.")
        val collection = db.collection(COLLECTION)
        val batch = db.batch()

        operations.forEach { operation ->
            val document = collection.document(operation.recordId)
            when (operation.kind) {
                OP_DELETE -> batch.delete(document)
                OP_UPSERT -> {
                    val record = operation.record
                        ?: error("Brak danych rekordu dla operacji ${operation.operationId}.")
                    batch.set(document, record.toCloudMap())
                }
                else -> error("Nieznany typ operacji T1: ${operation.kind}")
            }
        }

        batch.commit().await()
    }

    private fun DocumentSnapshot.toAtypicalRecord(): AtypicalRecord? {
        val idValue = getString("id") ?: id
        if (idValue.isBlank()) return null

        return AtypicalRecord(
            id = idValue,
            documentGroupId = getString("documentGroupId").orEmpty(),
            documentNumber = getString("documentNumber").orEmpty(),
            documentType = getString("documentType") ?: "T1",
            carrierSide = getString("carrierSide") ?: "DHL",
            packageIndex = (getLong("packageIndex") ?: 1L).toInt().coerceAtLeast(1),
            packageTotal = (getLong("packageTotal") ?: 1L).toInt().coerceAtLeast(1),
            status = getString("status") ?: "W MAGAZYNIE",
            notes = getString("notes").orEmpty(),
            // Images stay on the device; do not reconstruct a remote URI.
            photoUri = "",
            createdAt = getLong("createdAt") ?: 0L,
            updatedAt = getLong("updatedAt") ?: 0L,
            createdBy = getString("createdBy").orEmpty()
        )
    }

    private fun AtypicalRecord.toCloudMap(): Map<String, Any> = mapOf(
        "id" to id,
        "documentGroupId" to documentGroupId,
        "documentNumber" to documentNumber,
        "documentType" to documentType,
        "carrierSide" to carrierSide,
        "packageIndex" to packageIndex,
        "packageTotal" to packageTotal,
        "status" to status,
        "notes" to notes,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
        "createdBy" to createdBy
    )

    companion object {
        const val COLLECTION = "atypical_records"
        const val OP_UPSERT = "UPSERT"
        const val OP_DELETE = "DELETE"
        const val MAX_BATCH_OPERATIONS = 450
    }
}
