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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
internal fun GateTeamAndLogTab(
    isAdmin: Boolean,
    users: List<String>,
    roleAssignments: Map<String, Set<String>>,
    auditEvents: List<GateAuditEvent>,
    kpiMetrics: GateKpiMetrics,
    cloudSyncSummary: GateCloudSyncSummary,
    onConnectGoogleAccount: () -> Unit,
    onSyncCloudNow: () -> Unit,
    onAssignRoles: (String, Set<String>) -> Boolean,
    onMessage: (String) -> Unit
) {
    var roleAssignmentsLocal by remember(roleAssignments) { mutableStateOf(roleAssignments) }
    var roleUser by remember(users) { mutableStateOf(users.firstOrNull().orEmpty()) }
    var roleReceive by remember(roleUser, roleAssignmentsLocal) { mutableStateOf("RECEIVING" in roleAssignmentsLocal[roleUser].orEmpty()) }
    var roleDispatch by remember(roleUser, roleAssignmentsLocal) { mutableStateOf("DISPATCH" in roleAssignmentsLocal[roleUser].orEmpty()) }
    var roleManager by remember(roleUser, roleAssignmentsLocal) { mutableStateOf("MANAGER" in roleAssignmentsLocal[roleUser].orEmpty()) }
    var auditFilter by remember { mutableStateOf(GateAuditFilter.ALL) }

    val filteredAudit = remember(auditEvents, auditFilter) {
        auditEvents.filter { ev ->
            when (auditFilter) {
                GateAuditFilter.ALL -> true
                GateAuditFilter.DELIVERY -> ev.action.startsWith("DELIVERY") || ev.action.startsWith("ARRIVAL")
                GateAuditFilter.UNIT -> ev.action.startsWith("UNIT")
                GateAuditFilter.DISPATCH -> ev.action.startsWith("DISPATCH")
                GateAuditFilter.PHOTO -> ev.action.startsWith("PHOTO")
                GateAuditFilter.DRIVER -> ev.action.startsWith("DRIVER")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "gate_kpi_management_card") {
            GateSectionCard(
                title = "ZARZĄDZANIE — KPI I STATYSTYKI E-BRAMY",
                subtitle = "Bieżąca skuteczność operacyjna terminalu, terminowość SLA i obciążenie ramp.",
                accent = NeonB25,
                headerAction = {
                    Icon(
                        imageVector = Icons.Filled.Analytics,
                        contentDescription = null,
                        tint = NeonB25,
                        modifier = Modifier.size(20.dp)
                    )
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GateKpiValue("SLA NA CZAS", "${kpiMetrics.onTimePercent}%", if (kpiMetrics.onTimePercent >= 85) NeonZostaje else NeonWc)
                    GateKpiValue("DOSTAWY", "${kpiMetrics.closedDeliveries}/${kpiMetrics.totalDeliveries}", NeonB25)
                    GateKpiValue("ROZBIEŻN.", kpiMetrics.discrepancyCount.toString(), if (kpiMetrics.discrepancyCount > 0) NeonWc else TextMuted)
                    GateKpiValue("BLOKADY", kpiMetrics.blockedUnits.toString(), if (kpiMetrics.blockedUnits > 0) NeonError else TextMuted)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GateKpiValue("JEDN. ZAŁAD.", "${kpiMetrics.totalUnitsLoaded}/${kpiMetrics.totalUnitsRegistered}", NeonB10)
                    GateKpiValue("KIER. NA TER.", kpiMetrics.activeDriversCount.toString(), NeonPaton)
                    GateKpiValue("ŚR. POBYT", "${kpiMetrics.avgDriverDwellMinutes}m", TextPrimary)
                }
                Text(
                    text = "Szczyt obłożenia (dziś): ${kpiMetrics.peakSlotLabel}",
                    color = NeonB25,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        item(key = "gate_cloud_sync_card") {
            GateSectionCard(
                title = "SYNCHRONIZACJA CHMUROWA GATE (FIREBASE)",
                subtitle = "Baza SQLite działa offline-first; logowanie Google włącza synchronizację Firestore i Storage.",
                accent = if (cloudSyncSummary.isSignedIn) NeonZostaje else NeonWc,
                headerAction = {
                    Icon(
                        imageVector = if (cloudSyncSummary.isSignedIn) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = if (cloudSyncSummary.isSignedIn) NeonZostaje else NeonWc,
                        modifier = Modifier.size(20.dp)
                    )
                }
            ) {
                if (cloudSyncSummary.isSignedIn) {
                    Text(
                        text = "Konto Google: ${cloudSyncSummary.signedInEmail ?: "Połączono"}",
                        color = NeonZostaje,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Text(
                        text = "Brak aktywnej sesji Google — zmiany zapisują się bezpiecznie lokalnie w kolejce synchronizacji.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "Kolejka zapisu: ${cloudSyncSummary.pendingOperations} oper. • Zdjęcia do wysłania: ${cloudSyncSummary.pendingPhotos}" +
                        (cloudSyncSummary.lastSyncedAt?.let { " • Ostatnio: ${formatGateTimeShort(it)}" } ?: ""),
                    color = TextMuted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                )
                if (!cloudSyncSummary.lastError.isNullOrBlank()) {
                    Text(
                        text = cloudSyncSummary.lastError,
                        color = NeonError,
                        fontSize = 10.5.sp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!cloudSyncSummary.isSignedIn) {
                        Button(
                            enabled = !cloudSyncSummary.isSyncing,
                            onClick = onConnectGoogleAccount,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25, contentColor = DarkBackground),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gate_connect_google_button")
                        ) {
                            Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("POŁĄCZ KONTO GOOGLE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    } else {
                        Button(
                            enabled = !cloudSyncSummary.isSyncing,
                            onClick = onSyncCloudNow,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gate_sync_now_button")
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (cloudSyncSummary.isSyncing) "SYNCHRONIZACJA..." else "SYNCHRONIZUJ Z CHMURĄ",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                        OutlinedButton(
                            enabled = !cloudSyncSummary.isSyncing,
                            onClick = onConnectGoogleAccount,
                            border = BorderStroke(1.dp, BorderDark),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("ZMIEŃ KONTO", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            item(key = "gate_admin_roles") {
                GateSectionCard(
                    title = "ADMINISTRACJA RÓL GATE",
                    subtitle = "Uprawnienia działają natychmiast w zakładce GATE i trybie bramowym. Zapisywane lokalnie na urządzeniu.",
                    accent = NeonPaton
                ) {
                    if (users.isEmpty()) {
                        Text("Brak zdefiniowanych operatorów.", color = TextMuted, fontSize = 11.sp)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            users.forEach { user ->
                                val currentRoles = roleAssignmentsLocal[user].orEmpty()
                                val roleSummary = if (currentRoles.isEmpty()) "BRAK DOSTĘPU" else currentRoles.sorted().joinToString(", ")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (roleUser == user) SurfaceCardHighlight else SurfaceInput)
                                        .border(1.dp, if (roleUser == user) NeonPaton else BorderDark, RoundedCornerShape(10.dp))
                                        .clickable { roleUser = user }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(user, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(roleSummary, color = if (currentRoles.isEmpty()) TextMuted else NeonZostaje, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        if (roleUser.isNotBlank()) {
                            HorizontalDivider(color = BorderDark)
                            Text("ROLE DLA: $roleUser", color = NeonPaton, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { roleReceive = !roleReceive }) {
                                Checkbox(checked = roleReceive, onCheckedChange = { roleReceive = it })
                                Text("PRZYJĘCIE (awizacje, rampa, zdjęcia, skany)", color = TextPrimary, fontSize = 12.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { roleDispatch = !roleDispatch }) {
                                Checkbox(checked = roleDispatch, onCheckedChange = { roleDispatch = it })
                                Text("WYDANIE / ZAŁADUNEK", color = TextPrimary, fontSize = 12.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { roleManager = !roleManager }) {
                                Checkbox(checked = roleManager, onCheckedChange = { roleManager = it })
                                Text("KIEROWNIK (kontrola i ponowne otwarcia)", color = TextPrimary, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val roles = buildSet {
                                        if (roleReceive) add("RECEIVING")
                                        if (roleDispatch) add("DISPATCH")
                                        if (roleManager) add("MANAGER")
                                    }
                                    if (onAssignRoles(roleUser, roles)) {
                                        roleAssignmentsLocal = roleAssignmentsLocal + (roleUser to roles)
                                        onMessage("Zapisano uprawnienia GATE dla: $roleUser")
                                    } else {
                                        onMessage("Nie udało się zapisać ról GATE.")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPaton, contentColor = TextPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("gate_save_roles_button")
                            ) {
                                Text("ZAPISZ UPRAWNIENIA GATE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        item(key = "gate_audit_header") {
            GateSectionCard(
                title = "DZIENNIK OPERACYJNY GATE (${filteredAudit.size})",
                subtitle = "Niezależny rejestr audytowy operacji bramowych."
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GateAuditFilter.entries.forEach { item ->
                        FilterChip(
                            selected = auditFilter == item,
                            onClick = { auditFilter = item },
                            label = { Text(item.label, fontSize = 10.5.sp) },
                            modifier = Modifier.height(38.dp)
                        )
                    }
                }
            }
        }

        if (filteredAudit.isEmpty()) {
            item(key = "gate_audit_empty") {
                GateSectionCard(title = "BRAK ZDARZEŃ") {
                    Text("Brak wpisów dla wybranego filtra.", color = TextMuted, fontSize = 11.sp)
                }
            }
        } else {
            items(filteredAudit, key = { it.id }) { event ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = formatGateTimeShort(event.createdAt),
                        color = TextMuted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(event.action, color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Text(event.details, color = TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun GateKpiValue(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
        Text(
            text = label,
            color = TextMuted,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
