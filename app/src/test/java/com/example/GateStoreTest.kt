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
import com.example.gate.GateLayoutBreakpoints
import com.example.gate.GateUnit
import com.example.gate.GateUnitState
import com.example.gate.computeDeliveryTimeliness
import com.example.gate.computeStagingAge
import com.example.gate.resolveGatePhotoFile
import com.example.gate.saveDownloadedGatePhotoBytes
import com.example.gate.GateTransportStatus
import com.example.gate.GateTransportVisit
import com.example.gate.isGateTransportOnSite
import com.example.gate.normalizeGateLicensePlate
import com.example.gate.GATE_ALLEY_ZONES
import com.example.gate.GATE_SLOT_WINDOWS
import com.example.gate.GATE_STANDARD_ALLEYS
import com.example.gate.GateDispatchScanVerdict
import com.example.gate.computeAssignedShipmentsDatabase
import com.example.gate.computeDeliveryCumulativeWeight
import com.example.gate.computeForecastSlots
import com.example.gate.findGateAlleyZoneInfo
import com.example.gate.findNearestFreeSlot
import com.example.gate.slotBoundsForDay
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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
    fun `GATE responsive breakpoints keep primary navigation and operation grids usable`() {
        assertEquals(2, GateLayoutBreakpoints.navigationColumnCount(300f))
        assertEquals(3, GateLayoutBreakpoints.navigationColumnCount(411f))
        assertEquals(6, GateLayoutBreakpoints.navigationColumnCount(900f))
        assertEquals(3, GateLayoutBreakpoints.headerMetricColumnCount(411f))
        assertEquals(6, GateLayoutBreakpoints.headerMetricColumnCount(900f))

        assertEquals(2, GateLayoutBreakpoints.dashboardMetricColumnCount(411f))
        assertEquals(4, GateLayoutBreakpoints.dashboardMetricColumnCount(600f))

        assertEquals(2, GateLayoutBreakpoints.transportGridColumnCount(411f))
        assertEquals(4, GateLayoutBreakpoints.transportGridColumnCount(600f))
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

        val dispRes = store.createDispatch("WYD-01", "WA-12345", "DHL Freight", listOf("EB-2001", "EB-2002"), "Marek")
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

    @Test
    fun `verify transport visit registration carrier validation duplicate plate rejection ramp assignment blocking and checkout`() {
        // Blank carrier must be rejected
        val missingCarrier = store.checkInTransport(
            licensePlate = "DW 99999",
            carrier = "   ",
            referenceNumber = "AWZ-00",
            operatorName = "Jan"
        )
        assertTrue(missingCarrier is GateResult.Error)

        val checkInRes = store.checkInTransport(
            licensePlate = "DW 12345",
            carrier = "TransLogistyka",
            referenceNumber = "AWZ-42",
            deliveryId = null,
            dispatchId = null,
            notes = "Naczepa chłodnia",
            operatorName = "Jan"
        )
        assertTrue(checkInRes is GateResult.Success)
        val transport = (checkInRes as GateResult.Success).value
        assertEquals("DW 12345", transport.licensePlate)
        assertEquals("TransLogistyka", transport.carrier)
        assertEquals("AWZ-42", transport.referenceNumber)
        assertEquals(GateTransportStatus.CHECKED_IN, transport.status)
        assertEquals(1, store.getStats().activeTransports)

        // Duplicate active license plate must be rejected
        val dupPlateRes = store.checkInTransport(
            licensePlate = "DW 12345",
            carrier = "Inny Przewoźnik",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "",
            operatorName = "Jan"
        )
        assertTrue(dupPlateRes is GateResult.Error)

        // Formatting differences must not allow the same vehicle to enter twice.
        val dupFormattedPlateRes = store.checkInTransport(
            licensePlate = "DW-12345",
            carrier = "Inny Przewoźnik",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "",
            operatorName = "Jan"
        )
        assertTrue(dupFormattedPlateRes is GateResult.Error)
        assertEquals(normalizeGateLicensePlate("DW 12345"), normalizeGateLicensePlate("dw-12345"))
        assertTrue(isGateTransportOnSite(GateTransportStatus.CHECKED_IN))
        assertTrue(isGateTransportOnSite(GateTransportStatus.AT_RAMP))
        assertTrue(isGateTransportOnSite(GateTransportStatus.BLOCKED))
        assertFalse(isGateTransportOnSite(GateTransportStatus.CHECKED_OUT))

        // Assign transport to ramp
        val assignRes = store.assignTransportToRamp(transport.id, "R-02", null, "Jan")
        assertTrue(assignRes is GateResult.Success)
        val atRampTransport = (assignRes as GateResult.Success).value
        assertEquals(GateTransportStatus.AT_RAMP, atRampTransport.status)
        assertTrue(atRampTransport.notes.contains("R-02"))

        // Check out transport
        val checkOutRes = store.checkOutTransport(transport.id, "Jan")
        assertTrue(checkOutRes is GateResult.Success)
        val checkedOutTransport = (checkOutRes as GateResult.Success).value
        assertEquals(GateTransportStatus.CHECKED_OUT, checkedOutTransport.status)
        assertNotNull(checkedOutTransport.checkOutTime)
        assertEquals(0, store.getStats().activeTransports)

        // After checkout, the same license plate can enter again
        val reEnterRes = store.checkInTransport(
            licensePlate = "DW 12345",
            carrier = "TransLogistyka",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "Kolejny kurs",
            operatorName = "Jan"
        )
        assertTrue(reEnterRes is GateResult.Success)
        val secondVisitId = (reEnterRes as GateResult.Success).value.id

        // Block transport entry
        val blockRes = store.blockTransport(secondVisitId, "Brak uprawnień ADR", "Jan")
        assertTrue(blockRes is GateResult.Success)
        assertEquals(GateTransportStatus.BLOCKED, (blockRes as GateResult.Success).value.status)

        // A blocked vehicle is still physically on site, so both operational KPIs count it.
        assertEquals(1, store.getStats().activeTransports)
        assertEquals(1, store.getKpiMetrics().activeTransportsCount)

        // A blocked vehicle is still on site until an operator records its exit.
        val blockedReentry = store.checkInTransport(
            licensePlate = "DW12345",
            carrier = "TransLogistyka",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "Próba ponownego wjazdu",
            operatorName = "Jan"
        )
        assertTrue(blockedReentry is GateResult.Error)

        val blockedCheckout = store.checkOutTransport(secondVisitId, "Jan")
        assertTrue(blockedCheckout is GateResult.Success)
        assertEquals(GateTransportStatus.CHECKED_OUT, (blockedCheckout as GateResult.Success).value.status)
        assertEquals(0, store.getStats().activeTransports)
        assertEquals(0, store.getKpiMetrics().activeTransportsCount)

        // Once checkout is recorded, the same vehicle may enter again despite another plate format.
        val reenterAfterBlockedCheckout = store.checkInTransport(
            licensePlate = "DW12345",
            carrier = "TransLogistyka",
            referenceNumber = "",
            deliveryId = null,
            dispatchId = null,
            notes = "Nowa wizyta po wyjeździe",
            operatorName = "Jan"
        )
        assertTrue(reenterAfterBlockedCheckout is GateResult.Success)
        assertEquals(1, store.getStats().activeTransports)
        assertEquals(1, store.getKpiMetrics().activeTransportsCount)
    }

    @Test
    fun `verify ramp time slot reservations and conflict rejection on overlapping windows`() {
        val (slotStart, slotEnd) = slotBoundsForDay(0, GATE_SLOT_WINDOWS[1])

        val del1 = store.createDelivery(
            reference = "AWZ-SLOT-01",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Dostawca A",
            plannedUnits = 10,
            grossWeightKg = 200.0,
            alley = "AL-01",
            notes = "",
            plannedAt = slotStart,
            operatorName = "Jan",
            ramp = "R-01",
            slotStartTime = slotStart,
            slotEndTime = slotEnd
        )
        assertTrue(del1 is GateResult.Success)
        val createdDel = (del1 as GateResult.Success).value
        assertEquals("R-01", createdDel.ramp)
        assertEquals(slotStart, createdDel.slotStartTime)
        assertEquals(slotEnd, createdDel.slotEndTime)

        // Overlapping reservation on the same ramp R-01 must be rejected
        val delConflict = store.createDelivery(
            reference = "AWZ-SLOT-02",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Dostawca B",
            plannedUnits = 5,
            grossWeightKg = 100.0,
            alley = "AL-01",
            notes = "",
            plannedAt = slotStart,
            operatorName = "Jan",
            ramp = "R-01",
            slotStartTime = slotStart,
            slotEndTime = slotEnd
        )
        assertTrue(delConflict is GateResult.Error)

        // Same slot on a different ramp R-03 succeeds
        val delDifferentRamp = store.createDelivery(
            reference = "AWZ-SLOT-03",
            kind = GateDeliveryKind.IMPORT,
            supplier = "Dostawca C",
            plannedUnits = 8,
            grossWeightKg = 150.0,
            alley = "AL-02",
            notes = "",
            plannedAt = slotStart,
            operatorName = "Jan",
            ramp = "R-03",
            slotStartTime = slotStart,
            slotEndTime = slotEnd
        )
        assertTrue(delDifferentRamp is GateResult.Success)

        // Reschedule delivery slot to free ramp R-04
        val reassignRes = store.assignDeliverySlot((delDifferentRamp as GateResult.Success).value.id, "R-04", slotStart, slotEnd, "Jan")
        assertTrue(reassignRes is GateResult.Success)
        assertEquals("R-04", (reassignRes as GateResult.Success).value.ramp)
    }

    @Test
    fun `verify forecast calculation peak hour detection and nearest free slot`() {
        val now = System.currentTimeMillis()
        val (wStart, wEnd) = slotBoundsForDay(0, GATE_SLOT_WINDOWS[2], now)

        val del = (store.createDelivery(
            reference = "PEAK-DEL-1",
            kind = GateDeliveryKind.IMPORT,
            supplier = "MegaTrans",
            plannedUnits = 45, // >= 40 triggers dynamic peak-hour heuristic
            grossWeightKg = 2500.0,
            alley = "AL-03",
            notes = "",
            plannedAt = wStart,
            operatorName = "Jan",
            ramp = "R-01",
            slotStartTime = wStart,
            slotEndTime = wEnd
        ) as GateResult.Success).value

        val deliveries = store.listDeliveries()
        val dispatches = store.listDispatches()
        val slots = computeForecastSlots(0, deliveries, dispatches, now)

        val r1Slot = slots.firstOrNull { it.ramp == "R-01" && it.startTime == wStart }
        assertNotNull(r1Slot)
        assertFalse(r1Slot!!.isFree)
        assertEquals("PEAK-DEL-1", r1Slot.occupiedByRef)
        assertTrue(r1Slot.isPeakHour)

        // Nearest free slot suggestion
        val nearest = findNearestFreeSlot(deliveries, dispatches, now)
        assertNotNull(nearest)
        assertTrue(nearest!!.isFree)

        // KPI metrics
        val kpis = store.getKpiMetrics(now)
        assertEquals(1, kpis.totalDeliveries)
        assertTrue(kpis.peakSlotLabel.contains("SZCZYT"))
    }

    @Test
    fun `verify KapiKluska Global CFS dossier ADR CIR admin report relocation seals and dashboard alerts`() {
        val exp1 = (store.createDelivery(
            reference = "EX-2026-901",
            kind = GateDeliveryKind.EXPORT,
            supplier = "DTA Trans",
            plannedUnits = 2,
            grossWeightKg = 320.0,
            alley = "ML-10",
            notes = "Konsolidacja morska",
            operatorName = "Piotr Goździecki",
            principal = "Global Spedycja",
            bookingRef = "BK-778899",
            fileHbl = "HBL-GDN-01",
            shipper = "Nadawca Alfa",
            consignee = "Odbiorca Beta",
            etd = "2026-12-10",
            originKind = "PIERWOTNE",
            adrUnCode = "3481",
            adrClass = "9",
            adrPackingGroup = "II",
            sealNumbers = "PL-100"
        ) as GateResult.Success).value

        assertTrue(exp1.hasAdr)
        assertEquals("UN:3481, C:9, P:II", exp1.formatAdrBadge())

        // Duplicate booking detection with second EXPORT sharing BK-778899
        val exp2 = (store.createDelivery(
            reference = "EX-2026-902",
            kind = GateDeliveryKind.EXPORT,
            supplier = "DTA Trans",
            plannedUnits = 1,
            grossWeightKg = 110.0,
            alley = "ML-11",
            notes = "",
            operatorName = "Piotr Goździecki",
            principal = "Global Spedycja",
            bookingRef = "bk-778899"
        ) as GateResult.Success).value
        assertNotNull(exp2)

        store.confirmArrival(exp1.id, "R-01", "Piotr Goździecki")
        val u1 = (store.addUnit(
            deliveryId = exp1.id,
            scannedExternalCode = "0001596257",
            unitType = "Brak",
            lengthCm = 33.0,
            widthCm = 24.0,
            heightCm = 50.0,
            operatorName = "Piotr Goździecki",
            origin = "OBCE",
            packageCount = 1,
            grossWeightKg = 155.0,
            location = "ML-10",
            sealNumber = null
        ) as GateResult.Success).value
        assertEquals("33*24*50 cm", u1.formatDimensionsStar())
        assertEquals("ML-10", u1.location)

        val u2 = (store.addUnit(
            deliveryId = exp1.id,
            scannedExternalCode = "0001596256",
            unitType = "Brak",
            lengthCm = 40.0,
            widthCm = 50.0,
            heightCm = 40.0,
            operatorName = "Piotr Goździecki",
            origin = "OBCE",
            packageCount = 1,
            grossWeightKg = 165.0,
            location = "ML-10",
            sealNumber = "PL-200"
        ) as GateResult.Success).value
        assertEquals("40*50*40 cm", u2.formatDimensionsStar())

        // Update seal on u1
        val sealedU1 = (store.updateUnitSealAndLocation(u1.id, "PL-101", "ML-10", 2, 160.0, "OBCE", "Piotr") as GateResult.Success).value
        assertEquals("PL-101", sealedU1.sealNumber)
        assertEquals(2, sealedU1.packageCount)

        // Relocate delivery and staging units to ML-12
        val relocated = (store.relocateDeliveryAndUnits(exp1.id, "ML-12", true, "Piotr") as GateResult.Success).value
        assertEquals("ML-12", relocated.alley)
        assertTrue(store.listUnits(exp1.id).all { it.location == "ML-12" })

        // C.I.R. validation: IRREGULARITY with < 3 chars must fail
        assertTrue(store.updateDeliveryCir(exp1.id, "IRREGULARITY", "x", "Piotr") is GateResult.Error)
        val cirUpdated = (store.updateDeliveryCir(exp1.id, "OK", "Opakowania nienaruszone", "Piotr") as GateResult.Success).value
        assertEquals("OK", cirUpdated.cirStatus)

        // Categorized photo
        val dir = File(context.filesDir, "gate/photos").apply { mkdirs() }
        val f = File(dir, "truck_cat.jpg").apply { writeText("jpeg") }
        val catPhoto = (store.addDeliveryPhoto(
            exp1.id,
            "gate/photos/truck_cat.jpg",
            "Auto",
            "Piotr",
            com.example.gate.GatePhotoCategory.ON_TRUCK
        ) as GateResult.Success).value
        assertEquals(com.example.gate.GatePhotoCategory.ON_TRUCK, catPhoto.category)
        f.delete()

        // Before admin report: exp1 has 2/2 units -> unreported export alert + duplicate booking alert
        val summaryBefore = com.example.gate.computeGlobalDashboardSummary(
            deliveries = store.listDeliveries(),
            allUnits = store.listAllUnits(),
            dispatches = store.listDispatches()
        )
        assertEquals(1, summaryBefore.duplicateBookingAlerts.size)
        assertEquals(2, summaryBefore.duplicateBookingAlerts.first().occurrences)
        assertEquals(1, summaryBefore.unreportedExportAlerts.size)
        assertEquals(1, summaryBefore.adrDeliveries.size)

        // Send 100% admin report -> clears unreported alert
        val reported = (store.sendDeliveryAdminReport(exp1.id, "Piotr Goździecki", "Komplet na ML-12") as GateResult.Success).value
        assertNotNull(reported.reportSentAt)

        val summaryAfter = com.example.gate.computeGlobalDashboardSummary(
            deliveries = store.listDeliveries(),
            allUnits = store.listAllUnits(),
            dispatches = store.listDispatches()
        )
        assertEquals(0, summaryAfter.unreportedExportAlerts.size)
    }

    @Test
    fun `verify dispatch loading scan verification verdicts and weight tracking`() {
        val d1 = (store.createDelivery("EXP-A", GateDeliveryKind.EXPORT, "Trans A", 3, 450.0, "ML-10", "", null, "Jan") as GateResult.Success).value
        store.confirmArrival(d1.id, "R-01", "Jan")
        store.addUnit(d1.id, "EB-V1", "PALETA", 120.0, 80.0, 140.0, "Jan", grossWeightKg = 150.0, location = "ML-10")
        store.addUnit(d1.id, "EB-V2", "KARTON", 40.0, 50.0, 40.0, "Jan", grossWeightKg = 50.0, location = "ML-10")
        val uBlocked = (store.addUnit(d1.id, "EB-VBLK", "PALETA", null, null, null, "Jan", grossWeightKg = 100.0) as GateResult.Success).value
        store.addUnit(d1.id, "EB-VSTAG", "PALETA", null, null, null, "Jan", grossWeightKg = 90.0)
        store.blockUnit(uBlocked.id, "Uszkodzona paleta", "Jan")

        val d2 = (store.createDelivery("EXP-B", GateDeliveryKind.EXPORT, "Trans B", 1, 200.0, "ML-11", "", null, "Jan") as GateResult.Success).value
        store.confirmArrival(d2.id, "R-02", "Jan")
        store.addUnit(d2.id, "EB-VOTHER", "PALETA", null, null, null, "Jan", grossWeightKg = 200.0)

        val disp1 = (store.createDispatch("WYD-CONT-1", "MSKU-111", "TransPol 1", listOf("EB-V1", "EB-V2"), "Jan") as GateResult.Success).value
        store.createDispatch("WYD-CONT-2", "TIR-222", "TransPol 2", listOf("EB-VOTHER"), "Jan")

        // 1. UNKNOWN_CODE
        val unknown = store.verifyAndLoadForDispatch(disp1.id, "EB-NOPE", "Jan")
        assertEquals(GateDispatchScanVerdict.UNKNOWN_CODE, unknown.verdict)
        assertFalse(unknown.isSuccess)

        // 2. BLOCKED
        val blocked = store.verifyAndLoadForDispatch(disp1.id, "EB-VBLK", "Jan")
        assertEquals(GateDispatchScanVerdict.BLOCKED, blocked.verdict)
        assertFalse(blocked.isSuccess)

        // 3. UNASSIGNED_IN_STAGING
        val staging = store.verifyAndLoadForDispatch(disp1.id, "EB-VSTAG", "Jan")
        assertEquals(GateDispatchScanVerdict.UNASSIGNED_IN_STAGING, staging.verdict)
        assertFalse(staging.isSuccess)

        // 4. WRONG_DISPATCH (belongs to WYD-CONT-2)
        val wrong = store.verifyAndLoadForDispatch(disp1.id, "EB-VOTHER", "Jan")
        assertEquals(GateDispatchScanVerdict.WRONG_DISPATCH, wrong.verdict)
        assertEquals("WYD-CONT-2", wrong.conflictingDispatchRef)
        assertEquals("TIR-222", wrong.conflictingVehicle)
        assertFalse(wrong.isSuccess)

        // 5. LOADED_OK
        val ok1 = store.verifyAndLoadForDispatch(disp1.id, "EB-V1", "Jan")
        assertEquals(GateDispatchScanVerdict.LOADED_OK, ok1.verdict)
        assertTrue(ok1.isSuccess)
        assertEquals(1, ok1.loadedCount)
        assertEquals(2, ok1.totalCount)
        assertEquals(150.0, ok1.loadedWeightKg, 0.01)
        assertEquals(200.0, ok1.totalWeightKg, 0.01)

        // 6. DUPLICATE_LOADED
        val dup = store.verifyAndLoadForDispatch(disp1.id, "EB-V1", "Jan")
        assertEquals(GateDispatchScanVerdict.DUPLICATE_LOADED, dup.verdict)
        assertFalse(dup.isSuccess)
    }

    @Test
    fun `verify cumulative delivery weights assigned shipments database and no-rack container alleys`() {
        assertTrue(GATE_STANDARD_ALLEYS.size >= 10)
        assertTrue(GATE_ALLEY_ZONES.none { it.description.contains("regałow", ignoreCase = true) && !it.description.contains("bez regałów", ignoreCase = true) })
        assertNotNull(findGateAlleyZoneInfo("ml-10"))
        assertNotNull(findGateAlleyZoneInfo("EXP-KONTENER-A"))

        val now = System.currentTimeMillis()
        val delExp = (store.createDelivery(
            reference = "EX-CUM-1",
            kind = GateDeliveryKind.EXPORT,
            supplier = "Export Sped",
            plannedUnits = 3,
            grossWeightKg = 500.0,
            alley = "EXP-KONTENER-A",
            notes = "",
            operatorName = "Piotr",
            bookingRef = "BK-CUM-01"
        ) as GateResult.Success).value
        store.confirmArrival(delExp.id, "R-01", "Piotr")
        store.addUnit(delExp.id, "EB-C1", "PALETA", null, null, null, "Piotr", grossWeightKg = 180.0, location = "EXP-KONTENER-A")
        store.addUnit(delExp.id, "EB-C2", "KARTON", null, null, null, "Piotr", grossWeightKg = 140.0, location = "EXP-KONTENER-A")
        store.addUnit(delExp.id, "EB-C3", "PALETA", null, null, null, "Piotr", grossWeightKg = null, location = "EXP-KONTENER-A")

        val units = store.listUnits(delExp.id)
        val wSummary = computeDeliveryCumulativeWeight(delExp, units)
        assertEquals(3, wSummary.totalUnitsCount)
        assertEquals(2, wSummary.weighedUnitsCount)
        assertEquals(320.0, wSummary.unitsGrossWeightSumKg, 0.01)
        assertEquals(-180.0, wSummary.weightDifferenceKg!!, 0.01)

        // Dispatch 2 of the 3 units, leaving 1 in staging
        val disp = (store.createDispatch("CONT-99", "HLXU-888", "Rhenus Logistics", listOf("EB-C1", "EB-C2"), "Piotr") as GateResult.Success).value
        store.verifyAndLoadForDispatch(disp.id, "EB-C1", "Piotr")

        val assignedDb = computeAssignedShipmentsDatabase(
            deliveries = store.listDeliveries(),
            allUnits = store.listAllUnits(),
            dispatches = store.listDispatches(),
            nowMillis = now
        )
        val linkedRow = assignedDb.firstOrNull { it.delivery.id == delExp.id && it.dispatch?.id == disp.id }
        assertNotNull(linkedRow)
        assertEquals(1, linkedRow!!.assignedUnitsCount)
        assertEquals(1, linkedRow.loadedUnitsCount)
        assertEquals(1, linkedRow.stagingUnitsCount)
        assertEquals(320.0, linkedRow.cumulativeWeightKg!!, 0.01)
        assertTrue(linkedRow.sameWeekDue)

        val remainingStagingRow = assignedDb.firstOrNull { it.delivery.id == delExp.id && it.dispatch == null }
        assertNotNull(remainingStagingRow)
        assertEquals(1, remainingStagingRow!!.stagingUnitsCount)
    }

    @Test
    fun `classifyGateFirestoreError distinguishes anonymous permission denied Google permission denied and transient errors`() {
        val anonDenied = com.example.gate.classifyGateFirestoreError(
            isPermissionDenied = true,
            isAnonymous = true,
            googleEmail = null,
            source = "gate_dispatch_units",
            rawMessage = "PERMISSION_DENIED: Missing or insufficient permissions.",
            retryWaitSec = 10L
        )
        assertTrue(anonDenied.isPermissionDenied)
        assertTrue(anonDenied.requiresGoogleSignIn)
        assertTrue(anonDenied.userMessage.contains("sesji anonimowej"))
        assertTrue(anonDenied.userMessage.contains("połącz konto Google"))

        val googleDenied = com.example.gate.classifyGateFirestoreError(
            isPermissionDenied = true,
            isAnonymous = false,
            googleEmail = "Xelnarek@gmail.com",
            source = "gate_dispatch_units",
            rawMessage = "PERMISSION_DENIED",
            retryWaitSec = 10L
        )
        assertTrue(googleDenied.isPermissionDenied)
        assertFalse(googleDenied.requiresGoogleSignIn)
        assertTrue(googleDenied.userMessage.contains("Xelnarek@gmail.com"))

        val transientNet = com.example.gate.classifyGateFirestoreError(
            isPermissionDenied = false,
            isAnonymous = true,
            googleEmail = null,
            source = "gate_deliveries",
            rawMessage = "UNAVAILABLE: Unable to resolve host",
            retryWaitSec = 5L
        )
        assertFalse(transientNet.isPermissionDenied)
        assertFalse(transientNet.requiresGoogleSignIn)
        assertTrue(transientNet.userMessage.contains("ponawiam za 5s"))

        val defaultRealtime = com.example.gate.GateRealtimeUpdate(isConnected = false, source = "gate_units")
        assertTrue(defaultRealtime.dataChanged)
        assertFalse(defaultRealtime.isPermissionDenied)
        assertFalse(defaultRealtime.requiresGoogleSignIn)
    }
    @Test
    fun `concurrent check ins from separate store instances cannot register the same normalized plate twice`() {
        val secondStore = GateStore(context)
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)

        try {
            val first = executor.submit<GateResult<GateTransportVisit>> {
                ready.countDown()
                check(start.await(5, TimeUnit.SECONDS))
                store.checkInTransport(
                    licensePlate = "DW 77777",
                    carrier = "Carrier A",
                    operatorName = "Operator A"
                )
            }
            val second = executor.submit<GateResult<GateTransportVisit>> {
                ready.countDown()
                check(start.await(5, TimeUnit.SECONDS))
                secondStore.checkInTransport(
                    licensePlate = "DW-77777",
                    carrier = "Carrier B",
                    operatorName = "Operator B"
                )
            }

            assertTrue("Both concurrent check-in tasks should be ready", ready.await(5, TimeUnit.SECONDS))
            start.countDown()

            val results = listOf(
                first.get(10, TimeUnit.SECONDS),
                second.get(10, TimeUnit.SECONDS)
            )
            assertEquals("Exactly one concurrent check-in must be accepted", 1, results.count { it is GateResult.Success<*> })
            assertEquals("Only one active transport with this normalized plate may exist", 1, store.listTransports().count {
                isGateTransportOnSite(it.status) && normalizeGateLicensePlate(it.licensePlate) == "DW77777"
            })
        } finally {
            start.countDown()
            executor.shutdownNow()
            secondStore.close()
        }
    }

}


