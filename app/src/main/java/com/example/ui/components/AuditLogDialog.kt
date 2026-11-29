package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.WarehouseLogEntry
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel

@Composable
fun AuditLogDialog(
    viewModel: AppViewModel,
    onDismissRequest: () -> Unit
) {
    val auditLogs by viewModel.auditLogs.collectAsState()
    val isCloudOnline by viewModel.isCloudOnline.collectAsState()
    val clipboardManager = LocalClipboardManager.current

    var selectedFilter by remember { mutableStateOf("WSZYSTKIE") }
    var searchQuery by remember { mutableStateOf("") }
    var showCopiedToast by remember { mutableStateOf(false) }

    LaunchedEffect(showCopiedToast) {
        if (showCopiedToast) {
            kotlinx.coroutines.delay(2000)
            showCopiedToast = false
        }
    }

    val filteredLogs: List<WarehouseLogEntry> = remember(auditLogs, selectedFilter, searchQuery) {
        auditLogs.filter { log: WarehouseLogEntry ->
            val matchesFilter = when (selectedFilter) {
                "SKANY" -> log.type == "SCAN"
                "ZMIANY" -> log.type == "STATUS_CHANGE"
                "BŁĘDY" -> log.type == "ERROR"
                "SYNC" -> log.type == "SYNC" || log.type == "SYSTEM"
                else -> true
            }
            val matchesSearch = searchQuery.isBlank() ||
                log.message.contains(searchQuery, ignoreCase = true) ||
                log.details.contains(searchQuery, ignoreCase = true) ||
                log.user.contains(searchQuery, ignoreCase = true) ||
                log.timestamp.contains(searchQuery, ignoreCase = true)

            matchesFilter && matchesSearch
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .border(1.dp, BorderDark, RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = DarkBackgroundElevated)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(NeonPaton, CircleShape)
                            )
                            Text(
                                "REJESTR AUDYTU W CZASIE RZECZYWISTYM",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.3.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            "Zarejestrowano wpisów: ${auditLogs.size} • Baza: ${if (isCloudOnline) "FIRESTORE ONLINE" else "LOKALNA"}",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier
                            .size(36.dp)
                            .background(SurfaceDark, CircleShape)
                            .border(1.dp, BorderDark, CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Zamknij", tint = TextPrimary, modifier = Modifier.size(16.dp))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        placeholder = { Text("Szukaj AWB / zdarzenia...", fontSize = 11.sp, color = TextMuted) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceDark,
                            focusedBorderColor = NeonB25,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp)
                    )

                    Button(
                        onClick = {
                            val textReport = viewModel.exportAuditLogsText()
                            clipboardManager.setText(AnnotatedString(textReport))
                            showCopiedToast = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(46.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFF041710), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("EKSPORT TXT", color = Color(0xFF041710), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }

                    IconButton(
                        onClick = { viewModel.clearAuditLogs() },
                        modifier = Modifier
                            .size(46.dp)
                            .background(SurfaceDark, RoundedCornerShape(10.dp))
                            .border(1.dp, NeonError.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Wyczyść logi", tint = NeonError, modifier = Modifier.size(18.dp))
                    }
                }

                AnimatedVisibility(visible = showCopiedToast) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .background(NeonZostaje.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                            .border(1.dp, NeonZostaje.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(vertical = 6.dp, horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "SKOPIOWANO RAPORT AUDYTOWY DO SCHOWKA",
                            color = NeonZostaje,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "WSZYSTKIE" to "WSZYSTKIE",
                        "SKANY" to "SKANY",
                        "ZMIANY" to "STATUSY",
                        "BŁĘDY" to "BŁĘDY",
                        "SYNC" to "SYSTEM"
                    ).forEach { (key, label) ->
                        val isSelected = selectedFilter == key
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) NeonB25 else SurfaceDark)
                                .border(1.dp, if (isSelected) NeonB25 else BorderDark, RoundedCornerShape(10.dp))
                                .clickable { selectedFilter = key }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color(0xFF04101A) else TextSecondary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (filteredLogs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(SurfaceDark, RoundedCornerShape(12.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "BRAK ZDARZEŃ W REJESTRZE AUDYTOWYM",
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items = filteredLogs, key = { logItem -> logItem.id }) { logItem ->
                            AuditLogRowItem(log = logItem)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AuditLogRowItem(log: WarehouseLogEntry) {
    val typeColor = when (log.type) {
        "SCAN" -> NeonZostaje
        "STATUS_CHANGE" -> NeonB25
        "ERROR" -> NeonError
        "SYNC" -> NeonWc
        else -> NeonB10
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(38.dp)
                    .background(typeColor, RoundedCornerShape(2.dp))
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(typeColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = log.type,
                            color = typeColor,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = log.timestamp,
                        color = TextMuted,
                        fontSize = 9.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = log.message,
                    color = TextPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )

                if (log.details.isNotBlank()) {
                    Text(
                        text = log.details,
                        color = TextSecondary,
                        fontSize = 9.5.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = log.user.take(10),
                color = NeonB25,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(DarkBackground, RoundedCornerShape(6.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}
