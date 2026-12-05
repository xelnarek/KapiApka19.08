package com.example.gate

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun GateDeliveriesTab(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    allUnits: List<GateUnit>,
    selectedDelivery: GateDelivery?,
    units: List<GateUnit>,
    photos: List<GatePhoto>,
    photosByDelivery: Map<String, List<GatePhoto>>,
    modeFilter: GateDeliveryModeFilter,
    onModeFilterChange: (GateDeliveryModeFilter) -> Unit,
    canReceive: Boolean,
    canModifyBlock: Boolean,
    busy: Boolean,
    scannedCodeInput: String,
    onScannedCodeConsumed: () -> Unit,
    onSelectDelivery: (GateDelivery) -> Unit,
    onCreateDelivery: (
        ref: String,
        kind: GateDeliveryKind,
        supplier: String,
        plannedUnits: Int,
        weightKg: Double?,
        alley: String,
        notes: String,
        plannedAt: Long?,
        ramp: String?,
        slotStart: Long?,
        slotEnd: Long?,
        principal: String,
        bookingRef: String,
        fileHbl: String,
        shipper: String,
        consignee: String,
        etd: String,
        originKind: String,
        adrUnCode: String?,
        sealNumbers: String
    ) -> Unit,
    onAssignDeliverySlot: (deliveryId: String, ramp: String, slotStart: Long, slotEnd: Long) -> Unit,
    onConfirmArrival: (deliveryId: String, ramp: String) -> Unit,
    onCloseDelivery: (deliveryId: String) -> Unit,
    onAddUnit: (
        deliveryId: String,
        code: String,
        type: String,
        len: Double?,
        wid: Double?,
        hei: Double?,
        origin: String,
        pkgCount: Int,
        grossKg: Double?,
        loc: String,
        seal: String?
    ) -> Unit,
    onRemoveUnit: (unitId: String) -> Unit,
    onBlockUnit: (GateUnit) -> Unit,
    onUnblockUnit: (GateUnit) -> Unit,
    onScanUnitCode: () -> Unit,
    onPhotoTileClick: (GatePhotoCategory) -> Unit,
    onOpenEditDossier: (GateDelivery) -> Unit,
    onOpenAdminReport: (GateDelivery) -> Unit,
    onOpenCirReport: (GateDelivery) -> Unit,
    onOpenAdrDialog: (GateDelivery) -> Unit,
    onOpenRelocateDialog: (GateDelivery) -> Unit,
    onOpenUnitSealDialog: (GateUnit) -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit,
    onInspectUnit: (GateUnit) -> Unit,
    onPrintUnitLabel: (GateUnit, GateDelivery) -> Unit
) {
    var showCreateForm by remember { mutableStateOf(false) }
    var newRef by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf(GateDeliveryKind.EXPORT) }
    var newSupplier by remember { mutableStateOf("") }
    var newPlannedUnits by remember { mutableStateOf("1") }
    var newWeight by remember { mutableStateOf("") }
    var newAlley by remember { mutableStateOf(GATE_STANDARD_ALLEYS.first()) }
    var newNotes by remember { mutableStateOf("") }
    var newRamp by remember { mutableStateOf(GATE_STANDARD_RAMPS.first()) }
    var newPrincipal by remember { mutableStateOf("") }
    var newBookingRef by remember { mutableStateOf("") }
    var newFileHbl by remember { mutableStateOf("") }
    var newShipper by remember { mutableStateOf("") }
    var newConsignee by remember { mutableStateOf("") }
    var newEtd by remember { mutableStateOf("") }
    var newOriginKind by remember { mutableStateOf("PIERWOTNE") }
    var newAdrUn by remember { mutableStateOf("") }
    var newSeals by remember { mutableStateOf("") }

    var unitCode by remember { mutableStateOf("") }
    var unitType by remember { mutableStateOf("PALETA") }
    var unitLen by remember { mutableStateOf("120") }
    var unitWid by remember { mutableStateOf("80") }
    var unitHei by remember { mutableStateOf("140") }
    var unitOrigin by remember { mutableStateOf("OBCE") }
    var unitPkgCount by remember { mutableStateOf("1") }
    var unitGrossKg by remember { mutableStateOf("") }
    var unitLocation by remember { mutableStateOf(selectedDelivery?.alley ?: GATE_STANDARD_ALLEYS.first()) }
    var unitSeal by remember { mutableStateOf("") }
    var arrivalRamp by remember(selectedDelivery?.id) {
        mutableStateOf(selectedDelivery?.ramp ?: GATE_STANDARD_RAMPS.first())
    }

    LaunchedEffect(scannedCodeInput) {
        if (scannedCodeInput.isNotBlank()) {
            unitCode = scannedCodeInput
            onScannedCodeConsumed()
        }
    }

    LaunchedEffect(selectedDelivery?.id, selectedDelivery?.alley) {
        if (selectedDelivery != null) {
            unitLocation = selectedDelivery.alley
        }
    }

    val filteredDeliveries = remember(deliveries, modeFilter) {
        when (modeFilter) {
            GateDeliveryModeFilter.ALL -> deliveries
            GateDeliveryModeFilter.EXPORT_CFS -> deliveries.filter { it.kind == GateDeliveryKind.EXPORT }
            GateDeliveryModeFilter.IMPORT_DEVANNING -> deliveries.filter { it.kind == GateDeliveryKind.IMPORT }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "deliveries_header") {
            GateSectionCard(
                title = "PRZESYŁKI EKSPORT / IMPORT (${filteredDeliveries.size})",
                accent = NeonZostaje,
                headerAction = if (canReceive) {
                    {
                        FilledTonalButton(
                            onClick = { showCreateForm = !showCreateForm },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("gate_toggle_new_delivery")
                        ) {
                            Icon(if (showCreateForm) Icons.Filled.Close else Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (showCreateForm) "UKRYJ" else "NOWA", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GateDeliveryModeFilter.entries.forEach { mf ->
                        GateChoiceButton(
                            label = mf.label,
                            selected = modeFilter == mf,
                            modifier = Modifier.weight(1f),
                            accent = NeonZostaje,
                            onClick = { onModeFilterChange(mf) }
                        )
                    }
                }

                AnimatedVisibility(visible = showCreateForm && canReceive) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(color = BorderDark)
                        Text("NOWA AWIZACJA PRZESYŁKI CFS", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateChoiceButton("EKSPORT (CFS)", newKind == GateDeliveryKind.EXPORT, Modifier.weight(1f), NeonZostaje) {
                                newKind = GateDeliveryKind.EXPORT
                            }
                            GateChoiceButton("IMPORT (DEVANNING)", newKind == GateDeliveryKind.IMPORT, Modifier.weight(1f), NeonB25) {
                                newKind = GateDeliveryKind.IMPORT
                            }
                        }
                        GateTextField(newRef, { newRef = it }, "Numer referencyjny / AWZ *", testTagName = "gate_new_del_ref")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(newSupplier, { newSupplier = it }, "Przewoźnik / Dostawca *", Modifier.weight(1f), testTagName = "gate_new_del_supplier")
                            GateTextField(newPrincipal, { newPrincipal = it }, "Zleceniodawca", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(newPlannedUnits, { newPlannedUnits = it }, "Planowane jedn. *", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                            GateTextField(newWeight, { newWeight = it }, "Waga brutto (kg)", Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                            GateTextField(newAlley, { newAlley = it }, "Strefa / alejka", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(newBookingRef, { newBookingRef = it }, "Booking / Ref", Modifier.weight(1f))
                            GateTextField(newFileHbl, { newFileHbl = it }, "Plik / HBL / T1", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(newShipper, { newShipper = it }, "Nadawca", Modifier.weight(1f))
                            GateTextField(newConsignee, { newConsignee = it }, "Odbiorca", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(newEtd, { newEtd = it }, "ETD (RRRR-MM-DD)", Modifier.weight(1f))
                            GateTextField(newSeals, { newSeals = it }, "Plomby", Modifier.weight(1f))
                            GateTextField(newAdrUn, { newAdrUn = it }, "ADR UN", Modifier.weight(1f))
                        }
                        GateTextField(newNotes, { newNotes = it }, "Uwagi operacyjne", singleLine = false)

                        Button(
                            onClick = {
                                val slotBounds = slotBoundsForDay(0, GATE_SLOT_WINDOWS[1])
                                onCreateDelivery(
                                    newRef.trim(),
                                    newKind,
                                    newSupplier.trim(),
                                    newPlannedUnits.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                    newWeight.replace(',', '.').toDoubleOrNull(),
                                    newAlley.trim().ifBlank { GATE_STANDARD_ALLEYS.first() },
                                    newNotes.trim(),
                                    System.currentTimeMillis(),
                                    newRamp,
                                    slotBounds.first,
                                    slotBounds.second,
                                    newPrincipal.trim(),
                                    newBookingRef.trim(),
                                    newFileHbl.trim(),
                                    newShipper.trim(),
                                    newConsignee.trim(),
                                    newEtd.trim(),
                                    newOriginKind,
                                    newAdrUn.trim().ifBlank { null },
                                    newSeals.trim()
                                )
                                newRef = ""
                                newSupplier = ""
                                newNotes = ""
                                showCreateForm = false
                            },
                            enabled = !busy && newRef.isNotBlank() && newSupplier.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("gate_create_delivery_submit")
                        ) {
                            Text("UTWÓRZ PRZESYŁKĘ", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }

        if (selectedDelivery != null) {
            item(key = "selected_delivery_${selectedDelivery.id}") {
                val weightSummary = remember(selectedDelivery, units) {
                    computeDeliveryCumulativeWeight(selectedDelivery, units)
                }
                GateSectionCard(
                    title = "${selectedDelivery.reference} • ${selectedDelivery.supplier}",
                    subtitle = "${selectedDelivery.kind.name} • Jednostki: ${selectedDelivery.actualUnits}/${selectedDelivery.plannedUnits} • Rampa: ${selectedDelivery.ramp ?: "—"}",
                    accent = NeonB25
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GateContainerZoneBadge(alleyLabel = selectedDelivery.alley)
                        GateCumulativeWeightBadge(weightSummary = weightSummary)
                        if (selectedDelivery.hasAdr) {
                            GlobalAdrDiamondBadge(modifier = Modifier.size(26.dp))
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Arrival / Close / Admin Actions
                    if (canReceive && selectedDelivery.closedAt == null) {
                        if (selectedDelivery.arrivedAt == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GATE_STANDARD_RAMPS.take(4).forEach { r ->
                                    GateChoiceButton(r, arrivalRamp == r, Modifier.weight(1f), NeonZostaje) {
                                        arrivalRamp = r
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onConfirmArrival(selectedDelivery.id, arrivalRamp) },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("POTWIERDŹ PRZYJAZD ($arrivalRamp)", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val b = slotBoundsForDay(0, GATE_SLOT_WINDOWS[2])
                                        onAssignDeliverySlot(selectedDelivery.id, arrivalRamp, b.first, b.second)
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("SLOT", fontSize = 11.sp)
                                }
                            }
                        } else {
                            // Add unit form
                            Text("REJESTRACJA JEDNOSTKI E-BRAMY", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GateTextField(
                                    value = unitCode,
                                    onValueChange = { unitCode = it },
                                    label = "Kod E-Bramy *",
                                    modifier = Modifier.weight(1f),
                                    testTagName = "gate_unit_code_input"
                                )
                                FilledIconButton(
                                    onClick = onScanUnitCode,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "Skanuj kod jednostki")
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GateTextField(unitType, { unitType = it }, "Typ", Modifier.weight(1f))
                                GateTextField(unitPkgCount, { unitPkgCount = it }, "Colli", Modifier.weight(0.7f), keyboardType = KeyboardType.Number)
                                GateTextField(unitGrossKg, { unitGrossKg = it }, "Waga kg", Modifier.weight(0.9f), keyboardType = KeyboardType.Decimal)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GateTextField(unitLen, { unitLen = it }, "Dł.", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                                GateTextField(unitWid, { unitWid = it }, "Szer.", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                                GateTextField(unitHei, { unitHei = it }, "Wys.", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GateTextField(unitLocation, { unitLocation = it }, "Strefa", Modifier.weight(1f))
                                GateTextField(unitSeal, { unitSeal = it }, "Plomba", Modifier.weight(1f))
                                GateTextField(unitOrigin, { unitOrigin = it }, "Pochodzenie", Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        onAddUnit(
                                            selectedDelivery.id,
                                            unitCode.trim(),
                                            unitType.trim().ifBlank { "PALETA" },
                                            unitLen.toDoubleOrNull(),
                                            unitWid.toDoubleOrNull(),
                                            unitHei.toDoubleOrNull(),
                                            unitOrigin.trim().ifBlank { "OBCE" },
                                            unitPkgCount.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                            unitGrossKg.replace(',', '.').toDoubleOrNull(),
                                            unitLocation.trim().ifBlank { selectedDelivery.alley },
                                            unitSeal.trim().ifBlank { null }
                                        )
                                        unitCode = ""
                                    },
                                    enabled = !busy && unitCode.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("DODAJ JEDNOSTKĘ", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                OutlinedButton(
                                    onClick = { onCloseDelivery(selectedDelivery.id) },
                                    enabled = !busy,
                                    border = BorderStroke(1.dp, NeonWc.copy(alpha = 0.65f)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonWc, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ZAMKNIJ", fontSize = 11.sp, color = NeonWc, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Dossier / CIR / ADR / Relocate / Report quick actions
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onOpenEditDossier(selectedDelivery) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("KARTOTEKA", fontSize = 10.sp)
                        }
                        OutlinedButton(
                            onClick = { onOpenRelocateDialog(selectedDelivery) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("STREFA", fontSize = 10.sp)
                        }
                        OutlinedButton(
                            onClick = { onOpenAdrDialog(selectedDelivery) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ADR", fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { onOpenCirReport(selectedDelivery) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("C.I.R.", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { onOpenAdminReport(selectedDelivery) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25, contentColor = DarkBackground),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("RAPORT 100%", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Categorized Photos Grid
                    Text("DOKUMENTACJA FOTO (${photos.size})", color = TextSecondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GatePhotoCategory.entries.forEach { cat ->
                            val count = photos.count { it.category == cat }
                            OutlinedButton(
                                onClick = { onPhotoTileClick(cat) },
                                border = BorderStroke(1.dp, if (count > 0) NeonZostaje else BorderDark),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = cat.label, modifier = Modifier.size(14.dp))
                                    Text("${cat.name.take(6)} ($count)", fontSize = 8.5.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                    if (photos.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            photos.take(4).forEach { ph ->
                                AssistChip(
                                    onClick = { onPreviewPhoto(ph) },
                                    label = { Text(ph.category.label.take(12), fontSize = 10.sp) }
                                )
                            }
                        }
                    }

                    // Delivery Units
                    if (units.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("JEDNOSTKI W PRZESYŁCE (${units.size})", color = TextSecondary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            units.forEach { u ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onInspectUnit(u) },
                                    color = SurfaceVariantDark,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, BorderDark)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(u.externalCode, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            Text(
                                                "${u.unitType} • ${u.location} • ${u.state.name}" +
                                                    (u.sealNumber.takeIf { it.isNotBlank() }?.let { " • Plomba: $it" } ?: ""),
                                                color = TextSecondary,
                                                fontSize = 10.sp
                                            )
                                        }
                                        IconButton(onClick = { onOpenUnitSealDialog(u) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edytuj plombę", tint = NeonB25)
                                        }
                                        IconButton(onClick = { onPrintUnitLabel(u, selectedDelivery) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Filled.Print, contentDescription = "Drukuj etykietę", tint = NeonZostaje)
                                        }
                                        if (canReceive && u.state == GateUnitState.IN_STAGING && selectedDelivery.closedAt == null) {
                                            IconButton(onClick = { onRemoveUnit(u.id) }, modifier = Modifier.size(48.dp)) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Usuń jednostkę", tint = NeonError)
                                            }
                                        } else if (canModifyBlock && u.state != GateUnitState.LOADED) {
                                            TextButton(onClick = {
                                                if (u.state == GateUnitState.BLOCKED) onUnblockUnit(u) else onBlockUnit(u)
                                            }) {
                                                Text(if (u.state == GateUnitState.BLOCKED) "ODBL." else "BLOK.", fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(filteredDeliveries, key = { it.id }) { delivery ->
            val isSelected = selectedDelivery?.id == delivery.id
            val timeliness = remember(delivery) { computeDeliveryTimeliness(delivery) }
            val delUnits = remember(allUnits, delivery.id) { allUnits.filter { it.deliveryId == delivery.id } }
            val photoCount = photosByDelivery[delivery.id]?.size ?: 0
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectDelivery(delivery) },
                color = if (isSelected) SurfaceVariantDark else SurfaceDark,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) NeonB25 else BorderDark)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(delivery.reference, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            if (delivery.hasAdr) GlobalAdrDiamondBadge(modifier = Modifier.size(20.dp))
                        }
                        Text(
                            "${delivery.supplier} • ${delivery.kind.name} • Strefa: ${delivery.alley} • Foto: $photoCount",
                            color = TextSecondary,
                            fontSize = 10.5.sp
                        )
                        Text(
                            "Jedn.: ${delUnits.size.coerceAtLeast(delivery.actualUnits)}/${delivery.plannedUnits} • ${timeliness.label}",
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                    }
                    GateStatusBadge(
                        text = when {
                            delivery.closedAt != null -> "ZAMKNIĘTA"
                            delivery.arrivedAt != null -> delivery.ramp ?: "NA RAMPIE"
                            else -> "OCZEKUJE"
                        },
                        color = when {
                            delivery.closedAt != null -> TextMuted
                            delivery.arrivedAt != null -> NeonZostaje
                            else -> NeonB25
                        }
                    )
                }
            }
        }
    }
}
