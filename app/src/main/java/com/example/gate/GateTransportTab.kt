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
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalShipping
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
internal fun GateTransportTab(
    transports: List<GateTransportVisit>,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    canReceive: Boolean,
    busy: Boolean,
    onCheckInTransport: (
        licensePlate: String,
        carrier: String,
        referenceNumber: String,
        deliveryId: String?,
        dispatchId: String?,
        notes: String
    ) -> Unit,
    onAssignTransportToRamp: (transportId: String, ramp: String, deliveryId: String?) -> Unit,
    onBlockTransport: (transportId: String, reason: String) -> Unit,
    onCheckOutTransport: (transportId: String) -> Unit,
    onMessage: (String) -> Unit
) {
    var filter by remember { mutableStateOf(GateTransportFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showCheckInDialog by remember { mutableStateOf(false) }
    var showForecast by remember { mutableStateOf(true) }
    var forecastDayOffset by remember { mutableIntStateOf(0) }
    var rampAssignTarget by remember { mutableStateOf<GateTransportVisit?>(null) }
    var blockTarget by remember { mutableStateOf<GateTransportVisit?>(null) }

    val nowMillis = System.currentTimeMillis()
    val forecastSlots = remember(deliveries, dispatches, forecastDayOffset) {
        computeForecastSlots(forecastDayOffset, deliveries, dispatches, nowMillis)
    }
    val nearestFreeSlot = remember(deliveries, dispatches) {
        findNearestFreeSlot(deliveries, dispatches, nowMillis)
    }

    val filteredTransports = remember(transports, filter, searchQuery) {
        transports.filter { t ->
            val matchesFilter = when (filter) {
                GateTransportFilter.ALL -> true
                // BLOCKED means access has been stopped, not that the vehicle has left.
                GateTransportFilter.ACTIVE -> isGateTransportOnSite(t.status)
                GateTransportFilter.AT_RAMP -> t.status == GateTransportStatus.AT_RAMP
                GateTransportFilter.COMPLETED -> t.status == GateTransportStatus.CHECKED_OUT
            }
            val q = searchQuery.trim().lowercase(Locale.getDefault())
            val matchesQuery = q.isBlank() ||
                t.licensePlate.lowercase(Locale.getDefault()).contains(q) ||
                t.carrier.lowercase(Locale.getDefault()).contains(q) ||
                t.referenceNumber.lowercase(Locale.getDefault()).contains(q) ||
                t.notes.lowercase(Locale.getDefault()).contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "gate_transport_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("TRANSPORT I FORECAST RAMP", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    Text("Rejestracja pojazdów i przewoźników, przydział ramp, godziny szczytu", color = TextSecondary, fontSize = 10.5.sp)
                }
                if (canReceive) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { showCheckInDialog = true },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonPaton, contentColor = DarkBackground),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("gate_check_in_transport_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("REJESTRUJ POJAZD", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }

        // Forecast & Peak Hours Card
        item(key = "gate_forecast_card") {
            GateSectionCard(
                title = "FORECAST — OBŁOŻENIE RAMP I SZCZYTY",
                subtitle = "Planowanie pracy ramp z wyprzedzeniem i najbliższy termin dla transportów bez awizacji.",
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
                            text = "Najbliższy wolny termin (spóźnione / bez awizacji): ${nearestFreeSlot.ramp} • ${formatSlotRange(nearestFreeSlot.startTime, nearestFreeSlot.endTime)}",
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
                                    val columns = GateLayoutBreakpoints.transportGridColumnCount(maxWidth.value)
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
        item(key = "gate_transport_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GateTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = "Szukaj tablicy rejestracyjnej, przewoźnika lub nr awizacji",
                    testTagName = "gate_transport_search_input"
                )
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val columns = GateLayoutBreakpoints.transportGridColumnCount(maxWidth.value)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GateTransportFilter.entries.chunked(columns).forEach { rowFilters ->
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

        // Transport Visits List
        if (filteredTransports.isEmpty()) {
            item(key = "gate_transport_empty") {
                GateSectionCard(title = "BRAK POJAZDÓW") {
                    Text("Brak transportów spełniających kryteria wyszukiwania.", color = TextMuted, fontSize = 11.sp)
                }
            }
        } else {
            items(filteredTransports, key = { it.id }) { visit ->
                GateTransportCard(
                    visit = visit,
                    deliveries = deliveries,
                    dispatches = dispatches,
                    canReceive = canReceive,
                    busy = busy,
                    nowMillis = nowMillis,
                    onAssignRamp = { rampAssignTarget = visit },
                    onBlock = { blockTarget = visit },
                    onCheckOut = { onCheckOutTransport(visit.id) }
                )
            }
        }
    }

    if (showCheckInDialog) {
        GateCheckInTransportDialog(
            deliveries = deliveries.filter { it.closedAt == null },
            dispatches = dispatches.filter { it.completedAt == null },
            onDismiss = { showCheckInDialog = false },
            onConfirm = { plate, carrier, refNum, delId, dispId, notes ->
                showCheckInDialog = false
                onCheckInTransport(plate, carrier, refNum, delId, dispId, notes)
            }
        )
    }

    if (rampAssignTarget != null) {
        GateAssignTransportRampDialog(
            visit = rampAssignTarget!!,
            deliveries = deliveries.filter { it.closedAt == null },
            onDismiss = { rampAssignTarget = null },
            onConfirm = { ramp, deliveryId ->
                val target = rampAssignTarget!!
                rampAssignTarget = null
                onAssignTransportToRamp(target.id, ramp, deliveryId)
            }
        )
    }

    if (blockTarget != null) {
        GateBlockTransportDialog(
            visit = blockTarget!!,
            onDismiss = { blockTarget = null },
            onConfirm = { reason ->
                val target = blockTarget!!
                blockTarget = null
                onBlockTransport(target.id, reason)
            }
        )
    }
}

@Composable
private fun GateTransportCard(
    visit: GateTransportVisit,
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
    val delivery = deliveries.firstOrNull { it.id == visit.deliveryId }
    val dispatch = dispatches.firstOrNull { it.id == visit.dispatchId }
    val dwellMin = (((visit.checkOutTime ?: nowMillis) - visit.checkInTime).coerceAtLeast(0L)) / 60_000L
    val dwellText = if (dwellMin >= 60) "${dwellMin / 60}h ${dwellMin % 60}m" else "$dwellMin min"

    val statusColor = when (visit.status) {
        GateTransportStatus.CHECKED_IN -> NeonB25
        GateTransportStatus.AT_RAMP -> NeonZostaje
        GateTransportStatus.CHECKED_OUT -> TextMuted
        GateTransportStatus.BLOCKED -> NeonError
    }

    val statusLabel = when (visit.status) {
        GateTransportStatus.CHECKED_IN -> "NA TERENIE (BRAMA)"
        GateTransportStatus.AT_RAMP -> "NA RAMPIE"
        GateTransportStatus.CHECKED_OUT -> "WYJECHAŁ"
        GateTransportStatus.BLOCKED -> "ZABLOKOWANY"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceDark)
            .border(
                1.dp,
                when (visit.status) {
                    GateTransportStatus.AT_RAMP -> NeonZostaje.copy(alpha = 0.55f)
                    GateTransportStatus.BLOCKED -> NeonError.copy(alpha = 0.6f)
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
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null, tint = NeonB25, modifier = Modifier.size(18.dp))
                    Text(
                        text = visit.licensePlate,
                        color = NeonB25,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                GateStatusBadge(statusLabel, statusColor)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = NeonPaton, modifier = Modifier.size(14.dp))
                    Text(
                        text = visit.carrier.ifBlank { "Przewoźnik niezdefiniowany" },
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (visit.referenceNumber.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ConfirmationNumber, contentDescription = null, tint = TextMuted, modifier = Modifier.size(13.dp))
                        Text(visit.referenceNumber, color = TextSecondary, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp)
                    }
                }
            }

            Text(
                text = "Wjazd: ${dateFmt.format(Date(visit.checkInTime))}" +
                    (visit.checkOutTime?.let { " • Wyjazd: ${dateFmt.format(Date(it))}" } ?: "") +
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

            if (visit.notes.isNotBlank()) {
                Text(
                    text = visit.notes,
                    color = if (visit.status == GateTransportStatus.BLOCKED) NeonError else TextSecondary,
                    fontSize = 10.5.sp
                )
            }

            if (canReceive && visit.status != GateTransportStatus.CHECKED_OUT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (visit.status == GateTransportStatus.CHECKED_IN) {
                        OutlinedButton(
                            onClick = onAssignRamp,
                            enabled = !busy,
                            border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gate_transport_assign_ramp_${visit.id}")
                        ) {
                            Icon(Icons.Filled.Warehouse, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("NA RAMPĘ", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                        }
                    }
                    if (visit.status != GateTransportStatus.BLOCKED) {
                        OutlinedButton(
                            onClick = onBlock,
                            enabled = !busy,
                            border = BorderStroke(1.dp, NeonWc.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gate_transport_block_${visit.id}")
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
                            .testTag("gate_transport_checkout_${visit.id}")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("WYJAZD", fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GateCheckInTransportDialog(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    onDismiss: () -> Unit,
    onConfirm: (
        licensePlate: String,
        carrier: String,
        referenceNumber: String,
        deliveryId: String?,
        dispatchId: String?,
        notes: String
    ) -> Unit
) {
    var licensePlate by remember { mutableStateOf("") }
    var carrier by remember { mutableStateOf("") }
    var referenceNumber by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var selectedDelId by remember { mutableStateOf<String?>(null) }
    var selectedDispId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rejestracja Pojazdu / Transportu", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GateTextField(
                    value = licensePlate,
                    onValueChange = { licensePlate = it },
                    label = "Nr rejestracyjny pojazdu (np. DW 12345) *",
                    testTagName = "gate_transport_plate_input"
                )
                GateTextField(
                    value = carrier,
                    onValueChange = { carrier = it },
                    label = "Przewoźnik / Firma transportowa *",
                    testTagName = "gate_transport_carrier_input"
                )
                GateTextField(
                    value = referenceNumber,
                    onValueChange = { referenceNumber = it },
                    label = "Nr awizacji / CMR / przepustki",
                    testTagName = "gate_transport_ref_input"
                )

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
                                    if (carrier.isBlank() && del.supplier.isNotBlank()) carrier = del.supplier
                                    if (referenceNumber.isBlank() && del.bookingRef.isNotBlank()) referenceNumber = del.bookingRef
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
                                    if (licensePlate.isBlank() && disp.vehicle.isNotBlank()) licensePlate = disp.vehicle
                                    if (carrier.isBlank() && disp.carrier.isNotBlank()) carrier = disp.carrier
                                    if (referenceNumber.isBlank() && disp.reference.isNotBlank()) referenceNumber = disp.reference
                                },
                                label = { Text("${disp.reference} (${disp.vehicle})", fontSize = 10.sp) }
                            )
                        }
                    }
                }

                GateTextField(notes, { notes = it }, "Uwagi transportowe", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                enabled = normalizeGateLicensePlate(licensePlate).isNotBlank() && carrier.isNotBlank(),
                onClick = { onConfirm(licensePlate, carrier, referenceNumber, selectedDelId, selectedDispId, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonPaton, contentColor = DarkBackground),
                modifier = Modifier.height(48.dp).testTag("gate_transport_save_checkin_btn")
            ) {
                Text("ZAPISZ WJAZD", fontWeight = FontWeight.Bold)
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
private fun GateAssignTransportRampDialog(
    visit: GateTransportVisit,
    deliveries: List<GateDelivery>,
    onDismiss: () -> Unit,
    onConfirm: (ramp: String, deliveryId: String?) -> Unit
) {
    var selectedRamp by remember { mutableStateOf(GATE_STANDARD_RAMPS.first()) }
    var selectedDeliveryId by remember { mutableStateOf(visit.deliveryId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("SKIERUJ POJAZD NA RAMPĘ", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${visit.licensePlate} • ${visit.carrier}", color = NeonZostaje, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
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
private fun GateBlockTransportDialog(
    visit: GateTransportVisit,
    onDismiss: () -> Unit,
    onConfirm: (reason: String) -> Unit
) {
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("ZABLOKUJ WJAZD POJAZDU", color = NeonError, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${visit.licensePlate} • ${visit.carrier}", color = TextPrimary, fontSize = 12.sp)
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
