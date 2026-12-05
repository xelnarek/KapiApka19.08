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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

private val RegistryVioletLocation = Color(0xFFB388FF)

@Composable
internal fun GateRegistryTab(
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
    val deliveryMap = remember(deliveries) { deliveries.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 3-Way View Switcher: Stany magazynowe | Harmonogram ruchów | Kartoteka E-Bramy
        item(key = "gate_registry_mode_switcher") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GateRegistryViewMode.entries.forEach { mode ->
                        val selected = viewMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) NeonB25.copy(alpha = 0.18f) else Color.Transparent)
                                .border(1.dp, if (selected) NeonB25 else Color.Transparent, RoundedCornerShape(9.dp))
                                .clickable { onViewModeChange(mode) }
                                .padding(horizontal = 6.dp, vertical = 9.dp)
                                .testTag("gate_registry_mode_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) NeonB25 else TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Export CSV / PDF / Zebra quick bar available across all views
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = onExportCsv,
                        border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_export_csv_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CSV", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                    }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = onExportPdf,
                        border = BorderStroke(1.dp, NeonWc.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_export_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, tint = NeonWc, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("RAPORT PDF", color = NeonWc, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenPrinterConfig,
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("gate_zebra_config_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, tint = NeonB25, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (zebraIp.isNotBlank()) "ZEBRA" else "IP ZEBRA",
                            color = NeonB25,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        when (viewMode) {
            GateRegistryViewMode.STOCK_TABLE -> {
                item(key = "gate_stock_table_section") {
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
                item(key = "gate_hourly_schedule_section") {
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
                item(key = "gate_registry_controls") {
                    GateSectionCard(
                        title = "KARTOTEKA I WYSZUKIWARKA E-BRAMY (${units.size})",
                        subtitle = "Miniatury zdjęć dostaw, plomby, lokacje (ML-10), alerty składowania i kwarantanna.",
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
                                label = "Szukaj: kod E-Bramy, przesyłka, Booking, HBL, plomba, ML-10",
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
                                    modifier = Modifier.heightIn(min = 48.dp)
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
                                Text("Nie znaleziono jednostek w rejestrze KapiKluska Global", color = TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                Text("Wpisz lub zeskanuj kod E-Bramy albo zmień filtr statusu.", color = TextMuted, fontSize = 11.sp)
                            }
                        }
                    }
                } else {
                    items(units, key = { it.id }) { unit ->
                        val delivery = deliveryMap[unit.deliveryId]
                        val deliveryPhotos = photosByDelivery[unit.deliveryId].orEmpty()
                        val leadPhoto = deliveryPhotos.firstOrNull()
                        val stagingAge = remember(unit) { computeStagingAge(unit) }
                        val deliverySla = remember(delivery) { delivery?.let { computeDeliveryTimeliness(it) } }
                        val locLabel = unit.location.ifBlank { delivery?.alley.orEmpty() }.ifBlank { "—" }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceDark)
                                .border(
                                    1.dp,
                                    if (unit.state == GateUnitState.BLOCKED) NeonError.copy(alpha = 0.55f) else BorderDark,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onInspectUnit(unit) }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GatePhotoThumbnail(
                                photo = leadPhoto,
                                extraCount = (deliveryPhotos.size - 1).coerceAtLeast(0),
                                modifier = Modifier.size(56.dp),
                                onClick = if (leadPhoto != null) {
                                    { onPreviewPhoto(leadPhoto) }
                                } else null
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(unit.externalCode, color = NeonZostaje, style = AwbMonoStyle, fontSize = 13.sp)
                                    Text(
                                        text = locLabel,
                                        color = RegistryVioletLocation,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.5.sp
                                    )
                                }
                                Text(
                                    text = "${unit.unitType} • Przes.: ${delivery?.reference ?: unit.deliveryId.take(8)} • Poch.: ${unit.origin}",
                                    color = TextSecondary,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${unit.formatDimensionsStar() ?: formatUnitDimensions(unit)} • Plomba: ${unit.sealNumber.ifBlank { "brak" }}",
                                    color = TextMuted,
                                    fontSize = 10.sp
                                )
                                if (unit.state == GateUnitState.BLOCKED && !unit.blockedReason.isNullOrBlank()) {
                                    Text(
                                        text = "Kwarantanna: ${unit.blockedReason}",
                                        color = NeonError,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (unit.state == GateUnitState.IN_STAGING && stagingAge.label.isNotBlank()) {
                                        GateStagingAgeBadge(stagingAge)
                                    }
                                    if (deliverySla != null && (deliverySla.status == GateSlaStatus.DELAYED || deliverySla.status == GateSlaStatus.OVERDUE_WAITING)) {
                                        GateDeliverySlaBadge(deliverySla)
                                    }
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                GateStatusBadge(gateUnitStateLabel(unit.state), gateUnitStateColor(unit.state))
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (canModifyBlock && unit.state != GateUnitState.LOADED) {
                                        val isBlocked = unit.state == GateUnitState.BLOCKED
                                        IconButton(
                                            onClick = { if (isBlocked) onUnblockUnit(unit) else onBlockUnit(unit) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                                contentDescription = if (isBlocked) "Odblokuj jednostkę" else "Zablokuj jednostkę",
                                                tint = if (isBlocked) NeonZostaje else NeonError,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onPrintUnitLabel(unit, delivery) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Print, contentDescription = "Drukuj etykietę Zebra", tint = NeonB25, modifier = Modifier.size(18.dp))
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
