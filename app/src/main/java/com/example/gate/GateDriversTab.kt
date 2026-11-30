package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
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
    onCheckOutDriver: (driverId: String) -> Unit,
    onMessage: (String) -> Unit
) {
    var filter by remember { mutableStateOf(GateDriverFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var showCheckInDialog by remember { mutableStateOf(false) }

    val filteredDrivers = remember(drivers, filter, searchQuery) {
        drivers.filter { d ->
            val matchesFilter = when (filter) {
                GateDriverFilter.ALL -> true
                GateDriverFilter.ACTIVE -> d.status == GateDriverStatus.CHECKED_IN || d.status == GateDriverStatus.AT_RAMP
                GateDriverFilter.AT_RAMP -> d.status == GateDriverStatus.AT_RAMP
                GateDriverFilter.COMPLETED -> d.status == GateDriverStatus.CHECKED_OUT
            }
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isBlank() ||
                d.name.lowercase().contains(q) ||
                d.company.lowercase().contains(q) ||
                d.licensePlate.lowercase().contains(q) ||
                d.badgeNumber.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("REJESTR KIEROWCÓW I WIZYT BRAMOWYCH", color = TextPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp)
                Text("Kontrola wjazdów, przepustek, tablic rejestracyjnych i czasu pobytu na terenie", color = TextSecondary, fontSize = 10.5.sp)
            }
            if (canReceive) {
                Button(
                    onClick = { showCheckInDialog = true },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPaton, contentColor = DarkBackground),
                    modifier = Modifier.height(44.dp).testTag("gate_check_in_driver_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("REJESTRUJ WAZ", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }

        // Search & Filter Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Szukaj kierowcy, firmy, tablicy...", color = TextMuted, fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonPaton,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                textStyle = LocalTextStyle.current.copy(fontSize = 12.sp)
            )
        }

        // Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GateDriverFilter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(f.label, fontSize = 10.5.sp) },
                    modifier = Modifier.height(36.dp)
                )
            }
        }

        // Drivers List
        if (filteredDrivers.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                GateSectionCard(title = "BRAK KIEROWCÓW") {
                    Text("Brak wizyt spełniających kryteria wyszukiwania.", color = TextMuted, fontSize = 11.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredDrivers, key = { it.id }) { driver ->
                    GateDriverCard(
                        driver = driver,
                        deliveries = deliveries,
                        dispatches = dispatches,
                        canReceive = canReceive,
                        busy = busy,
                        onCheckOut = { onCheckOutDriver(driver.id) }
                    )
                }
            }
        }
    }

    if (showCheckInDialog) {
        GateCheckInDriverDialog(
            deliveries = deliveries,
            dispatches = dispatches,
            onDismiss = { showCheckInDialog = false },
            onConfirm = { name, comp, plate, phone, badge, delId, dispId, notes ->
                showCheckInDialog = false
                onCheckInDriver(name, comp, plate, phone, badge, delId, dispId, notes)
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
    onCheckOut: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }
    val deliveryRef = deliveries.firstOrNull { it.id == driver.deliveryId }?.reference
    val dispatchRef = dispatches.firstOrNull { it.id == driver.dispatchId }?.reference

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
            .border(1.dp, if (driver.status == GateDriverStatus.AT_RAMP) NeonZostaje.copy(alpha = 0.5f) else BorderDark, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = NeonPaton, modifier = Modifier.size(18.dp))
                    Text(driver.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Box(
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                        .border(1.dp, statusColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(statusLabel, color = statusColor, fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                }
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Wejście: ${dateFmt.format(Date(driver.checkInTime))}" +
                            (driver.checkOutTime?.let { " • Wyjście: ${dateFmt.format(Date(it))}" } ?: ""),
                        color = TextMuted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    )
                    if (!deliveryRef.isNullOrBlank() || !dispatchRef.isNullOrBlank()) {
                        Text(
                            text = listOfNotNull(deliveryRef?.let { "Dostawa: $it" }, dispatchRef?.let { "Wydanie: $it" }).joinToString(" • "),
                            color = NeonZostaje,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (driver.badgeNumber.isNotBlank()) {
                        Text("Przepustka: #${driver.badgeNumber}", color = TextSecondary, fontSize = 10.sp)
                    }
                }

                if (canReceive && driver.status != GateDriverStatus.CHECKED_OUT) {
                    Button(
                        onClick = onCheckOut,
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark, contentColor = NeonError),
                        border = BorderStroke(1.dp, NeonError.copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(Icons.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(14.dp))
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
        title = { Text("Rejestracja Kierowcy / Wizyty Bramowej", color = TextPrimary, fontSize = 14.sp) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Imię i nazwisko kierowcy") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = company,
                    onValueChange = { company = it },
                    label = { Text("Firma przewozowa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = plate,
                    onValueChange = { plate = it },
                    label = { Text("Nr rejestracyjny pojazdu (np. DW 12345)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Nr telefonu kontaktowego") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = badge,
                    onValueChange = { badge = it },
                    label = { Text("Nr przepustki / ID wizyty") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Uwagi / Awizacja") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, company, plate, phone, badge, selectedDelId, selectedDispId, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonPaton, contentColor = DarkBackground)
            ) {
                Text("ZAPISZ WEJŚCIE", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj", color = TextSecondary)
            }
        },
        containerColor = SurfaceDark
    )
}
