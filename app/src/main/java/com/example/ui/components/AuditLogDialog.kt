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
import androidx.compose.ui.text.font.FontFamily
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
    
    var selectedFilter by remember { mutableStateOf("WSZYSTKIE") } // "WSZYSTKIE", "SCAN", "STATUS_CHANGE", "ERROR", "SYNC"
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
                .border(1.dp, BorderDark, RoundedCornerShape(16.dp)),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkBackground)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                // Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(NeonPaton, CircleShape)
                            )
                            Text(
                                "REJESTR AUDYTU W CZASIE RZECZYWISTYM",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }
                        Text(
                            "Zarejestrowano wpisów: ${auditLogs.size} • Baza: ${if (isCloudOnline) "FIRESTORE ONLINE" else "LOKALNA"}",
                            color = TextSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier
                            .size(32.dp)
                            .background(SurfaceDark, CircleShape)
                            .border(1.dp, BorderDark, CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Zamknij", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Search Bar & Actions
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
                            .height(42.dp),
                        placeholder = { Text("Szukaj AWB / zdarzenia...", fontSize = 10.sp, color = TextSecondary) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceDark,
                            unfocusedContainerColor = SurfaceDark,
                            focusedBorderColor = NeonB25,
                            unfocusedBorderColor = BorderDark,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp)
                    )

                    // Copy / Export Button
                    Button(
                        onClick = {
                            val textReport = viewModel.exportAuditLogsText()
                            clipboardManager.setText(AnnotatedString(textReport))
                            showCopiedToast = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(42.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("EKSPORT TXT", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }

                    // Clear button
                    IconButton(
                        onClick = { viewModel.clearAuditLogs() },
                        modifier = Modifier
                            .size(42.dp)
                            .background(SurfaceDark, RoundedCornerShape(8.dp))
                            .border(1.dp, NeonError.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Wyczyść logi", tint = NeonError, modifier = Modifier.size(18.dp))
                    }
                }

                AnimatedVisibility(visible = showCopiedToast) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .background(NeonZostaje.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                            .border(1.dp, NeonZostaje, RoundedCornerShape(6.dp))
                            .padding(vertical = 4.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "✅ SKOPIOWANO RAPORT AUDYTOWY W FORMATZE TEKSTOWYM DO SCHOWKA!",
                            color = NeonZostaje,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Filter Category Tags
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) NeonB25 else SurfaceDark)
                                .border(1.dp, if (isSelected) NeonB25 else BorderDark, RoundedCornerShape(12.dp))
                                .clickable { selectedFilter = key }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color.Black else TextSecondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Logs List
                if (filteredLogs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(SurfaceDark, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "BRAK ZDARZEŃ W REJESTRZE AUDYTOWYM",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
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
            .border(1.dp, BorderDark, RoundedCornerShape(8.dp)),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(36.dp)
                    .background(typeColor, RoundedCornerShape(2.dp))
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(typeColor.copy(alpha = 0.15f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = log.type,
                            color = typeColor,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Text(
                        text = log.timestamp,
                        color = TextSecondary,
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = log.message,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )

                if (log.details.isNotBlank()) {
                    Text(
                        text = log.details,
                        color = TextSecondary,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = log.user.take(8),
                color = NeonB25,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(DarkBackground, RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}
