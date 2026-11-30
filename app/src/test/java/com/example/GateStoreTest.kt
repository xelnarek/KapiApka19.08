package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.gate.GateCsvExporter
import com.example.gate.GateDelivery
import com.example.gate.GateDeliveryKind
import com.example.gate.GatePdfExporter
import com.example.gate.GateResult
import com.example.gate.GateSlaStatus
import com.example.gate.GateStagingAgeSeverity
import com.example.gate.GateStore
import com.example.gate.GateUnit
import com.example.gate.GateUnitState
import com.example.gate.computeDeliveryTimeliness
import com.example.gate.computeStagingAge
import com.example.gate.resolveGatePhotoFile
import com.example.gate.saveDownloadedGatePhotoBytes
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GateStoreTest {
    private lateinit var context: Context
    private lateinit var store: GateStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("gate_operations.db")
        store = GateStore(context)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase("gate_operations.db")
    }

    @Test
    fun `verify full delivery receiving discrepancy close and duplicate E-Brama rejection`() {
        val plannedTime = System.currentTimeMillis() + 3_600_000L
        val createdRes = store.createDelivery(
            reference = "AWZ-2026-01",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Kontrahent Alfa",
            plannedUnits = 3,
            grossWeightKg = 450.5,
            alley = "AL-04",
            notes = "Kontener poniedziałkowy",
            plannedAt = plannedTime,
            operatorName = "Jan"
        )
        assertTrue(createdRes is GateResult.Success)
        val delivery = (createdRes as GateResult.Success).value
        assertEquals(plannedTime, delivery.plannedAt)

        // Cannot add unit before arrival is confirmed
        val earlyUnit = store.addUnit(delivery.id, "EB-1001", "PALETA", 120.0, 80.0, 140.0, "Jan")
        assertTrue(earlyUnit is GateResult.Error)

        val arrivalRes = store.confirmArrival(delivery.id, "R-02", "Jan")
        assertTrue(arrivalRes is GateResult.Success)
        assertEquals("R-02", (arrivalRes as GateResult.Success).value.ramp)

        val u1 = store.addUnit(delivery.id, "EB-1001", "PALETA", 120.0, 80.0, 140.0, "Jan")
        val u2 = store.addUnit(delivery.id, "EB-1002", "KARTON", null, null, null, "Jan")
        val u3 = store.addUnit(delivery.id, "EB-9999", "PALETA", null, null, null, "Jan")
        assertTrue(u1 is GateResult.Success)
        assertTrue(u2 is GateResult.Success)
        assertTrue(u3 is GateResult.Success)

        // Duplicate E-Brama code must be rejected
        val duplicate = store.addUnit(delivery.id, "EB-1001", "PALETA", null, null, null, "Jan")
        assertTrue(duplicate is GateResult.Error)

        // Remove mis-scanned staging unit before closing
        val removed = store.removeStagingUnit((u3 as GateResult.Success).value.id, "Jan")
        assertTrue(removed is GateResult.Success)

        // Close delivery even when actual (2) != planned (3)
        val closed = store.closeDelivery(delivery.id, "Jan")
        assertTrue(closed is GateResult.Success)
        val closedDelivery = (closed as GateResult.Success).value
        assertNotNull(closedDelivery.closedAt)
        assertEquals(2, closedDelivery.actualUnits)
        assertEquals(3, closedDelivery.plannedUnits)

        // Adding unit after delivery is closed must fail
        val afterClose = store.addUnit(delivery.id, "EB-1003", "PALETA", null, null, null, "Jan")
        assertTrue(afterClose is GateResult.Error)
    }

    @Test
    fun `verify dispatch loading partial blocking reopen and unit traceability`() {
        val d = (store.createDelivery("EXP-77", GateDeliveryKind.EXPORT, "Trans", 2, 120.0, "ST-2", "", null, "Anna") as GateResult.Success).value
        store.confirmArrival(d.id, "R-05", "Anna")
        val u1 = (store.addUnit(d.id, "EB-2001", "PALETA", 120.0, 80.0, 100.0, "Anna") as GateResult.Success).value
        store.addUnit(d.id, "EB-2002", "PALETA", 120.0, 80.0, 100.0, "Anna")

        val staging = store.listAvailableStagingUnits()
        assertEquals(2, staging.size)

        val dispRes = store.createDispatch("WYD-01", "WA-12345", "Kierowca", listOf("EB-2001", "EB-2002"), "Marek")
        assertTrue(dispRes is GateResult.Success)
        val dispatch = (dispRes as GateResult.Success).value

        // Staging list is now empty
        assertTrue(store.listAvailableStagingUnits().isEmpty())

        // Cannot assign same unit to another active dispatch
        val secondDisp = store.createDispatch("WYD-02", "WA-99999", "", listOf("EB-2001"), "Marek")
        assertTrue(secondDisp is GateResult.Error)

        // Unknown / foreign code rejected during loading scan
        assertTrue(store.scanForDispatch(dispatch.id, "EB-FOREIGN", "Marek") is GateResult.Error)

        // Scan first unit
        assertTrue(store.scanForDispatch(dispatch.id, "EB-2001", "Marek") is GateResult.Success)
        // Re-scanning already loaded unit rejected
        assertTrue(store.scanForDispatch(dispatch.id, "EB-2001", "Marek") is GateResult.Error)
        // Partial complete rejected
        assertTrue(store.completeDispatch(dispatch.id, "Marek") is GateResult.Error)

        val checklist = store.listDispatchUnits(dispatch.id)
        assertEquals(2, checklist.size)
        assertEquals(1, checklist.count { it.loadedAt != null })

        // Complete after scanning second unit
        assertTrue(store.scanForDispatch(dispatch.id, "EB-2002", "Marek") is GateResult.Success)
        assertTrue(store.completeDispatch(dispatch.id, "Marek") is GateResult.Success)

        // Traceability check
        val trace = store.getUnitTrace(u1.id)
        assertNotNull(trace)
        assertEquals("EXP-77", trace?.deliveryReference)
        assertEquals("ST-2", trace?.alley)
        assertEquals("R-05", trace?.ramp)
        assertEquals("WYD-01", trace?.dispatchReference)
        assertEquals(GateUnitState.LOADED, trace?.unit?.state)
        assertTrue((trace?.history?.size ?: 0) >= 2)

        // Search + filter check
        assertEquals(1, store.searchUnits("EB-2001", GateUnitState.LOADED).size)
        assertTrue(store.searchUnits("EB-2001", GateUnitState.IN_STAGING).isEmpty())

        // Manager reopen resets loaded state
        assertTrue(store.reopenDispatch(dispatch.id, "short", "Piotr") is GateResult.Error)
        val reopenRes = store.reopenDispatch(dispatch.id, "Korekta załadunku przy rampie", "Piotr")
        assertTrue(reopenRes is GateResult.Success)
        val reopened = (reopenRes as GateResult.Success).value
        assertNull(reopened.completedAt)
        assertEquals(0, reopened.loadedCount)
        assertEquals(1, store.listDispatchReopenHistory(dispatch.id).size)
    }

    @Test
    fun `verify photo registration deletion path safety and CSV and PDF export`() {
        val d = (store.createDelivery("IMP-CSV", GateDeliveryKind.IMPORT, "Dostawca X", 1, 50.0, "AL-1", "Uwagi", null, "Operator") as GateResult.Success).value
        store.confirmArrival(d.id, "R-1", "Operator")
        store.addUnit(d.id, "EB-3001", "KARTON", null, null, null, "Operator")

        // Create a real file inside private gate/photos
        val dir = File(context.filesDir, "gate/photos").apply { mkdirs() }
        val photoFile = File(dir, "test_photo.jpg").apply { writeText("jpeg-bytes") }
        val addedPhoto = (store.addDeliveryPhoto(d.id, "gate/photos/test_photo.jpg", "Paleta 1", "Operator") as GateResult.Success).value

        assertNotNull(resolveGatePhotoFile(context, addedPhoto.relativePath))
        assertNull(resolveGatePhotoFile(context, "../../outside.txt"))
        assertNull(saveDownloadedGatePhotoBytes(context, "../../outside.jpg", byteArrayOf(1, 2, 3)))
        val downloaded = saveDownloadedGatePhotoBytes(context, "gate/photos/remote_copy.jpg", byteArrayOf(1, 2, 3, 4))
        assertNotNull(downloaded)
        assertTrue(downloaded!!.exists())

        val photoMap = store.listPhotosByDeliveryMap()
        assertEquals(1, photoMap[d.id]?.size)

        val statsBeforeDelete = store.getStats()
        assertEquals(1, statsBeforeDelete.openDeliveries)
        assertEquals(1, statsBeforeDelete.stagingUnits)
        assertEquals(1, statsBeforeDelete.totalPhotos)

        val csvFile = GateCsvExporter.exportReportCsv(context, store)
        assertTrue(csvFile.exists())
        val csvText = csvFile.readText(Charsets.UTF_8)
        assertTrue(csvText.contains("IMP-CSV"))
        assertTrue(csvText.contains("EB-3001"))

        val pdfFile = GatePdfExporter.exportReportPdf(context, store, "Operator Test")
        assertTrue(pdfFile.exists())
        assertTrue(pdfFile.length() > 200L)
        assertTrue(pdfFile.readBytes().copyOfRange(0, 4).decodeToString() == "%PDF")

        val deletedPhoto = store.deleteDeliveryPhoto(addedPhoto.id, "Operator")
        assertTrue(deletedPhoto is GateResult.Success)
        assertTrue(store.listDeliveryPhotos(d.id).isEmpty())
        photoFile.delete()
        downloaded.delete()
        pdfFile.delete()
        csvFile.delete()
    }

    @Test
    fun `verify quarantine blocking detaches open dispatch rejects loaded and unblocks cleanly`() {
        val d = (store.createDelivery("IMP-BLK", GateDeliveryKind.IMPORT, "Dostawca Q", 3, 200.0, "AL-2", "", null, "Jan") as GateResult.Success).value
        store.confirmArrival(d.id, "R-03", "Jan")
        val uStaging = (store.addUnit(d.id, "EB-B1", "PALETA", null, null, null, "Jan") as GateResult.Success).value
        val uAssigned = (store.addUnit(d.id, "EB-B2", "PALETA", null, null, null, "Jan") as GateResult.Success).value
        val uLoaded = (store.addUnit(d.id, "EB-B3", "PALETA", null, null, null, "Jan") as GateResult.Success).value

        // Short reason must fail
        assertTrue(store.blockUnit(uStaging.id, "ok", "Jan") is GateResult.Error)

        // Block staging unit
        val blockedStaging = store.blockUnit(uStaging.id, "Zalany karton na palecie", "Jan")
        assertTrue(blockedStaging is GateResult.Success)
        assertEquals(GateUnitState.BLOCKED, (blockedStaging as GateResult.Success).value.state)
        assertEquals(1, store.getStats().blockedUnits)

        // Dispatch cannot include blocked unit
        assertTrue(store.createDispatch("WYD-BLK-ERR", "WA-11", "", listOf("EB-B1"), "Jan") is GateResult.Error)

        // Create dispatch with B2 and B3, load B3, leave B2 assigned
        val disp = (store.createDispatch("WYD-BLK", "WA-22", "Kier", listOf("EB-B2", "EB-B3"), "Jan") as GateResult.Success).value
        assertTrue(store.scanForDispatch(disp.id, "EB-B3", "Jan") is GateResult.Success)

        // Loaded unit cannot be blocked
        assertTrue(store.blockUnit(uLoaded.id, "Uszkodzenie po załadunku", "Jan") is GateResult.Error)

        // Blocking assigned (not yet loaded) unit detaches it from dispatch
        val blockedAssigned = store.blockUnit(uAssigned.id, "Pęknięta folia stretch", "Jan")
        assertTrue(blockedAssigned is GateResult.Success)
        assertNull((blockedAssigned as GateResult.Success).value.dispatchId)
        assertNull(store.getDispatchUnitRaw(disp.id, uAssigned.id))
        assertEquals(1, store.listDispatchUnits(disp.id).size)

        // Unblock returns unit to IN_STAGING
        val unblocked = store.unblockUnit(uStaging.id, "Przepakowano", "Kierownik")
        assertTrue(unblocked is GateResult.Success)
        assertEquals(GateUnitState.IN_STAGING, (unblocked as GateResult.Success).value.state)
        assertNull(unblocked.value.blockedReason)
        assertTrue(store.listAvailableStagingUnits().any { it.id == uStaging.id })
    }

    @Test
    fun `verify SLA timeliness and same-week staging age alerts`() {
        val base = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            set(2026, Calendar.MAY, 13, 10, 0, 0) // Wednesday
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val noSched = GateDelivery("d0", "R0", GateDeliveryKind.IMPORT, "S", 1, null, "A", "", base, plannedAt = null)
        assertEquals(GateSlaStatus.NO_SCHEDULE, computeDeliveryTimeliness(noSched, base).status)

        val onTime = GateDelivery("d1", "R1", GateDeliveryKind.IMPORT, "S", 1, null, "A", "", base, arrivedAt = base + 4 * 60_000L, plannedAt = base)
        assertEquals(GateSlaStatus.ON_TIME, computeDeliveryTimeliness(onTime, base + 5 * 60_000L).status)

        val delayed = GateDelivery("d2", "R2", GateDeliveryKind.IMPORT, "S", 1, null, "A", "", base, arrivedAt = base + 35 * 60_000L, plannedAt = base)
        assertEquals(GateSlaStatus.DELAYED, computeDeliveryTimeliness(delayed, base + 40 * 60_000L).status)

        val overdueWaiting = GateDelivery("d3", "R3", GateDeliveryKind.IMPORT, "S", 1, null, "A", "", base, arrivedAt = null, plannedAt = base)
        assertEquals(GateSlaStatus.OVERDUE_WAITING, computeDeliveryTimeliness(overdueWaiting, base + 20 * 60_000L).status)

        val mondayMorning = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            set(2026, Calendar.MAY, 11, 8, 0, 0) // Monday
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val uFresh = GateUnit("u1", "d1", "EB-1", "PALETA", null, null, null, GateUnitState.IN_STAGING, null, mondayMorning)
        // +1 day (Tuesday) -> NORMAL
        assertEquals(GateStagingAgeSeverity.NORMAL, computeStagingAge(uFresh, mondayMorning + 86_400_000L).severity)
        // +3 days (Thursday same week) -> WARNING
        assertEquals(GateStagingAgeSeverity.WARNING, computeStagingAge(uFresh, mondayMorning + 3 * 86_400_000L).severity)
        // +5 days (Saturday same week) -> OVERDUE
        assertEquals(GateStagingAgeSeverity.OVERDUE, computeStagingAge(uFresh, mondayMorning + 5 * 86_400_000L).severity)

        // Created Sunday night (prev week), checked Monday morning (<12h later) -> OVERDUE due to week rollover
        val sundayNight = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            set(2026, Calendar.MAY, 10, 22, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val uPrevWeek = GateUnit("u2", "d1", "EB-2", "PALETA", null, null, null, GateUnitState.IN_STAGING, null, sundayNight)
        val crossWeekAge = computeStagingAge(uPrevWeek, mondayMorning)
        assertFalse(crossWeekAge.sameCalendarWeek)
        assertEquals(GateStagingAgeSeverity.OVERDUE, crossWeekAge.severity)
    }

    @Test
    fun `verify transactional outbox coalescing and conflict-safe remote merge`() {
        val d = (store.createDelivery("IMP-SYNC", GateDeliveryKind.IMPORT, "Dostawca S", 2, 100.0, "AL-9", "", null, "Jan") as GateResult.Success).value
        store.confirmArrival(d.id, "R-08", "Jan")

        val pendingBefore = store.listPendingOutbox(50)
        // Delivery should be coalesced to 1 outbox row, plus audit events
        assertEquals(1, pendingBefore.count { it.entityType == GateStore.ENTITY_DELIVERY && it.entityId == d.id })

        // Remote delivery update must NOT overwrite local changes while delivery is still in outbox
        store.mergeRemoteDeliveries(listOf(d.copy(alley = "REMOTE-ALLEY", updatedAt = d.updatedAt + 60_000L)))
        assertEquals("AL-9", store.getDeliveryById(d.id)?.alley)

        // Drain outbox, then remote newer update should apply
        pendingBefore.forEach { store.markOutboxDone(it.id) }
        assertEquals(0, store.countPendingOutbox())

        store.mergeRemoteDeliveries(listOf(d.copy(alley = "REMOTE-ALLEY", updatedAt = d.updatedAt + 60_000L)))
        assertEquals("REMOTE-ALLEY", store.getDeliveryById(d.id)?.alley)
    }
}

