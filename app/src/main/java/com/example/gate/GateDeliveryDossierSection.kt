package com.example.gate

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import java.util.Locale

@Composable
internal fun GateImportDevanningHeroCard(
    delivery: GateDelivery,
    deliveryUnits: List<GateUnit> = emptyList(),
    deliveryPhotos: List<GatePhoto>,
    isSelected: Boolean,
    onClick: () -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit
) {
    val planned = delivery.plannedUnits.coerceAtLeast(1)
    val actual = delivery.actualUnits.coerceAtLeast(deliveryUnits.size)
    val targetRatio = (actual.toFloat() / planned.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = targetRatio,
        animationSpec = tween(durationMillis = 550),
        label = "devanningHeroProgress"
    )
    val pct = (targetRatio * 100f).toInt().coerceIn(0, 100)
    val primaryPhoto = remember(deliveryPhotos) { deliveryPhotos.firstOrNull() }
    val statusText = when {
        delivery.closedAt != null || delivery.reportSentAt != null -> "Zakończone i potwierdzone"
        delivery.arrivedAt != null -> "W trakcie (rampa ${delivery.ramp ?: "—"})"
        else -> "Oczekuje na podstawienie"
    }
    val statusColor = when {
        delivery.closedAt != null || delivery.reportSentAt != null -> NeonZostaje
        delivery.arrivedAt != null -> NeonB25
        else -> NeonWc
    }
    val accent = if (isSelected) NeonB25 else statusColor

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gate_devanning_card_${delivery.id}")
            .uhdGlassSurface(
                shape = RoundedCornerShape(14.dp),
                accentColor = accent
            )
            .then(
                if (isSelected) {
                    Modifier.border(1.5.dp, NeonB25, RoundedCornerShape(14.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    if (delivery.hasAdr) {
                        GlobalAdrDiamondBadge(modifier = Modifier.size(24.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Import CFS • ${delivery.reference}",
                            color = TextPrimary,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            append(delivery.principal.ifBlank { delivery.supplier }.ifBlank { "Kontener importowy" })
                            if (delivery.fileHbl.isNotBlank()) append(" • HBL: ${delivery.fileHbl}")
                        }
                        Text(
                            text = meta,
                            color = TextSecondary,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                GateStatusBadge(text = statusText, color = statusColor)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (primaryPhoto != null) {
                    GatePhotoThumbnail(
                        photo = primaryPhoto,
                        modifier = Modifier.size(64.dp),
                        onClick = { onPreviewPhoto(primaryPhoto) }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = "Brak zdjęcia rozformowania",
                            tint = TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (deliveryPhotos.isEmpty()) {
                        Text(
                            text = "Brak zdjęcia rozformowania",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                    } else {
                        val syncedCount = deliveryPhotos.count { it.synced }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudDone,
                                contentDescription = null,
                                tint = NeonZostaje,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Zdjęcie w chmurze (${syncedCount}/${deliveryPhotos.size})",
                                color = NeonZostaje,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Postęp ${pct}% • ${actual}/${planned} szt.",
                            color = TextPrimary,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (delivery.reportSentAt != null) {
                            GateStatusBadge(text = "Potwierdzone", color = NeonZostaje)
                        }
                    }

                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = statusColor,
                        trackColor = BorderDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Strefa: ${delivery.alley}",
                    color = NeonB25,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Jednostki na stanie: ${deliveryUnits.count { it.state == GateUnitState.IN_STAGING }} szt.",
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
internal fun GateShipmentDossierAndNavSection(
    delivery: GateDelivery,
    units: List<GateUnit>,
    photos: List<GatePhoto>,
    dispatches: List<GateDispatch> = emptyList(),
    canEdit: Boolean,
    busy: Boolean,
    onEditDossier: () -> Unit,
    onPhotoTileClick: (GatePhotoCategory) -> Unit,
    onOpenAdminReport: () -> Unit,
    onOpenCirReport: () -> Unit,
    onFocusAddPallet: () -> Unit,
    onOpenAdrDialog: () -> Unit,
    onOpenRelocateDialog: () -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit
) {
    val weightSummary = remember(delivery, units) {
        computeDeliveryCumulativeWeight(delivery, units)
    }
    val activeSeals = remember(delivery, units) { delivery.activeSealsList(units) }
    val linkedDispatches = remember(units, dispatches) {
        val ids = units.mapNotNull { it.dispatchId }.toSet()
        dispatches.filter { it.id in ids }
    }

    val dossierReportProgress by animateFloatAsState(
        targetValue = if (delivery.reportSentAt != null) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "dossierReportBar"
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Card 1: Dossier metadata
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceInput)
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (delivery.kind == GateDeliveryKind.EXPORT) {
                        "DANE PRZESYŁKI • DOSTAWA EKSPORTOWA"
                    } else {
                        "DANE PRZESYŁKI • IMPORT CFS"
                    },
                    color = NeonB25,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                if (canEdit) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = onEditDossier,
                        border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("gate_edit_dossier_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = NeonB25,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("EDYTUJ", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (delivery.reportSentAt != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(NeonZostaje.copy(alpha = 0.14f))
                        .border(1.dp, NeonZostaje.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Verified, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                            Text("Raport wysłany", color = NeonZostaje, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Text("100.00 %", color = NeonZostaje, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                    Text(
                        text = "Raport przekazany do administracji.${delivery.reportSentBy?.let { " ($it)" }.orEmpty()}",
                        color = TextPrimary,
                        fontSize = 10.5.sp
                    )
                    LinearProgressIndicator(
                        progress = { dossierReportProgress },
                        color = NeonZostaje,
                        trackColor = BorderDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            HorizontalDivider(color = BorderDark)

            DossierKeyValueRow(
                label = "Zleceniodawca:",
                value = delivery.principal.ifBlank { delivery.supplier }.ifBlank { "Nie określono" }
            )
            DossierKeyValueRow(label = "ID / Numer przesyłki:", value = delivery.reference, isMono = true)
            DossierKeyValueRow(label = "Booking:", value = delivery.bookingRef.ifBlank { "Nie określono" }, isMono = true)
            DossierKeyValueRow(label = "File / HBL:", value = delivery.fileHbl.ifBlank { "Nie określono" }, isMono = true)
            DossierKeyValueRow(label = "Nadawca:", value = delivery.shipper.ifBlank { "Nie określono" })
            DossierKeyValueRow(label = "Odbiorca:", value = delivery.consignee.ifBlank { "Nie określono" })

            val statusLabel = when {
                delivery.reportSentAt != null -> "Raport wysłany (100%)"
                delivery.closedAt != null -> "Zamknięta (${formatGateDateTime(delivery.closedAt)})"
                delivery.arrivedAt != null -> "W trakcie obsługi (rampa ${delivery.ramp ?: "—"})"
                else -> "Oczekuje na podstawienie"
            }
            DossierKeyValueRow(
                label = "Status:",
                value = statusLabel,
                valueColor = if (delivery.reportSentAt != null || delivery.arrivedAt != null) NeonZostaje else NeonWc
            )

            DossierKeyValueRow(
                label = "Łączna ilość:",
                value = "${delivery.plannedUnits} szt. (${units.size} rozłożono na paletach/kartonach)",
                isMono = true
            )

            if (weightSummary.weighedUnitsCount > 0) {
                val diffText = weightSummary.weightDifferenceKg?.let { diff ->
                    val sign = if (diff >= 0.0) "+" else ""
                    " (różnica: $sign${formatWeight(diff)} kg)"
                }.orEmpty()
                DossierKeyValueRow(
                    label = "Waga sumaryczna jednostek (${weightSummary.weighedUnitsCount}/${weightSummary.totalUnitsCount}):",
                    value = "${formatWeight(weightSummary.unitsGrossWeightSumKg)} kg$diffText",
                    valueColor = if ((weightSummary.weightDifferenceKg ?: 0.0) != 0.0) NeonWc else NeonZostaje,
                    isMono = true
                )
            }
            if (delivery.grossWeightKg != null) {
                DossierKeyValueRow(
                    label = "Deklarowana waga dostawy:",
                    value = if (weightSummary.weighedUnitsCount == 0) {
                        "${formatWeight(delivery.grossWeightKg)} kg (wg deklaracji dostawy)"
                    } else {
                        "${formatWeight(delivery.grossWeightKg)} kg"
                    },
                    isMono = true
                )
            }

            DossierKeyValueRow(
                label = "Plomby na przesyłce:",
                value = if (activeSeals.isEmpty()) {
                    "0 aktywnych"
                } else {
                    "${activeSeals.size} aktywnych (${activeSeals.joinToString(", ")})"
                }
            )
            DossierKeyValueRow(label = "ETD:", value = delivery.etd.ifBlank { "Nie określono" })
            DossierKeyValueRow(label = "Pochodzenie przesyłki:", value = delivery.originKind.ifBlank { "PIERWOTNE" })
            DossierKeyValueRow(
                label = "Strefa kontenerowa (bez regałów):",
                value = "${delivery.alley} • załadunek w tym samym tygodniu",
                valueColor = NeonB25
            )

            val dispatchesValue = when {
                linkedDispatches.isNotEmpty() -> linkedDispatches.joinToString("; ") { disp ->
                    "${disp.reference} (${disp.vehicle}: ${disp.loadedCount}/${disp.unitCount})"
                }
                units.any { it.state == GateUnitState.IN_STAGING } -> "W strefie — gotowe do przypisania"
                else -> "Brak przypisanych wydań"
            }
            DossierKeyValueRow(label = "Przypisane kontenery / TIRY:", value = dispatchesValue)

            DossierKeyValueRow(
                label = "Informacje o ADR:",
                value = if (delivery.hasAdr) {
                    val notesPart = delivery.adrNotes.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                    "${delivery.formatAdrBadge()}$notesPart"
                } else {
                    "Nie określono"
                },
                valueColor = if (delivery.hasAdr) AdrAmber else TextMuted
            )

            val cirValue = when (delivery.cirStatus) {
                "OK" -> "OK • Bez uwag${delivery.cirNotes.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()}"
                "IRREGULARITY" -> "NIEZGODNOŚĆ${delivery.cirNotes.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()}"
                else -> "Nie uzupełniono"
            }
            DossierKeyValueRow(
                label = "Raport C.I.R.:",
                value = cirValue,
                valueColor = when (delivery.cirStatus) {
                    "OK" -> NeonZostaje
                    "IRREGULARITY" -> NeonError
                    else -> TextMuted
                }
            )
        }

        // Card 2: 9 Operational Nav Tiles (3x3)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceInput)
                .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "NAWIGACJA OPERACYJNA PRZESYŁKI",
                color = NeonB25,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )

            val truckPhotos = photos.filter { it.category == GatePhotoCategory.ON_TRUCK }
            val warehousePhotos = photos.filter { it.category == GatePhotoCategory.IN_WAREHOUSE }
            val labelPhotos = photos.filter { it.category == GatePhotoCategory.MARKING_LABEL }
            val otherPhotos = photos.filter { it.category == GatePhotoCategory.OTHER }

            // Row 1: Photos (On Truck, In Warehouse, Marking Label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DossierPhotoNavTile(
                    title = "Zdjęcie na aucie",
                    latestPhoto = truckPhotos.firstOrNull(),
                    count = truckPhotos.size,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_photo_truck",
                    onClick = {
                        val latest = truckPhotos.firstOrNull()
                        if (!canEdit && latest != null) onPreviewPhoto(latest) else onPhotoTileClick(GatePhotoCategory.ON_TRUCK)
                    }
                )
                DossierPhotoNavTile(
                    title = "Zdjęcie na magazynie",
                    latestPhoto = warehousePhotos.firstOrNull(),
                    count = warehousePhotos.size,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_photo_warehouse",
                    onClick = {
                        val latest = warehousePhotos.firstOrNull()
                        if (!canEdit && latest != null) onPreviewPhoto(latest) else onPhotoTileClick(GatePhotoCategory.IN_WAREHOUSE)
                    }
                )
                DossierPhotoNavTile(
                    title = "Etykieta oznaczeń",
                    latestPhoto = labelPhotos.firstOrNull(),
                    count = labelPhotos.size,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_photo_label",
                    onClick = {
                        val latest = labelPhotos.firstOrNull()
                        if (!canEdit && latest != null) onPreviewPhoto(latest) else onPhotoTileClick(GatePhotoCategory.MARKING_LABEL)
                    }
                )
            }

            // Row 2: Other photo, Admin report, C.I.R.
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DossierPhotoNavTile(
                    title = "Dodaj inne zdjęcie",
                    latestPhoto = otherPhotos.firstOrNull(),
                    count = otherPhotos.size,
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    showCountBadge = true,
                    testTag = "gate_tile_photo_other",
                    onClick = { onPhotoTileClick(GatePhotoCategory.OTHER) }
                )
                DossierActionNavTile(
                    title = "Dane raportu",
                    subtitle = if (delivery.reportSentAt != null) "Wysłano 100%" else "Wyślij do adm.",
                    accent = if (delivery.reportSentAt != null) NeonZostaje else NeonB25,
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_admin_report",
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.Assessment,
                            contentDescription = null,
                            tint = if (delivery.reportSentAt != null) NeonZostaje else NeonB25,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = onOpenAdminReport
                )
                DossierActionNavTile(
                    title = "Kontrola stanu",
                    subtitle = when (delivery.cirStatus) {
                        "OK" -> "OK • bez uwag"
                        "IRREGULARITY" -> "Niezgodność"
                        else -> "Uzupełnij C.I.R."
                    },
                    accent = when (delivery.cirStatus) {
                        "OK" -> NeonZostaje
                        "IRREGULARITY" -> NeonError
                        else -> NeonWc
                    },
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_cir",
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.FactCheck,
                            contentDescription = null,
                            tint = when (delivery.cirStatus) {
                                "OK" -> NeonZostaje
                                "IRREGULARITY" -> NeonError
                                else -> NeonWc
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = onOpenCirReport
                )
            }

            // Row 3: Add pallet, ADR, Relocate
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val stagingCount = units.count { it.state == GateUnitState.IN_STAGING }
                DossierActionNavTile(
                    title = "Dodaj paletę",
                    subtitle = "Na stanie: $stagingCount szt.",
                    accent = NeonZostaje,
                    enabled = !busy && canEdit && delivery.closedAt == null && delivery.arrivedAt != null,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_add_pallet",
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.AddBox,
                            contentDescription = null,
                            tint = NeonZostaje,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = onFocusAddPallet
                )
                DossierActionNavTile(
                    title = "Towary ADR",
                    subtitle = if (delivery.hasAdr) delivery.formatAdrBadge() else "Uzupełnij UN",
                    accent = if (delivery.hasAdr) AdrAmber else TextSecondary,
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_adr",
                    icon = {
                        if (delivery.hasAdr) {
                            GlobalAdrDiamondBadge(modifier = Modifier.size(22.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = AdrAmber,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    onClick = onOpenAdrDialog
                )
                DossierActionNavTile(
                    title = "Zmień lokację",
                    subtitle = "Obecnie: ${delivery.alley}",
                    accent = NeonB25,
                    enabled = !busy && canEdit && delivery.closedAt == null,
                    modifier = Modifier.weight(1f),
                    testTag = "gate_tile_relocate",
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            tint = NeonB25,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    onClick = onOpenRelocateDialog
                )
            }
        }
    }
}

@Composable
internal fun GateCfsPalletUnitCard(
    unit: GateUnit,
    delivery: GateDelivery,
    canEdit: Boolean,
    canModifyBlock: Boolean,
    isDeliveryClosed: Boolean,
    onInspectUnit: () -> Unit,
    onOpenSealDialog: () -> Unit,
    onPrintLabel: () -> Unit,
    onToggleBlock: () -> Unit,
    onRemoveStagingUnit: () -> Unit
) {
    val stateColor = gateUnitStateColor(unit.state)
    val effectiveLocation = unit.location.ifBlank { delivery.alley }
    val dims = remember(unit) { unit.formatDimensionsStar() ?: formatUnitDimensions(unit) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gate_unit_card_${unit.id}")
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceInput)
            .border(1.dp, stateColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .clickable(onClick = onInspectUnit)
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
                Icon(
                    imageVector = Icons.Filled.Inventory2,
                    contentDescription = null,
                    tint = stateColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = unit.externalCode,
                    color = TextPrimary,
                    style = AwbMonoStyle,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            GateStatusBadge(text = gateUnitStateLabel(unit.state), color = stateColor)
        }

        Text(
            text = "Typ: ${unit.unitType} • Wymiary: $dims",
            color = TextSecondary,
            fontSize = 11.sp
        )
        Text(
            text = "Pochodzenie: ${unit.origin} • Ilość opakowań: ${unit.packageCount} szt.",
            color = TextSecondary,
            fontSize = 11.sp
        )
        if (unit.grossWeightKg != null) {
            Text(
                text = "Rzeczywista waga brutto: ${formatWeight(unit.grossWeightKg)} kg",
                color = NeonZostaje,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "Lokacja: $effectiveLocation${if (unit.sealNumber.isNotBlank()) " • Plomby: ${unit.sealNumber}" else ""}",
            color = NeonB25,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (unit.createdBy.isNotBlank()) {
            Text(
                text = "Utworzone przez: ${unit.createdBy} (${formatGateTimeShort(unit.createdAt)})",
                color = TextMuted,
                fontSize = 10.sp
            )
        }
        if (unit.state == GateUnitState.BLOCKED) {
            Text(
                text = "Kwarantanna: ${unit.blockedReason ?: "Brak podanego powodu"}",
                color = NeonError,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }

        HorizontalDivider(color = BorderDark, modifier = Modifier.padding(vertical = 2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canEdit && !isDeliveryClosed) {
                OutlinedButton(
                    onClick = onOpenSealDialog,
                    border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("gate_unit_seal_btn_${unit.id}")
                ) {
                    Text(
                        text = if (unit.sealNumber.isBlank()) "Przypisz plombę i lokację" else "PLOMBA",
                        color = NeonB25,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onPrintLabel,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceCardHighlight)
                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
            ) {
                Icon(Icons.Filled.Print, contentDescription = "Drukuj etykietę Zebra", tint = NeonB25, modifier = Modifier.size(18.dp))
            }

            if (canModifyBlock && unit.state != GateUnitState.LOADED) {
                val isBlocked = unit.state == GateUnitState.BLOCKED
                IconButton(
                    onClick = onToggleBlock,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background((if (isBlocked) NeonZostaje else NeonError).copy(alpha = 0.14f))
                        .border(1.dp, (if (isBlocked) NeonZostaje else NeonError).copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                ) {
                    Icon(
                        imageVector = if (isBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                        contentDescription = if (isBlocked) "Odblokuj jednostkę" else "Zablokuj jednostkę",
                        tint = if (isBlocked) NeonZostaje else NeonError,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (canEdit && !isDeliveryClosed && unit.state == GateUnitState.IN_STAGING) {
                IconButton(
                    onClick = onRemoveStagingUnit,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(NeonError.copy(alpha = 0.12f))
                        .border(1.dp, NeonError.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Usuń paletę ze strefy", tint = NeonError, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun DossierKeyValueRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    isMono: Boolean = false,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlight) {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceCardHighlight)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                } else {
                    Modifier.padding(vertical = 1.dp)
                }
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label ",
            color = TextMuted,
            fontSize = 10.5.sp,
            modifier = Modifier.weight(0.44f)
        )
        Text(
            text = value,
            color = valueColor,
            fontFamily = if (isMono) JetBrainsMonoFontFamily else SpaceGroteskFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.56f)
        )
    }
}

@Composable
private fun DossierPhotoNavTile(
    title: String,
    latestPhoto: GatePhoto?,
    count: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    showCountBadge: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val accent = if (latestPhoto != null) NeonZostaje else NeonB25
    Column(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) DarkBackgroundElevated else DarkBackgroundElevated.copy(alpha = 0.5f))
            .border(1.dp, accent.copy(alpha = if (enabled) 0.5f else 0.25f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceInput),
            contentAlignment = Alignment.Center
        ) {
            if (latestPhoto != null) {
                GatePhotoThumbnail(
                    photo = latestPhoto,
                    modifier = Modifier.fillMaxSize(),
                    onClick = onClick
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = title,
                    tint = if (enabled) NeonB25 else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (count > 0 && (showCountBadge || count > 1)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(NeonZostaje)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = count.toString(),
                        color = DarkBackground,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }
        }
        Text(
            text = title,
            color = if (enabled) TextPrimary else TextMuted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            lineHeight = 12.sp
        )
        Text(
            text = if (latestPhoto != null) "Dodano: $count" else "Aparat / Galeria",
            color = if (latestPhoto != null) NeonZostaje else TextMuted,
            fontSize = 8.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DossierActionNavTile(
    title: String,
    subtitle: String,
    accent: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) DarkBackgroundElevated else DarkBackgroundElevated.copy(alpha = 0.5f))
            .border(1.dp, accent.copy(alpha = if (enabled) 0.5f else 0.22f), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            icon()
        }
        Text(
            text = title,
            color = if (enabled) TextPrimary else TextMuted,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            color = if (enabled) accent else TextMuted,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

private fun formatWeight(weight: Double): String =
    String.format(Locale.US, "%.2f", weight)
