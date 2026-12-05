package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun GateDashboardTab(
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
        computeGlobalDashboardSummary(deliveries, allUnits, dispatches)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "dash_kpis") {
            GateSectionCard(
                title = "CENTRUM OPERACYJNE CFS / E-BRAMA",
                subtitle = "Podsumowanie załadunków, eksportu, rozformowań oraz alertów ADR na żywo",
                accent = NeonZostaje
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val cols = GateLayoutBreakpoints.dashboardMetricColumnCount(maxWidth.value)
                    val tiles = listOf(
                        Triple("Załadunki otwarte", "${summary.loadingsInProgress}/${summary.remainingAdvisedDispatches}", NeonB25) to onOpenDispatches,
                        Triple("Eksport do przyjęcia", "${summary.exportToReceive}", NeonWc) to onOpenExportDeliveries,
                        Triple("Na magazynie CFS", "${summary.exportInStock} jedn.", NeonZostaje) to onOpenStockTable,
                        Triple("Rozformowania T1/IMP", "${summary.devanningPercent}%", NeonPaton) to onOpenImportDevanning
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tiles.chunked(cols).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { (metric, clickAction) ->
                                    DashboardKpiTile(
                                        label = metric.first,
                                        value = metric.second,
                                        accent = metric.third,
                                        modifier = Modifier.weight(1f),
                                        onClick = clickAction
                                    )
                                }
                                if (rowItems.size < cols) {
                                    repeat(cols - rowItems.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "dash_quick_links") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenStockTable,
                    border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("gate_dash_stock_btn")
                ) {
                    Icon(Icons.Filled.Inventory, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("STANY CFS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NeonB25)
                }
                OutlinedButton(
                    onClick = onOpenSchedule,
                    border = BorderStroke(1.dp, NeonPaton.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("gate_dash_schedule_btn")
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = NeonPaton, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("HARMONOGRAM", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NeonPaton)
                }
            }
        }

        if (summary.unreportedExportAlerts.isNotEmpty() || summary.duplicateBookingAlerts.isNotEmpty() || summary.adrDeliveries.isNotEmpty()) {
            item(key = "dash_alerts") {
                GateSectionCard(
                    title = "ALERTY OPERACYJNE I ZDARZENIA",
                    subtitle = "Brakujące raporty administracyjne, duplikaty bookingów oraz ładunki ADR",
                    accent = NeonWc
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        summary.unreportedExportAlerts.forEach { alert ->
                            val delivery = deliveries.firstOrNull { it.id == alert.deliveryId }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = delivery != null) {
                                        delivery?.let(onSelectDelivery)
                                    },
                                color = NeonWc.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, NeonWc.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = "Brak raportu", tint = NeonWc, modifier = Modifier.size(18.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Eksport gotowy bez raportu 100%: ${alert.reference}",
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            "${alert.principalOrSupplier} • Booking: ${alert.bookingRef} • ${alert.completedDateLabel} ${alert.completedTimeLabel}",
                                            color = TextSecondary,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                    GateStatusBadge("RAPORT", NeonWc)
                                }
                            }
                        }

                        summary.duplicateBookingAlerts.forEach { dup ->
                            Surface(
                                color = NeonError.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, NeonError.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Powtórzony numer bookingu: ${dup.bookingRef} (${dup.occurrences}x)",
                                            color = NeonError,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(dup.principalOrSupplier, color = TextSecondary, fontSize = 10.5.sp)
                                    }
                                    GateStatusBadge("DUPLIKAT", NeonError)
                                }
                            }
                        }

                        summary.adrDeliveries.take(5).forEach { adrDel ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectDelivery(adrDel) },
                                color = Color(0xFFFF6D00).copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFFF9100).copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlobalAdrDiamondBadge(modifier = Modifier.size(28.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${adrDel.reference} • ${adrDel.formatAdrBadge()}",
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(
                                            "Strefa: ${adrDel.alley} • Zleceniodawca: ${adrDel.principal.ifBlank { adrDel.supplier }}",
                                            color = TextSecondary,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "dash_active_deliveries") {
            val openList = remember(deliveries) {
                deliveries.filter { it.closedAt == null }.take(6)
            }
            GateSectionCard(
                title = "AKTYWNE PRZESYŁKI NA RAMPIE / W STREFACH (${openList.size})",
                accent = NeonB25
            ) {
                if (openList.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = TextMuted)
                        Text("Brak otwartych przesyłek — dodaj nową w zakładce DOSTAWY.", color = TextSecondary, fontSize = 12.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        openList.forEach { d ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectDelivery(d) },
                                color = SurfaceVariantDark,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, BorderDark)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${d.reference} (${d.kind.name})",
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp
                                        )
                                        Text(
                                            "${d.supplier} • Jednostki: ${d.actualUnits}/${d.plannedUnits} • Strefa: ${d.alley}",
                                            color = TextSecondary,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                    GateStatusBadge(
                                        text = if (d.arrivedAt != null) d.ramp ?: "NA RAMPIE" else "OCZEKUJE",
                                        color = if (d.arrivedAt != null) NeonZostaje else NeonB25
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clickable(onClick = onClick),
        color = SurfaceVariantDark,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                color = accent,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}
