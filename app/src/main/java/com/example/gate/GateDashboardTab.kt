package com.example.gate

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.SectorRingGauge
import com.example.ui.components.opticalSweepSheen
import com.example.ui.components.pulseLoading
import com.example.ui.components.tactilePressScale
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*

private data class GateDashboardMetric(
    val label: String,
    val count: Int,
    val accent: Color,
    val onClick: () -> Unit
)

@Composable
private fun GlobalKpiGrid(metrics: List<GateDashboardMetric>) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = GateLayoutBreakpoints.dashboardMetricColumnCount(maxWidth.value)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            metrics.chunked(columns).forEach { rowMetrics ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowMetrics.forEach { metric ->
                        GlobalKpiTile(
                            label = metric.label,
                            count = metric.count,
                            accent = metric.accent,
                            modifier = Modifier.weight(1f),
                            onClick = metric.onClick
                        )
                    }
                    repeat(columns - rowMetrics.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun GateDashboardTab(
    deliveries: List<GateDelivery>,
    dispatches: List<GateDispatch>,
    allUnits: List<GateUnit>,
    onOpenExportDeliveries: () -> Unit,
    onOpenImportDevanning: () -> Unit,
    onOpenDispatches: () -> Unit,
    onOpenStockTable: () -> Unit,
    onOpenSchedule: () -> Unit,
    onSelectDelivery: (GateDelivery) -> Unit
) {
    val summary = remember(deliveries, allUnits, dispatches) {
        computeGlobalDashboardSummary(
            deliveries = deliveries,
            allUnits = allUnits,
            dispatches = dispatches
        )
    }

    val totalAlertsCount = summary.duplicateBookingAlerts.size + summary.unreportedExportAlerts.size
    val devanningActiveCount = (summary.devanningTotalCount - summary.devanningCompletedCount).coerceAtLeast(0)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("gate_dashboard_list"),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Hero Banner: KapiKluska Global CFS / Magazyn Czasowego Składowania
        item(key = "global_hero", contentType = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        accentColor = NeonZostaje,
                        highlighted = true
                    )
                    .opticalSweepSheen(enabled = true, accentColor = NeonZostaje)
            ) {
                HudReticleCornerOverlay(
                    accentColor = NeonZostaje,
                    cornerLength = 12.dp,
                    strokeWidth = 1.75.dp,
                    modifier = Modifier.matchParentSize()
                )
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(NeonZostaje, CircleShape)
                                        .pulseLoading(isPulsing = true, minScale = 0.8f, maxScale = 1.3f, durationMillis = 950)
                                )
                                Text(
                                    text = "LIVE CFS • PULPIT OPERACYJNY",
                                    color = NeonZostaje,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            Text(
                                text = "KapiKluska Global — Eksport, Rozformowania, ADR i Alerty",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        GateStatusBadge(
                            text = if (totalAlertsCount == 0) "BRAK UWAG EX" else "ALERTY EX: $totalAlertsCount",
                            color = if (totalAlertsCount == 0) NeonZostaje else AdrAmber,
                            isPulsing = totalAlertsCount > 0
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenStockTable,
                            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_open_stock_btn")
                        ) {
                            Icon(Icons.Filled.Inventory2, contentDescription = null, tint = NeonB25, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("STANY MAGAZYNOWE", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenSchedule,
                            border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_open_schedule_btn")
                        ) {
                            Icon(Icons.Filled.Schedule, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("HARMONOGRAM 8-20", color = NeonZostaje, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // 1. ZAŁADUNKI + EKSPORT cards modeled on gate.dta.com.pl Strona główna
        item(key = "global_loads_and_export") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GateSectionCard(
                    title = "ZAŁADUNKI (WYDANIA OUTBOUND)",
                    subtitle = "Bieżący status awizacji wydań i załadunków na rampach",
                    accent = NeonB10,
                    headerAction = {
                        TextButton(
                            onClick = onOpenDispatches,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("OTWÓRZ", color = NeonB10, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = NeonB10, modifier = Modifier.size(14.dp))
                        }
                    }
                ) {
                    GlobalKpiGrid(
                        listOf(
                            GateDashboardMetric("Oczekujące", summary.loadingsPending, NeonWc, onOpenDispatches),
                            GateDashboardMetric("W trakcie", summary.loadingsInProgress, NeonZostaje, onOpenDispatches),
                            GateDashboardMetric("Planowane", summary.loadingsPlanned, NeonB25, onOpenDispatches),
                            GateDashboardMetric("Zakończone", summary.loadingsCompleted, TextSecondary, onOpenDispatches)
                        )
                    )
                }

                GateSectionCard(
                    title = "EKSPORT (KONSOLIDACJA CFS)",
                    subtitle = "Przesyłki eksportowe, formowanie palet i raportowanie 100% do administracji",
                    accent = NeonZostaje,
                    headerAction = {
                        TextButton(
                            onClick = onOpenExportDeliveries,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("DOSTAWY EX", color = NeonZostaje, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                        }
                    }
                ) {
                    GlobalKpiGrid(
                        listOf(
                            GateDashboardMetric("Do przyjęcia", summary.exportToReceive, NeonWc, onOpenExportDeliveries),
                            GateDashboardMetric(
                                "Do raportu",
                                summary.exportToReport,
                                if (summary.exportToReport > 0) AdrAmber else NeonZostaje,
                                onOpenExportDeliveries
                            ),
                            GateDashboardMetric("Przyjęte dziś", summary.exportReceivedToday, NeonB25, onOpenExportDeliveries),
                            GateDashboardMetric("Na stanie", summary.exportInStock, ZoneViolet, onOpenStockTable)
                        )
                    )
                }
            }
        }

        // 2. ROZFORMOWANIA (Import Devanning) live progress card with SectorRingGauge
        item(key = "global_devanning") {
            val targetProgress = (summary.devanningPercent / 100f).coerceIn(0f, 1f)
            val animatedDevanning by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "dashboardDevanningProgress"
            )
            val devanningInteraction = remember { MutableInteractionSource() }
            val haptic = LocalHapticFeedback.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .tactilePressScale(devanningInteraction)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(17.dp),
                        accentColor = NeonZostaje,
                        highlighted = summary.devanningPercent >= 100
                    )
                    .clickable(
                        interactionSource = devanningInteraction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenImportDevanning()
                        }
                    )
                    .testTag("dashboard_devanning_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                            Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    text = "ROZFORMOWANIA (IMPORT DEVANNING)",
                                    color = NeonZostaje,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "W trakcie: $devanningActiveCount • Zakończone i potwierdzone: ${summary.devanningCompletedCount}",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        SectorRingGauge(
                            progress = targetProgress,
                            accentColor = NeonZostaje,
                            centerLabel = "${summary.devanningPercent}%",
                            size = 46.dp,
                            strokeWidth = 4.dp,
                            isComplete = summary.devanningPercent >= 100 && summary.devanningTotalCount > 0
                        )
                    }
                    LinearProgressIndicator(
                        progress = { animatedDevanning },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = NeonZostaje,
                        trackColor = SurfaceInput
                    )
                }
            }
        }

        // 3. OBSŁUGA ADR (Active Hazmat Shipments)
        item(key = "global_adr_section") {
            GateSectionCard(
                title = "OBSŁUGA ADR (${summary.adrDeliveries.size})",
                subtitle = "Aktywne przesyłki niebezpieczne (UN / Klasa / Grupa pakowania)",
                accent = AdrAmber
            ) {
                if (summary.adrDeliveries.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceInput)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Brak przesyłek z zadeklarowanym towarem ADR na magazynie.",
                            color = TextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.adrDeliveries.forEach { d ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AdrAmber.copy(alpha = 0.10f))
                                    .border(1.dp, AdrAmber.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                    .clickable { onSelectDelivery(d) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GlobalAdrDiamondBadge()
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = d.reference,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                        GateContainerZoneBadge(alleyLabel = d.alley)
                                    }
                                    Text(
                                        text = d.formatAdrBadge(),
                                        color = AdrAmber,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val sub = listOfNotNull(
                                        d.principal.takeIf { it.isNotBlank() } ?: d.supplier.takeIf { it.isNotBlank() },
                                        d.bookingRef.takeIf { it.isNotBlank() }?.let { "Booking: $it" }
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            color = TextSecondary,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. INFORMACJE I ALERTY (OUT green tile + EX duplicate bookings + EX unreported completed exports)
        item(key = "global_alerts_section") {
            GateSectionCard(
                title = "INFORMACJE I ALERTY",
                subtitle = "Automatyczna kontrola awizacji wydań (OUT), duplikatów bookingów i raportów (EX)",
                accent = if (totalAlertsCount > 0) AdrAmber else NeonZostaje
            ) {
                // OUT Green Operational Banner
                GlobalAlertBannerTile(
                    codeBadge = "OUT",
                    badgeBg = NeonZostaje,
                    containerBg = NeonZostaje.copy(alpha = 0.11f),
                    borderColor = NeonZostaje.copy(alpha = 0.50f),
                    title = "Nie wykryto uwag do działu awizacji wydań.",
                    body = "Pozostało ${summary.remainingAdvisedDispatches} awizowanych wydań do obsługi.",
                    onClick = onOpenDispatches
                )

                // EX Orange Tile: Duplicate Export Bookings
                if (summary.duplicateBookingAlerts.isNotEmpty()) {
                    val lines = summary.duplicateBookingAlerts.joinToString("\n") { dup ->
                        "• ${dup.bookingRef} (Wystąpienia: ${dup.occurrences}) - ${dup.principalOrSupplier}"
                    }
                    val firstDupId = summary.duplicateBookingAlerts.first().deliveryIds.firstOrNull()
                    val firstDupDelivery = deliveries.firstOrNull { it.id == firstDupId }
                    GlobalAlertBannerTile(
                        codeBadge = "EX",
                        badgeBg = AdrAmber,
                        containerBg = AdrAmber.copy(alpha = 0.12f),
                        borderColor = AdrAmber.copy(alpha = 0.60f),
                        title = "Wykryto duplikaty bookingów przesyłek eksportowych",
                        body = lines,
                        onClick = {
                            if (firstDupDelivery != null) onSelectDelivery(firstDupDelivery)
                            else onOpenExportDeliveries()
                        }
                    )
                }

                // EX Orange Tiles: Completed formation without client/admin report
                summary.unreportedExportAlerts.forEach { alert ->
                    val matchingDelivery = deliveries.firstOrNull { it.id == alert.deliveryId }
                    GlobalAlertBannerTile(
                        codeBadge = "EX",
                        badgeBg = AdrAmber,
                        containerBg = AdrAmber.copy(alpha = 0.12f),
                        borderColor = AdrAmber.copy(alpha = 0.55f),
                        title = "${alert.completedDateLabel} Booking:${alert.bookingRef} - ${alert.principalOrSupplier}",
                        body = "Formowanie zakończono o ${alert.completedTimeLabel}. Lecz nie wysłano raportu do klienta — kliknij, aby otworzyć i wysłać raport 100%.",
                        onClick = {
                            if (matchingDelivery != null) onSelectDelivery(matchingDelivery)
                            else onOpenExportDeliveries()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GlobalKpiTile(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val animatedCount by animateIntAsState(
        targetValue = count,
        animationSpec = tween(durationMillis = 300),
        label = "globalKpi_$label"
    )
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .tactilePressScale(interactionSource, pressedScale = 0.955f)
            .uhdGlassSurface(
                shape = RoundedCornerShape(13.dp),
                accentColor = accent,
                highlighted = count > 0
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = animatedCount.toString(),
            color = accent,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GlobalAdrDiamondBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(34.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .rotate(45f)
                .background(AdrAmber, RoundedCornerShape(3.dp))
                .border(1.5.dp, Color.Black, RoundedCornerShape(3.dp))
        )
        Text(
            text = "ADR",
            color = Color.Black,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun GlobalAlertBannerTile(
    codeBadge: String,
    badgeBg: Color,
    containerBg: Color,
    borderColor: Color,
    title: String,
    body: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(containerBg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 42.dp, minHeight = 36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(badgeBg)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = codeBadge,
                color = DarkBackground,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 11.sp
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp
            )
            Text(
                text = body,
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
        if (codeBadge == "EX") {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = badgeBg,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
