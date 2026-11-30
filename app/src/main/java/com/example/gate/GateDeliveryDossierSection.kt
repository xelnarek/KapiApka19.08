package com.example.gate

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.SectorRingGauge
import com.example.ui.theme.*
import java.util.Locale

/**
 * Import Devanning Hero Card modeled on Screenshot 6 (Rozformowania).
 * Shows date + elapsed handling time (e.g. 13m 11s), lead photo with green checkmark overlay,
 * Postęp X% bar, bold green title, and status (Zakończone i potwierdzone / W trakcie).
 */
@Composable
internal fun GateImportDevanningHeroCard(
    delivery: GateDelivery,
    deliveryUnits: List<GateUnit> = emptyList(),
    deliveryPhotos: List<GatePhoto>,
    isSelected: Boolean,
    onClick: () -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit
) {
    val weightSummary = remember(delivery, deliveryUnits) {
        computeDeliveryCumulativeWeight(delivery, deliveryUnits)
    }
    val leadPhoto = deliveryPhotos.firstOrNull()
    val isCompleted = delivery.closedAt != null || delivery.reportSentAt != null
    val progressPct = remember(delivery.actualUnits, delivery.plannedUnits, delivery.closedAt, delivery.reportSentAt) {
        when {
            delivery.closedAt != null || delivery.reportSentAt != null -> 100
            delivery.plannedUnits <= 0 -> if (delivery.actualUnits > 0) 100 else 0
            else -> ((delivery.actualUnits * 100) / delivery.plannedUnits).coerceIn(0, 100)
        }
    }
    val handlingDuration = remember(delivery.arrivedAt, delivery.closedAt) {
        formatHandlingDuration(delivery.arrivedAt ?: delivery.createdAt, delivery.closedAt)
    }
    val dateLabel = remember(delivery.createdAt) { formatGateDateTime(delivery.arrivedAt ?: delivery.createdAt) }
    val context = LocalContext.current
    val localLeadFile = remember(leadPhoto?.id, leadPhoto?.relativePath) {
        leadPhoto?.let { resolveGatePhotoFile(context, it.relativePath) }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = (progressPct / 100f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "devanningHeroProgress"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("gate_devanning_card_${delivery.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (isSelected) SurfaceCardHighlight else SurfaceInput),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) NeonZostaje else BorderDark
        )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (isSelected || isCompleted) {
                HudReticleCornerOverlay(
                    accentColor = NeonZostaje,
                    cornerLength = 10.dp,
                    strokeWidth = 1.5.dp,
                    modifier = Modifier.matchParentSize()
                )
            }
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateLabel,
                    color = TextSecondary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp
                )
                Text(
                    text = handlingDuration,
                    color = NeonB25,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Hero Photo Box with Checkmark Overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DarkBackground)
                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                    .then(if (leadPhoto != null) Modifier.clickable { onPreviewPhoto(leadPhoto) } else Modifier),
                contentAlignment = Alignment.Center
            ) {
                if (localLeadFile != null) {
                    AsyncImage(
                        model = localLeadFile,
                        contentDescription = delivery.reference,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalShipping,
                            contentDescription = null,
                            tint = NeonZostaje.copy(alpha = 0.55f),
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (deliveryPhotos.isEmpty()) "Brak zdjęcia rozformowania" else "Zdjęcie w chmurze (${deliveryPhotos.size})",
                            color = TextMuted,
                            fontSize = 10.5.sp
                        )
                    }
                }
                if (isCompleted) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(NeonZostaje),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Potwierdzone",
                            tint = DarkBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(DarkBackground.copy(alpha = 0.85f))
                ) {
                    GateContainerZoneBadge(alleyLabel = delivery.alley)
                }
            }

            // Postęp X% + SectorRingGauge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    SectorRingGauge(
                        progress = (progressPct / 100f).coerceIn(0f, 1f),
                        accentColor = NeonZostaje,
                        centerLabel = "$progressPct%",
                        size = 38.dp,
                        strokeWidth = 3.5.dp,
                        isComplete = isCompleted
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Postęp $progressPct% • ${delivery.actualUnits}/${delivery.plannedUnits} szt.",
                            color = NeonZostaje,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        GateCumulativeWeightBadge(weightSummary = weightSummary)
                    }
                }
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = NeonZostaje,
                trackColor = DarkBackground
            )

            // Bold Green Title + Status
            Text(
                text = delivery.reference,
                color = NeonZostaje,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (delivery.principal.ifBlank { delivery.supplier }).ifBlank { "Import CFS" },
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        isCompleted -> "Zakończone i potwierdzone"
                        delivery.arrivedAt != null -> "W trakcie (${delivery.ramp ?: "rampa"})"
                        else -> "Oczekuje na podstawienie"
                    },
                    color = if (isCompleted) NeonZostaje else NeonWc,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            }
        }
    }
}

