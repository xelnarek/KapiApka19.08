package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun GateDriversTab(
    drivers: List<GateDriver>,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    canReceive: Boolean,
    busy: Boolean,
    onCheckInDriver: (name: String, company: String, plate: String, phone: String, badge: String, deliveryId: String?, dispatchId: String?, notes: String) -> Unit,
    onAssignDriverToRamp: (driverId: String, ramp: String, deliveryId: String?) -> Unit,
    onBlockDriver: (driverId: String, reason: String) -> Unit,
    onCheckOutDriver: (driverId: String) -> Unit,
    onMessage: (String) -> Unit
) {
    var filter by remember { mutableStateOf(GateDriverFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showCheckInDialog by remember { mutableStateOf(false) }
    var showForecast by remember { mutableStateOf(true) }
    var forecastDayOffset by remember { mutableIntStateOf(0) }
    var rampAssignTarget by remember { mutableStateOf<GateDriver?>(null) }
    var blockTarget by remember { mutableStateOf<GateDriver?>(null) }

    val nowMillis = System.currentTimeMillis()
    val forecastSlots = remember(deliveries, dispatches, forecastDayOffset) {
        computeForecastSlots(forecastDayOffset, deliveries, dispatches, nowMillis)
    }
    val nearestFreeSlot = remember(deliveries, dispatches) {
        findNearestFreeSlot(deliveries, dispatches, nowMillis)
    }

    val filteredDrivers = remember(drivers, filter, searchQuery) {
        drivers.filter { d ->
            val matchesFilter = when (filter) {
                GateDriverFilter.ALL -> true
                // BLOCKED means access has been stopped, not that the vehicle has left.
                GateDriverFilter.ACTIVE -> isGateDriverOnSite(d.status)
                GateDriverFilter.AT_RAMP -> d.status == GateDriverStatus.AT_RAMP
                GateDriverFilter.COMPLETED -> d.status == GateDriverStatus.CHECKED_OUT
            }
            val q = searchQuery.trim().lowercase(Locale.getDefault())
            val matchesQuery = q.isBlank() ||
                d.name.lowercase(Locale.getDefault()).contains(q) ||
                d.company.lowercase(Locale.getDefault()).contains(q) ||
                d.licensePlate.lowercase(Locale.getDefault()).contains(q) ||
                d.badgeNumber.lowercase(Locale.getDefault()).contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "gate_drivers_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("KIEROWCY I FORECAST RAMP", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    Text("Rejestr wizyt bramowych, przydział ramp, godziny szczytu", color = TextSecondary, fontSize = 10.5.sp)
                }
                if (canReceive) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { showCheckInDialog = true },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonPaton, contentColor = DarkBackground),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("gate_check_in_driver_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("REJESTRUJ WJAZD", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }

        // Forecast & Peak Hours Card (E-Brama "Forecast")
        item(key = "gate_forecast_card") {
            GateSectionCard(
                title = "FORECAST — OBŁOŻENIE RAMP I SZCZYTY",
                subtitle = "Planowanie pracy ramp z wyprzedzeniem i najbliższy termin dla kierowców bez awizacji.",
                accent = NeonB25,
                headerAction = {
                    IconButton(
                        onClick = { showForecast = !showForecast },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("gate_toggle_forecast_btn")
                    ) {
                        Icon(
                            imageVector = if (showForecast) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showForecast) "Zwiń Forecast" else "Rozwiń Forecast",
                            tint = NeonB25
                        )
                    }
                }
            ) {
                if (nearestFreeSlot != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(NeonZostaje.copy(alpha = 0.12f))
                            .border(1.dp, NeonZostaje.copy(alpha = 0.4f), RoundedCornerShape(9.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Najbliższy wolny termin (spóźnieni / bez awizacji): ${nearestFreeSlot.ramp} • ${formatSlotRange(nearestFreeSlot.startTime, nearestFreeSlot.endTime)}",
                            color = NeonZostaje,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (showForecast) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GateChoiceButton("DZIŚ", forecastDayOffset == 0, Modifier.weight(1f), NeonB25) {
                            forecastDayOffset = 0
                        }
                        GateChoiceButton("JUTRO", forecastDayOffset == 1, Modifier.weight(1f), NeonB10) {
                            forecastDayOffset = 1
                        }
                    }

                    val groupedByWindow = remember(forecastSlots) {
                        forecastSlots.groupBy { it.windowLabel }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        groupedByWindow.forEach { (windowLabel, slots) ->
                            val isPeak = slots.firstOrNull()?.isPeakHour == true
                            val busyCount = slots.count { !it.isFree }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(SurfaceInput)
                                    .border(
                                        1.dp,
                                        if (isPeak) NeonWc.copy(alpha = 0.6f) else BorderDark,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = windowLabel,
                                        color = TextPrimary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (isPeak) {
                                            GateStatusBadge("GODZINA SZCZYTU", NeonWc)
                                        }
                                        Text(
                                            text = "Zajęte: $busyCount/${GATE_STANDARD_RAMPS.size}",
                                            color = if (busyCount > 0) NeonB25 else TextMuted,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                    val columns = GateLayoutBreakpoints.driverGridColumnCount(maxWidth.value)
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        slots.chunked(columns).forEach { rowSlots ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                rowSlots.forEach { slot ->
                                                    val bg = if (slot.isFree) NeonZostaje.copy(alpha = 0.14f) else if (slot.isDelivery) NeonWc.copy(alpha = 0.18f) else NeonB10.copy(alpha = 0.18f)
                                                    val border = if (slot.isFree) NeonZostaje.copy(alpha = 0.5f) else if (slot.isDelivery) NeonWc.copy(alpha = 0.6f) else NeonB10.copy(alpha = 0.6f)
                                                    val fg = if (slot.isFree) NeonZostaje else if (slot.isDelivery) NeonWc else NeonB10
                                                    Column(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(bg)
                                                            .border(1.dp, border, RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                val info = if (slot.isFree) {
                                                                    "Rampa ${slot.ramp} wolna w oknie $windowLabel"
                                                                } else {
                                                                    "Rampa ${slot.ramp} ($windowLabel): ${slot.occupiedByRef} (${slot.plannedUnits} jedn.)"
                                                                }
                                                                onMessage(info)
                                                            }
                                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Text(
                                                            text = slot.ramp,
                                                            color = fg,
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.ExtraBold
                                                        )
                                                        Text(
                                                            text = if (slot.isFree) "WOLNA" else slot.occupiedByRef?.takeIf { it.isNotBlank() } ?: "ZAJĘTA",
                                                            color = fg,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                repeat(columns - rowSlots.size) {
                                                    Spacer(Modifier.weight(1f))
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
        }

        // Search & Filter Row
        item(key = "gate_drivers_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GateTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Szukaj kierowcy, firmy, tablicy lub przepustki",
                    testTagName = "gate_driver_search_input"
                )
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = GateLayoutBreakpoints.driverGridColumnCount(maxWidth.value)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GateDriverFilter.entries.chunked(columns).forEach { rowFilters ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowFilters.forEach { item ->
                                    FilterChip(
                                        selected = filter == item,
                                        onClick = { filter = item },
                                        label = {
                                            Text(
                                                item.label,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    )
                                }
                                repeat(columns - rowFilters.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Drivers List
        if (filteredDrivers.isEmpty()) {
            item(key = "gate_drivers_empty") {
                GateSectionCard(title = "BRAK KIEROWCÓW") {
                    Text("Brak wizyt spełniających kryteria wyszukiwania.", color = TextMuted, fontSize = 11.sp)
                }
            }
        } else {
            items(filteredDrivers, key = { it.id }) { driver ->
                GateDriverCard(
                    driver = driver,
                    deliveries = deliveries,
                    dispatches = dispatches,
                    canReceive = canReceive,
                    busy = busy,
                    nowMillis = nowMillis,
                    onAssignRamp = { rampAssignTarget = driver },
                    onBlock = { blockTarget = driver },
                    onCheckOut = { onCheckOutDriver(driver.id) }
                )
            }
        }
    }

    if (showCheckInDialog) {
        GateCheckInDriverDialog(
            deliveries = deliveries.filter { it.closedAt == null },
            dispatches = dispatches.filter { it.completedAt == null },
            onDismiss = { showCheckInDialog = false },
            onConfirm = { name, comp, plate, phone, badge, delId, dispId, notes ->
                showCheckInDialog = false
                onCheckInDriver(name, comp, plate, phone, badge, delId, dispId, notes)
            }
        )
    }

    if (rampAssignTarget != null) {
        GateAssignDriverRampDialog(
            driver = rampAssignTarget!!,
            deliveries = deliveries.filter { it.closedAt == null },
            onDismiss = { rampAssignTarget = null },
            onConfirm = { ramp, deliveryId ->
                val target = rampAssignTarget!!
                rampAssignTarget = null
                onAssignDriverToRamp(target.id, ramp, deliveryId)
            }
        )
    }

    if (blockTarget != null) {
        GateBlockDriverDialog(
            driver = blockTarget!!,
            onDismiss = { blockTarget = null },
            onConfirm = { reason ->
                val target = blockTarget!!
                blockTarget = null
                onBlockDriver(target.id, reason)
            }
        )
    }
}

@Composable
private fun GateDriverCard(
    driver: GateDriver,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    canReceive: Boolean,
    busy: Boolean,
    nowMillis: Long,
    onAssignRamp: () -> Unit,
    onBlock: () -> Unit,
    onCheckOut: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }
    val delivery = deliveries.firstOrNull { it.id == driver.deliveryId }
    val dispatch = dispatches.firstOrNull { it.id == driver.dispatchId }
    val dwellMin = (((driver.checkOutTime ?: nowMillis) - driver.checkInTime).coerceAtLeast(0L)) / 60_000L
    val dwellText = if (dwellMin >= 60) "${dwellMin / 60}h ${dwellMin % 60}m" else "$dwellMin min"

    val statusColor = when (driver.status) {
        GateDriverStatus.CHECKED_IN -> NeonB25
        GateDriverStatus.AT_RAMP -> NeonZostaje
        GateDriverStatus.CHECKED_OUT -> TextMuted
        GateDriverStatus.BLOCKED -> NeonError
    }

    val statusLabel = when (driver.status) {
        GateDriverStatus.CHECKED_IN -> "OBECNY (BRAMA)"
        GateDriverStatus.AT_RAMP -> "NA RAMPIE"
        GateDriverStatus.CHECKED_OUT -> "WYJECHAŁ"
        GateDriverStatus.BLOCKED -> "ZABLOKOWANY"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceDark)
            .border(
                1.dp,
                when (driver.status) {
                    GateDriverStatus.AT_RAMP -> NeonZostaje.copy(alpha = 0.55f)
                    GateDriverStatus.BLOCKED -> NeonError.copy(alpha = 0.6f)
                    else -> BorderDark
                },
                RoundedCornerShape(12.dp)
            )
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = NeonPaton, modifier = Modifier.size(18.dp))
                    Text(
                        text = driver.name,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                GateStatusBadge(statusLabel, statusColor)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = TextMuted, modifier = Modifier.size(14.dp))
                    Text(driver.company.ifBlank { "Przewoźnik niezdefiniowany" }, color = TextSecondary, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = NeonB25, modifier = Modifier.size(14.dp))
                    Text(driver.licensePlate, color = NeonB25, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }

            Text(
                text = "Wejście: ${dateFmt.format(Date(driver.checkInTime))}" +
                    (driver.checkOutTime?.let { " • Wyjście: ${dateFmt.format(Date(it))}" } ?: "") +
                    " • Pobyt: $dwellText",
                color = TextMuted,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp
            )

            if (delivery != null || dispatch != null) {
                Text(
                    text = listOfNotNull(
                        delivery?.let { "Dostawa: ${it.reference}${it.ramp?.let { r -> " ($r)" }.orEmpty()}" },
                        dispatch?.let { "Wydanie: ${it.reference}${it.ramp?.let { r -> " ($r)" }.orEmpty()}" }
                    ).joinToString(" • "),
                    color = NeonZostaje,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (driver.badgeNumber.isNotBlank() || driver.phone.isNotBlank()) {
                Text(
                    text = listOfNotNull(
                        driver.badgeNumber.takeIf { it.isNotBlank() }?.let { "Przepustka: #$it" },
                        driver.phone.takeIf { it.isNotBlank() }?.let { "Tel: $it" }
                    ).joinToString(" • "),
                    color = TextSecondary,
                    fontSize = 10.sp
                )
            }

            if (driver.notes.isNotBlank()) {
                Text(
                    text = driver.notes,
                    color = if (driver.status == GateDriverStatus.BLOCKED) NeonError else TextSecondary,
                    fontSize = 10.5.sp
                )
            }

            if (canReceive && driver.status != GateDriverStatus.CHECKED_OUT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (driver.status == GateDriverStatus.CHECKED_IN) {
                        OutlinedButton(
                            onClick = onAssignRamp,
                            enabled = !busy,
                            border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gate_driver_assign_ramp_${driver.id}")
                        ) {
                            Icon(Icons.Filled.Warehouse, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("NA RAMPĘ", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                    if (driver.status != GateDriverStatus.BLOCKED) {
                        OutlinedButton(
                            onClick = onBlock,
                            enabled = !busy,
                            border = BorderStroke(1.dp, NeonWc.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gate_driver_block_${driver.id}")
                        ) {
                            Icon(Icons.Filled.Block, contentDescription = null, tint = NeonWc, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("BLOKUJ", color = NeonWc, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                    Button(
                        onClick = onCheckOut,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark, contentColor = NeonError),
                        border = BorderStroke(1.dp, NeonError.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_driver_checkout_${driver.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("WYJŚCIE", fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GateCheckInDriverDialog(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, company: String, plate: String, phone: String, badge: String, deliveryId: String?, dispatchId: String?, notes: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var badge by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var selectedDelId by remember { mutableStateOf<String?>(null) }
    var selectedDispId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rejestracja Kierowcy / Wizyty Bramowej", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GateTextField(name, { name = it }, "Imię i nazwisko kierowcy *", testTagName = "gate_driver_name_input")
                GateTextField(company, { company = it }, "Firma przewozowa")
                GateTextField(plate, { plate = it }, "Nr rejestracyjny pojazdu (np. DW 12345) *", testTagName = "gate_driver_plate_input")
                GateTextField(phone, { phone = it }, "Nr telefonu kontaktowego")
                GateTextField(badge, { badge = it }, "Nr przepustki / ID wizyty")

                if (deliveries.isNotEmpty()) {
                    Text("Powiązana dostawa / awizacja:", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedDelId == null,
                            onClick = { selectedDelId = null },
                            label = { Text("Brak", fontSize = 10.sp) }
                        )
                        deliveries.take(12).forEach { del ->
                            FilterChip(
                                selected = selectedDelId == del.id,
                                onClick = {
                                    selectedDelId = if (selectedDelId == del.id) null else del.id
                                    if (company.isBlank() && del.supplier.isNotBlank()) company = del.supplier
                                },
                                label = { Text("${del.reference}${del.ramp?.let { " ($it)" }.orEmpty()}", fontSize = 10.sp) }
                            )
                        }
                    }
                }

                if (dispatches.isNotEmpty()) {
                    Text("Powiązane wydanie / załadunek:", color = NeonB10, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedDispId == null,
                            onClick = { selectedDispId = null },
                            label = { Text("Brak", fontSize = 10.sp) }
                        )
                        dispatches.take(12).forEach { disp ->
                            FilterChip(
                                selected = selectedDispId == disp.id,
                                onClick = {
                                    selectedDispId = if (selectedDispId == disp.id) null else disp.id
                                    if (plate.isBlank() && disp.vehicle.isNotBlank()) plate = disp.vehicle
                                },
                                label = { Text("${disp.reference} (${disp.vehicle})", fontSize = 10.sp) }
                            )
                        }
                    }
                }

                GateTextField(notes, { notes = it }, "Uwagi / Awizacja", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && plate.isNotBlank(),
                onClick = { onConfirm(name, company, plate, phone, badge, selectedDelId, selectedDispId, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonPaton, contentColor = DarkBackground),
                modifier = Modifier.height(48.dp).testTag("gate_driver_save_checkin_btn")
            ) {
                Text("ZAPISZ WEJŚCIE", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Anuluj", color = TextSecondary)
            }
        },
        containerColor = SurfaceDark
    )
}

@Composable
private fun GateAssignDriverRampDialog(
    driver: GateDriver,
    deliveries: List<GateDelivery>,
    onDismiss: () -> Unit,
    onConfirm: (ramp: String, deliveryId: String?) -> Unit
) {
    var selectedRamp by remember { mutableStateOf(GATE_STANDARD_RAMPS.first()) }
    var selectedDeliveryId by remember { mutableStateOf(driver.deliveryId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("SKIERUJ KIEROWCĘ NA RAMPĘ", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${driver.name} • ${driver.licensePlate}", color = NeonZostaje, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text("Wybierz rampę (1 kliknięcie):", color = TextSecondary, fontSize = 11.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GATE_STANDARD_RAMPS.forEach { ramp ->
                        FilterChip(
                            selected = selectedRamp == ramp,
                            onClick = { selectedRamp = ramp },
                            label = { Text(ramp, fontWeight = FontWeight.Bold, fontSize = 11.sp) }
                        )
                    }
                }
                if (deliveries.isNotEmpty()) {
                    Text("Powiąż z dostawą (opcjonalnie):", color = TextSecondary, fontSize = 11.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        deliveries.take(10).forEach { del ->
                            FilterChip(
                                selected = selectedDeliveryId == del.id,
                                onClick = { selectedDeliveryId = if (selectedDeliveryId == del.id) null else del.id },
                                label = { Text(del.reference, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedRamp, selectedDeliveryId) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                modifier = Modifier.height(48.dp)
            ) { Text("POTWIERDŹ RAMPĘ", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("Anuluj", color = TextMuted) }
        }
    )
}

@Composable
private fun GateBlockDriverDialog(
    driver: GateDriver,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit
) {
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("ZABLOKUJ WJAZD KIEROWCY", color = NeonError, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${driver.name} • ${driver.licensePlate}", color = TextPrimary, fontSize = 12.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Brak awizacji / szczyt", "Błędne dokumenty", "Uszkodzony pojazd").forEach { preset ->
                        AssistChip(
                            onClick = { reason = preset },
                            label = { Text(preset, fontSize = 10.sp) }
                        )
                    }
                }
                GateTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = "Powód blokady (min. 5 znaków)",
                    singleLine = false
                )
            }
        },
        confirmButton = {
            Button(
                enabled = reason.trim().length >= 5,
                onClick = { onConfirm(reason) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonError, contentColor = TextPrimary),
                modifier = Modifier.height(48.dp)
            ) { Text("ZABLOKUJ", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("Anuluj", color = TextMuted) }
        }
    )
}
