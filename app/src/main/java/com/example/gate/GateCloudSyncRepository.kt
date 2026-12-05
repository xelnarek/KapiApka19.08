package com.example.gate

import android.content.Context
import android.net.Uri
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.callbackFlow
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
private const val TOKEN_REFRESH_THROTTLE_MS = 5_000L

internal data class GateErrorClassification(
    val isPermissionDenied: Boolean,
    val requiresGoogleSignIn: Boolean,
    val userMessage: String
)

internal fun classifyGateFirestoreError(
    isPermissionDenied: Boolean,
    isAnonymous: Boolean,
    googleEmail: String?,
    source: String,
    rawMessage: String?,
    retryWaitSec: Long? = null
): GateErrorClassification {
    if (isPermissionDenied) {
        val retrySuffix = retryWaitSec?.let { " Ponawiam za ${it}s." } ?: ""
        return if (isAnonymous) {
            GateErrorClassification(
                isPermissionDenied = true,
                requiresGoogleSignIn = true,
                userMessage = "Brak uprawnień chmury ($source) dla sesji anonimowej — połącz konto Google lub kliknij PONÓW.$retrySuffix"
            )
        } else {
            val who = googleEmail?.takeIf { it.isNotBlank() } ?: "aktywnej sesji"
            GateErrorClassification(
                isPermissionDenied = true,
                requiresGoogleSignIn = false,
                userMessage = "Brak uprawnień Firestore ($source) dla $who — sprawdź konto lub kliknij PONÓW.$retrySuffix"
            )
        }
    }
    val detail = rawMessage?.takeIf { it.isNotBlank() }?.take(80) ?: "błąd sieci"
    val msg = if (retryWaitSec != null) {
        "Nasłuch $source przerwany; ponawiam za ${retryWaitSec}s ($detail)."
    } else {
        "Błąd synchronizacji chmury ($source): $detail"
    }
    return GateErrorClassification(
        isPermissionDenied = false,
        requiresGoogleSignIn = false,
        userMessage = msg
    )
}

class GateCloudSyncRepository(context: Context) {
    private val appContext = context.applicationContext
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore
        get() = com.example.data.FirestoreDatabaseProvider.getDatabase(appContext)
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()
    private val tokenRefreshMutex = Mutex()
    @Volatile
    private var lastTokenRefreshMs = 0L

    /** True only when a verified Google Sign-In session is active. */
    fun hasAuthenticatedSession(): Boolean =
        com.example.data.DeviceAuthManager.isVerifiedGoogleUser(auth.currentUser)

    fun isAnonymousSession(): Boolean =
        auth.currentUser?.isAnonymous == true

    fun currentGoogleEmail(): String? =
        auth.currentUser?.takeIf { com.example.data.DeviceAuthManager.isVerifiedGoogleUser(it) }
            ?.email?.takeIf { it.isNotBlank() }

