package com.example.gate

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private const val MAX_PHOTO_DOWNLOAD_BYTES = 5L * 1024L * 1024L

class GateCloudSyncRepository(context: Context) {
    private val appContext = context.applicationContext
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()

    fun isSignedInNonAnonymous(): Boolean {
        val user = auth.currentUser
        return user != null && !user.isAnonymous
    }

    fun currentSignedInEmail(): String? {
        val user = auth.currentUser ?: return null
        if (user.isAnonymous) return null
        return user.email ?: user.displayName ?: user.uid
    }

    fun authStateFlow(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { fa ->
            val u = fa.currentUser
            trySend(if (u != null && !u.isAnonymous) (u.email ?: u.displayName ?: u.uid) else null)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * Pushes pending local outbox changes and photos to Firestore/Storage without full collection re-reads.
     * Ideal while [observeRealtimeUpdates] is active for instant cross-device propagation.
     */
    suspend fun flushOutboxAndPhotos(store: GateStore): GateResult<String> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
        if (user == null || user.isAnonymous) {
            return@withContext GateResult.Error("Połącz konto Google, aby wysłać zmiany GATE do chmury.")
        }
        val uid = user.uid
        try {
            val (pushedOps, uploadedPhotos, photoWarnings) = pushOutboxAndPhotosInternal(store, uid)
            val summaryMsg = buildString {
                append("Wysłano do chmury LIVE (operacje: $pushedOps")
                if (uploadedPhotos > 0) append(", zdjęcia: +$uploadedPhotos")
                if (photoWarnings > 0) append(", błędy zdjęć: $photoWarnings")
                append(")")
            }
            GateResult.Success(summaryMsg)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "PUSH_OUTBOX", "gate_*")
            GateResult.Error(e.message ?: "Nie udało się wysłać zmian GATE do chmury.")
        }
    }

