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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Sync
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
internal fun GateTeamAndLogTab(
    isAdmin: Boolean,
    users: List<String>,
    roleAssignments: Map<String, Set<String>>,
    auditEvents: List<GateAuditEvent>,
    kpiMetrics: GateKpiMetrics,
    cloudSyncSummary: GateCloudSyncSummary,
    onConnectGoogleAccount: () -> Unit,
    onDisconnectGoogleAccount: () -> Unit = {},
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
                GateAuditFilter.TRANSPORT -> ev.action.startsWith("TRANSPORT") || ev.action.startsWith("DRIVER")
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
                    GateStatChip("SLA NA CZAS", "${kpiMetrics.onTimePercent}%", if (kpiMetrics.onTimePercent >= 85) NeonZostaje else NeonWc)
                    GateStatChip("DOSTAWY", "${kpiMetrics.closedDeliveries}/${kpiMetrics.totalDeliveries}", NeonB25)
                    GateStatChip("ROZBIEŻN.", kpiMetrics.discrepancyCount, if (kpiMetrics.discrepancyCount > 0) NeonWc else TextMuted)
                    GateStatChip("BLOKADY", kpiMetrics.blockedUnits, if (kpiMetrics.blockedUnits > 0) NeonError else TextMuted)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GateStatChip("JEDN. ZAŁAD.", "${kpiMetrics.totalUnitsLoaded}/${kpiMetrics.totalUnitsRegistered}", NeonB10)
                    GateStatChip("TRANSP. NA TER.", kpiMetrics.activeTransportsCount, NeonPaton)
                    GateStatChip("ŚR. POBYT", "${kpiMetrics.avgTransportDwellMinutes}m", TextPrimary)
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
            val statusAccent = when {
                cloudSyncSummary.isRealtimeActive -> NeonZostaje
                cloudSyncSummary.hasPermissionError -> NeonError
                cloudSyncSummary.isSignedIn -> NeonB25
                else -> NeonWc
            }
            GateSectionCard(
                title = "CHMURA GATE • CZAS RZECZYWISTY (LIVE)",
                subtitle = "Automatyczna synchronizacja na żywo Firestore (snapshots) i Storage w bazie KapiKluska Global.",
                accent = statusAccent,
                headerAction = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .background(statusAccent.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                            .border(1.dp, statusAccent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        if (cloudSyncSummary.isRealtimeActive) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(NeonZostaje, CircleShape)
                            )
                        } else {
                            Icon(
                                imageVector = if (cloudSyncSummary.isSignedIn && !cloudSyncSummary.hasPermissionError) {
                                    Icons.Filled.CloudDone
                                } else {
                                    Icons.Filled.CloudOff
                                },
                                contentDescription = null,
                                tint = statusAccent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = when {
                                cloudSyncSummary.isRealtimeActive -> "LIVE AKTYWNY"
                                cloudSyncSummary.hasPermissionError -> "BRAK UPRAWNIEŃ"
                                cloudSyncSummary.isSignedIn -> "ŁĄCZENIE LIVE..."
                                else -> "OFFLINE"
                            },
                            color = statusAccent,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            ) {
                if (cloudSyncSummary.isSignedIn) {
                    Text(
                        text = if (cloudSyncSummary.isAnonymousSession) {
                            "Tryb sesji: SESJA MAGAZYNOWA (anonimowa)"
                        } else {
                            "Konto chmury Google: ${cloudSyncSummary.signedInEmail ?: "Połączono"}"
                        },
                        color = if (cloudSyncSummary.hasPermissionError) NeonWc else NeonZostaje,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            cloudSyncSummary.isRealtimeActive ->
                                "Zmiany dostaw, palet, wydań, transportu i zdjęć odświeżają się natychmiast na wszystkich urządzeniach."
                            cloudSyncSummary.hasPermissionError && cloudSyncSummary.isAnonymousSession ->
                                "Połącz konto Google lub kliknij synchronizację, aby odnowić uprawnienia sesji chmury."
                            cloudSyncSummary.hasPermissionError ->
                                "Wystąpił błąd uprawnień Firestore — odśwież połączenie lub przełącz konto Google."
                            else ->
                                "Inicjalizowanie strumienia czasu rzeczywistego Firestore..."
                        },
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                } else {
                    Text(
                        text = "Brak aktywnej sesji chmury — zmiany zapisują się lokalnie i zostaną wysłane natychmiast po połączeniu.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                val liveTimestamp = cloudSyncSummary.lastRealtimeEventAt ?: cloudSyncSummary.lastSyncedAt
                Text(
                    text = "Kolejka zapisu: ${cloudSyncSummary.pendingOperations} oper. • Zdjęcia do wysłania: ${cloudSyncSummary.pendingPhotos}" +
                        (liveTimestamp?.let { " • Ostatni impuls LIVE: ${formatGateTimeShort(it)}" } ?: ""),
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
                if (!cloudSyncSummary.isSignedIn) {
                    Button(
                        enabled = !cloudSyncSummary.isSyncing,
                        onClick = onConnectGoogleAccount,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_connect_google_button")
                    ) {
                        Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("POŁĄCZ KONTO GOOGLE (TRYB LIVE)", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !cloudSyncSummary.isSyncing,
                            onClick = onSyncCloudNow,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("gate_sync_now_button")
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (cloudSyncSummary.isSyncing) "SYNCHRONIZACJA..." else "WYMUSZ PEŁNĄ SYNCHRONIZACJĘ",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = !cloudSyncSummary.isSyncing,
                                onClick = onConnectGoogleAccount,
                                border = BorderStroke(1.dp, if (cloudSyncSummary.isAnonymousSession) NeonZostaje.copy(alpha = 0.65f) else BorderDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gate_switch_google_button")
                            ) {
                                Text(
                                    text = if (cloudSyncSummary.isAnonymousSession) "POŁĄCZ GOOGLE" else "ZMIEŃ KONTO",
                                    color = if (cloudSyncSummary.isAnonymousSession) NeonZostaje else TextSecondary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                enabled = !cloudSyncSummary.isSyncing,
                                onClick = onDisconnectGoogleAccount,
                                border = BorderStroke(1.dp, NeonError.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gate_disconnect_google_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    tint = NeonError,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("WYLOGUJ CHMURĘ", color = NeonError, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            item(key = "gate_admin_roles") {
                GateSectionCard(
                    title = "ADMINISTRACJA RÓL GATE",
                    subtitle = "Uprawnienia działają natychmiast w zakładce GATE i trybie bramowym oraz synchronizują się z chmurą (wymagane konto Google administratora).",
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
                            modifier = Modifier.heightIn(min = 48.dp)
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
