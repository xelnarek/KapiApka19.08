package com.example.gate

/**
 * GATE is an independent operational domain. IMPORT and EXPORT are company
 * delivery labels, not directions; both follow the same workflow.
 */
enum class GateDeliveryKind { IMPORT, EXPORT }

enum class GateUnitState { IN_STAGING, ASSIGNED_TO_LOAD, LOADED, BLOCKED }

enum class GateTab(val title: String) {
    DELIVERIES("DOSTAWY"),
    DISPATCHES("WYDANIA"),
    REGISTRY("REJESTR"),
    TEAM_AND_LOG("LOG / ROLE")
}

enum class GateDeliveryFilter(val label: String) {
    ALL("Wszystkie"),
    PENDING_ARRIVAL("Oczekujące"),
    AT_RAMP("Na rampie"),
    CLOSED("Zamknięte")
}

enum class GateUnitFilter(val label: String) {
    ALL("Wszystkie"),
    IN_STAGING("W strefie"),
    ASSIGNED_TO_LOAD("Do wydania"),
    LOADED("Załadowane")
}

enum class GateAuditFilter(val label: String) {
    ALL("Wszystkie"),
    DELIVERY("Dostawy"),
    UNIT("Jednostki"),
    DISPATCH("Wydania"),
    PHOTO("Zdjęcia")
}

data class GateDelivery(
    val id: String,
    val reference: String,
    val kind: GateDeliveryKind,
    val supplier: String,
    val plannedUnits: Int,
    val grossWeightKg: Double?,
    val alley: String,
    val notes: String,
    val createdAt: Long,
    val closedAt: Long? = null,
    val actualUnits: Int = 0,
    val ramp: String? = null,
    val arrivedAt: Long? = null,
    val plannedAt: Long? = null
)

data class GateUnit(
    val id: String,
    val deliveryId: String,
    val externalCode: String,
    val unitType: String,
    val lengthCm: Double?,
    val widthCm: Double?,
    val heightCm: Double?,
    val state: GateUnitState,
    val dispatchId: String?,
    val createdAt: Long
)

data class GateUnitTrace(
    val unit: GateUnit,
    val deliveryReference: String,
    val deliveryKind: GateDeliveryKind,
    val supplier: String,
    val alley: String,
    val ramp: String?,
    val arrivedAt: Long?,
    val dispatchReference: String?,
    val vehicle: String?,
    val loadedAt: Long?,
    val history: List<GateAuditEvent>
)

data class GateDispatch(
    val id: String,
    val reference: String,
    val vehicle: String,
    val driver: String,
    val createdAt: Long,
    val completedAt: Long? = null,
    val unitCount: Int = 0,
    val loadedCount: Int = 0
)

data class GateDispatchUnitItem(
    val unit: GateUnit,
    val loadedAt: Long?
)

data class GateStats(
    val openDeliveries: Int = 0,
    val closedDeliveries: Int = 0,
    val stagingUnits: Int = 0,
    val openDispatches: Int = 0,
    val totalPhotos: Int = 0
)

sealed class GateResult<out T> {
    data class Success<T>(val value: T) : GateResult<T>()
    data class Error(val message: String) : GateResult<Nothing>()
}

data class GatePhoto(
    val id: String,
    val deliveryId: String,
    val relativePath: String,
    val displayName: String,
    val createdAt: Long
)

data class GateAuditEvent(
    val id: String,
    val deliveryId: String?,
    val unitCode: String?,
    val action: String,
    val details: String,
    val createdAt: Long
)

data class GateDispatchReopenEvent(
    val id: String,
    val dispatchId: String,
    val reason: String,
    val reopenedBy: String,
    val previousCompletedAt: Long,
    val reopenedAt: Long
)