/**
 * CFS Shipment Dossier ("Dane przesyłki") + 9-Tile "Nawigacja" Action Grid modeled on Screenshot 2.
 */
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
    val activeSeals = remember(delivery.sealNumbers, units) { delivery.activeSealsList(units) }
    val usedLocations = remember(delivery.alley, units) {
        (listOf(delivery.alley) + units.map { it.location })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
            .ifBlank { "—" }
    }
    val weightSummary = remember(delivery, units) {
        computeDeliveryCumulativeWeight(delivery, units)
    }
    val linkedDispatches = remember(units, dispatches) {
        val ids = units.mapNotNull { it.dispatchId }.toSet()
        dispatches.filter { it.id in ids }
    }
    val statusText = when {
        delivery.closedAt != null && delivery.reportSentAt != null -> "Przyjęto i zaraportowano"
        delivery.closedAt != null -> "Zakończono przyjęcie"
        delivery.arrivedAt != null -> "W trakcie formowania (${delivery.ramp ?: "rampa"})"
        else -> "Awizowana / Oczekuje"
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Kartoteka Przesyłki ("Dane przesyłki" with 4.dp vertical green left bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(SurfaceInput)
                .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(NeonZostaje)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (delivery.kind == GateDeliveryKind.EXPORT) "DANE PRZESYŁKI • DOSTAWA EKSPORTOWA" else "DANE PRZESYŁKI • IMPORT CFS",
                        color = NeonZostaje,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (canEdit) {
                        TextButton(
                            onClick = onEditDossier,
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("gate_edit_dossier_btn")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, tint = NeonB25, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("EDYTUJ", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                DossierKeyValueRow("Zleceniodawca:", delivery.principal.ifBlank { delivery.supplier.ifBlank { "Nie podano" } })
                DossierKeyValueRow("ID / Numer przesyłki:", delivery.reference, valueColor = NeonZostaje, mono = true)
                DossierKeyValueRow("Booking:", delivery.bookingRef.ifBlank { "Nie podano" }, mono = delivery.bookingRef.isNotBlank())
                DossierKeyValueRow("File / HBL:", delivery.fileHbl.ifBlank { "Nie podano" }, mono = delivery.fileHbl.isNotBlank())
                DossierKeyValueRow("Nadawca:", delivery.shipper.ifBlank { "Nie podano" })
                DossierKeyValueRow("Odbiorca:", delivery.consignee.ifBlank { "Nie podano" })
                DossierKeyValueRow("Status:", statusText, valueColor = if (delivery.reportSentAt != null) NeonZostaje else NeonWc)

                // Green 100% Report Banner modeled on Screenshot 1 & 2
                if (delivery.reportSentAt != null) {
                    val reportBar by animateFloatAsState(
                        targetValue = 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessLow),
                        label = "dossierReportBar"
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NeonZostaje.copy(alpha = 0.12f))
                            .border(1.dp, NeonZostaje.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    ) {
                        HudReticleCornerOverlay(
                            accentColor = NeonZostaje,
                            cornerLength = 10.dp,
                            strokeWidth = 1.5.dp,
                            modifier = Modifier.matchParentSize()
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Raport wysłany",
                                tint = NeonZostaje,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "Raport przekazany do administracji.",
                                color = TextPrimary,
                                fontSize = 11.5.sp,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "100.00 %",
                                color = NeonZostaje,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            LinearProgressIndicator(
                                progress = { reportBar },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = NeonZostaje,
                                trackColor = DarkBackground
                            )
                        }
                    }
                }

                // Quick Container Zone & Cumulative Weight Badges
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GateContainerZoneBadge(alleyLabel = usedLocations, showNoRackTag = true)
                    GateCumulativeWeightBadge(weightSummary = weightSummary)
                }

                DossierKeyValueRow(
                    label = "Łączna ilość:",
                    value = "${delivery.plannedUnits} szt. (${units.size} rozłożono na paletach/kartonach)",
                    valueColor = NeonZostaje
                )
                DossierKeyValueRow(
                    label = "Deklarowana waga dostawy:",
                    value = delivery.grossWeightKg?.let { "${formatWeight(it)} kg" } ?: "Nie podano"
                )
                DossierKeyValueRow(
                    label = "Waga sumaryczna jednostek (${weightSummary.weighedUnitsCount}/${weightSummary.totalUnitsCount}):",
                    value = when {
                        weightSummary.weighedUnitsCount > 0 -> {
                            val diffText = weightSummary.weightDifferenceKg?.let { d ->
                                val sign = if (d >= 0) "+" else ""
                                " (różnica: $sign${formatGateWeightKg(d)} kg)"
                            }.orEmpty()
                            "${formatWeight(weightSummary.unitsGrossWeightSumKg)} kg$diffText"
                        }
                        delivery.grossWeightKg != null -> "${formatWeight(delivery.grossWeightKg)} kg (wg deklaracji dostawy)"
                        else -> "Nie podano"
                    },
                    valueColor = if (weightSummary.weighedUnitsCount > 0) NeonZostaje else TextPrimary,
                    mono = weightSummary.weighedUnitsCount > 0
                )
                DossierKeyValueRow(
                    label = "Plomby na przesyłce:",
                    value = if (activeSeals.isEmpty()) "0 aktywnych" else "${activeSeals.size} aktywnych (${activeSeals.joinToString(", ")})",
                    valueColor = if (activeSeals.isEmpty()) TextMuted else NeonZostaje
                )
                DossierKeyValueRow("ETD:", delivery.etd.ifBlank { "Nie określono" })
                DossierKeyValueRow("Pochodzenie przesyłki:", delivery.originKind.ifBlank { "PIERWOTNE" })
                DossierKeyValueRow(
                    label = "Strefa kontenerowa (bez regałów):",
                    value = "$usedLocations • załadunek w tym samym tygodniu",
                    valueColor = ZoneViolet,
                    mono = true
                )
                DossierKeyValueRow(
                    label = "Przypisane kontenery / TIRY:",
                    value = if (linkedDispatches.isEmpty()) {
                        if (units.any { it.state == GateUnitState.IN_STAGING }) "W strefie — gotowe do przypisania" else "Brak przypisanych wydań"
                    } else {
                        linkedDispatches.joinToString("; ") { disp ->
                            "${disp.reference} (${disp.vehicle}: ${disp.loadedCount}/${disp.unitCount})"
                        }
                    },
                    valueColor = if (linkedDispatches.isEmpty()) NeonWc else NeonB10
                )
                DossierKeyValueRow(
                    label = "Informacje o ADR:",
                    value = if (delivery.hasAdr) {
                        buildString {
                            append(delivery.formatAdrBadge())
                            if (delivery.adrNotes.isNotBlank()) append(" (${delivery.adrNotes})")
                        }
                    } else {
                        "Nie określono"
                    },
                    valueColor = if (delivery.hasAdr) AdrAmber else TextMuted
                )
                DossierKeyValueRow(
                    label = "Raport C.I.R.:",
                    value = if (delivery.cirStatus != null) {
                        val statusPl = if (delivery.cirStatus == "OK") "OK • Bez uwag" else "NIEZGODNOŚĆ"
                        if (delivery.cirNotes.isNotBlank()) "$statusPl — ${delivery.cirNotes}" else statusPl
                    } else {
                        "Nie uzupełniono"
                    },
                    valueColor = when (delivery.cirStatus) {
                        "OK" -> NeonZostaje
                        "IRREGULARITY" -> NeonError
                        else -> TextMuted
                    }
                )
            }
        }

        // 2. "Nawigacja" 9-Tile Action Grid (Screenshot 2)
        Text(
            text = "NAWIGACJA OPERACYJNA PRZESYŁKI",
            color = NeonB25,
            fontFamily = SpaceGroteskFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp
        )

        val onTruckPhoto = remember(photos) { photos.firstOrNull { it.category == GatePhotoCategory.ON_TRUCK } }
        val warehousePhoto = remember(photos) { photos.firstOrNull { it.category == GatePhotoCategory.IN_WAREHOUSE } }
        val labelPhoto = remember(photos) { photos.firstOrNull { it.category == GatePhotoCategory.MARKING_LABEL } }
        val otherPhotosCount = remember(photos) { photos.count { it.category == GatePhotoCategory.OTHER } }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Row 1: Zdjęcie na aucie | Zdjęcie na magazynie
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DossierPhotoNavTile(
                    title = "Zdjęcie na aucie",
                    photo = onTruckPhoto,
                    count = photos.count { it.category == GatePhotoCategory.ON_TRUCK },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_tile_photo_truck",
                    onClick = {
                        if (canEdit && delivery.closedAt == null && delivery.arrivedAt != null) {
                            onPhotoTileClick(GatePhotoCategory.ON_TRUCK)
                        } else if (onTruckPhoto != null) {
                            onPreviewPhoto(onTruckPhoto)
                        } else {
                            onPhotoTileClick(GatePhotoCategory.ON_TRUCK)
                        }
                    }
                )
                DossierPhotoNavTile(
                    title = "Zdjęcie na magazynie",
                    photo = warehousePhoto,
                    count = photos.count { it.category == GatePhotoCategory.IN_WAREHOUSE },
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_tile_photo_warehouse",
                    onClick = {
                        if (canEdit && delivery.closedAt == null && delivery.arrivedAt != null) {
                            onPhotoTileClick(GatePhotoCategory.IN_WAREHOUSE)
                        } else if (warehousePhoto != null) {
                            onPreviewPhoto(warehousePhoto)
                        } else {
                            onPhotoTileClick(GatePhotoCategory.IN_WAREHOUSE)
                        }
                    }
                )
            }

            // Row 2: Etykieta oznaczeń | Dodaj inne zdjęcie
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DossierPhotoNavTile(
                    title = "Etykieta oznaczeń",
                    photo = labelPhoto,
                    count = photos.count { it.category == GatePhotoCategory.MARKING_LABEL },
                    enabled = !busy,
                    isQrLabel = true,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_tile_photo_label",
                    onClick = {
                        if (canEdit && delivery.closedAt == null && delivery.arrivedAt != null) {
                            onPhotoTileClick(GatePhotoCategory.MARKING_LABEL)
                        } else if (labelPhoto != null) {
                            onPreviewPhoto(labelPhoto)
                        } else {
                            onPhotoTileClick(GatePhotoCategory.MARKING_LABEL)
                        }
                    }
                )
                DossierActionNavTile(
                    title = "Dodaj inne zdjęcie",
                    subtitle = if (otherPhotosCount > 0) "Dodano: $otherPhotosCount" else "Aparat / Galeria",
                    accent = NeonB25,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_tile_photo_other",
                    iconContent = {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = NeonB25, modifier = Modifier.size(26.dp))
                    },
                    onClick = { onPhotoTileClick(GatePhotoCategory.OTHER) }
                )
            }

            // Row 3: Dane raportu | Uzupełnij C.I.R.
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DossierActionNavTile(
                    title = "Dane raportu",
                    subtitle = if (delivery.reportSentAt != null) "Wysłano 100%" else "Wyślij do adm.",
                    accent = if (delivery.reportSentAt != null) NeonZostaje else NeonWc,
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_tile_admin_report",
                    iconContent = {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (delivery.reportSentAt != null) NeonZostaje else NeonWc,
                            modifier = Modifier.size(28.dp)
                        )
                    },
                    onClick = onOpenAdminReport
                )
                DossierActionNavTile(
                    title = "Uzupełnij C.I.R.",
                    subtitle = delivery.cirStatus ?: "Kontrola stanu",
                    accent = when (delivery.cirStatus) {
                        "OK" -> NeonZostaje
                        "IRREGULARITY" -> NeonError
                        else -> NeonB25
                    },
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_tile_cir",
                    iconContent = {
                        Icon(Icons.Filled.EditNote, contentDescription = null, tint = NeonB25, modifier = Modifier.size(28.dp))
                    },
                    onClick = onOpenCirReport
                )
            }

            // Row 4: Dodaj paletę | Uzupełnij UN (ADR)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DossierActionNavTile(
                    title = "Dodaj paletę",
                    subtitle = "Na stanie: ${units.size} szt.",
                    accent = NeonZostaje,
                    enabled = !busy && canEdit && delivery.closedAt == null,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_tile_add_pallet",
                    iconContent = {
                        Icon(Icons.Filled.Inventory2, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(26.dp))
                    },
                    onClick = onFocusAddPallet
                )
                DossierActionNavTile(
                    title = "Uzupełnij UN",
                    subtitle = if (delivery.hasAdr) delivery.formatAdrBadge() else "Towary ADR",
                    accent = AdrAmber,
                    enabled = !busy && canEdit,
                    modifier = Modifier.weight(1f),
                    testTagName = "gate_tile_adr",
                    iconContent = {
                        GlobalAdrDiamondBadge()
                    },
                    onClick = onOpenAdrDialog
                )
            }

            // Row 5: Centered bottom tile "Zmień lokację"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                DossierActionNavTile(
                    title = "Zmień lokację",
                    subtitle = "Obecnie: ${delivery.alley}",
                    accent = ZoneViolet,
                    enabled = !busy && canEdit,
                    modifier = Modifier.fillMaxWidth(0.62f),
                    testTagName = "gate_tile_relocate",
                    iconContent = {
                        Icon(Icons.Filled.Place, contentDescription = null, tint = ZoneViolet, modifier = Modifier.size(26.dp))
                    },
                    onClick = onOpenRelocateDialog
                )
            }
        }
    }
}

