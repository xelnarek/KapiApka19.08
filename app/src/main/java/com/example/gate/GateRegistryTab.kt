package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun GateRegistryTab(
    viewMode: GateRegistryViewMode,
    onViewModeChange: (GateRegistryViewMode) -> Unit,
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    allUnits: List<GateUnit>,
    units: List<GateUnit>,
    photosByDelivery: Map<String, List<GatePhoto>>,
    searchQuery: String,
    unitFilter: GateUnitFilter,
    canModifyBlock: Boolean,
    busy: Boolean,
    zebraIp: String,
    onSearchQueryChange: (String) -> Unit,
    onUnitFilterChange: (GateUnitFilter) -> Unit,
    onScanForSearch: () -> Unit,
    onInspectUnit: (GateUnit) -> Unit,
    onSelectDelivery: (GateDelivery) -> Unit,
    onSelectDispatch: (GateDispatch) -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit,
    onBlockUnit: (GateUnit) -> Unit,
    onUnblockUnit: (GateUnit) -> Unit,
    onPrintUnitLabel: (GateUnit, GateDelivery?) -> Unit,
    onOpenPrinterConfig: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit
) {
    val deliveryById = remember(deliveries) { deliveries.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "registry_controls") {
            GateSectionCard(
                title = "STANY MAGAZYNOWE, SLOTY I KARTOTEKA E-BRAMY",
                accent = NeonB25,
                headerAction = {
                    IconButton(
                        onClick = onOpenPrinterConfig,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "Ustawienia drukarki Zebra", tint = NeonB25)
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GateRegistryViewMode.entries.forEach { mode ->
                        GateChoiceButton(
                            label = mode.label,
                            selected = viewMode == mode,
                            modifier = Modifier.weight(1f),
                            accent = NeonB25,
                            onClick = { onViewModeChange(mode) }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportCsv,
                        enabled = !busy,
                        border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("gate_export_csv_btn")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("EKSPORT CSV", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NeonZostaje)
                    }
                    OutlinedButton(
                        onClick = onExportPdf,
                        enabled = !busy,
                        border = BorderStroke(1.dp, NeonPaton.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("gate_export_pdf_btn")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = NeonPaton, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("RAPORT PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NeonPaton)
                    }
                }

                if (zebraIp.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Aktywna drukarka Zebra: $zebraIp", color = TextMuted, fontSize = 10.5.sp)
                }
            }
        }

        when (viewMode) {
            GateRegistryViewMode.STOCK_TABLE -> {
                item(key = "stock_table_section") {
                    GateWarehouseStockTable(
                        deliveries = deliveries,
                        allUnits = allUnits,
                        searchQuery = searchQuery,
                        onSearchQueryChange = onSearchQueryChange,
                        onSelectDelivery = onSelectDelivery
                    )
                }
            }

            GateRegistryViewMode.MOVEMENT_SCHEDULE -> {
                item(key = "movement_schedule_section") {
                    GateHourlyMovementSchedule(
                        deliveries = deliveries,
                        dispatches = dispatches,
                        allUnits = allUnits,
                        onSelectDelivery = onSelectDelivery,
                        onSelectDispatch = onSelectDispatch
                    )
                }
            }

            GateRegistryViewMode.UNIT_CARDS -> {
                item(key = "unit_search_card") {
                    GateSectionCard(title = "WYSZUKIWARKA JEDNOSTEK E-BRAMY (${units.size})", accent = NeonB25) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GateTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                label = "Kod E-Bramy / strefa / plomba",
                                modifier = Modifier.weight(1f),
                                testTagName = "gate_registry_search_input"
                            )
                            FilledIconButton(
                                onClick = onScanForSearch,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = "Skanuj kod do wyszukania")
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GateUnitFilter.entries.take(3).forEach { f ->
                                GateChoiceButton(
                                    label = f.label,
                                    selected = unitFilter == f,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onUnitFilterChange(f) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GateUnitFilter.entries.drop(3).forEach { f ->
                                GateChoiceButton(
                                    label = f.label,
                                    selected = unitFilter == f,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onUnitFilterChange(f) }
                                )
                            }
                        }
                    }
                }

                if (units.isEmpty()) {
                    item(key = "unit_cards_empty") {
                        GateSectionCard(title = "BRAK JEDNOSTEK") {
                            Text("Brak jednostek pasujących do aktualnego filtra.", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                } else {
                    items(units, key = { it.id }) { unit ->
                        val del = deliveryById[unit.deliveryId]
                        val delPhotos = photosByDelivery[unit.deliveryId].orEmpty()
                        val age = remember(unit) { computeStagingAge(unit) }
                        val stateColor = when (unit.state) {
                            GateUnitState.IN_STAGING -> NeonZostaje
                            GateUnitState.ASSIGNED_TO_LOAD -> NeonB25
                            GateUnitState.LOADED -> NeonPaton
                            GateUnitState.BLOCKED -> NeonError
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onInspectUnit(unit) },
                            color = SurfaceDark,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, stateColor.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        unit.externalCode,
                                        color = TextPrimary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp
                                    )
                                    GateStatusBadge(unit.state.name, stateColor)
                                }
                                Text(
                                    "Przesyłka: ${del?.reference ?: unit.deliveryId} • Typ: ${unit.unitType} • Colli: ${unit.packageCount}" +
                                        (unit.grossWeightKg?.let { " • Waga: ${formatGateWeightKg(it)} kg" } ?: ""),
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (unit.location.isNotBlank()) {
                                        GateContainerZoneBadge(alleyLabel = unit.location)
                                    }
                                    GateStagingAgeBadge(age)
                                    if (delPhotos.isNotEmpty()) {
                                        Surface(
                                            modifier = Modifier.clickable { onPreviewPhoto(delPhotos.first()) },
                                            color = NeonB25.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                "ZDJĘCIA: ${delPhotos.size}",
                                                color = NeonB25,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (!unit.blockedReason.isNullOrBlank()) {
                                    Text("Powód blokady: ${unit.blockedReason}", color = NeonError, fontSize = 11.sp)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onPrintUnitLabel(unit, del) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("ETYKIETA", fontSize = 11.sp)
                                    }
                                    if (canModifyBlock && unit.state != GateUnitState.LOADED) {
                                        if (unit.state == GateUnitState.BLOCKED) {
                                            Button(
                                                onClick = { onUnblockUnit(unit) },
                                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("ODBLOKUJ", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { onBlockUnit(unit) },
                                                border = BorderStroke(1.dp, NeonError.copy(alpha = 0.6f)),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Filled.Block, contentDescription = null, tint = NeonError, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("BLOKUJ", fontSize = 11.sp, color = NeonError)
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
}
