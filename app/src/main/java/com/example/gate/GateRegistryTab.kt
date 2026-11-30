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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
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
internal fun GateRegistryTab(
    deliveries: List<GateDelivery>,
    units: List<GateUnit>,
    searchQuery: String,
    unitFilter: GateUnitFilter,
    busy: Boolean,
    zebraIp: String,
    onSearchQueryChange: (String) -> Unit,
    onUnitFilterChange: (GateUnitFilter) -> Unit,
    onScanForSearch: () -> Unit,
    onInspectUnit: (GateUnit) -> Unit,
    onPrintUnitLabel: (GateUnit, GateDelivery?) -> Unit,
    onOpenPrinterConfig: () -> Unit,
    onExportCsv: () -> Unit
) {
    val deliveryMap = remember(deliveries) { deliveries.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "gate_registry_controls") {
            GateSectionCard(
                title = "WYSZUKIWARKA KODÓW E-BRAMY (${units.size})",
                subtitle = "Znajdź dowolną paletę lub karton bez otwierania dostawy. Kliknij pozycję, aby zobaczyć pełny ślad.",
                accent = NeonB25
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GateTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = "Szukaj: kod E-Bramy, dostawa, dostawca, alejka",
                        modifier = Modifier.weight(1f),
                        testTagName = "gate_registry_search_input"
                    )
                    IconButton(
                        onClick = onScanForSearch,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NeonZostaje.copy(alpha = 0.16f))
                            .border(1.dp, NeonZostaje.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                            .testTag("gate_registry_scan_search_button")
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "Skanuj kod do wyszukania", tint = NeonZostaje)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GateUnitFilter.entries.forEach { item ->
                        FilterChip(
                            selected = unitFilter == item,
                            onClick = { onUnitFilterChange(item) },
                            label = { Text(item.label, fontSize = 10.5.sp) },
                            modifier = Modifier.height(38.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = onExportCsv,
                        border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_export_csv_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("EKSPORT CSV", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenPrinterConfig,
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_zebra_config_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (zebraIp.isNotBlank()) "ZEBRA $zebraIp" else "KONFIG. ZEBRA",
                            color = NeonB25,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }

        if (units.isEmpty()) {
            item(key = "gate_registry_empty") {
                GateSectionCard(title = "BRAK WYNIKÓW") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(28.dp))
                        Text("Nie znaleziono jednostek w rejestrze GATE", color = TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        Text("Wpisz lub zeskanuj kod E-Bramy albo zmień filtr statusu.", color = TextMuted, fontSize = 11.sp)
                    }
                }
            }
        } else {
            items(units, key = { it.id }) { unit ->
                val delivery = deliveryMap[unit.deliveryId]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .clickable { onInspectUnit(unit) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(unit.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 13.sp)
                        Text(
                            text = "${unit.unitType} • Dostawa: ${delivery?.reference ?: unit.deliveryId.take(8)} • Strefa: ${delivery?.alley ?: "—"}",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "Wymiary: ${formatUnitDimensions(unit)} • Przyjęto: ${formatGateTimeShort(unit.createdAt)}",
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GateStatusBadge(gateUnitStateLabel(unit.state), gateUnitStateColor(unit.state))
                        IconButton(
                            onClick = { onPrintUnitLabel(unit, delivery) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = "Drukuj etykietę Zebra", tint = NeonB25, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