    fun currentAuthDiagnosticLabel(): String {
        val user = auth.currentUser ?: return "Wymagane logowanie Google"
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)) {
            return if (user.isAnonymous) {
                "Sesja anonimowa zablokowana — zaloguj się kontem Google"
            } else {
                "Niezweryfikowana sesja — zaloguj się kontem Google"
            }
        }
        return "Konto Google: ${user.email ?: user.displayName ?: user.uid}"
    }

    private fun cloudIdentityLabel(user: com.google.firebase.auth.FirebaseUser?): String? {
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)) return null
        return user?.email ?: user?.displayName ?: user?.uid
    }

    fun currentSignedInEmail(): String? = cloudIdentityLabel(auth.currentUser)

    fun authStateFlow(): Flow<String?> = callbackFlow {
        trySend(cloudIdentityLabel(auth.currentUser))
        val listener = FirebaseAuth.AuthStateListener { fa ->
            trySend(cloudIdentityLabel(fa.currentUser))
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    /**
     * Forces a Firebase ID token refresh (throttled across concurrent listeners) and retries full sync.
     */
    suspend fun refreshSessionAndSync(store: GateStore): GateResult<String> {
        refreshAuthTokenThrottled(force = true)
        return syncNow(store)
    }

    private suspend fun refreshAuthTokenThrottled(force: Boolean = false): Boolean {
        val user = auth.currentUser ?: return false
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user)) return false
        return tokenRefreshMutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && now - lastTokenRefreshMs < TOKEN_REFRESH_THROTTLE_MS) {
                return@withLock false
            }
            try {
                user.getIdToken(true).await()
                lastTokenRefreshMs = System.currentTimeMillis()
                true
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("GateCloudSync", "Nie udało się odświeżyć tokenu Firebase: ${e.message}")
                false
            }
        }
    }

    /**
     * Pushes pending local outbox changes and photos to Firestore/Storage without full collection re-reads.
     * Ideal while [observeRealtimeUpdates] is active for instant cross-device propagation.
     */
    suspend fun flushOutboxAndPhotos(store: GateStore): GateResult<String> = withContext(Dispatchers.IO) {
        val user = auth.currentUser
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user) || user == null) {
            return@withContext GateResult.Error("Wymagane zalogowanie kontem Google — dane GATE zostały bezpiecznie zapisane lokalnie.")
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
            val firestoreEx = findFirestoreException(e)
            val classified = classifyGateFirestoreError(
                isPermissionDenied = firestoreEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED,
                isAnonymous = isAnonymousSession(),
                googleEmail = currentGoogleEmail(),
                source = "outbox",
                rawMessage = e.message
            )
            GateResult.Error(classified.userMessage)
        }
    }

    /**
     * Subscribes to all 8 GATE Firestore collections in real time via first-party Query.snapshots().
     * Never attaches listeners without Firebase Auth; anonymous warehouse sessions are valid.
     * Re-merges cached child collections whenever parent deliveries/dispatches update so FK
     * constraints never drop rows on out-of-order initial snapshots.
     */
    fun observeRealtimeUpdates(store: GateStore): Flow<GateRealtimeUpdate> {
        if (!hasAuthenticatedSession()) {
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

        var lastDeliveries: List<GateDelivery>? = null
        var lastDispatches: List<GateDispatch>? = null
        var lastUnits: List<GateUnit>? = null
        var lastDispatchUnits: List<Triple<String, String, Long?>>? = null
        var lastPhotos: List<GatePhoto>? = null
        var lastTransports: List<GateTransportVisit>? = null
        var lastAudit: List<GateAuditEvent>? = null
        var lastReopen: List<GateDispatchReopenEvent>? = null

        val deliveriesFlow = firestore.collection(COL_DELIVERIES).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteDeliveries = snap.documents.mapNotNull(::docToDelivery)
            val changed = lastDeliveries == null || remoteDeliveries != lastDeliveries
            val meaningfulChange = (lastDeliveries == null && remoteDeliveries.isNotEmpty()) ||
                (lastDeliveries != null && remoteDeliveries != lastDeliveries)
            if (changed) {
                mergeMutex.withLock {
                    store.mergeRemoteDeliveries(remoteDeliveries)
                    lastDeliveries = remoteDeliveries
                    if (cachedUnits.isNotEmpty()) store.mergeRemoteUnits(cachedUnits)
                    if (cachedDispatchUnits.isNotEmpty()) store.mergeRemoteDispatchUnits(cachedDispatchUnits)
                    if (cachedPhotos.isNotEmpty()) store.mergeRemotePhotos(cachedPhotos)
                }
            }
            val allSourcesHealthy = markServerHealth(COL_DELIVERIES, !snap.metadata.isFromCache)
            GateRealtimeUpdate(
                isConnected = allSourcesHealthy,
                source = COL_DELIVERIES,
                errorMessage = null,
                dataChanged = meaningfulChange
            )
        }

        val dispatchesFlow = firestore.collection(COL_DISPATCHES).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteDispatches = snap.documents.mapNotNull(::docToDispatch)
            val changed = lastDispatches == null || remoteDispatches != lastDispatches
            val meaningfulChange = (lastDispatches == null && remoteDispatches.isNotEmpty()) ||
                (lastDispatches != null && remoteDispatches != lastDispatches)
            if (changed) {
                mergeMutex.withLock {
                    store.mergeRemoteDispatches(remoteDispatches)
                    lastDispatches = remoteDispatches
                    if (cachedDispatchUnits.isNotEmpty()) store.mergeRemoteDispatchUnits(cachedDispatchUnits)
                }
            }
            val allSourcesHealthy = markServerHealth(COL_DISPATCHES, !snap.metadata.isFromCache)
            GateRealtimeUpdate(
                isConnected = allSourcesHealthy,
                source = COL_DISPATCHES,
                errorMessage = null,
                dataChanged = meaningfulChange
            )
        }

        val unitsFlow = firestore.collection(COL_UNITS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteUnits = snap.documents.mapNotNull(::docToUnit)
            val changed = lastUnits == null || remoteUnits != lastUnits
            val meaningfulChange = (lastUnits == null && remoteUnits.isNotEmpty()) ||
                (lastUnits != null && remoteUnits != lastUnits)
            if (changed) {
                mergeMutex.withLock {
                    cachedUnits = remoteUnits
                    store.mergeRemoteUnits(remoteUnits)
                    lastUnits = remoteUnits
                    if (cachedDispatchUnits.isNotEmpty()) store.mergeRemoteDispatchUnits(cachedDispatchUnits)
                }
            }
            val allSourcesHealthy = markServerHealth(COL_UNITS, !snap.metadata.isFromCache)
            GateRealtimeUpdate(
                isConnected = allSourcesHealthy,
                source = COL_UNITS,
                errorMessage = null,
                dataChanged = meaningfulChange
            )
        }

        val dispatchUnitsFlow = firestore.collection(COL_DISPATCH_UNITS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteDispatchUnits = snap.documents.mapNotNull { doc ->
                val dId = doc.getString("dispatchId") ?: return@mapNotNull null
                val uId = doc.getString("unitId") ?: return@mapNotNull null
                val loadedAt = doc.getLong("loadedAt")
                Triple(dId, uId, loadedAt)
            }
            val changed = lastDispatchUnits == null || remoteDispatchUnits != lastDispatchUnits
            val meaningfulChange = (lastDispatchUnits == null && remoteDispatchUnits.isNotEmpty()) ||
                (lastDispatchUnits != null && remoteDispatchUnits != lastDispatchUnits)
            if (changed) {
                mergeMutex.withLock {
                    cachedDispatchUnits = remoteDispatchUnits
                    store.mergeRemoteDispatchUnits(remoteDispatchUnits)
                    lastDispatchUnits = remoteDispatchUnits
                }
            }
            val allSourcesHealthy = markServerHealth(COL_DISPATCH_UNITS, !snap.metadata.isFromCache)
            GateRealtimeUpdate(
                isConnected = allSourcesHealthy,
                source = COL_DISPATCH_UNITS,
                errorMessage = null,
                dataChanged = meaningfulChange
            )
        }

        val photosFlow = firestore.collection(COL_PHOTOS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remotePhotos = snap.documents.mapNotNull(::docToPhoto)
            val changed = lastPhotos == null || remotePhotos != lastPhotos
            val meaningfulChange = (lastPhotos == null && remotePhotos.isNotEmpty()) ||
                (lastPhotos != null && remotePhotos != lastPhotos)
            if (changed) {
                mergeMutex.withLock {
                    cachedPhotos = remotePhotos
                    store.mergeRemotePhotos(remotePhotos)
                    lastPhotos = remotePhotos
                }
            }
            val allSourcesHealthy = markServerHealth(COL_PHOTOS, !snap.metadata.isFromCache)
            GateRealtimeUpdate(
                isConnected = allSourcesHealthy,
                source = COL_PHOTOS,
                errorMessage = null,
                dataChanged = meaningfulChange
            )
        }

        val transportsFlow = firestore.collection(COL_TRANSPORTS).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteTransports = snap.documents.mapNotNull(::docToTransport)
            val changed = lastTransports == null || remoteTransports != lastTransports
            val meaningfulChange = (lastTransports == null && remoteTransports.isNotEmpty()) ||
                (lastTransports != null && remoteTransports != lastTransports)
            if (changed) {
                mergeMutex.withLock {
                    store.mergeRemoteTransports(remoteTransports)
                    lastTransports = remoteTransports
                }
            }
            val allSourcesHealthy = markServerHealth(COL_TRANSPORTS, !snap.metadata.isFromCache)
            GateRealtimeUpdate(
                isConnected = allSourcesHealthy,
                source = COL_TRANSPORTS,
                errorMessage = null,
                dataChanged = meaningfulChange
            )
        }

        val auditFlow = firestore.collection(COL_AUDIT).limit(200).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteAudit = snap.documents.mapNotNull(::docToAudit)
            val changed = lastAudit == null || remoteAudit != lastAudit
            val meaningfulChange = (lastAudit == null && remoteAudit.isNotEmpty()) ||
                (lastAudit != null && remoteAudit != lastAudit)
            if (changed) {
                mergeMutex.withLock {
                    store.mergeRemoteAudit(remoteAudit)
                    lastAudit = remoteAudit
                }
            }
            val allSourcesHealthy = markServerHealth(COL_AUDIT, !snap.metadata.isFromCache)
            GateRealtimeUpdate(
                isConnected = allSourcesHealthy,
                source = COL_AUDIT,
                errorMessage = null,
                dataChanged = meaningfulChange
            )
        }

        val reopenFlow = firestore.collection(COL_REOPEN).limit(100).snapshots(MetadataChanges.INCLUDE).map { snap ->
            val remoteReopen = snap.documents.mapNotNull(::docToReopen)
            val changed = lastReopen == null || remoteReopen != lastReopen
            val meaningfulChange = (lastReopen == null && remoteReopen.isNotEmpty()) ||
                (lastReopen != null && remoteReopen != lastReopen)
            if (changed) {
                mergeMutex.withLock {
                    store.mergeRemoteReopenHistory(remoteReopen)
                    lastReopen = remoteReopen
                }
            }
            val allSourcesHealthy = markServerHealth(COL_REOPEN, !snap.metadata.isFromCache)
            GateRealtimeUpdate(
                isConnected = allSourcesHealthy,
                source = COL_REOPEN,
                errorMessage = null,
                dataChanged = meaningfulChange
            )
        }

        val outboxRecoveryFlow = flow<GateRealtimeUpdate> {
            // Recover queued GATE writes even when one snapshot listener is still reconnecting.
            while (currentCoroutineContext().isActive) {
                delay(20_000L)
                val user = auth.currentUser
                if (user != null && user.uid.isNotBlank()) {
                    try {
                        val (pushedOps, uploadedPhotos, _) = pushOutboxAndPhotosInternal(store, user.uid)
                        if (pushedOps > 0 || uploadedPhotos > 0) {
                            emit(
                                GateRealtimeUpdate(
                                    isConnected = true,
                                    source = "outbox_recovery",
                                    errorMessage = null,
                                    dataChanged = true
                                )
                            )
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        handleFirestoreError(error, "OUTBOX_RETRY", "gate_outbox")
                    }
                }
            }
        }

        return merge(
            deliveriesFlow.keepRealtimeListener(COL_DELIVERIES) { markServerHealth(COL_DELIVERIES, false) },
            dispatchesFlow.keepRealtimeListener(COL_DISPATCHES) { markServerHealth(COL_DISPATCHES, false) },
            unitsFlow.keepRealtimeListener(COL_UNITS) { markServerHealth(COL_UNITS, false) },
            dispatchUnitsFlow.keepRealtimeListener(COL_DISPATCH_UNITS) { markServerHealth(COL_DISPATCH_UNITS, false) },
            photosFlow.keepRealtimeListener(COL_PHOTOS) { markServerHealth(COL_PHOTOS, false) },
            transportsFlow.keepRealtimeListener(COL_TRANSPORTS) { markServerHealth(COL_TRANSPORTS, false) },
            auditFlow.keepRealtimeListener(COL_AUDIT) { markServerHealth(COL_AUDIT, false) },
            reopenFlow.keepRealtimeListener(COL_REOPEN) { markServerHealth(COL_REOPEN, false) },
            outboxRecoveryFlow
        ).flowOn(Dispatchers.IO)

    }

    /**
     * Reconnects a single GATE collection without cancelling sibling listeners.
     * Refreshes Firebase Auth ID tokens once on PERMISSION_DENIED before backing off.
     */
    private fun Flow<GateRealtimeUpdate>.keepRealtimeListener(
        source: String,
        markDisconnected: suspend () -> Boolean
    ): Flow<GateRealtimeUpdate> = flow {
        val networkRetryDelaysMs = longArrayOf(2000L, 5000L, 10000L, 30000L)
        val permissionRetryDelaysMs = longArrayOf(10000L, 30000L, 60000L, 120000L)
        var retryAttempt = 0
        var tokenRefreshTriedAfterDeny = false

        while (currentCoroutineContext().isActive) {
            try {
                this@keepRealtimeListener.collect { update ->
                    emit(update)
                    if (update.isConnected) {
                        retryAttempt = 0
                        tokenRefreshTriedAfterDeny = false
                    }
                }
                if (!currentCoroutineContext().isActive) break

                val allSourcesHealthy = markDisconnected()
                val waitMs = networkRetryDelaysMs[minOf(retryAttempt, networkRetryDelaysMs.lastIndex)]
                retryAttempt++
                emit(GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = "$source-reopen",
                    errorMessage = "Nasłuch $source zakończył się; ponawiam za ${waitMs / 1000}s.",
                    dataChanged = false
                ))
                delay(waitMs)
            } catch (throwable: Throwable) {
                val firestoreEx = findFirestoreException(throwable)
                if (throwable is CancellationException && firestoreEx == null) throw throwable
                val handled = firestoreEx ?: (throwable as? Exception ?: Exception(throwable.message, throwable))
                val isPermissionDenied = firestoreEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                if (isPermissionDenied && !tokenRefreshTriedAfterDeny) {
                    tokenRefreshTriedAfterDeny = true
                    if (refreshAuthTokenThrottled(force = true)) {
                        continue
                    }
                }

                val allSourcesHealthy = markDisconnected()
                val schedule = if (isPermissionDenied) permissionRetryDelaysMs else networkRetryDelaysMs
                val waitMs = schedule[minOf(retryAttempt, schedule.lastIndex)]
                retryAttempt++
                handleFirestoreError(handled, "REALTIME_LISTEN", source)
                val classified = classifyGateFirestoreError(
                    isPermissionDenied = isPermissionDenied,
                    isAnonymous = isAnonymousSession(),
                    googleEmail = currentGoogleEmail(),
                    source = source,
                    rawMessage = handled.localizedMessage,
                    retryWaitSec = waitMs / 1000L
                )
                emit(GateRealtimeUpdate(
                    isConnected = allSourcesHealthy,
                    source = "$source-reconnect",
                    errorMessage = classified.userMessage,
                    dataChanged = false,
                    isPermissionDenied = classified.isPermissionDenied,
                    requiresGoogleSignIn = classified.requiresGoogleSignIn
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
                // Stream the private JPEG file instead of allocating a second full-size byte array.
                ref.putFile(Uri.fromFile(localFile)).await()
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
        if (!com.example.data.DeviceAuthManager.isVerifiedGoogleUser(user) || user == null) {
            return@withContext GateResult.Error("Wymagane zalogowanie kontem Google — nie można zsynchronizować danych GATE.")
        }
        val uid = user.uid

        try {
            val (pushedOps, uploadedPhotos, photoWarnings) = pushOutboxAndPhotosInternal(store, uid)

            // 3. Fetch all 8 collections in parallel, then merge parents before children so FK constraints always pass
            coroutineScope {
                val deliveriesDeferred = async { firestore.collection(COL_DELIVERIES).get().await() }
                val dispatchesDeferred = async { firestore.collection(COL_DISPATCHES).get().await() }
                val unitsDeferred = async { firestore.collection(COL_UNITS).get().await() }
                val dispatchUnitsDeferred = async { firestore.collection(COL_DISPATCH_UNITS).get().await() }
                val photosDeferred = async { firestore.collection(COL_PHOTOS).get().await() }
                val auditDeferred = async { firestore.collection(COL_AUDIT).limit(200).get().await() }
                val reopenDeferred = async { firestore.collection(COL_REOPEN).limit(100).get().await() }
                val transportsDeferred = async { firestore.collection(COL_TRANSPORTS).get().await() }

                val remoteDeliveries = deliveriesDeferred.await().documents.mapNotNull(::docToDelivery)
                val remoteDispatches = dispatchesDeferred.await().documents.mapNotNull(::docToDispatch)
                val remoteUnits = unitsDeferred.await().documents.mapNotNull(::docToUnit)
                val remoteDispatchUnits = dispatchUnitsDeferred.await().documents.mapNotNull { doc ->
                    val dId = doc.getString("dispatchId") ?: return@mapNotNull null
                    val uId = doc.getString("unitId") ?: return@mapNotNull null
                    val loadedAt = doc.getLong("loadedAt")
                    Triple(dId, uId, loadedAt)
                }
                val remotePhotos = photosDeferred.await().documents.mapNotNull(::docToPhoto)
                val remoteAudit = auditDeferred.await().documents.mapNotNull(::docToAudit)
                val remoteReopen = reopenDeferred.await().documents.mapNotNull(::docToReopen)
                val remoteTransports = transportsDeferred.await().documents.mapNotNull(::docToTransport)

                store.mergeRemoteDeliveries(remoteDeliveries)
                store.mergeRemoteDispatches(remoteDispatches)
                store.mergeRemoteUnits(remoteUnits)
                store.mergeRemoteDispatchUnits(remoteDispatchUnits)
                store.mergeRemotePhotos(remotePhotos)
                store.mergeRemoteAudit(remoteAudit)
                store.mergeRemoteReopenHistory(remoteReopen)
                store.mergeRemoteTransports(remoteTransports)
            }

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
            val firestoreEx = findFirestoreException(e)
            val classified = classifyGateFirestoreError(
                isPermissionDenied = firestoreEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED,
                isAnonymous = isAnonymousSession(),
                googleEmail = currentGoogleEmail(),
                source = "gate_*",
                rawMessage = e.message
            )
            GateResult.Error(classified.userMessage)
        }
    }

    suspend fun ensurePhotoLocalFile(store: GateStore, photo: GatePhoto): File? = withContext(Dispatchers.IO) {
        resolveGatePhotoFile(appContext, photo.relativePath)?.let { return@withContext it }
        if (!hasAuthenticatedSession()) return@withContext null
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
                        put("alley", delivery.alley.ifBlank { "ML-10" })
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
                        "alley" to delivery.alley.ifBlank { "ML-10" },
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
                        unit.dispatchId?.takeIf { it.isNotBlank() }?.let { put("dispatchId", it) }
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
                        "dispatchId" to (unit.dispatchId?.takeIf { it.isNotBlank() } ?: FieldValue.delete()),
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
                        put("driver", dispatch.carrier)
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
                        "driver" to dispatch.carrier,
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

            GateStore.ENTITY_TRANSPORT, "driver" -> {
                val docRef = firestore.collection(COL_TRANSPORTS).document(item.entityId)
                if (item.operation == GateStore.OP_DELETE) {
                    val existing = docRef.get().await()
                    if (existing.exists()) docRef.delete().await()
                    return
                }
                val visit = store.getTransportById(item.entityId) ?: return
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val data = buildMap<String, Any> {
                        put("name", "${visit.licensePlate} • ${visit.carrier}".trim(' ', '•'))
                        put("company", visit.carrier)
                        put("licensePlate", visit.licensePlate)
                        put("phone", "")
                        put("badgeNumber", visit.referenceNumber)
                        visit.deliveryId?.let { put("deliveryId", it) }
                        visit.dispatchId?.let { put("dispatchId", it) }
                        put("checkInTime", visit.checkInTime)
                        visit.checkOutTime?.let { put("checkOutTime", it) }
                        put("status", visit.status.name)
                        put("notes", visit.notes)
                        put("createdAt", visit.checkInTime)
                        put("updatedAt", visit.updatedAt)
                        put("createdByUid", uid)
                        put("updatedByUid", uid)
                        put("serverCreatedAt", FieldValue.serverTimestamp())
                        put("serverUpdatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.set(data).await()
                } else {
                    val updates = mapOf<String, Any>(
                        "name" to "${visit.licensePlate} • ${visit.carrier}".trim(' ', '•'),
                        "company" to visit.carrier,
                        "licensePlate" to visit.licensePlate,
                        "phone" to "",
                        "badgeNumber" to visit.referenceNumber,
                        "deliveryId" to (visit.deliveryId ?: FieldValue.delete()),
                        "dispatchId" to (visit.dispatchId ?: FieldValue.delete()),
                        "checkInTime" to visit.checkInTime,
                        "checkOutTime" to (visit.checkOutTime ?: FieldValue.delete()),
                        "status" to visit.status.name,
                        "notes" to visit.notes,
                        "updatedAt" to visit.updatedAt,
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
            carrier = doc.getString("driver").orEmpty(),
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

    private fun docToTransport(doc: DocumentSnapshot): GateTransportVisit? {
        val rawName = doc.getString("name")
        val licensePlate = doc.getString("licensePlate") ?: return null
        val company = doc.getString("company").orEmpty()
        val carrier = company.ifBlank { rawName.orEmpty() }
        if (carrier.isBlank() && rawName == null) return null
        val checkInTime = doc.getLong("checkInTime")
            ?: doc.getTimestamp("serverCreatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
            ?: return null
        val statusStr = doc.getString("status") ?: GateTransportStatus.CHECKED_IN.name
        val status = runCatching { GateTransportStatus.valueOf(statusStr) }.getOrDefault(GateTransportStatus.CHECKED_IN)
        return GateTransportVisit(
            id = doc.id,
            licensePlate = licensePlate,
            carrier = carrier,
            referenceNumber = doc.getString("badgeNumber").orEmpty(),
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
        private const val COL_TRANSPORTS = "gate_drivers"
    }
}