/**
 * Pallet / Package Unit Card modeled on Screenshot 1 ("Palety/opakowania").
 * Shows centered bold green code (0001596257), dimensions (33*24*50 cm), Typ, Pochodzenie,
 * Ilość opakowań, Rzeczywista waga brutto, Utworzone przez, violet Lokacja (ML-10),
 * Plomby, and the right-docked green Plomba tag button.
 */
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
    val stagingAge = remember(unit) { computeStagingAge(unit) }
    val effectiveLocation = unit.location.ifBlank { delivery.alley }.ifBlank { "—" }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceInput)
            .border(
                width = 1.dp,
                color = if (unit.state == GateUnitState.BLOCKED) NeonError.copy(alpha = 0.65f) else BorderDark,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onInspectUnit)
            .testTag("gate_unit_card_${unit.externalCode}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 64.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            // Top centered Barcode & Star Dimensions
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = unit.externalCode,
                    color = NeonZostaje,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = unit.formatDimensionsStar() ?: "Brak wymiarów",
                    color = TextPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(2.dp))
            DossierKeyValueRow("Typ:", unit.unitType.ifBlank { "Brak" })
            DossierKeyValueRow("Pochodzenie:", unit.origin.ifBlank { "OBCE" })
            DossierKeyValueRow("Ilość opakowań:", unit.packageCount.toString())
            DossierKeyValueRow(
                label = "Rzeczywista waga brutto:",
                value = unit.grossWeightKg?.let { "${formatWeight(it)} kg" } ?: "Nie podano",
                italicIfFallback = unit.grossWeightKg == null
            )
            DossierKeyValueRow("Utworzone przez:", unit.createdBy.ifBlank { "Operator" })
            DossierKeyValueRow("Lokacja:", effectiveLocation, valueColor = ZoneViolet, mono = true)
            DossierKeyValueRow(
                label = "Plomby:",
                value = unit.sealNumber.ifBlank { "Brak informacji" },
                valueColor = if (unit.sealNumber.isBlank()) NeonWc else NeonZostaje,
                italicIfFallback = unit.sealNumber.isBlank()
            )

            if (unit.state == GateUnitState.BLOCKED && !unit.blockedReason.isNullOrBlank()) {
                Text(
                    text = "Kwarantanna: ${unit.blockedReason}",
                    color = NeonError,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
            } else if (unit.state == GateUnitState.IN_STAGING && stagingAge.severity != GateStagingAgeSeverity.NORMAL) {
                GateStagingAgeBadge(stagingAge)
            }

            // Secondary operator actions strip (status, Zebra print, quarantine, delete)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GateStatusBadge(gateUnitStateLabel(unit.state), gateUnitStateColor(unit.state))
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onPrintLabel,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.Print, contentDescription = "Drukuj etykietę Zebra", tint = NeonB25, modifier = Modifier.size(18.dp))
                }
                if (canModifyBlock && unit.state != GateUnitState.LOADED) {
                    val isBlocked = unit.state == GateUnitState.BLOCKED
                    IconButton(
                        onClick = onToggleBlock,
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
                if (canEdit && !isDeliveryClosed && unit.state == GateUnitState.IN_STAGING && unit.dispatchId == null) {
                    IconButton(
                        onClick = onRemoveStagingUnit,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Usuń błędną jednostkę", tint = NeonError, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Right-docked Green "Plomba" Seal Tag Button (Screenshot 1)
        if (canEdit) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 50.dp, height = 58.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                    .background(NeonZostaje)
                    .clickable(onClick = onOpenSealDialog)
                    .testTag("gate_unit_seal_btn_${unit.externalCode}"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalOffer,
                        contentDescription = "Przypisz plombę i lokację",
                        tint = DarkBackground,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "PLOMBA",
                        color = DarkBackground,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Black
                    )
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
    mono: Boolean = false,
    italicIfFallback: Boolean = false
) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = TextSecondary, fontWeight = FontWeight.Bold)) {
                append("$label ")
            }
            withStyle(
                SpanStyle(
                    color = valueColor,
                    fontFamily = if (mono) JetBrainsMonoFontFamily else null,
                    fontStyle = if (italicIfFallback) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (mono || valueColor != TextPrimary) FontWeight.SemiBold else FontWeight.Normal
                )
            ) {
                append(value)
            }
        },
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    )
}

