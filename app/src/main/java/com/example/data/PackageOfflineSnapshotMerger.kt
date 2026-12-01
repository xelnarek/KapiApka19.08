package com.example.data

/**
 * Reconciles a complete, server-confirmed Firestore snapshot with the durable PACZKI cache.
 *
 * The acknowledged list is the previous server baseline. Local rows that differ from that
 * baseline are pending operator edits/new records; baseline rows missing locally are pending
 * deletes. Those pending local operations win over the newly received remote snapshot.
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

        val pendingUpserts = localById.filter { (id, local) ->
            baselineById[id] != local
        }
        val pendingDeletes = baselineById.keys - localById.keys

        // The latest confirmed remote snapshot is the new baseline.
        val mergedById = LinkedHashMap(remoteById)
        pendingUpserts.forEach { (id, local) -> mergedById[id] = local }
        pendingDeletes.forEach { id -> mergedById.remove(id) }

        val merged = mergedById.values.toList()
        return PackageOfflineSnapshot(
            inbound = merged.filter { it.historyTime.isNullOrBlank() },
            history = merged.filter { !it.historyTime.isNullOrBlank() },
            acknowledged = remoteById.values.toList()
        )
    }
}
