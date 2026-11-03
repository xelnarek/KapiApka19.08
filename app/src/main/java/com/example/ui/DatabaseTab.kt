package com.example.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AwbValidator
import com.example.data.PackageModel
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatabaseTab(viewModel: AppViewModel) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Inbound, 1: History
    var selectedSectorFilter by remember { mutableStateOf("WSZYSTKIE") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var activeDetailPkg by remember { mutableStateOf<PackageModel?>(null) }
    var activeTrackingPkg by remember { mutableStateOf<PackageModel?>(null) }

    val context = LocalContext.current
    val inboundPackages by viewModel.inboundPackages.collectAsState()
    val historyPackages by viewModel.historyPackages.collectAsState()
    val isAdmin by viewModel.isAdminState.collectAsState()
    val activeUser by viewModel.activeUser.collectAsState()
    val isPiotrAdmin = isAdmin || activeUser.contains("Piotr", ignoreCase = true) || viewModel.isAdmin()

    val currentList = if (selectedTab == 0) inboundPackages else historyPackages
    val filteredList = remember(currentList, searchQuery, selectedSectorFilter) {
        currentList.filter {
            val matchesQuery = searchQuery.isBlank() || it.awb.contains(searchQuery, ignoreCase = true)
            val matchesSector = when (selectedSectorFilter) {
                "WSZYSTKIE" -> true
                "DHL" -> AwbValidator.isDhl(it.awb)
                "FEDEX" -> AwbValidator.isFedEx(it.awb)
                "OCZEKIWANIE" -> it.status == "OCZEKIWANIE"
                "ZOSTAJE" -> it.status == "ZOSTAJE"
                else -> it.dest == selectedSectorFilter
            }
            matchesQuery && matchesSector
        }
    }

    val totalInboundWeight = remember(inboundPackages) { inboundPackages.sumOf { it.weight ?: 0.0 } }
    val totalHistoryWeight = remember(historyPackages) { historyPackages.sumOf { it.weight ?: 0.0 } }
    val totalInboundColli = remember(inboundPackages) { inboundPackages.sumOf { it.colli ?: 1 } }
    val totalHistoryColli = remember(historyPackages) { historyPackages.sumOf { it.colli ?: 1 } }
    val filteredColli = remember(filteredList) { filteredList.sumOf { it.colli ?: 1 } }

    val dhlCount = remember(currentList) { currentList.count { AwbValidator.isDhl(it.awb) } }
    val fedexCount = remember(currentList) { currentList.count { AwbValidator.isFedEx(it.awb) } }
    val patonCount = remember(currentList) { currentList.count { it.dest == "PATON" } }
    val b25Count = remember(currentList) { currentList.count { it.dest == "B25" } }
    val b10Count = remember(currentList) { currentList.count { it.dest == "B10" } }
    val wcCount = remember(currentList) { currentList.count { it.dest == "WC" } }
    val zostajeCount = remember(currentList) { currentList.count { it.dest == "ZOSTAJE" || it.status == "ZOSTAJE" } }
    val oczekiwanieCount = remember(currentList) { currentList.count { it.status == "OCZEKIWANIE" } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            // Header with metrics summary card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, NeonPaton.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(NeonPaton, CircleShape)
                            )
                            Text(
                                "REJESTR BAZY PRZESYŁEK",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }
                        if (isPiotrAdmin) {
                            Box(
                                modifier = Modifier
                                    .background(NeonZostaje.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                    .border(1.dp, NeonZostaje, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("👑 ADMIN", color = NeonZostaje, fontSize = 8.5.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Metrics Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(DarkBackground, RoundedCornerShape(6.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Column {
                                Text("W BUFORZE", color = TextSecondary, fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                                Text("${inboundPackages.size} przesyłek (${totalInboundColli} paczek, ${String.format("%.1f", totalInboundWeight)} kg)", color = NeonB25, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(DarkBackground, RoundedCornerShape(6.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Column {
                                Text("WYDANE DZISIAJ", color = TextSecondary, fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                                Text("${historyPackages.size} przesyłek (${totalHistoryColli} paczek, ${String.format("%.1f", totalHistoryWeight)} kg)", color = NeonZostaje, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }

            // Search Bar (Clear, unclipped, responsive height)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(SurfaceDark, androidx.compose.foundation.shape.CircleShape)
                    .border(
                        BorderStroke(
                            1.2.dp,
                            if (searchQuery.isNotBlank()) NeonPaton else BorderLight
                        ),
                        androidx.compose.foundation.shape.CircleShape
                    )
                    .shadow(
                        6.dp,
                        androidx.compose.foundation.shape.CircleShape,
                        ambientColor = if (searchQuery.isNotBlank()) NeonPaton else Color.Transparent,
                        spotColor = if (searchQuery.isNotBlank()) NeonPaton else Color.Transparent
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = "Szukaj",
                        tint = if (searchQuery.isNotBlank()) NeonPaton else TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                "Filtruj po AWB lub sektorze...",
                                color = TextSecondary.copy(alpha = 0.9f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            ),
                            cursorBrush = SolidColor(NeonPaton),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Text("✕", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Sector, Carrier & Status Filter Chips Bar with Live Dynamic Counts
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val filterChips = listOf(
                        Triple("WSZYSTKIE", "WSZYSTKIE", currentList.size),
                        Triple("DHL", "🟡 DHL", dhlCount),
                        Triple("FEDEX", "🟣 FEDEX", fedexCount),
                        Triple("PATON", "PATON", patonCount),
                        Triple("B25", "B25", b25Count),
                        Triple("B10", "B10", b10Count),
                        Triple("WC", "WC", wcCount),
                        Triple("ZOSTAJE", "ZOSTAJE", zostajeCount),
                        Triple("OCZEKIWANIE", "OCZEKIWANIE", oczekiwanieCount)
                    )

                    filterChips.forEach { (filterKey, label, count) ->
                        val isSelected = selectedSectorFilter == filterKey
                        val chipColor = when (filterKey) {
                            "DHL" -> CarrierDhlYellow
                            "FEDEX" -> CarrierFedExPurple
                            "PATON" -> NeonPaton
                            "B25" -> NeonB25
                            "B10" -> NeonB10
                            "WC", "OCZEKIWANIE" -> NeonWc
                            "ZOSTAJE" -> NeonZostaje
                            else -> NeonPaton
                        }

                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) chipColor.copy(alpha = 0.28f) else SurfaceDark)
                                .border(
                                    BorderStroke(1.2.dp, if (isSelected) chipColor else BorderDark),
                                    RoundedCornerShape(8.dp)
                                )
                                .then(
                                    if (isSelected) Modifier.shadow(6.dp, RoundedCornerShape(8.dp), ambientColor = chipColor, spotColor = chipColor)
                                    else Modifier
                                )
                                .clickable { selectedSectorFilter = filterKey }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) Color.White else TextSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold
                                )
                                Box(
                                    modifier = Modifier
                                        .background(if (isSelected) chipColor else DarkBackgroundElevated, CircleShape)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "$count",
                                        color = if (isSelected) Color.Black else TextSecondary,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sub-Tab Switcher (Modern Segmented Control)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .border(BorderStroke(1.dp, BorderLight), RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Tab 0: DO ROZDZIELENIA
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selectedTab == 0) NeonPaton.copy(alpha = 0.28f) else Color.Transparent)
                        .border(
                            BorderStroke(1.2.dp, if (selectedTab == 0) NeonPaton else Color.Transparent),
                            RoundedCornerShape(8.dp)
                        )
                        .then(
                            if (selectedTab == 0) Modifier.shadow(8.dp, RoundedCornerShape(8.dp), ambientColor = NeonPaton, spotColor = NeonPaton)
                            else Modifier
                        )
                        .clickable { selectedTab = 0 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "DO ROZDZIELENIA: ${inboundPackages.size} ($totalInboundColli paczek)",
                        fontWeight = FontWeight.Black,
                        fontSize = 9.5.sp,
                        color = if (selectedTab == 0) Color.White else TextSecondary,
                        letterSpacing = 0.3.sp
                    )
                }

                // Tab 1: HISTORIA WYDANYCH
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selectedTab == 1) NeonZostaje.copy(alpha = 0.28f) else Color.Transparent)
                        .border(
                            BorderStroke(1.2.dp, if (selectedTab == 1) NeonZostaje else Color.Transparent),
                            RoundedCornerShape(8.dp)
                        )
                        .then(
                            if (selectedTab == 1) Modifier.shadow(8.dp, RoundedCornerShape(8.dp), ambientColor = NeonZostaje, spotColor = NeonZostaje)
                            else Modifier
                        )
                        .clickable { selectedTab = 1 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "HISTORIA WYDANYCH: ${historyPackages.size} ($totalHistoryColli paczek)",
                        fontWeight = FontWeight.Black,
                        fontSize = 9.5.sp,
                        color = if (selectedTab == 1) Color.White else TextSecondary,
                        letterSpacing = 0.3.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Admin Only: Copy Packages Bar (For Piotr Admin)
            if (isPiotrAdmin) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "👑 KOPIOWANIE AWB DLA ADMINISTRATORA",
                                color = NeonZostaje,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                "${filteredList.size} przesyłek ($filteredColli paczek)",
                                color = TextSecondary,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.copyAwbListToClipboard(context, filteredList, includeDetails = false)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                modifier = Modifier.weight(1.3f).height(32.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, "Kopiuj", tint = Color.Black, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("📋 KOPIUJ NUMERY (${filteredList.size})", color = Color.Black, fontSize = 8.5.sp, fontWeight = FontWeight.Black)
                            }

                            Button(
                                onClick = {
                                    viewModel.copyAwbListToClipboard(context, filteredList, includeDetails = true)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                border = BorderStroke(1.dp, NeonB25),
                                modifier = Modifier.weight(1f).height(32.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("+ SEKTORY", color = NeonB25, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Export & Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(
                    onClick = { viewModel.copyReportToClipboard(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                    modifier = Modifier.weight(1f).height(32.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("📄 KOPIUJ RAPORT", fontSize = 9.sp, fontWeight = FontWeight.Black)
                }

                Button(
                    onClick = { showClearConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.2f)),
                    border = BorderStroke(1.dp, NeonError),
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("⚠️ WYCZYŚĆ BAZĘ", color = NeonError, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        if (filteredList.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Brak przesyłek w wybranym widoku",
                        color = TextSecondary.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            items(items = filteredList, key = { pkg -> pkg.id }) { pkg ->
                val sectorColor = when (pkg.dest) {
                    "PATON" -> NeonPaton
                    "B25" -> NeonB25
                    "B10" -> NeonB10
                    "WC" -> NeonWc
                    else -> NeonZostaje
                }
                val isDhl = pkg.awb.length == 10 && pkg.awb.all { it.isDigit() }
                val isFedex = pkg.awb.length == 12 && pkg.awb.all { it.isDigit() }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .shadow(4.dp, RoundedCornerShape(10.dp), ambientColor = sectorColor.copy(alpha = 0.25f), spotColor = sectorColor.copy(alpha = 0.4f)),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(
                        1.dp,
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            listOf(sectorColor.copy(alpha = 0.65f), BorderDark)
                        )
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height(68.dp)
                                .clip(RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp))
                                .background(sectorColor)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                // Carrier Badge
                                Box(
                                    modifier = Modifier
                                        .background(
                                            when {
                                                isDhl -> CarrierDhlYellow.copy(alpha = 0.22f)
                                                isFedex -> CarrierFedExPurple.copy(alpha = 0.22f)
                                                else -> NeonB25.copy(alpha = 0.22f)
                                            },
                                            RoundedCornerShape(6.dp)
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                isDhl -> CarrierDhlYellow
                                                isFedex -> CarrierFedExPurple
                                                else -> NeonB25
                                            },
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.5.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isDhl -> "🟡 DHL"
                                            isFedex -> "🟣 FEDEX"
                                            else -> "📦 INNE"
                                        },
                                        color = when {
                                            isDhl -> CarrierDhlYellow
                                            isFedex -> CarrierFedExPurple
                                            else -> NeonB25
                                        },
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }

                                Text(
                                    text = pkg.awb,
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 14.sp,
                                    letterSpacing = 0.5.sp
                                )

                                IconButton(
                                    onClick = { viewModel.copySingleAwb(context, pkg.awb) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.ContentCopy,
                                        contentDescription = "Kopiuj AWB",
                                        tint = NeonZostaje,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Status Selection Dropdown Badge
                                var statusExpanded by remember { mutableStateOf(false) }
                                Box {
                                    val statusColor = if (pkg.status == "OCZEKIWANIE") NeonWc else NeonZostaje
                                    Box(
                                        modifier = Modifier
                                            .background(statusColor.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                            .border(1.dp, statusColor, RoundedCornerShape(6.dp))
                                            .clickable { statusExpanded = true }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = pkg.status,
                                            color = statusColor,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 9.sp
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = statusExpanded,
                                        onDismissRequest = { statusExpanded = false }
                                    ) {
                                        listOf("ZOSTAJE", "OCZEKIWANIE", "WYDANE").forEach { s ->
                                            DropdownMenuItem(
                                                text = { Text(s, fontWeight = FontWeight.Bold) },
                                                onClick = {
                                                    viewModel.updatePackageStatusAndDest(pkg.id, s, pkg.dest)
                                                    statusExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }

                                // Sector Selection Dropdown Badge
                                var sectorExpanded by remember { mutableStateOf(false) }
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .background(sectorColor.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                            .border(1.dp, sectorColor, RoundedCornerShape(6.dp))
                                            .clickable { sectorExpanded = true }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = pkg.dest,
                                            color = sectorColor,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 9.sp
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = sectorExpanded,
                                        onDismissRequest = { sectorExpanded = false }
                                    ) {
                                        listOf("BRAK", "PATON", "B25", "B10", "WC").forEach { s ->
                                            DropdownMenuItem(
                                                text = { Text(s, fontWeight = FontWeight.Bold) },
                                                onClick = {
                                                    viewModel.updatePackageStatusAndDest(pkg.id, pkg.status, s)
                                                    sectorExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val colliText = pkg.colli?.let { "$it szt." } ?: "—"
                        val weightText = pkg.weight?.let { "$it kg" } ?: "—"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(DarkBackground, RoundedCornerShape(4.dp))
                                        .border(1.dp, BorderDark, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Text("📦 Colli: $colliText", color = TextPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                                Box(
                                    modifier = Modifier
                                        .background(DarkBackground, RoundedCornerShape(4.dp))
                                        .border(1.dp, BorderDark, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Text("⚖️ $weightText", color = TextPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(
                                    onClick = { activeTrackingPkg = pkg },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, "Śledzenie", tint = NeonB25, modifier = Modifier.size(16.dp))
                                }

                                IconButton(
                                    onClick = { activeDetailPkg = pkg },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Filled.Info, "Detale", tint = NeonB10, modifier = Modifier.size(16.dp))
                                }

                                IconButton(
                                    onClick = { viewModel.deletePackage(pkg.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, "Usuń", tint = NeonError, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    // Detail Dialog Modal
    if (activeDetailPkg != null) {
        val pkg = activeDetailPkg!!
        val colliDisplay = pkg.colli?.let { "$it szt." } ?: "—"
        val weightDisplay = pkg.weight?.let { "$it kg" } ?: "—"
        AlertDialog(
            onDismissRequest = { activeDetailPkg = null },
            title = { Text("Szczegóły AWB: ${pkg.awb}", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Identyfikator: ${pkg.id}")
                    Text("Ilość sztuk (Colli): $colliDisplay")
                    Text("Waga całkowita: $weightDisplay")
                    Text("Sektor docelowy: ${pkg.dest}")
                    Text("Status przepływu: ${pkg.status}")
                    Text("Data wprowadzenia: ${pkg.dateIn}")
                    if (pkg.historyTime != null) {
                        Text("Czas wydania: ${pkg.historyTime}")
                    }
                    if (isPiotrAdmin) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { viewModel.copySingleAwb(context, pkg.awb) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, "Kopiuj", tint = Color.Black, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("KOPIUJ TEN NUMER AWB (PIOTR ADMIN)", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { activeDetailPkg = null }) {
                    Text("ZAMKNIJ")
                }
            }
        )
    }

    // Carrier Tracking Dialog
    if (activeTrackingPkg != null) {
        val pkg = activeTrackingPkg!!
        AlertDialog(
            onDismissRequest = { activeTrackingPkg = null },
            title = { Text("Szybkie Śledzenie Paczki: ${pkg.awb}", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Wybierz przewoźnika, aby otworzyć zewnętrzny system śledzenia przesyłki:", fontSize = 13.sp)

                    Button(
                        onClick = {
                            val url = "https://www.fedex.com/fedextrack/?trknbr=${pkg.awb}"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            activeTrackingPkg = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🔵 ŚLEDŹ W FEDEX CARGO", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val url = "https://www.dhl.com/pl-pl/home/tracking.html?tracking-id=${pkg.awb}"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            activeTrackingPkg = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonWc),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🟡 ŚLEDŹ W DHL EXPRESS", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeTrackingPkg = null }) {
                    Text("ANULUJ")
                }
            }
        )
    }

    // Clear DB Warning Modal
    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("WYCZYSZCZENIE BAZY I CACHE", color = NeonError, fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Wybierz zakres operacji czyszczenia. Spowoduje to bezpowrotne usunięcie danych z pamięci aplikacji oraz chmury Firestore:",
                        fontSize = 12.sp,
                        color = Color.White
                    )
                    Text(
                        "• Usuwa wszystkie paczki z bufora (oczekujące i zostające)\n• Usuwa historię wydań i sesji skanowania\n• Czyści pamięć podręczną (Cache) Firestore",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.wipeAllSessionAndCache()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonError)
                ) {
                    Text("🗑️ WYCZYŚĆ BAZĘ I BUFOR (LOKALNIE I W CHMURZE)")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("ANULUJ")
                }
            }
        )
    }
}
