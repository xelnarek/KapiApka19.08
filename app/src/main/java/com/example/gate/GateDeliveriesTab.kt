package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
internal fun GateDeliveriesTab(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    selectedDelivery: GateDelivery?,
    units: List<GateUnit>,
    photos: List<GatePhoto>,
    photosByDelivery: Map<String, List<GatePhoto>>,
    canReceive: Boolean,
    canModifyBlock: Boolean,
    busy: Boolean,
    scannedCodeInput: String,
    onScannedCodeConsumed: () -> Unit,
    onSelectDelivery: (GateDelivery) -> Unit,
    onCreateDelivery: (
        reference: String,
        kind: GateDeliveryKind,
        supplier: String,
        plannedUnits: Int,
        grossWeightKg: Double?,
        alley: String,
        notes: String,
        plannedAt: Long?,
        ramp: String?,
        slotStartTime: Long?,
        slotEndTime: Long?
    ) -> Unit,
    onAssignDeliverySlot: (deliveryId: String, ramp: String, slotStartTime: Long, slotEndTime: Long) -> Unit,
    onConfirmArrival: (deliveryId: String, ramp: String) -> Unit,
    onCloseDelivery: (deliveryId: String) -> Unit,
    onAddUnit: (
        deliveryId: String,
        code: String,
        unitType: String,
        lengthCm: Double?,
        widthCm: Double?,
        heightCm: Double?
    ) -> Unit,
    onRemoveUnit: (unitId: String) -> Unit,
    onBlockUnit: (GateUnit) -> Unit,
    onUnblockUnit: (GateUnit) -> Unit,
    onScanUnitCode: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit,
    onInspectUnit: (GateUnit) -> Unit,
    onPrintUnitLabel: (GateUnit, GateDelivery) -> Unit
) {
    var showCreateForm by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(GateDeliveryFilter.ALL) }
    var searchText by remember { mutableStateOf("") }

    // Create delivery form state
    var kind by remember { mutableStateOf(GateDeliveryKind.IMPORT) }
    var reference by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var planned by remember { mutableStateOf("0") }
    var weight by remember { mutableStateOf("") }
    var alley by remember { mutableStateOf("") }
    var plannedDateText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var slotDayOffset by remember { mutableStateOf<Int?>(null) } // null = no slot, 0 = today, 1 = tomorrow
    var slotRamp by remember { mutableStateOf(GATE_STANDARD_RAMPS.first()) }
    var slotWindow by remember { mutableStateOf(GATE_SLOT_WINDOWS[1]) }

    // Receiving / unit registration state
    var ramp by remember(selectedDelivery?.id) { mutableStateOf(selectedDelivery?.ramp.orEmpty()) }
    var unitCode by remember { mutableStateOf("") }
    var unitType by remember { mutableStateOf("PALETA") }
    var length by remember { mutableStateOf("") }
    var width by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var showCloseDialog by remember { mutableStateOf(false) }
    var showSlotDialog by remember { mutableStateOf(false) }

    val forecastForCreate = remember(deliveries, dispatches, slotDayOffset) {
        slotDayOffset?.let { offset -> computeForecastSlots(offset, deliveries, dispatches) }.orEmpty()
    }
    val selectedCreateSlotOccupancy = remember(forecastForCreate, slotRamp, slotWindow) {
        forecastForCreate.firstOrNull { it.ramp == slotRamp && it.windowLabel == slotWindow.label }
    }

    LaunchedEffect(scannedCodeInput) {
        if (scannedCodeInput.isNotBlank()) {
            unitCode = scannedCodeInput
            onScannedCodeConsumed()
        }
    }

    val filteredDeliveries = remember(deliveries, filter, searchText) {
        val q = searchText.trim().lowercase(Locale.getDefault())
        deliveries.filter { d ->
            val matchesFilter = when (filter) {
                GateDeliveryFilter.ALL -> true
                GateDeliveryFilter.PENDING_ARRIVAL -> d.arrivedAt == null && d.closedAt == null
                GateDeliveryFilter.AT_RAMP -> d.arrivedAt != null && d.closedAt == null
                GateDeliveryFilter.CLOSED -> d.closedAt != null
            }
            val matchesQuery = q.isBlank() ||
                d.reference.lowercase(Locale.getDefault()).contains(q) ||
                d.supplier.lowercase(Locale.getDefault()).contains(q) ||
                d.alley.lowercase(Locale.getDefault()).contains(q) ||
                d.ramp.orEmpty().lowercase(Locale.getDefault()).contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (canReceive) {
            item(key = "gate_create_delivery") {
                GateSectionCard(
                    title = "NOWA AWIZACJA DOSTAWY",
                    subtitle = "Dane planowane zapisywane oddzielnie od przyjętych jednostek.",
                    accent = NeonZostaje,
                    headerAction = {
                        IconButton(
                            onClick = { showCreateForm = !showCreateForm },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("gate_toggle_create_delivery")
                        ) {
                            Icon(
                                imageVector = if (showCreateForm) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (showCreateForm) "Zwiń formularz" else "Rozwiń formularz",
                                tint = NeonB25
                            )
                        }
                    }
                ) {
                    if (!showCreateForm) {
                        OutlinedButton(
                            onClick = { showCreateForm = true },
                            border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_open_create_delivery_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("DODAJ NOWĄ AWIZACJĘ", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateChoiceButton("IMPORT", kind == GateDeliveryKind.IMPORT, Modifier.weight(1f), NeonZostaje) {
                                kind = GateDeliveryKind.IMPORT
                            }
                            GateChoiceButton("EXPORT", kind == GateDeliveryKind.EXPORT, Modifier.weight(1f), NeonB10) {
                                kind = GateDeliveryKind.EXPORT
                            }
                        }
                        GateTextField(reference, { reference = it }, "Numer awizacji / referencja *", testTagName = "gate_delivery_ref_input")
                        GateTextField(supplier, { supplier = it }, "Dostawca / przewoźnik / transport")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(
                                value = planned,
                                onValueChange = { planned = it.filter(Char::isDigit) },
                                label = "Plan (szt.)",
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            GateTextField(
                                value = weight,
                                onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                label = "Waga całk. (kg)",
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                        GateTextField(alley, { alley = it }, "Alejka / strefa tymczasowa *", testTagName = "gate_delivery_alley_input")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GATE_STANDARD_ALLEYS.forEach { presetAlley ->
                                FilterChip(
                                    selected = alley.equals(presetAlley, ignoreCase = true),
                                    onClick = { alley = presetAlley },
                                    label = { Text(presetAlley, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) }
                                )
                            }
                        }

                        Text("Okno czasowe rampy (Forecast E-Bramy):", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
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
                                    val occ = forecastForCreate.firstOrNull { it.ramp == r && it.windowLabel == slotWindow.label }
                                    val isBusy = occ != null && !occ.isFree
                                    FilterChip(
                                        selected = slotRamp == r,
                                        onClick = { slotRamp = r },
                                        label = {
                                            Text(
                                                text = if (isBusy) "$r (zaj.)" else r,
                                                fontSize = 10.sp,
                                                color = if (isBusy) NeonError else TextPrimary
                                            )
                                        }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GATE_SLOT_WINDOWS.forEach { w ->
                                    val windowPeak = forecastForCreate.firstOrNull { it.windowLabel == w.label }?.isPeakHour == true
                                    FilterChip(
                                        selected = slotWindow == w,
                                        onClick = { slotWindow = w },
                                        label = {
                                            Text(
                                                text = if (windowPeak) "${w.label} ★" else w.label,
                                                fontSize = 10.sp
                                            )
                                        }
                                    )
                                }
                            }
                            if (selectedCreateSlotOccupancy != null && !selectedCreateSlotOccupancy.isFree) {
                                Text(
                                    text = "Rampa $slotRamp w oknie ${slotWindow.label} zajęta przez ${selectedCreateSlotOccupancy.occupiedByRef}. Wybierz inną.",
                                    color = NeonError,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (selectedCreateSlotOccupancy?.isPeakHour == true) {
                                Text(
                                    text = "Godzina szczytu na terminalu — zalecana punktualność.",
                                    color = NeonWc,
                                    fontSize = 10.5.sp
                                )
                            }
                        }

                        GateTextField(
                            value = plannedDateText,
                            onValueChange = { plannedDateText = it },
                            label = "Planowana data/godz. (opcj., np. 30.11.2026 14:00)"
                        )
                        GateTextField(notes, { notes = it }, "Uwagi operacyjne (opcjonalnie)", singleLine = false)
                        val slotConflict = slotDayOffset != null && selectedCreateSlotOccupancy != null && !selectedCreateSlotOccupancy.isFree
                        Button(
                            enabled = !busy && reference.isNotBlank() && alley.isNotBlank() && !slotConflict,
                            onClick = {
                                val bounds = slotDayOffset?.let { slotBoundsForDay(it, slotWindow) }
                                val parsedPlannedAt = parsePlannedDateMillis(plannedDateText) ?: bounds?.first
                                onCreateDelivery(
                                    reference,
                                    kind,
                                    supplier,
                                    planned.toIntOrNull() ?: 0,
                                    weight.replace(',', '.').toDoubleOrNull(),
                                    alley,
                                    notes,
                                    parsedPlannedAt,
                                    if (bounds != null) slotRamp else null,
                                    bounds?.first,
                                    bounds?.second
                                )
                                reference = ""
                                supplier = ""
                                planned = "0"
                                weight = ""
                                alley = ""
                                plannedDateText = ""
                                notes = ""
                                slotDayOffset = null
                                showCreateForm = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_save_delivery_button")
                        ) {
                            Text("ZAPISZ AWIZACJĘ", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }

        item(key = "gate_delivery_list") {
            GateSectionCard(
                title = "DOSTAWY (${filteredDeliveries.size}/${deliveries.size})",
                subtitle = "Wybierz dostawę, aby obsłużyć rampę, zdjęcia i skany E-Bramy."
            ) {
                GateTextField(searchText, { searchText = it }, "Filtruj po referencji, dostawcy, alejce lub rampie")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GateDeliveryFilter.entries.forEach { item ->
                        FilterChip(
                            selected = filter == item,
                            onClick = { filter = item },
                            label = { Text(item.label, fontSize = 10.5.sp) },
                            modifier = Modifier.height(38.dp)
                        )
                    }
                }

                if (filteredDeliveries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = TextMuted, modifier = Modifier.size(30.dp))
                        Text("Brak dostaw spełniających kryteria", color = TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        Text("Dodaj nową awizację albo zmień filtr wyszukiwania.", color = TextMuted, fontSize = 11.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredDeliveries.forEach { d ->
                            val isSelected = selectedDelivery?.id == d.id
                            val deliveryPhotos = photosByDelivery[d.id].orEmpty()
                            val sla = computeDeliveryTimeliness(d)
                            val (statusText, statusColor) = when {
                                d.closedAt != null -> "ZAMKNIĘTA" to TextMuted
                                d.arrivedAt != null -> "RAMPA ${d.ramp ?: "—"}" to NeonZostaje
                                else -> "OCZEKUJE" to NeonWc
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) SurfaceCardHighlight else SurfaceInput)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) NeonB25 else BorderDark,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectDelivery(d) }
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${d.kind.name} • ${d.reference}",
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    GateStatusBadge(statusText, statusColor)
                                }
                                Text(
                                    text = "${d.supplier.ifBlank { "Brak dostawcy" }} • Strefa: ${d.alley}",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Przyjęto: ${d.actualUnits} / Plan: ${d.plannedUnits}",
                                        color = if (d.actualUnits != d.plannedUnits && d.closedAt != null) NeonWc else NeonZostaje,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Waga: ${d.grossWeightKg?.toString() ?: "—"} kg",
                                        color = TextMuted,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp
                                    )
                                }
                                if (d.plannedAt != null || d.slotStartTime != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val schedText = if (d.slotStartTime != null) {
                                            "Slot: ${formatSlotRange(d.slotStartTime, d.slotEndTime)}${d.ramp?.let { " • $it" }.orEmpty()}"
                                        } else {
                                            "Plan: ${formatGateDateTime(d.plannedAt!!)}"
                                        }
                                        Text(schedText, color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        if (d.plannedAt != null) GateDeliverySlaBadge(sla)
                                    }
                                }
                                if (deliveryPhotos.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        deliveryPhotos.take(4).forEachIndexed { idx, p ->
                                            val extra = if (idx == 3 && deliveryPhotos.size > 4) deliveryPhotos.size - 4 else 0
                                            GatePhotoThumbnail(
                                                photo = p,
                                                extraCount = extra,
                                                modifier = Modifier.size(44.dp),
                                                onClick = { onPreviewPhoto(p) }
                                            )
                                        }
                                        Text(
                                            text = "${deliveryPhotos.size} zdj.",
                                            color = NeonB25,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedDelivery != null) {
            val isClosed = selectedDelivery.closedAt != null
            val selectedSla = computeDeliveryTimeliness(selectedDelivery)
            item(key = "gate_selected_delivery_ops_${selectedDelivery.id}") {
                GateSectionCard(
                    title = "OBSŁUGA DOSTAWY • ${selectedDelivery.reference}",
                    subtitle = buildString {
                        append("Strefa: ${selectedDelivery.alley}")
                        if (selectedDelivery.notes.isNotBlank()) append(" • Uwagi: ${selectedDelivery.notes}")
                    },
                    accent = if (isClosed) TextMuted else NeonWc,
                    headerAction = {
                        GateStatusBadge(
                            text = if (isClosed) "ZAMKNIĘTA" else if (selectedDelivery.arrivedAt != null) "W TOKU" else "OCZEKUJE",
                            color = if (isClosed) TextMuted else if (selectedDelivery.arrivedAt != null) NeonZostaje else NeonWc
                        )
                    }
                ) {
                    if (selectedDelivery.plannedAt != null || selectedDelivery.slotStartTime != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val schedLabel = if (selectedDelivery.slotStartTime != null) {
                                "Slot: ${formatSlotRange(selectedDelivery.slotStartTime, selectedDelivery.slotEndTime)}${selectedDelivery.ramp?.let { " • Rampa $it" }.orEmpty()}"
                            } else {
                                "Plan awizacji: ${formatGateDateTime(selectedDelivery.plannedAt!!)}"
                            }
                            Text(schedLabel, color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            if (selectedDelivery.plannedAt != null) GateDeliverySlaBadge(selectedSla)
                        }
                    }

                    if (canReceive && !isClosed) {
                        OutlinedButton(
                            onClick = { showSlotDialog = true },
                            enabled = !busy,
                            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_assign_delivery_slot_btn")
                        ) {
                            Text(
                                text = if (selectedDelivery.slotStartTime != null) "ZMIEŃ OKNO CZASOWE RAMPY" else "ZAREZERWUJ SLOT RAMPY (E-BRAMA)",
                                color = NeonB25,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            )
                        }
                    }

                    if (selectedDelivery.arrivedAt == null) {
                        Text("Przyjazd niepotwierdzony — przypisz rampę, aby odblokować skanowanie jednostek i zdjęcia.", color = NeonWc, fontSize = 11.sp)
                    } else {
                        Text(
                            "Przyjazd: ${formatGateDateTime(selectedDelivery.arrivedAt)} • Rampa: ${selectedDelivery.ramp ?: "—"}",
                            color = NeonZostaje,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (canReceive && !isClosed && selectedDelivery.arrivedAt == null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GATE_STANDARD_RAMPS.forEach { presetRamp ->
                                FilterChip(
                                    selected = ramp.equals(presetRamp, ignoreCase = true),
                                    onClick = { ramp = presetRamp },
                                    label = { Text(presetRamp, fontWeight = FontWeight.Bold, fontSize = 10.5.sp) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GateTextField(
                                value = ramp,
                                onValueChange = { ramp = it },
                                label = "Numer rampy",
                                modifier = Modifier.weight(1f),
                                testTagName = "gate_ramp_input"
                            )
                            Button(
                                enabled = !busy && ramp.isNotBlank(),
                                onClick = { onConfirmArrival(selectedDelivery.id, ramp) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonWc, contentColor = DarkBackground),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("gate_confirm_arrival_button")
                            ) {
                                Text("POTWIERDŹ", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }

                    HorizontalDivider(color = BorderDark)
                    Text("DOKUMENTACJA ZDJĘCIOWA (${photos.size})", color = NeonB25, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    if (canReceive && !isClosed && selectedDelivery.arrivedAt != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onTakePhoto,
                                border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gate_take_photo_button")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("APARAT", color = NeonB25, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onPickPhoto,
                                border = BorderStroke(1.dp, BorderDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gate_pick_photo_button")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Z GALERII", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (photos.isEmpty()) {
                        Text("Brak zdjęć dla tej dostawy.", color = TextMuted, fontSize = 11.sp)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(photos, key = { it.id }) { photo ->
                                GatePhotoThumbnail(
                                    photo = photo,
                                    modifier = Modifier.size(84.dp),
                                    onClick = { onPreviewPhoto(photo) }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = BorderDark)
                    Text(
                        "JEDNOSTKI E-BRAMY (${units.size} przyjętych / ${selectedDelivery.plannedUnits} planowanych)",
                        color = NeonZostaje,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (canReceive && !isClosed && selectedDelivery.arrivedAt != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GateTextField(
                                value = unitCode,
                                onValueChange = { unitCode = it },
                                label = "Kod E-Bramy (skan lub wpis)",
                                modifier = Modifier.weight(1f),
                                testTagName = "gate_unit_code_input"
                            )
                            IconButton(
                                onClick = onScanUnitCode,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(NeonZostaje.copy(alpha = 0.16f))
                                    .border(1.dp, NeonZostaje.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                    .testTag("gate_scan_unit_code_button")
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = "Skanuj kod E-Bramy aparatem", tint = NeonZostaje)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("PALETA", "KARTON", "INNA").forEach { option ->
                                GateChoiceButton(
                                    label = option,
                                    selected = unitType == option,
                                    modifier = Modifier.weight(1f),
                                    accent = NeonB25
                                ) { unitType = option }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GATE_UNIT_PRESETS.forEach { preset ->
                                val lenInt = preset.lengthCm.toInt().toString()
                                val widInt = preset.widthCm.toInt().toString()
                                val heiInt = preset.heightCm.toInt().toString()
                                val isChosen = unitType == preset.unitType && length == lenInt && width == widInt && height == heiInt
                                FilterChip(
                                    selected = isChosen,
                                    onClick = {
                                        unitType = preset.unitType
                                        length = lenInt
                                        width = widInt
                                        height = heiInt
                                    },
                                    label = { Text(preset.label, fontSize = 10.sp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GateTextField(
                                length,
                                { length = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                "Dł. cm",
                                Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                            GateTextField(
                                width,
                                { width = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                "Szer. cm",
                                Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                            GateTextField(
                                height,
                                { height = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                "Wys. cm",
                                Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                        Button(
                            enabled = !busy && unitCode.isNotBlank(),
                            onClick = {
                                onAddUnit(
                                    selectedDelivery.id,
                                    unitCode,
                                    unitType,
                                    length.replace(',', '.').toDoubleOrNull(),
                                    width.replace(',', '.').toDoubleOrNull(),
                                    height.replace(',', '.').toDoubleOrNull()
                                )
                                unitCode = ""
                                length = ""
                                width = ""
                                height = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_add_unit_button")
                        ) {
                            Text("ZAREJESTRUJ JEDNOSTKĘ", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    if (units.isEmpty()) {
                        Text("Brak zarejestrowanych jednostek.", color = TextMuted, fontSize = 11.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            units.forEach { u ->
                                val stagingAge = remember(u) { computeStagingAge(u) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (u.state == GateUnitState.BLOCKED) NeonError.copy(alpha = 0.55f) else BorderDark,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onInspectUnit(u) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(u.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 12.sp)
                                        Text("${u.unitType} • ${formatUnitDimensions(u)}", color = TextMuted, fontSize = 10.sp)
                                        if (u.state == GateUnitState.BLOCKED && !u.blockedReason.isNullOrBlank()) {
                                            Text("Blokada: ${u.blockedReason}", color = NeonError, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        } else if (u.state == GateUnitState.IN_STAGING && stagingAge.severity != GateStagingAgeSeverity.NORMAL) {
                                            GateStagingAgeBadge(stagingAge)
                                        }
                                    }
                                    GateStatusBadge(gateUnitStateLabel(u.state), gateUnitStateColor(u.state))
                                    IconButton(
                                        onClick = { onPrintUnitLabel(u, selectedDelivery) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Filled.Print, contentDescription = "Drukuj etykietę Zebra", tint = NeonB25, modifier = Modifier.size(18.dp))
                                    }
                                    if (canModifyBlock && u.state != GateUnitState.LOADED) {
                                        val isBlocked = u.state == GateUnitState.BLOCKED
                                        IconButton(
                                            onClick = { if (isBlocked) onUnblockUnit(u) else onBlockUnit(u) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                                contentDescription = if (isBlocked) "Odblokuj jednostkę" else "Zablokuj jednostkę",
                                                tint = if (isBlocked) NeonZostaje else NeonError,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    if (canReceive && !isClosed && u.state == GateUnitState.IN_STAGING && u.dispatchId == null) {
                                        IconButton(
                                            onClick = { onRemoveUnit(u.id) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Usuń błędną jednostkę", tint = NeonError, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (canReceive && !isClosed && selectedDelivery.arrivedAt != null) {
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            enabled = !busy,
                            onClick = { showCloseDialog = true },
                            border = BorderStroke(1.dp, NeonWc.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_close_delivery_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = NeonWc, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ZAMKNIJ PRZYJĘCIE DOSTAWY", color = NeonWc, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    } else if (selectedDelivery.closedAt != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                            Text(
                                "Dostawa zamknięta ${formatGateDateTime(selectedDelivery.closedAt)}",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCloseDialog && selectedDelivery != null) {
        val diff = selectedDelivery.actualUnits - selectedDelivery.plannedUnits
        AlertDialog(
            onDismissRequest = { showCloseDialog = false },
            containerColor = SurfaceDark,
            title = { Text("ZAMKNĄĆ DOSTAWĘ?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Dostawa ${selectedDelivery.reference}: przyjęto ${selectedDelivery.actualUnits} z ${selectedDelivery.plannedUnits} planowanych jednostek.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    if (diff != 0) {
                        Text(
                            "Uwaga: wykryto rozbieżność ilościową (${if (diff > 0) "+$diff" else "$diff"} szt.). Zamknięcie zablokuje dalsze dodawanie jednostek i zdjęć.",
                            color = NeonWc,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text("Zamknięcie zablokuje dalszą edycję jednostek i zdjęć tej dostawy.", color = TextMuted, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCloseDialog = false
                        onCloseDelivery(selectedDelivery.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonWc, contentColor = DarkBackground)
                ) { Text("POTWIERDŹ ZAMKNIĘCIE", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showCloseDialog = false }) { Text("ANULUJ", color = TextMuted) }
            }
        )
    }

    if (showSlotDialog && selectedDelivery != null) {
        GateAssignDeliverySlotDialog(
            delivery = selectedDelivery,
            deliveries = deliveries,
            dispatches = dispatches,
            onDismiss = { showSlotDialog = false },
            onConfirm = { chosenRamp, sStart, sEnd ->
                showSlotDialog = false
                onAssignDeliverySlot(selectedDelivery.id, chosenRamp, sStart, sEnd)
            }
        )
    }
}

@Composable
private fun GateAssignDeliverySlotDialog(
    delivery: GateDelivery,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    onDismiss: () -> Unit,
    onConfirm: (ramp: String, slotStartTime: Long, slotEndTime: Long) -> Unit
) {
    var dayOffset by remember { mutableIntStateOf(0) }
    var selectedRamp by remember { mutableStateOf(delivery.ramp?.takeIf { it in GATE_STANDARD_RAMPS } ?: GATE_STANDARD_RAMPS.first()) }
    var selectedWindow by remember { mutableStateOf(GATE_SLOT_WINDOWS[1]) }

    val forecast = remember(deliveries, dispatches, dayOffset) {
        computeForecastSlots(dayOffset, deliveries, dispatches)
    }
    val occupancy = remember(forecast, selectedRamp, selectedWindow) {
        forecast.firstOrNull { it.ramp == selectedRamp && it.windowLabel == selectedWindow.label }
    }
    val hasConflict = occupancy != null && !occupancy.isFree && occupancy.occupiedByRef != delivery.reference

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("SLOT RAMPY • ${delivery.reference}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton("DZIŚ", dayOffset == 0, Modifier.weight(1f), NeonB25) { dayOffset = 0 }
                    GateChoiceButton("JUTRO", dayOffset == 1, Modifier.weight(1f), NeonB10) { dayOffset = 1 }
                }
                Text("Rampa:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GATE_STANDARD_RAMPS.forEach { r ->
                        val occ = forecast.firstOrNull { it.ramp == r && it.windowLabel == selectedWindow.label }
                        val busyOther = occ != null && !occ.isFree && occ.occupiedByRef != delivery.reference
                        FilterChip(
                            selected = selectedRamp == r,
                            onClick = { selectedRamp = r },
                            label = {
                                Text(
                                    text = if (busyOther) "$r (zaj.)" else r,
                                    fontSize = 10.sp,
                                    color = if (busyOther) NeonError else TextPrimary
                                )
                            }
                        )
                    }
                }
                Text("Okno czasowe:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GATE_SLOT_WINDOWS.forEach { w ->
                        val peak = forecast.firstOrNull { it.windowLabel == w.label }?.isPeakHour == true
                        FilterChip(
                            selected = selectedWindow == w,
                            onClick = { selectedWindow = w },
                            label = { Text(if (peak) "${w.label} ★" else w.label, fontSize = 10.sp) }
                        )
                    }
                }
                if (hasConflict) {
                    Text(
                        "Konflikt: rampa zajęta przez ${occupancy?.occupiedByRef}.",
                        color = NeonError,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (occupancy?.isPeakHour == true) {
                    Text("Uwaga: wybrane okno przypada w godzinie szczytu.", color = NeonWc, fontSize = 10.5.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !hasConflict,
                onClick = {
                    val (sStart, sEnd) = slotBoundsForDay(dayOffset, selectedWindow)
                    onConfirm(selectedRamp, sStart, sEnd)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                modifier = Modifier.height(48.dp)
            ) { Text("REZERWUJ SLOT", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

private fun parsePlannedDateMillis(input: String): Long? {
    val clean = input.trim()
    if (clean.isBlank()) return null
    val patterns = listOf("dd.MM.yyyy HH:mm", "yyyy-MM-dd HH:mm", "dd.MM.yyyy")
    for (pattern in patterns) {
        val parsed = runCatching {
            SimpleDateFormat(pattern, Locale.getDefault()).apply { isLenient = false }.parse(clean)?.time
        }.getOrNull()
        if (parsed != null) return parsed
    }
    return null
}