@Composable
private fun DossierPhotoNavTile(
    title: String,
    photo: GatePhoto?,
    count: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    isQrLabel: Boolean = false,
    testTagName: String,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val localFile = remember(photo?.id, photo?.relativePath) {
        photo?.let { resolveGatePhotoFile(context, it.relativePath) }
    }
    Column(
        modifier = modifier
            .height(94.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceInput)
            .border(1.dp, if (count > 0) NeonZostaje.copy(alpha = 0.6f) else BorderDark, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(8.dp)
            .testTag(testTagName),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (localFile != null) {
                AsyncImage(
                    model = localFile,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (isQrLabel) Icons.Filled.QrCode2 else Icons.Filled.CameraAlt,
                        contentDescription = null,
                        tint = if (count > 0) NeonZostaje else NeonB25,
                        modifier = Modifier.size(24.dp)
                    )
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = NeonZostaje,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(6.dp))
                        .background(NeonZostaje.copy(alpha = 0.2f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "$count",
                        color = NeonZostaje,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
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
    testTagName: String,
    iconContent: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(94.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceInput)
            .border(1.dp, accent.copy(alpha = if (enabled) 0.50f else 0.22f), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(8.dp)
            .testTag(testTagName),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            iconContent()
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                color = if (enabled) TextPrimary else TextMuted,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatWeight(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.2f", v)
