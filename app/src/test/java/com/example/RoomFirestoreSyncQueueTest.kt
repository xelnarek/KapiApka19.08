package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AtypicalPendingOperation
import com.example.data.AtypicalRecord
import com.example.data.AtypicalRepository
import com.example.data.PackageModel
import com.example.data.WarehouseLogEntry
import com.example.data.sync.FirestoreWriteOpEntity
import com.example.data.sync.RoomFirestoreSyncQueueRepository
import com.example.data.sync.SyncQueueDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomFirestoreSyncQueueTest {

    private lateinit var db: SyncQueueDatabase
    private lateinit var queueRepo: RoomFirestoreSyncQueueRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SyncQueueDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        queueRepo = RoomFirestoreSyncQueueRepository(db.firestoreWriteQueueDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `package upserts coalesce per document ID and preserve revision guard against stale acks`() = runBlocking {
        val initialPkg = PackageModel(id = "1234567890", awb = "1234567890", status = "OCZEKIWANIE", dest = "BRAK")
        queueRepo.enqueuePackageUpsert(initialPkg, deviceId = "dev1")

        val firstSnapshot = queueRepo.getReadyPackageOperations()
        assertEquals(1, firstSnapshot.size)
        val firstRevision = firstSnapshot.first().revisionId
        val firstKey = firstSnapshot.first().opKey

        // Simulate concurrent local edit while the first batch is in flight
        val updatedPkg = initialPkg.copy(status = "ZOSTAJE", dest = "PATON", scanned = 1)
        queueRepo.enqueuePackageUpsert(updatedPkg, deviceId = "dev1")

        // Coalesced: still 1 row in queue, with updated payload and new revisionId
        val secondSnapshot = queueRepo.getReadyPackageOperations()
        assertEquals(1, secondSnapshot.size)
        assertTrue(firstRevision != secondSnapshot.first().revisionId)

        // Confirming the old (in-flight) revision must NOT remove the newer pending edit
        queueRepo.markConfirmed(listOf(firstKey to firstRevision))
        val remaining = queueRepo.getReadyPackageOperations()
        assertEquals(1, remaining.size)
        val decoded = queueRepo.decodePackagePayload(remaining.first().payloadJson)
        assertEquals("PATON", decoded?.dest)
        assertEquals("ZOSTAJE", decoded?.status)

        // Confirming the current revision deletes the queue entry
        queueRepo.markConfirmed(listOf(remaining.first().opKey to remaining.first().revisionId))
        assertEquals(0, queueRepo.packagesPendingCount.first())
    }

    @Test
    fun `enqueueClearPackages clears stale package mutations atomically while keeping other collections`() = runBlocking {
        val pkg1 = PackageModel(id = "1111111111", awb = "1111111111", status = "ZOSTAJE")
        val log1 = WarehouseLogEntry(id = "log-1", timestamp = "10:00", type = "SCAN", message = "ok", user = "Admin")
        val atypical1 = AtypicalRecord(
            id = "KK-NST-20261202-AAA",
            documentGroupId = "grp1",
            documentNumber = "T1-999",
            documentType = "T1",
            carrierSide = "DHL",
            status = "W MAGAZYNIE"
        )

        queueRepo.enqueuePackageUpsert(pkg1, deviceId = "dev1")
        queueRepo.enqueueAuditLog(log1, deviceId = "dev1")
        queueRepo.enqueueAtypicalUpserts(listOf(atypical1), deviceId = "dev1")

        // Enqueue full collection clear barrier + a subsequent post-clear scan
        queueRepo.enqueueClearPackages(deviceId = "dev1")
        val postClearPkg = PackageModel(id = "2222222222", awb = "2222222222", status = "OCZEKIWANIE")
        queueRepo.enqueuePackageUpsert(postClearPkg, deviceId = "dev1")

        val pkgOps = queueRepo.getAllPackageOperations()
        assertEquals(2, pkgOps.size)
        assertEquals(FirestoreWriteOpEntity.OP_CLEAR_COLLECTION, pkgOps[0].operationType)
        assertEquals("2222222222", pkgOps[1].documentId)

        val overlay = queueRepo.getPendingPackageOverlay()
        assertNotNull(overlay.clearCutoffTimestamp)
        assertEquals(setOf("2222222222"), overlay.upsertsById.keys)

        // Audit logs and atypical operations must remain untouched
        assertEquals(1, queueRepo.auditPendingCount.first())
        assertEquals(1, queueRepo.atypicalPendingCount.first())
    }

    @Test
    fun `failed operations apply backoff and immediately become ready after resetBackoffForReconnect`() = runBlocking {
        val pkg = PackageModel(id = "794801750851", awb = "794801750851", status = "ZOSTAJE")
        queueRepo.enqueuePackageUpsert(pkg, deviceId = "dev1")

        val now = System.currentTimeMillis()
        val initialOps = queueRepo.getReadyPackageOperations(now = now)
        assertEquals(1, initialOps.size)

        queueRepo.markBatchFailed(initialOps, "UNAVAILABLE")
        assertEquals(1, queueRepo.failedCount.first())
        // Right after failure, backoff hides the op until nextRetryAt passes
        assertTrue(queueRepo.getReadyPackageOperations(now = System.currentTimeMillis()).isEmpty())

        // Reconnect immediately resets nextRetryAt so the op drains right away
        queueRepo.resetBackoffForReconnect()
        assertEquals(1, queueRepo.getReadyPackageOperations(now = System.currentTimeMillis()).size)
    }

    @Test
    fun `migrateLegacyAtypicalPendingIfEmpty imports legacy operations once without overwriting Room`() = runBlocking {
        val legacyRecord = AtypicalRecord(
            id = "KK-NST-20261202-MIG1",
            documentGroupId = "g1",
            documentNumber = "MRN-100",
            documentType = "MRN",
            carrierSide = "FEDEX",
            status = "W MAGAZYNIE"
        )
        val legacyOps = listOf(
            AtypicalPendingOperation(
                operationId = "legacy-op-1",
                kind = AtypicalRepository.OP_UPSERT,
                recordId = legacyRecord.id,
                record = legacyRecord
            ),
            AtypicalPendingOperation(
                operationId = "legacy-op-2",
                kind = AtypicalRepository.OP_DELETE,
                recordId = "KK-NST-20261202-DEL1",
                record = null
            )
        )

        queueRepo.migrateLegacyAtypicalPendingIfEmpty(legacyOps, deviceId = "dev1")
        val migrated = queueRepo.getAllAtypicalOperations()
        assertEquals(2, migrated.size)

        // Calling migration again when Room already has records must be a no-op
        queueRepo.migrateLegacyAtypicalPendingIfEmpty(
            listOf(
                AtypicalPendingOperation(
                    operationId = "legacy-op-3",
                    kind = AtypicalRepository.OP_DELETE,
                    recordId = "SHOULD-NOT-ADD",
                    record = null
                )
            )
        )
        assertEquals(2, queueRepo.getAllAtypicalOperations().size)
        assertNull(queueRepo.getAllAtypicalOperations().find { it.second.recordId == "SHOULD-NOT-ADD" })
    }
}
