package com.example.gate

import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * GATE is an independent operational domain. IMPORT and EXPORT are company
 * delivery labels, not directions; both follow the same workflow.
 */
enum class GateDeliveryKind { IMPORT, EXPORT }

enum class GateUnitState { IN_STAGING, ASSIGNED_TO_LOAD, LOADED, BLOCKED }

enum class GateSyncStatus { PENDING, SYNCING, SYNCED, ERROR }

enum class GateSlaStatus { ON_TIME, DELAYED, OVERDUE_WAITING, NO_SCHEDULE }

enum class GateStagingAgeSeverity { NORMAL, WARNING, OVERDUE }

enum class GateDriverStatus { CHECKED_IN, AT_RAMP, CHECKED_OUT, BLOCKED }

enum class GateTab(val title: String) {
    DELIVERIES("DOSTAWY"),
    DISPATCHES("WYDANIA"),
    REGISTRY("REJESTR"),
    DRIVERS("KIEROWCY"),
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
    LOADED("Załadowane"),
    BLOCKED("Zablokowane")
}

enum class GateDriverFilter(val label: String) {
    ALL("Wszyscy"),
    ACTIVE("Na terenie"),
    AT_RAMP("Na rampie"),
    COMPLETED("Wyjechali")
}

enum class GateAuditFilter(val label: String) {
    ALL("Wszystkie"),
    DELIVERY("Dostawy"),
    UNIT("Jednostki"),
    DISPATCH("Wydania"),
    PHOTO("Zdjęcia"),
    DRIVER("Kierowcy")
}

data class GateDriver(
    val id: String,
    val name: String,
    val company: String,
    val licensePlate: String,
    val phone: String,
    val badgeNumber: String,
    val deliveryId: String?,
    val dispatchId: String?,
    val checkInTime: Long,
    val checkOutTime: Long? = null,
    val status: GateDriverStatus = GateDriverStatus.CHECKED_IN,
    val notes: String = "",
    val updatedAt: Long = checkInTime
)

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
    val plannedAt: Long? = null,
    val slotStartTime: Long? = null,
    val slotEndTime: Long? = null,
    val updatedAt: Long = createdAt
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
    val createdAt: Long,
    val blockedReason: String? = null,
    val blockedAt: Long? = null,
    val updatedAt: Long = createdAt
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
    val history: List<GateAuditEvent>,
    val photos: List<GatePhoto> = emptyList(),
    val plannedAt: Long? = null
)

