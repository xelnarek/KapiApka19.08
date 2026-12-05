package com.example.data

import com.example.data.sync.PendingPackageOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageOfflineSnapshotMergerTest {

    @Test
    fun `confirmed remote snapshot hydrates both local lists and server baseline`() {
        val inbound = PackageModel(id = "IN-1", awb = "IN-1", status = "ZOSTAJE")
        val history = PackageModel(
            id = "OUT-1",
            awb = "OUT-1",
            status = "WYDANE",
            historyTime = "2026-12-01 10:00"
        )

        val result = PackageOfflineSnapshotMerger.merge(
            localInbound = emptyList(),
            localHistory = emptyList(),
            acknowledged = emptyList(),
            remote = listOf(inbound, history)
        )

        assertEquals(listOf(inbound), result.inbound)
        assertEquals(listOf(history), result.history)
        assertEquals(setOf("IN-1", "OUT-1"), result.acknowledged.map { it.id }.toSet())
        assertEquals(2, result.acknowledged.size)
    }

    @Test
    fun `pending local edits and deletes override remote while server changes hydrate cache`() {
        val previousEdited = PackageModel(id = "EDIT", awb = "EDIT", status = "ZOSTAJE")
        val localEdited = previousEdited.copy(status = "OCZEKIWANIE")
        val deleted = PackageModel(id = "DELETE", awb = "DELETE", status = "ZOSTAJE")
        val unchanged = PackageModel(id = "SERVER", awb = "SERVER", dest = "B01")
        val serverChanged = unchanged.copy(dest = "B02")
        val localNew = PackageModel(id = "LOCAL-NEW", awb = "LOCAL-NEW")
        val remoteNew = PackageModel(id = "REMOTE-NEW", awb = "REMOTE-NEW")
        val remoteEdited = previousEdited.copy(status = "WYDANE")

        val result = PackageOfflineSnapshotMerger.merge(
            localInbound = listOf(localEdited, unchanged, localNew),
            localHistory = emptyList(),
            acknowledged = listOf(previousEdited, deleted, unchanged),
            remote = listOf(remoteEdited, deleted, serverChanged, remoteNew)
        )

        val mergedById = (result.inbound + result.history).associateBy { it.id }
        assertEquals("OCZEKIWANIE", mergedById.getValue("EDIT").status)
        assertFalse("A locally deleted row must stay hidden until its delete is acknowledged", "DELETE" in mergedById)
        assertEquals("B02", mergedById.getValue("SERVER").dest)
        assertTrue("A new offline row must remain visible", "LOCAL-NEW" in mergedById)
        assertTrue("New rows from the confirmed remote snapshot must hydrate locally", "REMOTE-NEW" in mergedById)

        val baselineById = result.acknowledged.associateBy { it.id }
        assertEquals("WYDANE", baselineById.getValue("EDIT").status)
        assertTrue("The remote row awaiting a local delete remains in the baseline", "DELETE" in baselineById)
        assertEquals("B02", baselineById.getValue("SERVER").dest)
        assertTrue("The remote-only row is part of the baseline", "REMOTE-NEW" in baselineById)
        assertFalse("The unacknowledged local-only row is not in the baseline", "LOCAL-NEW" in baselineById)
    }

    @Test
    fun `history entry wins when the same ID appears in both local lists`() {
        val inboundCopy = PackageModel(id = "DUP", awb = "DUP", status = "ZOSTAJE")
        val historyCopy = PackageModel(
            id = "DUP",
            awb = "DUP",
            status = "WYDANE",
            historyTime = "2026-12-01 12:00"
        )

        val result = PackageOfflineSnapshotMerger.merge(
            localInbound = listOf(inboundCopy),
            localHistory = listOf(historyCopy),
            acknowledged = emptyList(),
            remote = emptyList()
        )

        assertTrue(result.inbound.isEmpty())
        assertEquals(listOf(historyCopy), result.history)
    }

    @Test
    fun `mergeWithPendingQueue suppresses stale remote rows during offline clear barrier while keeping post-clear upserts`() {
        val staleRemote1 = PackageModel(id = "OLD-1", awb = "OLD-1", status = "ZOSTAJE")
        val staleRemote2 = PackageModel(id = "OLD-2", awb = "OLD-2", status = "WYDANE", historyTime = "10:00")
        val postClearUpsert = PackageModel(id = "NEW-1", awb = "NEW-1", status = "OCZEKIWANIE", dest = "PATON")

        val result = PackageOfflineSnapshotMerger.mergeWithPendingQueue(
            localInbound = listOf(postClearUpsert),
            localHistory = emptyList(),
            acknowledged = listOf(staleRemote1, staleRemote2),
            remote = listOf(staleRemote1, staleRemote2),
            pendingOverlay = PendingPackageOverlay(
                upsertsById = mapOf("NEW-1" to postClearUpsert),
                deleteIds = emptySet(),
                clearCutoffTimestamp = 1_700_000_000_000L
            )
        )

        assertEquals(listOf(postClearUpsert), result.inbound)
        assertTrue(result.history.isEmpty())
        assertEquals(setOf("OLD-1", "OLD-2"), result.acknowledged.map { it.id }.toSet())
    }

    @Test
    fun `mergeWithPendingQueue gives Room overlay priority over concurrent remote state`() {
        val remoteA = PackageModel(id = "AWB-A", awb = "AWB-A", status = "OCZEKIWANIE", dest = "BRAK")
        val remoteB = PackageModel(id = "AWB-B", awb = "AWB-B", status = "ZOSTAJE", dest = "B10")
        val remoteOther = PackageModel(id = "AWB-OTHER", awb = "AWB-OTHER", status = "ZOSTAJE", dest = "B25")
        val queuedEditA = remoteA.copy(status = "WYDANE", dest = "PATON", historyTime = "14:20")

        val result = PackageOfflineSnapshotMerger.mergeWithPendingQueue(
            localInbound = listOf(remoteA, remoteB),
            localHistory = emptyList(),
            acknowledged = listOf(remoteA, remoteB),
            remote = listOf(remoteA, remoteB, remoteOther),
            pendingOverlay = PendingPackageOverlay(
                upsertsById = mapOf("AWB-A" to queuedEditA),
                deleteIds = setOf("AWB-B"),
                clearCutoffTimestamp = null
            )
        )

        assertEquals(listOf(remoteOther), result.inbound)
        assertEquals(listOf(queuedEditA), result.history)
    }
}
