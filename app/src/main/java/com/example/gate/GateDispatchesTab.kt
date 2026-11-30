package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
internal fun GateDispatchesTab(
    dispatches: List<GateDispatch>,
    deliveries: List<GateDelivery>,
    availableStagingUnits: List<GateUnit>,
    activeDispatchId: String?,
    activeDispatchUnits: List<GateDispatchUnitItem>,
    reopenHistory: List<GateDispatchReopenEvent>,
    allReopenHistory: List<GateDispatchReopenEvent>,
    canDispatch: Boolean,
    canManage: Boolean,
    busy: Boolean,
    scannedCreateCode: String,
    scannedLoadCode: String,
    onScannedCreateCodeConsumed: () -> Unit,
    onScannedLoadCodeConsumed: () -> Unit,
    onSelectActiveDispatch: (String?) -> Unit,
    onCreateDispatch: (
        reference: String,
        vehicle: String,
        driver: String,
        codes: List<String>,
        ramp: String?,
        slotStartTime: Long?,
        slotEndTime: Long?
    ) -> Unit,
    onScanForDispatch: (dispatchId: String, code: String) -> Unit,
    onCompleteDispatch: (dispatchId: String) -> Unit,
    onPrintDispatchManifest: (GateDispatch) -> Unit,
    onSelectReopenDispatch: (GateDispatch?) -> Unit,
    onReopenDispatch: (dispatchId: String, reason: String) -> Unit,
    onRequestScanForCreate: () -> Unit,
    onRequestScanForLoad: () -> Unit
) {
    var dispatchRef by remember { mutableStateOf("") }
    var vehicle by remember { mutableStateOf("") }
    var driver by remember { mutableStateOf("") }
    var dispatchCodesText by remember { mutableStateOf("") }
    var loadCode by remember { mutableStateOf("") }
    var selectedReopenDispatch by remember { mutableStateOf<GateDispatch?>(null) }
    var reopenReason by remember { mutableStateOf("") }
    var slotDayOffset by remember { mutableStateOf<Int?>(null) }
    var slotRamp by remember { mutableStateOf(GATE_STANDARD_RAMPS.first()) }
    var slotWindow by remember { mutableStateOf(GATE_SLOT_WINDOWS[1]) }

    val selectedCodesSet = remember(dispatchCodesText) {
        dispatchCodesText.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
    val forecastForDispatch = remember(deliveries, dispatches, slotDayOffset) {
        slotDayOffset?.let { computeForecastSlots(it, deliveries, dispatches) }.orEmpty()
    }
    val selectedSlotOccupancy = remember(forecastForDispatch, slotRamp, slotWindow) {
        forecastForDispatch.firstOrNull { it.ramp == slotRamp && it.windowLabel == slotWindow.label }
    }

    LaunchedEffect(scannedCreateCode) {
        if (scannedCreateCode.isNotBlank()) {
            val current = dispatchCodesText.split(',', '\n').map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
            if (scannedCreateCode !in current) current.add(scannedCreateCode)
            dispatchCodesText = current.joinToString(", ")
            onScannedCreateCodeConsumed()
        }
    }

    LaunchedEffect(scannedLoadCode, activeDispatchId) {
        if (scannedLoadCode.isNotBlank() && activeDispatchId != null) {
            loadCode = scannedLoadCode
            onScannedLoadCodeConsumed()
            onScanForDispatch(activeDispatchId, scannedLoadCode)
        }
    }

    val openDispatches = remember(dispatches) { dispatches.filter { it.completedAt == null } }
    val closedDispatches = remember(dispatches) { dispatches.filter { it.completedAt != null } }
    val activeDispatch = remember(dispatches, activeDispatchId) { dispatches.firstOrNull { it.id == activeDispatchId } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (canDispatch) {
            item(key = "gate_open_dispatches") {
                GateSectionCard(
                    title = "AKTYWNE WYDANIA (${openDispatches.size})",
                    subtitle = "Wybierz wydanie, aby kontynuować skanowanie załadunku (obsługa wielu pojazdów równolegle).",
                    accent = NeonB10
                ) {
                    if (openDispatches.isEmpty()) {
                        Text("Brak aktywnych wydań.", color = TextMuted, fontSize = 11.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            openDispatches.forEach { d ->
                                val selected = d.id == activeDispatchId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) SurfaceCardHighlight else SurfaceInput)
                                        .border(1.dp, if (selected) NeonB10 else BorderDark, RoundedCornerShape(10.dp))
                                        .clickable { onSelectActiveDispatch(d.id) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${d.reference} • ${d.vehicle}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                        if (d.driver.isNotBlank()) {
                                            Text("Kierowca: ${d.driver}", color = TextMuted, fontSize = 10.5.sp)
                                        }
                                        if (d.slotStartTime != null || !d.ramp.isNullOrBlank()) {
                                            Text(
                                                text = listOfNotNull(
                                                    d.ramp?.let { "Rampa $it" },
                                                    d.slotStartTime?.let { formatSlotRange(it, d.slotEndTime) }
                                                ).joinToString(" • "),
                                                color = NeonB25,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    GateStatusBadge("${d.loadedCount}/${d.unitCount}", if (d.loadedCount == d.unitCount) NeonZostaje else NeonWc)
                                }
                            }
                        }
                    }
                }
            }

            if (activeDispatch != null && activeDispatch.completedAt == null) {
                item(key = "gate_active_loading_${activeDispatch.id}") {
                    GateSectionCard(
                        title = "ZAŁADUNEK: ${activeDispatch.reference} (${activeDispatch.loadedCount}/${activeDispatch.unitCount})",
                        subtitle = buildString {
                            append("Pojazd / kontener: ${activeDispatch.vehicle}")
                            activeDispatch.ramp?.let { append(" • Rampa: $it") }
                            activeDispatch.slotStartTime?.let { append(" (${formatSlotRange(it, activeDispatch.slotEndTime)})") }
                        },
                        accent = NeonZostaje,
                        headerAction = {
                            IconButton(
                                onClick = { onPrintDispatchManifest(activeDispatch) },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("gate_print_active_dispatch_manifest")
                            ) {
                                Icon(Icons.Filled.Print, contentDescription = "Etykieta zbiorcza Zebra", tint = NeonB25)
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GateTextField(
                                value = loadCode,
                                onValueChange = { loadCode = it },
                                label = "Kod E-Bramy do załadunku",
                                modifier = Modifier.weight(1f),
                                testTagName = "gate_load_scan_input"
                            )
                            IconButton(
                                onClick = onRequestScanForLoad,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NeonZostaje.copy(alpha = 0.16f))
                                    .border(1.dp, NeonZostaje.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                    .testTag("gate_scan_load_camera_button")
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = "Skanuj załadunek aparatem", tint = NeonZostaje)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !busy && loadCode.isNotBlank(),
                                onClick = {
                                    onScanForDispatch(activeDispatch.id, loadCode)
                                    loadCode = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gate_confirm_load_button")
                            ) {
                                Text("POTWIERDŹ SKAN", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                            OutlinedButton(
                                enabled = !busy && activeDispatch.unitCount > 0 && activeDispatch.loadedCount == activeDispatch.unitCount,
                                onClick = { onCompleteDispatch(activeDispatch.id) },
                                border = BorderStroke(1.dp, NeonB10.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gate_complete_dispatch_button")
                            ) {
                                Text("ZAMKNIJ WYDANIE", color = NeonB10, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }

                        OutlinedButton(
                            enabled = !busy && activeDispatch.unitCount > 0,
                            onClick = { onPrintDispatchManifest(activeDispatch) },
                            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_dispatch_manifest_zebra_button")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ETYKIETA ZBIORCZA ZEBRA (MANIFEST)", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }

                        HorizontalDivider(color = BorderDark)
                        Text("LISTA JEDNOSTEK WYDANIA", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            activeDispatchUnits.forEach { item ->
                                val isLoaded = item.loadedAt != null
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(SurfaceInput)
                                        .border(1.dp, if (isLoaded) NeonZostaje.copy(alpha = 0.4f) else BorderDark, RoundedCornerShape(9.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isLoaded) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (isLoaded) NeonZostaje else TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(item.unit.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 11.5.sp, modifier = Modifier.weight(1f))
                                    Text(
                                        text = if (isLoaded) "ZAŁADOWANO" else "OCZEKUJE",
                                        color = if (isLoaded) NeonZostaje else NeonWc,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "gate_create_dispatch") {
                GateSectionCard(
                    title = "UTWÓRZ NOWE WYDANIE",
                    subtitle = "Najstarsze palety w strefie wyświetlane jako pierwsze (reguła załadunku w tym samym tygodniu). Dostępnych: ${availableStagingUnits.size}.",
                    accent = NeonB25
                ) {
                    GateTextField(dispatchRef, { dispatchRef = it }, "Numer wydania *", testTagName = "gate_dispatch_ref_input")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateTextField(vehicle, { vehicle = it }, "Pojazd / kontener *", Modifier.weight(1f), testTagName = "gate_dispatch_vehicle_input")
                        GateTextField(driver, { driver = it }, "Kierowca", Modifier.weight(1f))
                    }

                    Text("Rezerwacja slotu załadunkowego (opcjonalnie):", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = slotDayOffset == null,
                            onClick = { slotDayOffset = null },
                            label = { Text("Bez slotu", fontSize = 10.sp) }
                        )
                        FilterChip(
                            selected = slotDayOffset == 0,
                            onClick = { slotDayOffset = 0 },
                            label = { Text("Dziś", fontSize = 10.sp) }
                        )
                        FilterChip(
                            selected = slotDayOffset == 1,
                            onClick = { slotDayOffset = 1 },
                            label = { Text("Jutro", fontSize = 10.sp) }
                        )
                    }
                    if (slotDayOffset != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GATE_STANDARD_RAMPS.forEach { r ->
                                val occ = forecastForDispatch.firstOrNull { it.ramp == r && it.windowLabel == slotWindow.label }
                                val isBusy = occ != null && !occ.isFree
                                FilterChip(
                                    selected = slotRamp == r,
                                    onClick = { slotRamp = r },
                                    label = { Text(if (isBusy) "$r (zaj.)" else r, fontSize = 10.sp, color = if (isBusy) NeonError else TextPrimary) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GATE_SLOT_WINDOWS.forEach { w ->
                                val peak = forecastForDispatch.firstOrNull { it.windowLabel == w.label }?.isPeakHour == true
                                FilterChip(
                                    selected = slotWindow == w,
                                    onClick = { slotWindow = w },
                                    label = { Text(if (peak) "${w.label} ★" else w.label, fontSize = 10.sp) }
                                )
                            }
                        }
                        if (selectedSlotOccupancy != null && !selectedSlotOccupancy.isFree) {
                            Text(
                                "Rampa $slotRamp zajęta przez ${selectedSlotOccupancy.occupiedByRef}.",
                                color = NeonError,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (availableStagingUnits.isNotEmpty()) {
                        Text("DOSTĘPNE W STREFIE (FIFO — kliknij, aby dodać/usunąć):", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            availableStagingUnits.take(20).forEach { unit ->
                                val picked = unit.externalCode in selectedCodesSet
                                val age = remember(unit) { computeStagingAge(unit) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (picked) NeonZostaje.copy(alpha = 0.14f) else SurfaceInput)
                                        .border(
                                            1.dp,
                                            when {
                                                picked -> NeonZostaje
                                                age.severity == GateStagingAgeSeverity.OVERDUE -> NeonError.copy(alpha = 0.6f)
                                                age.severity == GateStagingAgeSeverity.WARNING -> NeonWc.copy(alpha = 0.6f)
                                                else -> BorderDark
                                            },
                                            RoundedCornerShape(9.dp)
                                        )
                                        .clickable {
                                            val updated = selectedCodesSet.toMutableSet()
                                            if (picked) updated.remove(unit.externalCode) else updated.add(unit.externalCode)
                                            dispatchCodesText = updated.joinToString(", ")
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(unit.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 11.5.sp)
                                        if (age.label.isNotBlank()) {
                                            GateStagingAgeBadge(age)
                                        }
                                    }
                                    Text(unit.unitType, color = TextMuted, fontSize = 10.sp)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GateTextField(
                            value = dispatchCodesText,
                            onValueChange = { dispatchCodesText = it },
                            label = "Kody E-Bramy (oddzielone przecinkiem)",
                            modifier = Modifier.weight(1f),
                            singleLine = false,
                            testTagName = "gate_dispatch_codes_input"
                        )
                        IconButton(
                            onClick = onRequestScanForCreate,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NeonB25.copy(alpha = 0.14f))
                                .border(1.dp, NeonB25.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .testTag("gate_scan_dispatch_create_button")
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "Skanuj kod do wydania", tint = NeonB25)
                        }
                    }

                    val slotConflict = slotDayOffset != null && selectedSlotOccupancy != null && !selectedSlotOccupancy.isFree
                    Button(
                        enabled = !busy && dispatchRef.isNotBlank() && vehicle.isNotBlank() && selectedCodesSet.isNotEmpty() && !slotConflict,
                        onClick = {
                            val bounds = slotDayOffset?.let { slotBoundsForDay(it, slotWindow) }
                            onCreateDispatch(
                                dispatchRef,
                                vehicle,
                                driver,
                                selectedCodesSet.toList(),
                                if (bounds != null) slotRamp else null,
                                bounds?.first,
                                bounds?.second
                            )
                            dispatchRef = ""
                            vehicle = ""
                            driver = ""
                            dispatchCodesText = ""
                            slotDayOffset = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB10, contentColor = TextPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_create_dispatch_button")
                    ) {
                        Text("UTWÓRZ WYDANIE (${selectedCodesSet.size} JEDN.)", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }

        if (closedDispatches.isNotEmpty()) {
            item(key = "gate_closed_dispatches_manifest") {
                GateSectionCard(
                    title = "ZAMKNIĘTE WYDANIA (${closedDispatches.size})",
                    subtitle = "Wydrukuj etykietę zbiorczą Zebra dla zrealizowanego transportu.",
                    accent = TextSecondary
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        closedDispatches.take(10).forEach { d ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SurfaceInput)
                                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${d.reference} • ${d.vehicle}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(
                                        text = buildString {
                                            append("Załadowano: ${d.loadedCount}/${d.unitCount}")
                                            d.ramp?.let { append(" • $it") }
                                            d.completedAt?.let { append(" • ${formatGateDateTime(it)}") }
                                        },
                                        color = TextMuted,
                                        fontSize = 10.sp
                                    )
                                }
                                IconButton(
                                    onClick = { onPrintDispatchManifest(d) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Filled.Print, contentDescription = "Etykieta zbiorcza Zebra", tint = NeonB25, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (canManage) {
            item(key = "gate_manager_reopen") {
                GateSectionCard(
                    title = "KONTROLA KIEROWNIKA — PONOWNE OTWARCIE",
                    subtitle = "Ponowne otwarcie resetuje potwierdzenia skanów załadunku. Wymagane jest uzasadnienie (min. 8 znaków).",
                    accent = NeonWc
                ) {
                    if (closedDispatches.isEmpty()) {
                        Text("Brak zamkniętych wydań.", color = TextMuted, fontSize = 11.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            closedDispatches.forEach { d ->
                                GateChoiceButton(
                                    label = "${d.reference} • ${d.vehicle} (${d.loadedCount}/${d.unitCount})",
                                    selected = selectedReopenDispatch?.id == d.id,
                                    modifier = Modifier.fillMaxWidth(),
                                    accent = NeonWc
                                ) {
                                    selectedReopenDispatch = d
                                    reopenReason = ""
                                    onSelectReopenDispatch(d)
                                }
                            }
                        }
                    }

                    if (selectedReopenDispatch != null) {
                        GateTextField(
                            value = reopenReason,
                            onValueChange = { reopenReason = it },
                            label = "Powód ponownego otwarcia (min. 8 znaków)",
                            singleLine = false,
                            testTagName = "gate_reopen_reason_input"
                        )
                        Button(
                            enabled = !busy && reopenReason.trim().length >= 8,
                            onClick = {
                                val id = selectedReopenDispatch!!.id
                                onReopenDispatch(id, reopenReason)
                                selectedReopenDispatch = null
                                reopenReason = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonWc, contentColor = DarkBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_reopen_dispatch_button")
                        ) {
                            Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("OTWÓRZ PONOWNIE JAKO KIEROWNIK", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        reopenHistory.forEach { ev ->
                            Text(
                                "${ev.reopenedBy} • ${ev.reason} • ${formatGateDateTime(ev.reopenedAt)}",
                                color = TextMuted,
                                fontSize = 10.5.sp
                            )
                        }
                    }

                    if (allReopenHistory.isNotEmpty()) {
                        HorizontalDivider(color = BorderDark)
                        Text("HISTORIA PONOWNYCH OTWARĆ", color = NeonWc, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        allReopenHistory.take(10).forEach { ev ->
                            Text(
                                "Wydanie ${ev.dispatchId.take(8)} • ${ev.reopenedBy} • ${ev.reason} (${formatGateTimeShort(ev.reopenedAt)})",
                                color = TextSecondary,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