data class GateDispatch(
    val id: String,
    val reference: String,
    val vehicle: String,
    val driver: String,
    val createdAt: Long,
    val completedAt: Long? = null,
    val unitCount: Int = 0,
    val loadedCount: Int = 0,
    val slotStartTime: Long? = null,
    val slotEndTime: Long? = null,
    val ramp: String? = null,
    val updatedAt: Long = createdAt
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
    val totalPhotos: Int = 0,
    val blockedUnits: Int = 0,
    val agingAlertUnits: Int = 0,
    val delayedDeliveries: Int = 0,
    val pendingSyncCount: Int = 0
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
    val createdAt: Long,
    val storagePath: String? = null,
    val remoteUrl: String? = null,
    val syncStatus: GateSyncStatus = GateSyncStatus.PENDING,
    val updatedAt: Long = createdAt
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

data class GateStagingAgeInfo(
    val daysInStaging: Int,
    val sameCalendarWeek: Boolean,
    val severity: GateStagingAgeSeverity,
    val label: String
)

data class GateDeliveryTimeliness(
    val status: GateSlaStatus,
    val delayMinutes: Long,
    val label: String
)

data class GateOutboxItem(
    val id: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val createdAt: Long,
    val retryCount: Int = 0,
    val lastError: String? = null
)

data class GateCloudSyncSummary(
    val isSignedIn: Boolean = false,
    val signedInEmail: String? = null,
    val pendingOperations: Int = 0,
    val pendingPhotos: Int = 0,
    val isSyncing: Boolean = false,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null
)

private const val SLA_GRACE_MINUTES = 5L
private const val MILLIS_PER_MINUTE = 60_000L
private const val MILLIS_PER_DAY = 86_400_000L

fun computeDeliveryTimeliness(
    delivery: GateDelivery,
    nowMillis: Long = System.currentTimeMillis()
): GateDeliveryTimeliness {
    val planned = delivery.plannedAt ?: return GateDeliveryTimeliness(
        status = GateSlaStatus.NO_SCHEDULE,
        delayMinutes = 0L,
        label = "Brak terminu SLA"
    )
    val arrived = delivery.arrivedAt
    if (arrived != null) {
        val diffMin = (arrived - planned) / MILLIS_PER_MINUTE
        return if (diffMin > SLA_GRACE_MINUTES) {
            GateDeliveryTimeliness(
                status = GateSlaStatus.DELAYED,
                delayMinutes = diffMin,
                label = "OPÓŹNIONA (+${formatDelayDuration(diffMin)})"
            )
        } else {
            GateDeliveryTimeliness(
                status = GateSlaStatus.ON_TIME,
                delayMinutes = diffMin,
                label = "NA CZAS"
            )
        }
    }
    val waitDiffMin = (nowMillis - planned) / MILLIS_PER_MINUTE
    return if (delivery.closedAt == null && waitDiffMin > SLA_GRACE_MINUTES) {
        GateDeliveryTimeliness(
            status = GateSlaStatus.OVERDUE_WAITING,
            delayMinutes = waitDiffMin,
            label = "PO TERMINIE (+${formatDelayDuration(waitDiffMin)})"
        )
    } else {
        GateDeliveryTimeliness(
            status = GateSlaStatus.ON_TIME,
            delayMinutes = waitDiffMin,
            label = "PLANOWO"
        )
    }
}

fun computeStagingAge(
    unit: GateUnit,
    nowMillis: Long = System.currentTimeMillis()
): GateStagingAgeInfo {
    if (unit.state != GateUnitState.IN_STAGING) {
        return GateStagingAgeInfo(
            daysInStaging = 0,
            sameCalendarWeek = true,
            severity = GateStagingAgeSeverity.NORMAL,
            label = ""
        )
    }
    val elapsedMs = (nowMillis - unit.createdAt).coerceAtLeast(0L)
    val days = (elapsedMs / MILLIS_PER_DAY).toInt()
    val calCreated = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
        timeInMillis = unit.createdAt
    }
    val calNow = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
        timeInMillis = nowMillis
    }
    val sameWeek = calCreated.get(Calendar.WEEK_OF_YEAR) == calNow.get(Calendar.WEEK_OF_YEAR) &&
        calCreated.get(Calendar.YEAR) == calNow.get(Calendar.YEAR)

    return when {
        !sameWeek || days >= 5 -> GateStagingAgeInfo(
            daysInStaging = days,
            sameCalendarWeek = sameWeek,
            severity = GateStagingAgeSeverity.OVERDUE,
            label = if (!sameWeek) "ALERT: z poprz. tyg. (${days}d)" else "ALERT: ${days}d w strefie"
        )
        days >= 3 -> GateStagingAgeInfo(
            daysInStaging = days,
            sameCalendarWeek = sameWeek,
            severity = GateStagingAgeSeverity.WARNING,
            label = "UWAGA: ${days}d w strefie"
        )
        else -> GateStagingAgeInfo(
            daysInStaging = days,
            sameCalendarWeek = sameWeek,
            severity = GateStagingAgeSeverity.NORMAL,
            label = "${days}d • ten tydzień"
        )
    }
}

private fun formatDelayDuration(minutes: Long): String {
    val absMin = abs(minutes)
    val hours = absMin / 60
    val remMin = absMin % 60
    return when {
        hours >= 24 -> "${hours / 24}d ${hours % 24}h"
        hours > 0 -> "${hours}h ${remMin}m"
        else -> "${remMin} min"
    }
}