    /**
     * Subscribes to all 8 GATE Firestore collections in real time via first-party Query.snapshots().
     * Never attaches listeners when unauthenticated or anonymous.
     * Re-merges cached child collections whenever parent deliveries/dispatches update so FK
     * constraints never drop rows on out-of-order initial snapshots.
     */
    fun observeRealtimeUpdates(store: GateStore): Flow<GateRealtimeUpdate> {
        if (!isSignedInNonAnonymous()) {
            return flowOf(
                GateRealtimeUpdate(
                    isConnected = false,
                    source = "auth",
                    errorMessage = null
                )
            )
        }

        val mergeMutex = Mutex()
        val healthMutex = Mutex()
        val healthySources = mutableSetOf<String>()
        val expectedSources = 8

        suspend fun markServerHealth(source: String, serverConfirmed: Boolean): Boolean =
            healthMutex.withLock {
                if (serverConfirmed) healthySources.add(source) else healthySources.remove(source)
                healthySources.size == expectedSources
            }

        var cachedUnits: List<GateUnit> = emptyList()
        var cachedDispatchUnits: List<Triple<String, String, Long?>> = emptyList()
        var cachedPhotos: List<GatePhoto> = emptyList()

        val deliveriesFlow = firestore.collection(COL_DELIVERIES).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteDeliveries = snap.documents.mapNotNull(::docToDelivery)
            mergeMutex.withLock {
                store.mergeRemoteDeliveries(remoteDeliveries)
                if (cachedUnits.isNotEmpty()) store.mergeRemoteUnits(cachedUnits)
                if (cachedDispatchUnits.isNotEmpty()) store.mergeRemoteDispatchUnits(cachedDispatchUnits)
                if (cachedPhotos.isNotEmpty()) store.mergeRemotePhotos(cachedPhotos)
            }
            run {
                val allSourcesHealthy = markServerHealth(COL_DELIVERIES, !snap.metadata.isFromCache)
                GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = COL_DELIVERIES,
                    errorMessage = if (allSourcesHealthy) null
                        else "Oczekiwanie na potwierdzenie wszystkich nasłuchów GATE przez serwer."
                )
            }
        }

        val dispatchesFlow = firestore.collection(COL_DISPATCHES).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteDispatches = snap.documents.mapNotNull(::docToDispatch)
            mergeMutex.withLock {
                store.mergeRemoteDispatches(remoteDispatches)
                if (cachedDispatchUnits.isNotEmpty()) store.mergeRemoteDispatchUnits(cachedDispatchUnits)
            }
            run {
                val allSourcesHealthy = markServerHealth(COL_DISPATCHES, !snap.metadata.isFromCache)
                GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = COL_DISPATCHES,
                    errorMessage = if (allSourcesHealthy) null
                        else "Oczekiwanie na potwierdzenie wszystkich nasłuchów GATE przez serwer."
                )
            }
        }

        val unitsFlow = firestore.collection(COL_UNITS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteUnits = snap.documents.mapNotNull(::docToUnit)
            mergeMutex.withLock {
                cachedUnits = remoteUnits
                store.mergeRemoteUnits(remoteUnits)
                if (cachedDispatchUnits.isNotEmpty()) store.mergeRemoteDispatchUnits(cachedDispatchUnits)
            }
            run {
                val allSourcesHealthy = markServerHealth(COL_UNITS, !snap.metadata.isFromCache)
                GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = COL_UNITS,
                    errorMessage = if (allSourcesHealthy) null
                        else "Oczekiwanie na potwierdzenie wszystkich nasłuchów GATE przez serwer."
                )
            }
        }

        val dispatchUnitsFlow = firestore.collection(COL_DISPATCH_UNITS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteDispatchUnits = snap.documents.mapNotNull { doc ->
                val dId = doc.getString("dispatchId") ?: return@mapNotNull null
                val uId = doc.getString("unitId") ?: return@mapNotNull null
                val loadedAt = doc.getLong("loadedAt")
                Triple(dId, uId, loadedAt)
            }
            mergeMutex.withLock {
                cachedDispatchUnits = remoteDispatchUnits
                store.mergeRemoteDispatchUnits(remoteDispatchUnits)
            }
            run {
                val allSourcesHealthy = markServerHealth(COL_DISPATCH_UNITS, !snap.metadata.isFromCache)
                GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = COL_DISPATCH_UNITS,
                    errorMessage = if (allSourcesHealthy) null
                        else "Oczekiwanie na potwierdzenie wszystkich nasłuchów GATE przez serwer."
                )
            }
        }

        val photosFlow = firestore.collection(COL_PHOTOS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remotePhotos = snap.documents.mapNotNull(::docToPhoto)
            mergeMutex.withLock {
                cachedPhotos = remotePhotos
                store.mergeRemotePhotos(remotePhotos)
            }
            run {
                val allSourcesHealthy = markServerHealth(COL_PHOTOS, !snap.metadata.isFromCache)
                GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = COL_PHOTOS,
                    errorMessage = if (allSourcesHealthy) null
                        else "Oczekiwanie na potwierdzenie wszystkich nasłuchów GATE przez serwer."
                )
            }
        }

        val driversFlow = firestore.collection(COL_DRIVERS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteDrivers = snap.documents.mapNotNull(::docToDriver)
            mergeMutex.withLock {
                store.mergeRemoteDrivers(remoteDrivers)
            }
            run {
                val allSourcesHealthy = markServerHealth(COL_DRIVERS, !snap.metadata.isFromCache)
                GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = COL_DRIVERS,
                    errorMessage = if (allSourcesHealthy) null
                        else "Oczekiwanie na potwierdzenie wszystkich nasłuchów GATE przez serwer."
                )
            }
        }

        val auditFlow = firestore.collection(COL_AUDIT).limit(200).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteAudit = snap.documents.mapNotNull(::docToAudit)
            mergeMutex.withLock {
                store.mergeRemoteAudit(remoteAudit)
            }
            run {
                val allSourcesHealthy = markServerHealth(COL_AUDIT, !snap.metadata.isFromCache)
                GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = COL_AUDIT,
                    errorMessage = if (allSourcesHealthy) null
                        else "Oczekiwanie na potwierdzenie wszystkich nasłuchów GATE przez serwer."
                )
            }
        }

        val reopenFlow = firestore.collection(COL_REOPEN).limit(100).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteReopen = snap.documents.mapNotNull(::docToReopen)
            mergeMutex.withLock {
                store.mergeRemoteReopenHistory(remoteReopen)
            }
            run {
                val allSourcesHealthy = markServerHealth(COL_REOPEN, !snap.metadata.isFromCache)
                GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = COL_REOPEN,
                    errorMessage = if (allSourcesHealthy) null
                        else "Oczekiwanie na potwierdzenie wszystkich nasłuchów GATE przez serwer."
                )
            }
        }

        val outboxRecoveryFlow = flow<GateRealtimeUpdate> {
            // Recover queued GATE writes even when one snapshot listener is still reconnecting.
            while (true) {
                val user = auth.currentUser
                if (user != null && !user.isAnonymous) {
                    try {
                        pushOutboxAndPhotosInternal(store, user.uid)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        handleFirestoreError(error, "OUTBOX_RETRY", "gate_outbox")
                    }
                }
                delay(20_000L)
            }
        }

        return merge(
            deliveriesFlow.keepRealtimeListener(COL_DELIVERIES) { markServerHealth(COL_DELIVERIES, false) },
            dispatchesFlow.keepRealtimeListener(COL_DISPATCHES) { markServerHealth(COL_DISPATCHES, false) },
            unitsFlow.keepRealtimeListener(COL_UNITS) { markServerHealth(COL_UNITS, false) },
            dispatchUnitsFlow.keepRealtimeListener(COL_DISPATCH_UNITS) { markServerHealth(COL_DISPATCH_UNITS, false) },
            photosFlow.keepRealtimeListener(COL_PHOTOS) { markServerHealth(COL_PHOTOS, false) },
            driversFlow.keepRealtimeListener(COL_DRIVERS) { markServerHealth(COL_DRIVERS, false) },
            auditFlow.keepRealtimeListener(COL_AUDIT) { markServerHealth(COL_AUDIT, false) },
            reopenFlow.keepRealtimeListener(COL_REOPEN) { markServerHealth(COL_REOPEN, false) },
            outboxRecoveryFlow
        ).flowOn(Dispatchers.IO)

    }

    /**
     * Reconnects a single GATE collection without cancelling sibling listeners.
     * A normal completion is also treated as a dropped subscription.
     */
    private fun Flow<GateRealtimeUpdate>.keepRealtimeListener(
        source: String,
        markDisconnected: suspend () -> Boolean
    ): Flow<GateRealtimeUpdate> = flow {
        val retryDelaysMs = longArrayOf(2000L, 5000L, 10000L, 30000L)
        var retryAttempt = 0

        while (currentCoroutineContext().isActive) {
            try {
                this@keepRealtimeListener.collect { update ->
                    emit(update)
                    if (update.isConnected) retryAttempt = 0
                }
                if (!currentCoroutineContext().isActive) break

                val allSourcesHealthy = markDisconnected()
                val waitMs = retryDelaysMs[minOf(retryAttempt, retryDelaysMs.lastIndex)]
                retryAttempt++
                emit(GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = "$source-reopen",
                    errorMessage = "Nasłuch $source zakończył się; ponawiam za ${waitMs / 1000}s."
                ))
                delay(waitMs)
            } catch (throwable: Throwable) {
                val firestoreEx = findFirestoreException(throwable)
                if (throwable is CancellationException && firestoreEx == null) throw throwable
                val handled = firestoreEx ?: (throwable as? Exception ?: Exception(throwable.message, throwable))
                val allSourcesHealthy = markDisconnected()
                val waitMs = retryDelaysMs[minOf(retryAttempt, retryDelaysMs.lastIndex)]
                retryAttempt++
                handleFirestoreError(handled, "REALTIME_LISTEN", source)
                emit(GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = "$source-reconnect",
                    errorMessage = "Nasłuch $source przerwany; ponawiam za ${waitMs / 1000}s (${handled.localizedMessage ?: "błąd sieci"})."
                ))
                delay(waitMs)
            }
        }
    }
    private fun findFirestoreException(throwable: Throwable?): FirebaseFirestoreException? {
        var cursor: Throwable? = throwable
        while (cursor != null) {
            if (cursor is FirebaseFirestoreException) return cursor
            cursor = cursor.cause
        }
        return null
    }

    private suspend fun pushOutboxAndPhotosInternal(
        store: GateStore,
        uid: String
    ): Triple<Int, Int, Int> {
        var pushedOps = 0
        var uploadedPhotos = 0
        var photoWarnings = 0

        // 1. Push transactional outbox items to Firestore in order
        val outboxItems = store.listPendingOutbox(200)
        for (item in outboxItems) {
            try {
                pushOutboxItem(store, item, uid)
                store.markOutboxDone(item.id)
                pushedOps++
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleFirestoreError(e, item.operation, "${item.entityType}/${item.entityId}")
                store.markOutboxFailed(item.id, e.message ?: "Błąd synchronizacji")
            }
        }

        // 2. Upload pending local JPEG photos to Firebase Storage & update Firestore doc
        val pendingPhotos = store.listPendingPhotoUploads()
        for (photo in pendingPhotos) {
            val localFile = resolveGatePhotoFile(appContext, photo.relativePath) ?: continue
            val targetPath = photo.storagePath?.takeIf { it.isNotBlank() }
                ?: buildGateStoragePath(photo.deliveryId, photo.id)
            try {
                store.updatePhotoSyncState(photo.id, GateSyncStatus.SYNCING, targetPath, photo.remoteUrl)
                val ref = storage.reference.child(targetPath)
                ref.putBytes(localFile.readBytes()).await()
                val downloadUrl = runCatching { ref.downloadUrl.await().toString() }.getOrNull()
                // Mark the local photo as SYNCED only after Firestore metadata is acknowledged.
                // Otherwise a metadata failure could strand the photo as "synced" and suppress retries.
                updateRemotePhotoSyncMetadata(photo, uid, targetPath, downloadUrl)
                store.updatePhotoSyncState(photo.id, GateSyncStatus.SYNCED, targetPath, downloadUrl)
                uploadedPhotos++
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleFirestoreError(e, "UPLOAD", targetPath)
                store.updatePhotoSyncState(photo.id, GateSyncStatus.ERROR, targetPath, photo.remoteUrl)
                photoWarnings++
            }
        }

        return Triple(pushedOps, uploadedPhotos, photoWarnings)
    }

    suspend fun syncNow(store: GateStore): GateResult<String> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
        if (user == null || user.isAnonymous) {
            return@withContext GateResult.Error("Połącz konto Google, aby zsynchronizować dane GATE z chmurą.")
        }
        val uid = user.uid

        try {
            val (pushedOps, uploadedPhotos, photoWarnings) = pushOutboxAndPhotosInternal(store, uid)

            // 3. Pull remote state (parents before children so FK constraints always pass)
            val deliveriesSnap = firestore.collection(COL_DELIVERIES).get().await()
            val remoteDeliveries = deliveriesSnap.documents.mapNotNull(::docToDelivery)
            store.mergeRemoteDeliveries(remoteDeliveries)

            val dispatchesSnap = firestore.collection(COL_DISPATCHES).get().await()
            val remoteDispatches = dispatchesSnap.documents.mapNotNull(::docToDispatch)
            store.mergeRemoteDispatches(remoteDispatches)

            val unitsSnap = firestore.collection(COL_UNITS).get().await()
            val remoteUnits = unitsSnap.documents.mapNotNull(::docToUnit)
            store.mergeRemoteUnits(remoteUnits)

            val dispatchUnitsSnap = firestore.collection(COL_DISPATCH_UNITS).get().await()
            val remoteDispatchUnits = dispatchUnitsSnap.documents.mapNotNull { doc ->
                val dId = doc.getString("dispatchId") ?: return@mapNotNull null
                val uId = doc.getString("unitId") ?: return@mapNotNull null
                val loadedAt = doc.getLong("loadedAt")
                Triple(dId, uId, loadedAt)
            }
            store.mergeRemoteDispatchUnits(remoteDispatchUnits)

            val photosSnap = firestore.collection(COL_PHOTOS).get().await()
            val remotePhotos = photosSnap.documents.mapNotNull(::docToPhoto)
            store.mergeRemotePhotos(remotePhotos)

            val auditSnap = firestore.collection(COL_AUDIT).limit(200).get().await()
            val remoteAudit = auditSnap.documents.mapNotNull(::docToAudit)
            store.mergeRemoteAudit(remoteAudit)

            val reopenSnap = firestore.collection(COL_REOPEN).limit(100).get().await()
            val remoteReopen = reopenSnap.documents.mapNotNull(::docToReopen)
            store.mergeRemoteReopenHistory(remoteReopen)

            val driversSnap = firestore.collection(COL_DRIVERS).get().await()
            val remoteDrivers = driversSnap.documents.mapNotNull(::docToDriver)
            store.mergeRemoteDrivers(remoteDrivers)

            val summaryMsg = buildString {
                append("Synchronizacja zakończona (wysłano: $pushedOps")
                if (uploadedPhotos > 0) append(", zdjęcia: +$uploadedPhotos")
                if (photoWarnings > 0) append(", błędy zdjęć Storage: $photoWarnings")
                append(")")
            }
            GateResult.Success(summaryMsg)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "SYNC", "gate_*")
            GateResult.Error(e.message ?: "Nie udało się zsynchronizować danych GATE.")
        }
    }

    suspend fun ensurePhotoLocalFile(store: GateStore, photo: GatePhoto): File? = withContext(Dispatchers.IO) {
        resolveGatePhotoFile(appContext, photo.relativePath)?.let { return@withContext it }
        if (!isSignedInNonAnonymous()) return@withContext null
        val storagePath = photo.storagePath?.takeIf { it.isNotBlank() }
            ?: buildGateStoragePath(photo.deliveryId, photo.id)
        return@withContext try {
            val bytes = storage.reference.child(storagePath).getBytes(MAX_PHOTO_DOWNLOAD_BYTES).await()
            val saved = saveDownloadedGatePhotoBytes(appContext, photo.relativePath, bytes)
            if (saved != null) {
                store.updatePhotoSyncState(photo.id, GateSyncStatus.SYNCED, storagePath, photo.remoteUrl)
            }
            saved
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "DOWNLOAD", storagePath)
            null
        }
    }

    private suspend fun pushOutboxItem(store: GateStore, item: GateOutboxItem, uid: String) {
        when (item.entityType) {
            GateStore.ENTITY_DELIVERY -> {
                val docRef = firestore.collection(COL_DELIVERIES).document(item.entityId)
                val delivery = store.getDeliveryById(item.entityId) ?: return
                val cleanOrigin = delivery.originKind.takeIf { it == "OBCE" || it == "PIERWOTNE" } ?: "PIERWOTNE"
                val cleanCir = delivery.cirStatus?.takeIf { it == "OK" || it == "IRREGULARITY" }
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("reference", delivery.reference)
                        put("kind", delivery.kind.name)
                        put("supplier", delivery.supplier)
                        put("plannedUnits", delivery.plannedUnits)
                        delivery.grossWeightKg?.let { put("grossWeightKg", it) }
                        put("alley", delivery.alley)
                        put("notes", delivery.notes)
                        put("createdAt", delivery.createdAt)
                        put("updatedAt", delivery.updatedAt)
                        delivery.closedAt?.let { put("closedAt", it) }
                        delivery.ramp?.let { put("ramp", it) }
                        delivery.arrivedAt?.let { put("arrivedAt", it) }
                        delivery.plannedAt?.let { put("plannedAt", it) }
                        delivery.slotStartTime?.let { put("slotStartTime", it) }
                        delivery.slotEndTime?.let { put("slotEndTime", it) }
                        put("principal", delivery.principal)
                        put("bookingRef", delivery.bookingRef)
                        put("fileHbl", delivery.fileHbl)
                        put("shipper", delivery.shipper)
                        put("consignee", delivery.consignee)
                        put("etd", delivery.etd)
                        put("originKind", cleanOrigin)
                        delivery.adrUnCode?.takeIf { it.isNotBlank() }?.let { put("adrUnCode", it) }
                        delivery.adrClass?.takeIf { it.isNotBlank() }?.let { put("adrClass", it) }
                        delivery.adrPackingGroup?.takeIf { it.isNotBlank() }?.let { put("adrPackingGroup", it) }
                        put("adrNotes", delivery.adrNotes)
                        put("sealNumbers", delivery.sealNumbers)
                        cleanCir?.let { put("cirStatus", it) }
                        put("cirNotes", delivery.cirNotes)
                        delivery.reportSentAt?.let { put("reportSentAt", it) }
                        delivery.reportSentBy?.takeIf { it.isNotBlank() }?.let { put("reportSentBy", it) }
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "reference" to delivery.reference,
                        "kind" to delivery.kind.name,
                        "supplier" to delivery.supplier,
                        "plannedUnits" to delivery.plannedUnits,
                        "grossWeightKg" to (delivery.grossWeightKg ?: FieldValue.delete()),
                        "alley" to delivery.alley,
                        "notes" to delivery.notes,
                        "updatedAt" to delivery.updatedAt,
                        "closedAt" to (delivery.closedAt ?: FieldValue.delete()),
                        "ramp" to (delivery.ramp ?: FieldValue.delete()),
                        "arrivedAt" to (delivery.arrivedAt ?: FieldValue.delete()),
                        "plannedAt" to (delivery.plannedAt ?: FieldValue.delete()),
                        "slotStartTime" to (delivery.slotStartTime ?: FieldValue.delete()),
                        "slotEndTime" to (delivery.slotEndTime ?: FieldValue.delete()),
                        "principal" to delivery.principal,
                        "bookingRef" to delivery.bookingRef,
                        "fileHbl" to delivery.fileHbl,
                        "shipper" to delivery.shipper,
                        "consignee" to delivery.consignee,
                        "etd" to delivery.etd,
                        "originKind" to cleanOrigin,
                        "adrUnCode" to (delivery.adrUnCode?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
                        "adrClass" to (delivery.adrClass?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
                        "adrPackingGroup" to (delivery.adrPackingGroup?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
                        "adrNotes" to delivery.adrNotes,
                        "sealNumbers" to delivery.sealNumbers,
                        "cirStatus" to (cleanCir ?: FieldValue.delete()),
                        "cirNotes" to delivery.cirNotes,
                        "reportSentAt" to (delivery.reportSentAt ?: FieldValue.delete()),
                        "reportSentBy" to (delivery.reportSentBy?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_UNIT -> {
                val docRef = firestore.collection(COL_UNITS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) {
                        docRef.delete().await()
                    }
                    return
                }
                val unit = store.getUnitById(item.entityId) ?: return
                val cleanOrigin = unit.origin.takeIf { it == "OBCE" || it == "PIERWOTNE" } ?: "OBCE"
                val cleanUnitType = unit.unitType.trim().ifBlank { "PALETA" }.take(60)
                val cleanPackageCount = unit.packageCount.coerceIn(1, 100000)
                val cleanLengthCm = unit.lengthCm?.takeIf { it > 0.0 }
                val cleanWidthCm = unit.widthCm?.takeIf { it > 0.0 }
                val cleanHeightCm = unit.heightCm?.takeIf { it > 0.0 }
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("deliveryId", unit.deliveryId)
                        put("externalCode", unit.externalCode)
                        put("unitType", cleanUnitType)
                        cleanLengthCm?.let { put("lengthCm", it) }
                        cleanWidthCm?.let { put("widthCm", it) }
                        cleanHeightCm?.let { put("heightCm", it) }
                        put("state", unit.state.name)
                        unit.dispatchId?.let { put("dispatchId", it) }
                        unit.blockedReason?.let { put("blockedReason", it) }
                        unit.blockedAt?.let { put("blockedAt", it) }
                        put("origin", cleanOrigin)
                        put("packageCount", cleanPackageCount)
                        unit.grossWeightKg?.takeIf { it >= 0.0 }?.let { put("grossWeightKg", it) }
                        put("location", unit.location)
                        unit.sealNumber?.takeIf { it.isNotBlank() }?.let { put("sealNumber", it) }
                        put("createdBy", unit.createdBy)
                        put("createdAt", unit.createdAt)
                        put("updatedAt", unit.updatedAt)
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "deliveryId" to unit.deliveryId,
                        "externalCode" to unit.externalCode,
                        "unitType" to cleanUnitType,
                        "lengthCm" to (cleanLengthCm ?: FieldValue.delete()),
                        "widthCm" to (cleanWidthCm ?: FieldValue.delete()),
                        "heightCm" to (cleanHeightCm ?: FieldValue.delete()),
                        "state" to unit.state.name,
                        "dispatchId" to (unit.dispatchId ?: FieldValue.delete()),
                        "blockedReason" to (unit.blockedReason ?: FieldValue.delete()),
                        "blockedAt" to (unit.blockedAt ?: FieldValue.delete()),
                        "origin" to cleanOrigin,
                        "packageCount" to cleanPackageCount,
                        "grossWeightKg" to (unit.grossWeightKg?.takeIf { it >= 0.0 } ?: FieldValue.delete()),
                        "location" to unit.location,
                        "sealNumber" to (unit.sealNumber?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
                        "createdBy" to unit.createdBy,
                        "updatedAt" to unit.updatedAt,
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_DISPATCH -> {
                val docRef = firestore.collection(COL_DISPATCHES).document(item.entityId)
                val dispatch = store.getDispatchById(item.entityId) ?: return
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("reference", dispatch.reference)
                        put("vehicle", dispatch.vehicle)
                        put("driver", dispatch.driver)
                        put("createdAt", dispatch.createdAt)
                        put("updatedAt", dispatch.updatedAt)
                        dispatch.completedAt?.let { put("completedAt", it) }
                        dispatch.ramp?.let { put("ramp", it) }
                        dispatch.slotStartTime?.let { put("slotStartTime", it) }
                        dispatch.slotEndTime?.let { put("slotEndTime", it) }
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "reference" to dispatch.reference,
                        "vehicle" to dispatch.vehicle,
                        "driver" to dispatch.driver,
                        "updatedAt" to dispatch.updatedAt,
                        "completedAt" to (dispatch.completedAt ?: FieldValue.delete()),
                        "ramp" to (dispatch.ramp ?: FieldValue.delete()),
                        "slotStartTime" to (dispatch.slotStartTime ?: FieldValue.delete()),
                        "slotEndTime" to (dispatch.slotEndTime ?: FieldValue.delete()),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_DISPATCH_UNIT -> {
                val docRef = firestore.collection(COL_DISPATCH_UNITS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                val parts = item.entityId.split("_")
                if (parts.size < 2) return
                val dispatchId = parts[0]
                val unitId = parts.drop(1).joinToString("_")
                val row = store.getDispatchUnitRaw(dispatchId, unitId) ?: return
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("dispatchId", row.first)
                        put("unitId", row.second)
                        row.third?.let { put("loadedAt", it) }
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "dispatchId" to row.first,
                        "unitId" to row.second,
                        "loadedAt" to (row.third ?: FieldValue.delete()),
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_PHOTO -> {
                val docRef = firestore.collection(COL_PHOTOS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) {
                        val sp = existing.getString("storagePath")
                        if (!sp.isNullOrBlank()) {
                            runCatching { storage.reference.child(sp).delete().await() }
                        }
                        docRef.delete().await()
                    }
                    return
                }
                val photo = store.getPhotoById(item.entityId) ?: return
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("deliveryId", photo.deliveryId)
                        put("relativePath", photo.relativePath)
                        put("displayName", photo.displayName)
                        photo.storagePath?.let { put("storagePath", it) }
                        photo.remoteUrl?.let { put("remoteUrl", it) }
                        put("syncStatus", photo.syncStatus.name)
                        put("category", photo.category.name)
                        put("createdAt", photo.createdAt)
                        put("updatedAt", photo.updatedAt)
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "deliveryId" to photo.deliveryId,
                        "relativePath" to photo.relativePath,
                        "displayName" to photo.displayName,
                        "storagePath" to (photo.storagePath ?: FieldValue.delete()),
                        "remoteUrl" to (photo.remoteUrl ?: FieldValue.delete()),
                        "syncStatus" to photo.syncStatus.name,
                        "category" to photo.category.name,
                        "updatedAt" to photo.updatedAt,
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }

            GateStore.ENTITY_AUDIT -> {
                val docRef = firestore.collection(COL_AUDIT).document(item.entityId)
                if (docRef.get().await().exists()) return
                val ev = store.getAuditById(item.entityId) ?: return
                val data = buildMap<String, Any> {
                    ev.deliveryId?.let { put("deliveryId", it) }
                    ev.unitCode?.let { put("unitCode", it) }
                    put("action", ev.action)
                    put("details", ev.details)
                    put("createdAt", ev.createdAt)
                    put("createdByUid", uid)
                    put("serverCreatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(data).await()
            }

            GateStore.ENTITY_REOPEN -> {
                val docRef = firestore.collection(COL_REOPEN).document(item.entityId)
                if (docRef.get().await().exists()) return
                val ev = store.getReopenById(item.entityId) ?: return
                val data = mapOf<String, Any>(
                    "dispatchId" to ev.dispatchId,
                    "reason" to ev.reason,
                    "reopenedBy" to ev.reopenedBy,
                    "previousCompletedAt" to ev.previousCompletedAt,
                    "reopenedAt" to ev.reopenedAt,
                    "createdByUid" to uid,
                    "serverCreatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(data).await()
            }

            GateStore.ENTITY_DRIVER -> {
                val docRef = firestore.collection(COL_DRIVERS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                val driver = store.getDriverById(item.entityId) ?: return
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("name", driver.name)
                        put("company", driver.company)
                        put("licensePlate", driver.licensePlate)
                        put("phone", driver.phone)
                        put("badgeNumber", driver.badgeNumber)
                        driver.deliveryId?.let { put("deliveryId", it) }
                        driver.dispatchId?.let { put("dispatchId", it) }
                        put("checkInTime", driver.checkInTime)
                        driver.checkOutTime?.let { put("checkOutTime", it) }
                        put("status", driver.status.name)
                        put("notes", driver.notes)
                        put("createdAt", driver.checkInTime)
                        put("updatedAt", driver.updatedAt)
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "name" to driver.name,
                        "company" to driver.company,
                        "licensePlate" to driver.licensePlate,
                        "phone" to driver.phone,
                        "badgeNumber" to driver.badgeNumber,
                        "deliveryId" to (driver.deliveryId ?: FieldValue.delete()),
                        "dispatchId" to (driver.dispatchId ?: FieldValue.delete()),
                        "checkInTime" to driver.checkInTime,
                        "checkOutTime" to (driver.checkOutTime ?: FieldValue.delete()),
                        "status" to driver.status.name,
                        "notes" to driver.notes,
                        "updatedAt" to driver.updatedAt,
                        "updatedByUid" to uid,
                        "serverUpdatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.update(updates).await()
                }
            }
        }
    }

    private suspend fun updateRemotePhotoSyncMetadata(
        photo: GatePhoto,
        uid: String,
        storagePath: String,
        downloadUrl: String?
    ) {
        val docRef = firestore.collection(COL_PHOTOS).document(photo.id)
        val existing = docRef.get().await()
        val now = System.currentTimeMillis()
        if (!existing.exists()) {
            val data = buildMap<String, Any> {
                put("deliveryId", photo.deliveryId)
                put("relativePath", photo.relativePath)
                put("displayName", photo.displayName)
                put("storagePath", storagePath)
                if (!downloadUrl.isNullOrBlank()) put("remoteUrl", downloadUrl)
                put("syncStatus", GateSyncStatus.SYNCED.name)
                put("category", photo.category.name)
                put("createdAt", photo.createdAt)
                put("updatedAt", now)
                put("createdByUid", uid)
                put("updatedByUid", uid)
                put("serverCreatedAt", FieldValue.serverTimestamp())
                put("serverUpdatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(data).await()
        } else {
            docRef.update(
                mapOf<String, Any>(
                    "storagePath" to storagePath,
                    "remoteUrl" to (downloadUrl ?: FieldValue.delete()),
                    "syncStatus" to GateSyncStatus.SYNCED.name,
                    "category" to photo.category.name,
                    "updatedAt" to now,
                    "updatedByUid" to uid,
                    "serverUpdatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private fun docToDelivery(doc: DocumentSnapshot): GateDelivery? {
        val ref = doc.getString("reference") ?: return null
        val kindStr = doc.getString("kind") ?: return null
        val kind = runCatching { GateDeliveryKind.valueOf(kindStr) }.getOrNull() ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        return GateDelivery(
            id = doc.id,
            reference = ref,
            kind = kind,
            supplier = doc.getString("supplier").orEmpty(),
            plannedUnits = (doc.getLong("plannedUnits") ?: 0L).toInt(),
            grossWeightKg = doc.getDouble("grossWeightKg"),
            alley = doc.getString("alley").orEmpty(),
            notes = doc.getString("notes").orEmpty(),
            createdAt = createdAt,
            closedAt = doc.getLong("closedAt"),
            ramp = doc.getString("ramp"),
            arrivedAt = doc.getLong("arrivedAt"),
            plannedAt = doc.getLong("plannedAt"),
            slotStartTime = doc.getLong("slotStartTime"),
            slotEndTime = doc.getLong("slotEndTime"),
            updatedAt = doc.getLong("updatedAt") ?: createdAt,
            principal = doc.getString("principal").orEmpty(),
            bookingRef = doc.getString("bookingRef").orEmpty(),
            fileHbl = doc.getString("fileHbl").orEmpty(),
            shipper = doc.getString("shipper").orEmpty(),
            consignee = doc.getString("consignee").orEmpty(),
            etd = doc.getString("etd").orEmpty(),
            originKind = doc.getString("originKind")?.takeIf { it.isNotBlank() } ?: "PIERWOTNE",
            adrUnCode = doc.getString("adrUnCode"),
            adrClass = doc.getString("adrClass"),
            adrPackingGroup = doc.getString("adrPackingGroup"),
            adrNotes = doc.getString("adrNotes").orEmpty(),
            sealNumbers = doc.getString("sealNumbers").orEmpty(),
            cirStatus = doc.getString("cirStatus"),
            cirNotes = doc.getString("cirNotes").orEmpty(),
            reportSentAt = doc.getLong("reportSentAt"),
            reportSentBy = doc.getString("reportSentBy")
        )
    }

    private fun docToUnit(doc: DocumentSnapshot): GateUnit? {
        val deliveryId = doc.getString("deliveryId") ?: return null
        val externalCode = doc.getString("externalCode") ?: return null
        val stateStr = doc.getString("state") ?: return null
        val state = runCatching { GateUnitState.valueOf(stateStr) }.getOrNull() ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        return GateUnit(
            id = doc.id,
            deliveryId = deliveryId,
            externalCode = externalCode,
            unitType = doc.getString("unitType") ?: "PALETA",
            lengthCm = doc.getDouble("lengthCm"),
            widthCm = doc.getDouble("widthCm"),
            heightCm = doc.getDouble("heightCm"),
            state = state,
            dispatchId = doc.getString("dispatchId"),
            createdAt = createdAt,
            blockedReason = doc.getString("blockedReason"),
            blockedAt = doc.getLong("blockedAt"),
            updatedAt = doc.getLong("updatedAt") ?: createdAt,
            origin = doc.getString("origin")?.takeIf { it.isNotBlank() } ?: "OBCE",
            packageCount = (doc.getLong("packageCount") ?: 1L).toInt(),
            grossWeightKg = doc.getDouble("grossWeightKg"),
            location = doc.getString("location").orEmpty(),
            sealNumber = doc.getString("sealNumber").orEmpty(),
            createdBy = doc.getString("createdBy").orEmpty()
        )
    }

    private fun docToDispatch(doc: DocumentSnapshot): GateDispatch? {
        val ref = doc.getString("reference") ?: return null
        val vehicle = doc.getString("vehicle") ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        return GateDispatch(
            id = doc.id,
            reference = ref,
            vehicle = vehicle,
            driver = doc.getString("driver").orEmpty(),
            createdAt = createdAt,
            completedAt = doc.getLong("completedAt"),
            slotStartTime = doc.getLong("slotStartTime"),
            slotEndTime = doc.getLong("slotEndTime"),
            ramp = doc.getString("ramp"),
            updatedAt = doc.getLong("updatedAt") ?: createdAt
        )
    }

    private fun docToPhoto(doc: DocumentSnapshot): GatePhoto? {
        val deliveryId = doc.getString("deliveryId") ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        val syncStatus = runCatching { GateSyncStatus.valueOf(doc.getString("syncStatus") ?: "SYNCED") }
            .getOrDefault(GateSyncStatus.SYNCED)
        val category = runCatching { GatePhotoCategory.valueOf(doc.getString("category") ?: "OTHER") }
            .getOrDefault(GatePhotoCategory.OTHER)
        return GatePhoto(
            id = doc.id,
            deliveryId = deliveryId,
            relativePath = doc.getString("relativePath").orEmpty(),
            displayName = doc.getString("displayName") ?: "Zdjęcie dostawy",
            createdAt = createdAt,
            storagePath = doc.getString("storagePath"),
            remoteUrl = doc.getString("remoteUrl"),
            syncStatus = syncStatus,
            updatedAt = doc.getLong("updatedAt") ?: createdAt,
            category = category
        )
    }

    private fun docToAudit(doc: DocumentSnapshot): GateAuditEvent? {
        val action = doc.getString("action") ?: return null
        val details = doc.getString("details") ?: return null
        val createdAt = doc.getLong("createdAt")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        return GateAuditEvent(
            id = doc.id,
            deliveryId = doc.getString("deliveryId"),
            unitCode = doc.getString("unitCode"),
            action = action,
            details = details,
            createdAt = createdAt
        )
    }

    private fun docToReopen(doc: DocumentSnapshot): GateDispatchReopenEvent? {
        val dispatchId = doc.getString("dispatchId") ?: return null
        val reason = doc.getString("reason") ?: return null
        val reopenedBy = doc.getString("reopenedBy") ?: return null
        val previousCompletedAt = doc.getLong("previousCompletedAt") ?: return null
        val reopenedAt = doc.getLong("reopenedAt") ?: return null
        return GateDispatchReopenEvent(
            id = doc.id,
            dispatchId = dispatchId,
            reason = reason,
            reopenedBy = reopenedBy,
            previousCompletedAt = previousCompletedAt,
            reopenedAt = reopenedAt
        )
    }

    private fun docToDriver(doc: DocumentSnapshot): GateDriver? {
        val name = doc.getString("name") ?: return null
        val licensePlate = doc.getString("licensePlate") ?: return null
        val checkInTime = doc.getLong("checkInTime")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        val statusStr = doc.getString("status") ?: GateDriverStatus.CHECKED_IN.name
        val status = runCatching { GateDriverStatus.valueOf(statusStr) }.getOrDefault(GateDriverStatus.CHECKED_IN)
        return GateDriver(
            id = doc.id,
            name = name,
            company = doc.getString("company").orEmpty(),
            licensePlate = licensePlate,
            phone = doc.getString("phone").orEmpty(),
            badgeNumber = doc.getString("badgeNumber").orEmpty(),
            deliveryId = doc.getString("deliveryId"),
            dispatchId = doc.getString("dispatchId"),
            checkInTime = checkInTime,
            checkOutTime = doc.getLong("checkOutTime"),
            status = status,
            notes = doc.getString("notes").orEmpty(),
            updatedAt = doc.getLong("updatedAt") ?: checkInTime
        )
    }

    private fun handleFirestoreError(exception: Exception, operationType: String, path: String) {
        val currentUser = auth.currentUser
        val providerInfo = currentUser?.providerData?.map {
            mapOf(
                "providerId" to it.providerId,
                "displayName" to it.displayName,
                "email" to it.email
            )
        } ?: emptyList()

        val errorJson = JSONObject().apply {
            put("error", exception.message ?: exception.javaClass.simpleName)
            put("operationType", operationType)
            put("path", path)
            if (exception is FirebaseFirestoreException) {
                put("code", exception.code.name)
            }
            put("authInfo", JSONObject().apply {
                put("userId", currentUser?.uid)
                put("email", currentUser?.email)
                put("emailVerified", currentUser?.isEmailVerified)
                put("isAnonymous", currentUser?.isAnonymous)
                put("providerInfo", providerInfo)
            })
        }
        Log.e("FirestoreError", errorJson.toString())
    }

    companion object {
        private const val COL_DELIVERIES = "gate_deliveries"
        private const val COL_UNITS = "gate_units"
        private const val COL_DISPATCHES = "gate_dispatches"
        private const val COL_DISPATCH_UNITS = "gate_dispatch_units"
        private const val COL_PHOTOS = "gate_photos"
        private const val COL_AUDIT = "gate_audit"
        private const val COL_REOPEN = "gate_dispatch_reopen_history"
        private const val COL_DRIVERS = "gate_drivers"
    }
}
