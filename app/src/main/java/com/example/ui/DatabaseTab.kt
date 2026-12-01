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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AwbValidator
import com.example.data.PackageModel
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatabaseTab(viewModel: AppViewModel) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Inbound, 1: History
    var selectedSectorFilter by remember { mutableStateOf("WSZYSTKIE") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showBatchPrintConfirm by remember { mutableStateOf(false) }
    var expandBatchMultiColli by remember { mutableStateOf(true) }
    var activeDetailPkg by remember { mutableStateOf<PackageModel?>(null) }
    var activeTrackingPkg by remember { mutableStateOf<PackageModel?>(null) }

    val context = LocalContext.current
    val inboundPackages by viewModel.inboundPackages.collectAsState()
    val historyPackages by viewModel.historyPackages.collectAsState()
    val zebraConfig by viewModel.zebraConfig.collectAsState()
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
                "WYMAGA POTWIERDZENIA" -> it.status == "WYMAGA POTWIERDZENIA"
                "ZOSTAJE" -> it.dest == "ZOSTAJE" || it.status == "ZOSTAJE"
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
    val reviewCount = remember(currentList) { currentList.count { it.status == "WYMAGA POTWIERDZENIA" } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            // Header Card
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderDark),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(NeonPaton, CircleShape)
                            )
                            Text(
                                "REJESTR BAZY PRZESYŁEK",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp
                            )
                        }
                        if (isPiotrAdmin) {
                            Box(
                                modifier = Modifier
                                    .background(NeonZostaje.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                    .border(1.dp, NeonZostaje.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(11.dp))
                                    Text("ADMIN", color = NeonZostaje, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(SurfaceInput, RoundedCornerShape(10.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column {
                                Text("W BUFORZE", color = TextMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "${inboundPackages.size} (${totalInboundColli} szt • ${String.format(Locale.US, "%.1f", totalInboundWeight)} kg)",
                                    color = NeonB25,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(SurfaceInput, RoundedCornerShape(10.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column {
                                Text("WYDANE DZISIAJ", color = TextMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "${historyPackages.size} (${totalHistoryColli} szt • ${String.format(Locale.US, "%.1f", totalHistoryWeight)} kg)",
                                    color = NeonZostaje,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Crisp Search Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(SurfaceInput)
                    .border(
                        BorderStroke(
                            1.dp,
                            if (searchQuery.isNotBlank()) BorderSpecular else BorderDark
                        ),
                        RoundedCornerShape(24.dp)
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
                        tint = if (searchQuery.isNotBlank()) TextPrimary else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                "Filtruj po AWB lub sektorze...",
                                color = TextMuted,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = TextPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            cursorBrush = SolidColor(TextPrimary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Wyczyść", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sector & Carrier Filter Chips
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val filterChips = buildList {
                        add(Triple("WSZYSTKIE", "WSZYSTKIE", currentList.size))
                        if (reviewCount > 0) add(Triple("WYMAGA POTWIERDZENIA", "DO WERYF.", reviewCount))
                        add(Triple("DHL", "DHL", dhlCount))
                        add(Triple("FEDEX", "FEDEX", fedexCount))
                        add(Triple("PATON", "PATON", patonCount))
                        add(Triple("B25", "B25", b25Count))
                        add(Triple("B10", "B10", b10Count))
                        add(Triple("WC", "WC", wcCount))
                        add(Triple("ZOSTAJE", "ZOSTAJE", zostajeCount))
                        add(Triple("OCZEKIWANIE", "OCZEKIWANIE", oczekiwanieCount))
                    }

                    filterChips.forEach { (filterKey, label, count) ->
                        val isSelected = selectedSectorFilter == filterKey
                        val chipColor = when (filterKey) {
                            "WYMAGA POTWIERDZENIA" -> StatusWarning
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) chipColor.copy(alpha = 0.2f) else SurfaceDark)
                                .border(
                                    BorderStroke(1.dp, if (isSelected) chipColor else BorderDark),
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedSectorFilter = filterKey }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (filterKey == "DHL" || filterKey == "FEDEX") {
                                    Box(modifier = Modifier.size(6.dp).background(chipColor, CircleShape))
                                }
                                Text(
                                    text = label,
                                    color = if (isSelected) TextPrimary else TextSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Box(
                                    modifier = Modifier
                                        .background(if (isSelected) chipColor else SurfaceInput, CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "$count",
                                        color = if (isSelected) Color(0xFF04101A) else TextSecondary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Segmented Sub-Tab Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DarkBackgroundElevated)
                    .border(BorderStroke(1.dp, BorderDark), RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selectedTab == 0) SurfaceCardHighlight else Color.Transparent)
                        .border(
                            BorderStroke(1.dp, if (selectedTab == 0) BorderSpecular else Color.Transparent),
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { selectedTab = 0 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "DO ROZDZIELENIA: ${inboundPackages.size} ($totalInboundColli)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (selectedTab == 0) TextPrimary else TextMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selectedTab == 1) SurfaceCardHighlight else Color.Transparent)
                        .border(
                            BorderStroke(1.dp, if (selectedTab == 1) BorderSpecular else Color.Transparent),
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { selectedTab = 1 },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "HISTORIA WYDANYCH: ${historyPackages.size} ($totalHistoryColli)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (selectedTab == 1) TextPrimary else TextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Admin Copy Packages Bar
            if (isPiotrAdmin) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(13.dp))
                                Text(
                                    "KOPIOWANIE AWB DLA ADMINISTRATORA",
                                    color = NeonZostaje,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "${filteredList.size} przesyłek ($filteredColli szt)",
                                color = TextSecondary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.copyAwbListToClipboard(context, filteredList, includeDetails = false)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                modifier = Modifier.weight(1.3f).height(36.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, "Kopiuj", tint = Color(0xFF041710), modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("KOPIUJ NUMERY (${filteredList.size})", color = Color(0xFF041710), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    viewModel.copyAwbListToClipboard(context, filteredList, includeDetails = true)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                                border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.7f)),
                                modifier = Modifier.weight(1f).height(36.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("+ SEKTORY", color = NeonB25, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Export & Action Row (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.copyReportToClipboard(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                    border = BorderStroke(1.dp, BorderSpecular),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.Description, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("RAPORT", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                if (filteredList.isNotEmpty()) {
                    Button(
                        onClick = { showBatchPrintConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                        modifier = Modifier.weight(1.25f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "Drukuj serię etykiet", tint = Color(0xFF041710), modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("DRUKUJ SERIĘ (${filteredList.size})", color = Color(0xFF041710), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }

                Button(
                    onClick = { showClearConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.14f)),
                    border = BorderStroke(1.dp, NeonError.copy(alpha = 0.7f)),
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = NeonError, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("WYCZYŚĆ", color = NeonError, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        if (filteredList.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Brak przesyłek w wybranym widoku",
                        color = TextMuted,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            itemsIndexed(items = filteredList, key = { index, pkg -> "${index}_${pkg.id}_${pkg.awb}" }) { _, pkg ->
                val sectorColor = when (pkg.dest) {
                    "PATON" -> NeonPaton
                    "B25" -> NeonB25
                    "B10" -> NeonB10
                    "WC" -> NeonWc
                    else -> NeonZostaje
                }
                val isDhl = AwbValidator.isDhl(pkg.awb)
                val isFedex = AwbValidator.isFedEx(pkg.awb)

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.5.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(
                        1.dp,
                        Brush.horizontalGradient(listOf(sectorColor.copy(alpha = 0.5f), BorderDark))
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height(72.dp)
                                .background(sectorColor)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp)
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
                                    val carrierColor = when {
                                        isDhl -> CarrierDhlYellow
                                        isFedex -> CarrierFedExPurple
                                        else -> NeonB25
                                    }
                                    Box(
                                        modifier = Modifier
                                            .background(carrierColor.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                                            .border(1.dp, carrierColor.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.5.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                isDhl -> "DHL"
                                                isFedex -> "FEDEX"
                                                else -> "INNE"
                                            },
                                            color = carrierColor,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Text(
                                        text = pkg.awb,
                                        color = TextPrimary,
                                        style = AwbMonoStyle,
                                        fontSize = 13.5.sp
                                    )

                                    IconButton(
                                        onClick = { viewModel.copySingleAwb(context, pkg.awb) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.ContentCopy,
                                            contentDescription = "Kopiuj AWB",
                                            tint = NeonZostaje,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    var statusExpanded by remember { mutableStateOf(false) }
                                    Box {
                                        val statusColor = when (pkg.status) {
                                            "OCZEKIWANIE" -> NeonWc
                                            "WYMAGA POTWIERDZENIA" -> StatusWarning
                                            "WYDANE" -> NeonB25
                                            else -> NeonZostaje
                                        }
                                        val statusText = if (pkg.status == "WYMAGA POTWIERDZENIA") "DO WERYF." else pkg.status
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(statusColor.copy(alpha = 0.16f))
                                                .border(1.dp, statusColor.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                                .clickable { statusExpanded = true }
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = statusText,
                                                color = statusColor,
                                                fontWeight = FontWeight.Bold,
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

                                    var sectorExpanded by remember { mutableStateOf(false) }
                                    Box {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(sectorColor.copy(alpha = 0.16f))
                                                .border(1.dp, sectorColor.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                                .clickable { sectorExpanded = true }
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = pkg.dest,
                                                color = sectorColor,
                                                fontWeight = FontWeight.Bold,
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

                            Spacer(modifier = Modifier.height(7.dp))

                            val colliText = pkg.colli?.let { "$it szt." } ?: "—"
                            val weightText = pkg.weight?.let { "$it kg" } ?: "—"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .background(SurfaceInput, RoundedCornerShape(6.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.Inventory2, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                                        Text("Colli: $colliText", color = TextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .background(SurfaceInput, RoundedCornerShape(6.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.Scale, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                                        Text(weightText, color = TextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                                    IconButton(
                                        onClick = { viewModel.openPrintEditorForPackage(pkg) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Print, "Drukuj etykietę", tint = NeonZostaje, modifier = Modifier.size(18.dp))
                                    }

                                    IconButton(
                                        onClick = { activeTrackingPkg = pkg },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, "Śledzenie", tint = NeonB25, modifier = Modifier.size(17.dp))
                                    }

                                    IconButton(
                                        onClick = { activeDetailPkg = pkg },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Info, "Detale", tint = NeonB10, modifier = Modifier.size(17.dp))
                                    }

                                    IconButton(
                                        onClick = { viewModel.deletePackage(pkg.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, "Usuń", tint = NeonError, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (activeDetailPkg != null) {
        val pkg = activeDetailPkg!!
        val colliDisplay = pkg.colli?.let { "$it szt." } ?: "—"
        val weightDisplay = pkg.weight?.let { "$it kg" } ?: "—"
        AlertDialog(
            onDismissRequest = { activeDetailPkg = null },
            title = { Text("Szczegóły AWB: ${pkg.awb}", fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily) },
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
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            val selected = pkg
                            activeDetailPkg = null
                            viewModel.openPrintEditorForPackage(selected)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Print, "Drukuj", tint = Color(0xFF04101A), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("EDYTUJ I DRUKUJ ETYKIETĘ (ZEBRA)", color = Color(0xFF04101A), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    if (isPiotrAdmin) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { viewModel.copySingleAwb(context, pkg.awb) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, "Kopiuj", tint = Color(0xFF041710), modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("KOPIUJ TEN NUMER AWB (ADMIN)", color = Color(0xFF041710), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { activeDetailPkg = null }) {
                    Text("ZAMKNIJ")
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (activeTrackingPkg != null) {
        val pkg = activeTrackingPkg!!
        AlertDialog(
            onDismissRequest = { activeTrackingPkg = null },
            title = { Text("Śledzenie Paczki: ${pkg.awb}", fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Wybierz przewoźnika, aby otworzyć zewnętrzny system śledzenia przesyłki:", fontSize = 13.sp, color = TextSecondary)

                    Button(
                        onClick = {
                            val url = "https://www.fedex.com/fedextrack/?trknbr=${pkg.awb}"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            activeTrackingPkg = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CarrierFedExPurple),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("ŚLEDŹ W FEDEX CARGO", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val url = "https://www.dhl.com/pl-pl/home/tracking.html?tracking-id=${pkg.awb}"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            activeTrackingPkg = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CarrierDhlYellow),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("ŚLEDŹ W DHL EXPRESS", color = Color(0xFF070B12), fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeTrackingPkg = null }) {
                    Text("ANULUJ", color = TextSecondary)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("WYCZYSZCZENIE BAZY I CACHE", color = NeonError, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Wybierz zakres operacji czyszczenia. Spowoduje to bezpowrotne usunięcie danych z pamięci aplikacji oraz chmury Firestore:",
                        fontSize = 12.sp,
                        color = TextPrimary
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
                    Text("WYCZYŚĆ BAZĘ I BUFOR", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("ANULUJ", color = TextSecondary)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showBatchPrintConfirm) {
        val labelCount = if (expandBatchMultiColli) filteredColli else filteredList.size
        AlertDialog(
            onDismissRequest = { showBatchPrintConfirm = false },
            title = {
                Text(
                    "WYDRUK SERYJNY ZEBRA ZM600",
                    color = NeonZostaje,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Przygotowano do druku ${filteredList.size} przesyłek ($filteredColli szt. łącznie) w formacie ${zebraConfig.labelWidthMm}×${zebraConfig.labelHeightMm} mm (${zebraConfig.dpi} DPI).",
                        fontSize = 12.sp,
                        color = TextPrimary
                    )
                    Text(
                        text = if (zebraConfig.ipAddress.isNotBlank()) "Drukarka: ${zebraConfig.printerName} (${zebraConfig.ipAddress}:${zebraConfig.port})"
                        else "Brak zapisanego IP drukarki — przejdziesz do ustawień połączenia.",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(SurfaceInput)
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .minimumInteractiveComponentSize()
                            .clickable { expandBatchMultiColli = !expandBatchMultiColli }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Osobne etykiety dla wielopaczek", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("Rozwiń 1/N .. N/N (łącznie $labelCount etykiet)", color = TextSecondary, fontSize = 9.5.sp)
                        }
                        Switch(
                            checked = expandBatchMultiColli,
                            onCheckedChange = { expandBatchMultiColli = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF041710), checkedTrackColor = NeonZostaje)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBatchPrintConfirm = false
                        viewModel.printFilteredPackagesBatch(filteredList, expandBatchMultiColli)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, tint = Color(0xFF041710), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("DRUKUJ ($labelCount ETYKIET)", color = Color(0xFF041710), fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showBatchPrintConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ANULUJ", color = TextSecondary)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }
}
