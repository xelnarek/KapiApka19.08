package com.example.data

import com.example.data.sync.PendingPackageOverlay

/**
 * Reconciles a complete, server-confirmed Firestore snapshot with the durable PACZKI cache
 * and the transactional Room write-ahead queue.
 *
 * The acknowledged list is the previous server baseline. Local rows that differ from that
 * baseline or have active operations in [pendingOverlay] are pending operator edits/deletes/clears;
 * those pending local operations win over the newly received remote snapshot until flushed
 * and acknowledged by Firestore, while untouched remote changes from other devices hydrate immediately.
 */
data class PackageOfflineSnapshot(
    val inbound: List<PackageModel>,
    val history: List<PackageModel>,
    val acknowledged: List<PackageModel>
)

object PackageOfflineSnapshotMerger {

    fun merge(
        localInbound: List<PackageModel>,
        localHistory: List<PackageModel>,
        acknowledged: List<PackageModel>,
        remote: List<PackageModel>
    ): PackageOfflineSnapshot = mergeWithPendingQueue(
        localInbound = localInbound,
        localHistory = localHistory,
        acknowledged = acknowledged,
        remote = remote,
        pendingOverlay = PendingPackageOverlay()
    )

    fun mergeWithPendingQueue(
        localInbound: List<PackageModel>,
        localHistory: List<PackageModel>,
        acknowledged: List<PackageModel>,
        remote: List<PackageModel>,
        pendingOverlay: PendingPackageOverlay
    ): PackageOfflineSnapshot {
        // History wins if a corrupt/older cache contains the same ID in both lists.
        val localById = LinkedHashMap<String, PackageModel>()
        (localInbound + localHistory).forEach { pkg ->
            if (pkg.id.isNotBlank()) localById[pkg.id] = pkg
        }

        val baselineById = acknowledged
            .filter { it.id.isNotBlank() }
            .associateBy { it.id }
        val remoteById = LinkedHashMap<String, PackageModel>()
        remote.forEach { pkg ->
            if (pkg.id.isNotBlank()) remoteById[pkg.id] = pkg
        }

        val mergedById = if (pendingOverlay.clearCutoffTimestamp != null) {
            // A full collection clear barrier is still buffered in Room; suppress pre-clear
            // remote rows locally so cleared packages never flicker back before flush completes.
            LinkedHashMap()
        } else {
            val base = LinkedHashMap(remoteById)
            val pendingBaselineUpserts = localById.filter { (id, local) ->
                baselineById[id] != local
            }
            val pendingBaselineDeletes = baselineById.keys - localById.keys

            pendingBaselineUpserts.forEach { (id, local) -> base[id] = local }
            pendingBaselineDeletes.forEach { id -> base.remove(id) }
            base
        }

        // Authoritative Room queue overlay always wins until confirmed by Firestore.
        pendingOverlay.upsertsById.forEach { (id, pendingPkg) ->
            mergedById[id] = pendingPkg
        }
        pendingOverlay.deleteIds.forEach { id ->
            mergedById.remove(id)
        }

        val merged = mergedById.values.toList()
        return PackageOfflineSnapshot(
            inbound = merged.filter { it.historyTime.isNullOrBlank() },
            history = merged.filter { !it.historyTime.isNullOrBlank() },
            acknowledged = remoteById.values.toList()
        )
    }
}
