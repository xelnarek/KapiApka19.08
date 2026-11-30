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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val DeliveriesVioletLocation = Color(0xFFB388FF)

@Composable
internal fun GateDeliveriesTab(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    allUnits: List<GateUnit> = emptyList(),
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
        slotEndTime: Long?,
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
    onAssignDeliverySlot: (deliveryId: String, ramp: String, slotStartTime: Long, slotEndTime: Long) -> Unit,
    onConfirmArrival: (deliveryId: String, ramp: String) -> Unit,
    onCloseDelivery: (deliveryId: String) -> Unit,
    onAddUnit: (
        deliveryId: String,
        code: String,
        unitType: String,
        lengthCm: Double?,
        widthCm: Double?,
        heightCm: Double?,
        origin: String,
        packageCount: Int,
        grossWeightKg: Double?,
        location: String,
        sealNumber: String?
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
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var showCreateForm by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(GateDeliveryFilter.ALL) }
    var searchText by remember { mutableStateOf("") }
    var selectedPrincipal by remember { mutableStateOf<String?>(null) }
    var filterDayOffset by remember { mutableStateOf<Int?>(null) } // null = Wszystkie daty, 0 = Dzisiaj

    // Create delivery form state (with CFS fields)
    var kind by remember { mutableStateOf(GateDeliveryKind.EXPORT) }
    var reference by remember { mutableStateOf("") }
    var principal by remember { mutableStateOf("") }
    var bookingRef by remember { mutableStateOf("") }
    var fileHbl by remember { mutableStateOf("") }
    var shipper by remember { mutableStateOf("") }
    var consignee by remember { mutableStateOf("") }
    var etd by remember { mutableStateOf("") }
    var originKind by remember { mutableStateOf("PIERWOTNE") }
    var adrUnCode by remember { mutableStateOf("") }
    var sealNumbers by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var planned by remember { mutableStateOf("1") }
    var weight by remember { mutableStateOf("") }
    var alley by remember { mutableStateOf("ML-10") }
    var plannedDateText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var slotDayOffset by remember { mutableStateOf<Int?>(null) }
    var slotRamp by remember { mutableStateOf(GATE_STANDARD_RAMPS.first()) }
    var slotWindow by remember { mutableStateOf(GATE_SLOT_WINDOWS[1]) }

    // Receiving / unit registration state
    var ramp by remember(selectedDelivery?.id) { mutableStateOf(selectedDelivery?.ramp.orEmpty()) }
    var showAddPalletForm by remember(selectedDelivery?.id) { mutableStateOf(true) }
    var unitCode by remember { mutableStateOf("") }
    var unitType by remember { mutableStateOf("PALETA") }
    var length by remember { mutableStateOf("") }
    var width by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var unitOrigin by remember { mutableStateOf("OBCE") }
    var unitPackageCount by remember { mutableStateOf("1") }
    var unitWeight by remember { mutableStateOf("") }
    var unitLocation by remember(selectedDelivery?.id, selectedDelivery?.alley) {
        mutableStateOf(selectedDelivery?.alley.orEmpty())
    }
    var unitSeal by remember { mutableStateOf("") }

    var showCloseDialog by remember { mutableStateOf(false) }
    var showSlotDialog by remember { mutableStateOf(false) }

    LaunchedEffect(modeFilter) {
        when (modeFilter) {
            GateDeliveryModeFilter.EXPORT_CFS -> kind = GateDeliveryKind.EXPORT
            GateDeliveryModeFilter.IMPORT_DEVANNING -> kind = GateDeliveryKind.IMPORT
            GateDeliveryModeFilter.ALL -> Unit
        }
    }

    val forecastForCreate = remember(deliveries, dispatches, slotDayOffset) {
        slotDayOffset?.let { offset -> computeForecastSlots(offset, deliveries, dispatches) }.orEmpty()
    }
    val selectedCreateSlotOccupancy = remember(forecastForCreate, slotRamp, slotWindow) {
        forecastForCreate.firstOrNull { it.ramp == slotRamp && it.windowLabel == slotWindow.label }
    }

    LaunchedEffect(scannedCodeInput) {
        if (scannedCodeInput.isNotBlank()) {
            unitCode = scannedCodeInput
            showAddPalletForm = true
            onScannedCodeConsumed()
        }
    }

    val distinctPrincipals = remember(deliveries) {
        deliveries.mapNotNull { d ->
            (d.principal.ifBlank { d.supplier }).trim().takeIf { it.isNotBlank() }
        }.distinct().take(10)
    }

    val filterDateLabel = remember(filterDayOffset) {
        val offset = filterDayOffset ?: return@remember "Wszystkie daty"
        val cal = Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
            add(Calendar.DAY_OF_YEAR, offset)
        }
        val dateStr = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(cal.time)
        if (offset == 0) "Dzisiaj ($dateStr)" else dateStr
    }

    val filteredDeliveries = remember(deliveries, modeFilter, filter, searchText, selectedPrincipal, filterDayOffset) {
        val q = searchText.trim().lowercase(Locale.getDefault())
        val targetDayMillis = filterDayOffset?.let { offset ->
            Calendar.getInstance(Locale.forLanguageTag("pl-PL")).apply {
                add(Calendar.DAY_OF_YEAR, offset)
            }.timeInMillis
        }
        deliveries.filter { d ->
            val matchesMode = when (modeFilter) {
                GateDeliveryModeFilter.ALL -> true
                GateDeliveryModeFilter.EXPORT_CFS -> d.kind == GateDeliveryKind.EXPORT
                GateDeliveryModeFilter.IMPORT_DEVANNING -> d.kind == GateDeliveryKind.IMPORT
            }
            val matchesFilter = when (filter) {
                GateDeliveryFilter.ALL -> true
                GateDeliveryFilter.PENDING_ARRIVAL -> d.arrivedAt == null && d.closedAt == null
                GateDeliveryFilter.AT_RAMP -> d.arrivedAt != null && d.closedAt == null
                GateDeliveryFilter.CLOSED -> d.closedAt != null
            }
            val party = (d.principal.ifBlank { d.supplier }).trim()
            val matchesPrincipal = selectedPrincipal == null || party.equals(selectedPrincipal, ignoreCase = true)
            val matchesDay = targetDayMillis == null || isSameLocalDay(d.plannedAt ?: d.arrivedAt ?: d.createdAt, targetDayMillis)
            val matchesQuery = q.isBlank() ||
                d.reference.lowercase(Locale.getDefault()).contains(q) ||
                d.bookingRef.lowercase(Locale.getDefault()).contains(q) ||
                d.fileHbl.lowercase(Locale.getDefault()).contains(q) ||
                d.principal.lowercase(Locale.getDefault()).contains(q) ||
                d.supplier.lowercase(Locale.getDefault()).contains(q) ||
                d.alley.lowercase(Locale.getDefault()).contains(q) ||
                d.ramp.orEmpty().lowercase(Locale.getDefault()).contains(q)
            matchesMode && matchesFilter && matchesPrincipal && matchesDay && matchesQuery
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Mode Switcher: Wszystkie | Eksport (CFS) | Rozformowania Importowe
        item(key = "gate_deliveries_mode_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GateDeliveryModeFilter.entries.forEach { mode ->
                    val selected = modeFilter == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) NeonZostaje.copy(alpha = 0.18f) else Color.Transparent)
                            .border(1.dp, if (selected) NeonZostaje else Color.Transparent, RoundedCornerShape(9.dp))
                            .clickable { onModeFilterChange(mode) }
                            .padding(horizontal = 6.dp, vertical = 9.dp)
                            .testTag("gate_mode_${mode.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) NeonZostaje else TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. Create New CFS / Devanning Delivery Form
        if (canReceive) {
            item(key = "gate_create_delivery") {
                GateSectionCard(
                    title = "NOWA PRZESYŁKA CFS / AWIZACJA",
                    subtitle = "Zarejestruj Dostawę Eksportową (Booking/HBL) lub Rozformowanie Importowe.",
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
                            Text("DODAJ NOWĄ AWIZACJĘ / PRZESYŁKĘ CFS", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateChoiceButton("EKSPORT (CFS)", kind == GateDeliveryKind.EXPORT, Modifier.weight(1f), NeonZostaje) {
                                kind = GateDeliveryKind.EXPORT
                            }
                            GateChoiceButton("ROZFORMOWANIE IMP.", kind == GateDeliveryKind.IMPORT, Modifier.weight(1f), NeonB25) {
                                kind = GateDeliveryKind.IMPORT
                            }
                        }
                        GateTextField(reference, { reference = it }, "Numer przesyłki / awizacji *", testTagName = "gate_delivery_ref_input")
                        GateTextField(principal, { principal = it }, "Zleceniodawca (Spedycja / Klient)")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(bookingRef, { bookingRef = it }, "Booking", Modifier.weight(1f))
                            GateTextField(fileHbl, { fileHbl = it }, "File / HBL", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(shipper, { shipper = it }, "Nadawca", Modifier.weight(1f))
                            GateTextField(consignee, { consignee = it }, "Odbiorca", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(etd, { etd = it }, "ETD (opcj.)", Modifier.weight(1f))
                            GateTextField(
                                value = adrUnCode,
                                onValueChange = { adrUnCode = it.filter(Char::isDigit).take(4) },
                                label = "UN ADR (4 cyfry, opcj.)",
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateChoiceButton("PIERWOTNE", originKind == "PIERWOTNE", Modifier.weight(1f), NeonZostaje) { originKind = "PIERWOTNE" }
                            GateChoiceButton("OBCE", originKind == "OBCE", Modifier.weight(1f), NeonB25) { originKind = "OBCE" }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(supplier, { supplier = it }, "Przewoźnik / Transport", Modifier.weight(1f))
                            GateTextField(sealNumbers, { sealNumbers = it }, "Plomby (opcj.)", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateTextField(
                                value = planned,
                                onValueChange = { planned = it.filter(Char::isDigit) },
                                label = "Deklarowana ilość (szt.)",
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            GateTextField(
                                value = weight,
                                onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                label = "Waga brutto (kg)",
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                        GateTextField(
                            value = alley,
                            onValueChange = { alley = it.uppercase() },
                            label = "Alejka / Strefa kontenerowa (bez regałów, np. ML-10) *",
                            testTagName = "gate_delivery_alley_input"
                        )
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
                        val selectedZoneInfo = findGateAlleyZoneInfo(alley)
                        Text(
                            text = selectedZoneInfo?.let { "${it.title}: ${it.description}" }
                                ?: "Strefa posadzkowa kontenerowa (bez składowania regałowego) — załadunek w tym samym tygodniu.",
                            color = DeliveriesVioletLocation,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Text("Okno czasowe rampy (Forecast E-Bramy):", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = slotDayOffset == null, onClick = { slotDayOffset = null }, label = { Text("Bez slotu", fontSize = 10.sp) })
                            FilterChip(selected = slotDayOffset == 0, onClick = { slotDayOffset = 0 }, label = { Text("Dziś", fontSize = 10.sp) })
                            FilterChip(selected = slotDayOffset == 1, onClick = { slotDayOffset = 1 }, label = { Text("Jutro", fontSize = 10.sp) })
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
                                        label = { Text(if (isBusy) "$r (zaj.)" else r, fontSize = 10.sp, color = if (isBusy) NeonError else TextPrimary) }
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
                                        label = { Text(if (windowPeak) "${w.label} ★" else w.label, fontSize = 10.sp) }
                                    )
                                }
                            }
                            if (selectedCreateSlotOccupancy != null && !selectedCreateSlotOccupancy.isFree) {
                                Text(
                                    text = "Rampa $slotRamp w oknie ${slotWindow.label} zajęta przez ${selectedCreateSlotOccupancy.occupiedByRef}.",
                                    color = NeonError,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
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
                        val invalidAdr = adrUnCode.isNotBlank() && adrUnCode.length != 4
                        Button(
                            enabled = !busy && reference.isNotBlank() && alley.isNotBlank() && !slotConflict && !invalidAdr,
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
                                    bounds?.second,
                                    principal,
                                    bookingRef,
                                    fileHbl,
                                    shipper,
                                    consignee,
                                    etd,
                                    originKind,
                                    adrUnCode.takeIf { it.length == 4 },
                                    sealNumbers
                                )
                                reference = ""
                                principal = ""
                                bookingRef = ""
                                fileHbl = ""
                                shipper = ""
                                consignee = ""
                                etd = ""
                                adrUnCode = ""
                                sealNumbers = ""
                                supplier = ""
                                planned = "1"
                                weight = ""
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
                            Text("ZAPISZ PRZESYŁKĘ / AWIZACJĘ", fontWeight = FontWeight.ExtraBold, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }

        // 3. Filtrowanie + Delivery / Devanning List (Screenshot 6)
        item(key = "gate_delivery_list") {
            GateSectionCard(
                title = when (modeFilter) {
                    GateDeliveryModeFilter.IMPORT_DEVANNING -> "ROZFORMOWANIA IMPORTOWE (${filteredDeliveries.size}/${deliveries.count { it.kind == GateDeliveryKind.IMPORT }})"
                    GateDeliveryModeFilter.EXPORT_CFS -> "DOSTAWY EKSPORTOWE CFS (${filteredDeliveries.size}/${deliveries.count { it.kind == GateDeliveryKind.EXPORT }})"
                    GateDeliveryModeFilter.ALL -> "FILTROWANIE I PRZESYŁKI (${filteredDeliveries.size}/${deliveries.size})"
                },
                subtitle = "Filtruj po Zleceniodawcy, Bookingu, HBL, Statusie i dacie operacji.",
                headerAction = {
                    Icon(Icons.Filled.FilterList, contentDescription = null, tint = NeonB25, modifier = Modifier.size(18.dp))
                }
            ) {
                GateTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    label = "Szukaj: ID przesyłki, Booking, HBL, Zleceniodawca, lokacja (ML-10)"
                )

                // Date Selector Row (< | Wszystkie daty / Dzisiaj | >)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { filterDayOffset = (filterDayOffset ?: 0) - 1 },
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Poprzedni dzień", tint = TextPrimary)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceInput)
                            .border(1.dp, if (filterDayOffset != null) NeonZostaje else BorderDark, RoundedCornerShape(10.dp))
                            .clickable {
                                filterDayOffset = if (filterDayOffset == null) 0 else null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = filterDateLabel,
                            color = if (filterDayOffset != null) NeonZostaje else TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedButton(
                        onClick = { filterDayOffset = (filterDayOffset ?: 0) + 1 },
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Następny dzień", tint = TextPrimary)
                    }
                }

                // Zleceniodawca quick chips
                if (distinctPrincipals.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedPrincipal == null,
                            onClick = { selectedPrincipal = null },
                            label = { Text("Zleceniodawca: Wszyscy", fontSize = 10.sp) }
                        )
                        distinctPrincipals.forEach { p ->
                            FilterChip(
                                selected = selectedPrincipal.equals(p, ignoreCase = true),
                                onClick = { selectedPrincipal = if (selectedPrincipal.equals(p, ignoreCase = true)) null else p },
                                label = { Text(p, fontSize = 10.sp, maxLines = 1) }
                            )
                        }
                    }
                }

                // Status chips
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
                            modifier = Modifier.height(40.dp)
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
                        Text("Brak przesyłek spełniających kryteria", color = TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        Text("Dodaj nową przesyłkę CFS albo wyczyść filtry.", color = TextMuted, fontSize = 11.sp)
                    }
                } else {
                    val unitsByDelivery = remember(allUnits) { allUnits.groupBy { it.deliveryId } }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filteredDeliveries.forEach { d ->
                            val isSelected = selectedDelivery?.id == d.id
                            val deliveryPhotos = photosByDelivery[d.id].orEmpty()
                            val deliveryUnits = unitsByDelivery[d.id].orEmpty()
                            val weightSummary = remember(d, deliveryUnits) {
                                computeDeliveryCumulativeWeight(d, deliveryUnits)
                            }

                            if (modeFilter == GateDeliveryModeFilter.IMPORT_DEVANNING || (d.kind == GateDeliveryKind.IMPORT && deliveryPhotos.isNotEmpty())) {
                                GateImportDevanningHeroCard(
                                    delivery = d,
                                    deliveryUnits = deliveryUnits,
                                    deliveryPhotos = deliveryPhotos,
                                    isSelected = isSelected,
                                    onClick = { onSelectDelivery(d) },
                                    onPreviewPhoto = onPreviewPhoto
                                )
                            } else {
                                val sla = computeDeliveryTimeliness(d)
                                val (statusText, statusColor) = when {
                                    d.reportSentAt != null -> "RAPORT 100%" to NeonZostaje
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
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (d.hasAdr) {
                                                GlobalAdrDiamondBadge(modifier = Modifier.size(24.dp))
                                            }
                                            Text(
                                                text = "${d.kind.name} • ${d.reference}",
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        GateStatusBadge(statusText, statusColor)
                                    }
                                    val partyLine = buildString {
                                        append((d.principal.ifBlank { d.supplier }).ifBlank { "Brak zleceniodawcy" })
                                        if (d.bookingRef.isNotBlank()) append(" • Booking: ${d.bookingRef}")
                                        if (d.fileHbl.isNotBlank()) append(" • HBL: ${d.fileHbl}")
                                    }
                                    Text(partyLine, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Palety: ${d.actualUnits} / Plan: ${d.plannedUnits}",
                                            color = if (d.actualUnits != d.plannedUnits && d.closedAt != null) NeonWc else NeonZostaje,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val weightLabel = when {
                                            weightSummary.weighedUnitsCount > 0 ->
                                                "Suma: ${formatGateWeightKg(weightSummary.unitsGrossWeightSumKg)} kg (${weightSummary.weighedUnitsCount}/${weightSummary.totalUnitsCount})"
                                            d.grossWeightKg != null ->
                                                "Dekl.: ${formatGateWeightKg(d.grossWeightKg)} kg"
                                            else -> "Waga: —"
                                        }
                                        Text(
                                            text = "Alejka: ${d.alley} • $weightLabel",
                                            color = DeliveriesVioletLocation,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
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
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Selected Shipment Dossier + 9-Tile Navigation + Ramp Arrival + Palety/opakowania
        if (selectedDelivery != null) {
            val isClosed = selectedDelivery.closedAt != null
            item(key = "gate_selected_delivery_ops_${selectedDelivery.id}") {
                GateSectionCard(
                    title = if (selectedDelivery.kind == GateDeliveryKind.EXPORT) "DOSTAWA EKSPORTOWA • ${selectedDelivery.reference}" else "ROZFORMOWANIE IMPORTOWE • ${selectedDelivery.reference}",
                    subtitle = "Czas obsługi: ${formatHandlingDuration(selectedDelivery.arrivedAt ?: selectedDelivery.createdAt, selectedDelivery.closedAt)}",
                    accent = NeonZostaje,
                    headerAction = {
                        GateStatusBadge(
                            text = when {
                                selectedDelivery.reportSentAt != null -> "RAPORT 100%"
                                isClosed -> "ZAMKNIĘTA"
                                selectedDelivery.arrivedAt != null -> "W TRAKCIE"
                                else -> "OCZEKUJE"
                            },
                            color = if (selectedDelivery.reportSentAt != null || selectedDelivery.arrivedAt != null) NeonZostaje else NeonWc
                        )
                    }
                ) {
                    // Ramp & Arrival Confirmation Strip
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
                        Text(
                            "Potwierdź podstawienie auta na rampę, aby odblokować rejestrację palet i zdjęcia.",
                            color = NeonWc,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (canReceive && !isClosed) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
                    } else {
                        Text(
                            "Przyjazd: ${formatGateDateTime(selectedDelivery.arrivedAt)} • Rampa: ${selectedDelivery.ramp ?: "—"}",
                            color = NeonZostaje,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Kartoteka Przesyłki + 9 Action Tiles
                    GateShipmentDossierAndNavSection(
                        delivery = selectedDelivery,
                        units = units,
                        photos = photos,
                        dispatches = dispatches,
                        canEdit = canReceive,
                        busy = busy,
                        onEditDossier = { onOpenEditDossier(selectedDelivery) },
                        onPhotoTileClick = onPhotoTileClick,
                        onOpenAdminReport = { onOpenAdminReport(selectedDelivery) },
                        onOpenCirReport = { onOpenCirReport(selectedDelivery) },
                        onFocusAddPallet = {
                            showAddPalletForm = true
                            coroutineScope.launch {
                                runCatching { listState.animateScrollToItem(listState.layoutInfo.totalItemsCount - 1) }
                            }
                        },
                        onOpenAdrDialog = { onOpenAdrDialog(selectedDelivery) },
                        onOpenRelocateDialog = { onOpenRelocateDialog(selectedDelivery) },
                        onPreviewPhoto = onPreviewPhoto
                    )

                    if (photos.isNotEmpty()) {
                        HorizontalDivider(color = BorderDark)
                        Text("GALERIA ZDJĘĆ PRZESYŁKI (${photos.size})", color = NeonB25, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(photos, key = { it.id }) { photo ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    GatePhotoThumbnail(
                                        photo = photo,
                                        modifier = Modifier.size(78.dp),
                                        onClick = { onPreviewPhoto(photo) }
                                    )
                                    Text(photo.category.label, color = TextMuted, fontSize = 8.5.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = BorderDark)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PALETY / OPAKOWANIA (${units.size})",
                                color = NeonZostaje,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "1 kod E-Bramy = 1 paleta lub karton • bez regałów",
                                color = TextMuted,
                                fontSize = 9.5.sp
                            )
                        }
                        if (canReceive && !isClosed && selectedDelivery.arrivedAt != null) {
                            TextButton(
                                onClick = { showAddPalletForm = !showAddPalletForm },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = if (showAddPalletForm) "ZWIŃ FORMULARZ" else "+ DODAJ PALETĘ",
                                    color = NeonB25,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Add Pallet / Unit Form
                    if (canReceive && !isClosed && selectedDelivery.arrivedAt != null && showAddPalletForm) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(DarkBackgroundElevated)
                                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GateTextField(
                                    value = unitCode,
                                    onValueChange = { unitCode = it },
                                    label = "Kod palety / E-Bramy (np. 0001596257)",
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
                                listOf("PALETA", "KARTON", "Brak").forEach { option ->
                                    GateChoiceButton(
                                        label = if (option == "Brak") "TYP: BRAK" else option,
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
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GateTextField(
                                    value = unitPackageCount,
                                    onValueChange = { unitPackageCount = it.filter(Char::isDigit) },
                                    label = "Ilość opakowań",
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                                GateTextField(
                                    value = unitWeight,
                                    onValueChange = { unitWeight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                    label = "Waga brutto (kg)",
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GateTextField(
                                    value = unitLocation,
                                    onValueChange = { unitLocation = it.uppercase() },
                                    label = "Lokacja (np. ML-10)",
                                    modifier = Modifier.weight(1f)
                                )
                                GateTextField(
                                    value = unitSeal,
                                    onValueChange = { unitSeal = it },
                                    label = "Plomba (opcj.)",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GateChoiceButton("POCH.: OBCE", unitOrigin == "OBCE", Modifier.weight(1f), NeonB25) { unitOrigin = "OBCE" }
                                GateChoiceButton("POCH.: PIERWOTNE", unitOrigin == "PIERWOTNE", Modifier.weight(1f), NeonZostaje) { unitOrigin = "PIERWOTNE" }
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
                                        height.replace(',', '.').toDoubleOrNull(),
                                        unitOrigin,
                                        unitPackageCount.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                                        unitWeight.replace(',', '.').toDoubleOrNull(),
                                        unitLocation.ifBlank { selectedDelivery.alley },
                                        unitSeal.trim().ifBlank { null }
                                    )
                                    unitCode = ""
                                    length = ""
                                    width = ""
                                    height = ""
                                    unitWeight = ""
                                    unitSeal = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("gate_add_unit_button")
                            ) {
                                Text("ZAREJESTRUJ PALETĘ / OPAKOWANIE", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                        }
                    }

                    // Palety / opakowania Unit Cards (Screenshot 1)
                    if (units.isEmpty()) {
                        Text("Brak zarejestrowanych palet / opakowań dla tej przesyłki.", color = TextMuted, fontSize = 11.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            units.forEach { u ->
                                GateCfsPalletUnitCard(
                                    unit = u,
                                    delivery = selectedDelivery,
                                    canEdit = canReceive,
                                    canModifyBlock = canModifyBlock,
                                    isDeliveryClosed = isClosed,
                                    onInspectUnit = { onInspectUnit(u) },
                                    onOpenSealDialog = { onOpenUnitSealDialog(u) },
                                    onPrintLabel = { onPrintUnitLabel(u, selectedDelivery) },
                                    onToggleBlock = { if (u.state == GateUnitState.BLOCKED) onUnblockUnit(u) else onBlockUnit(u) },
                                    onRemoveStagingUnit = { onRemoveUnit(u.id) }
                                )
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
                            Text("ZAMKNIJ PRZYJĘCIE / ROZFORMOWANIE", color = NeonWc, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    } else if (selectedDelivery.closedAt != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                            Text(
                                "Zakończono obsługę ${formatGateDateTime(selectedDelivery.closedAt)}",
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
            title = { Text("ZAMKNĄĆ PRZESYŁKĘ?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Przesyłka ${selectedDelivery.reference}: przyjęto ${selectedDelivery.actualUnits} z ${selectedDelivery.plannedUnits} deklarowanych jednostek.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    if (diff != 0) {
                        Text(
                            "Uwaga: wykryto rozbieżność ilościową (${if (diff > 0) "+$diff" else "$diff"} szt.).",
                            color = NeonWc,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (selectedDelivery.kind == GateDeliveryKind.EXPORT && selectedDelivery.reportSentAt == null) {
                        Text(
                            "Pamiętaj: po zamknięciu wyślij jeszcze 'Dane raportu (100%)' do administracji / klienta, aby usunąć alert EX.",
                            color = NeonB25,
                            fontSize = 11.sp
                        )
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
                            label = { Text(if (busyOther) "$r (zaj.)" else r, fontSize = 10.sp, color = if (busyOther) NeonError else TextPrimary) }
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
                    Text("Konflikt: rampa zajęta przez ${occupancy?.occupiedByRef}.", color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
