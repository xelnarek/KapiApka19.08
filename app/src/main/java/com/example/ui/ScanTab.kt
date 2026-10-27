package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AwbValidator
import com.example.ui.components.CameraScannerView
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun ScanTab(viewModel: AppViewModel) {
    var barcode by remember { mutableStateOf("") }
    var isLiveCameraActive by remember { mutableStateOf(false) }
    var cameraScanBehavior by remember { mutableStateOf("continuous") } // "continuous" or "single"
    var scanDelayMs by remember { mutableLongStateOf(2000L) } // 2000L (2s base), 3000L (3s), 4000L (4s)
    var showQuickPasteDialog by remember { mutableStateOf(false) }
    var quickPasteText by remember { mutableStateOf("") }
    var quickPasteStatus by remember { mutableStateOf("OCZEKIWANIE") }

    var historyFilter by remember { mutableStateOf("WSZYSTKIE") }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val cameraPermissionState = rememberPermissionState(android.Manifest.permission.CAMERA)
    val micPermissionState = rememberPermissionState(android.Manifest.permission.RECORD_AUDIO)

    val scanStatus by viewModel.scanStatus.collectAsState()
    val recentHistory by viewModel.recentScanHistory.collectAsState()
    val inboundPackages by viewModel.inboundPackages.collectAsState()
    val historyPackages by viewModel.historyPackages.collectAsState()
    val carrierScanFilter by viewModel.carrierScanFilter.collectAsState()
    val multiColliStepByStep by viewModel.multiColliStepByStep.collectAsState()
    val isAdmin by viewModel.isAdminState.collectAsState()
    val activeUser by viewModel.activeUser.collectAsState()
    val isPiotrAdmin = isAdmin || activeUser.contains("Piotr", ignoreCase = true) || viewModel.isAdmin()

    val pendingCount = inboundPackages.count { it.status == "OCZEKIWANIE" }
    val zostajeCount = inboundPackages.count { it.status == "ZOSTAJE" }
    val issuedCount = historyPackages.size

    val filteredHistory = remember(recentHistory, historyFilter) {
        recentHistory.filter { entry ->
            when (historyFilter) {
                "WSZYSTKIE" -> true
                "DHL" -> AwbValidator.isDhl(entry.awb)
                "FEDEX" -> AwbValidator.isFedEx(entry.awb)
                "PATON" -> entry.dest == "PATON"
                "B25" -> entry.dest == "B25"
                "B10" -> entry.dest == "B10"
                "WC" -> entry.dest == "WC"
                "ZOSTAJE" -> entry.dest == "ZOSTAJE"
                else -> true
            }
        }
    }

    val statusColor by animateColorAsState(
        targetValue = when {
            scanStatus.isError || scanStatus.dest == "ERROR" -> NeonError
            scanStatus.dest == "PATON" -> NeonPaton
            scanStatus.dest == "B25" -> NeonB25
            scanStatus.dest == "B10" -> NeonB10
            scanStatus.dest == "WC" -> NeonWc
            scanStatus.dest == "ZOSTAJE" -> NeonZostaje
            else -> BorderDark
        },
        label = "statusColor"
    )

    // Quick Mass Paste Dialog (Bazowy status: OCZEKIWANIE / ZOSTAJE)
    if (showQuickPasteDialog) {
        AlertDialog(
            onDismissRequest = { showQuickPasteDialog = false },
            title = {
                Text(
                    "Wklejanie Paczek Masowo",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Wklej listę numerów lub treść z maila. Wybierz czy paczki mają trafić jako awizacja (OCZEKIWANIE) czy bezpośrednio na fizyczny stan (ZOSTAJE).",
                        fontSize = 10.sp,
                        color = TextSecondary,
                        lineHeight = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Status Toggle Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = quickPasteStatus == st
                            val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                                    .background(
                                        if (isSel) color.copy(alpha = 0.2f) else DarkBackground,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSel) color else BorderDark,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { quickPasteStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (st == "OCZEKIWANIE") "⏳ OCZEKIWANIE" else "📦 ZOSTAJE",
                                    color = if (isSel) color else TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = quickPasteText,
                        onValueChange = { quickPasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        placeholder = {
                            Text(
                                "Wklej numery lub wiersze:\n1234567890\n0987654321;2;15.5\n1122334455;PATON",
                                color = TextSecondary.copy(alpha = 0.5f),
                                fontSize = 11.sp
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = if (quickPasteStatus == "OCZEKIWANIE") NeonWc else NeonZostaje,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = DarkBackground,
                            unfocusedContainerColor = DarkBackground.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                val clip = clipboard.getText()?.text
                                if (!clip.isNullOrBlank()) {
                                    quickPasteText = clip
                                }
                            }
                        ) {
                            Text("📋 ZE SCHOWKA", color = NeonB10, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (quickPasteText.isNotBlank()) {
                            viewModel.parseAndImportFlexible(quickPasteText, importTarget = "package", directToDb = true, defaultStatus = quickPasteStatus)
                            quickPasteText = ""
                            showQuickPasteDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (quickPasteStatus == "OCZEKIWANIE") NeonWc else NeonZostaje)
                ) {
                    Text(
                        if (quickPasteStatus == "OCZEKIWANIE") "ZAPISZ (OCZEKIWANIE)" else "ZAPISZ (ZOSTAJE)",
                        color = Color.Black,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickPasteDialog = false }) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                // Header: Modern Glass Workflow Stats (OCZEKUJE -> ZOSTAJE -> WYDANE)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Pending Card
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .shadow(16.dp, RoundedCornerShape(20.dp), ambientColor = NeonWc.copy(alpha=0.3f), spotColor = NeonWc.copy(alpha=0.5f))
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        SurfaceDark,
                                        DarkBackgroundElevated
                                    )
                                )
                            )
                            .border(
                                BorderStroke(
                                    1.dp,
                                    Brush.verticalGradient(
                                        listOf(NeonWc.copy(alpha = 0.5f), BorderDark)
                                    )
                                ),
                                RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(modifier = Modifier.size(5.dp).background(NeonWc, CircleShape))
                                Text("OCZEKUJE", fontSize = 8.5.sp, color = NeonWc, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text("$pendingCount", fontSize = 21.sp, style = MetricMonoStyle, color = Color.White)
                        }
                    }

                    // Zostaje Card
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .shadow(16.dp, RoundedCornerShape(20.dp), ambientColor = NeonZostaje.copy(alpha=0.3f), spotColor = NeonZostaje.copy(alpha=0.5f))
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        SurfaceDark,
                                        DarkBackgroundElevated
                                    )
                                )
                            )
                            .border(
                                BorderStroke(
                                    1.dp,
                                    Brush.verticalGradient(
                                        listOf(NeonZostaje.copy(alpha = 0.6f), BorderDark)
                                    )
                                ),
                                RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(modifier = Modifier.size(5.dp).background(NeonZostaje, CircleShape))
                                Text("ZOSTAJE", fontSize = 8.5.sp, color = NeonZostaje, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text("$zostajeCount", fontSize = 21.sp, style = MetricMonoStyle, color = Color.White)
                        }
                    }

                    // Issued Card
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .shadow(16.dp, RoundedCornerShape(20.dp), ambientColor = NeonB25.copy(alpha=0.3f), spotColor = NeonB25.copy(alpha=0.5f))
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        SurfaceDark,
                                        DarkBackgroundElevated
                                    )
                                )
                            )
                            .border(
                                BorderStroke(
                                    1.dp,
                                    Brush.verticalGradient(
                                        listOf(NeonB25.copy(alpha = 0.6f), BorderDark)
                                    )
                                ),
                                RoundedCornerShape(20.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(modifier = Modifier.size(5.dp).background(NeonB25, CircleShape))
                                Text("WYDANE", fontSize = 8.5.sp, color = NeonB25, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text("$issuedCount", fontSize = 21.sp, style = MetricMonoStyle, color = Color.White)
                        }
                    }
                }

                // Quick Action Bar: Wklej Masowo, Cofnij, Dyktuj
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Button 1: Wklej paczki masowo
                    Card(
                        modifier = Modifier
                            .weight(1.3f)
                            .height(42.dp)
                            .shadow(8.dp, androidx.compose.foundation.shape.CircleShape, ambientColor = NeonZostaje.copy(alpha=0.4f), spotColor = NeonZostaje.copy(alpha=0.6f))
                            .border(1.dp, NeonZostaje.copy(alpha = 0.5f), androidx.compose.foundation.shape.CircleShape)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable { showQuickPasteDialog = true },
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        shape = androidx.compose.foundation.shape.CircleShape
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.ContentPaste, "Wklej masowo", tint = NeonZostaje, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WKLEJ MASOWO", fontSize = 9.sp, fontWeight = FontWeight.Black, color = NeonZostaje)
                        }
                    }

                    // Button 2: Cofnij skan
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .border(1.dp, BorderDark, androidx.compose.foundation.shape.CircleShape)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable { viewModel.undoLastScan() },
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        shape = androidx.compose.foundation.shape.CircleShape
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, "Cofnij", tint = NeonWc, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("COFNIJ", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }

                    // Button 3: Dyktuj
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .border(1.dp, BorderDark, androidx.compose.foundation.shape.CircleShape)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable {
                                if (micPermissionState.status.isGranted) viewModel.startListening()
                                else micPermissionState.launchPermissionRequest()
                            },
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        shape = androidx.compose.foundation.shape.CircleShape
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Mic, "Mikrofon", tint = NeonB25, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("DYKTUJ", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                }

                // Embedded Camera Scanner View Box (Pokazywany po kliknięciu APARAT)
                AnimatedVisibility(
                    visible = isLiveCameraActive,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .background(SurfaceDark, RoundedCornerShape(10.dp))
                            .border(1.dp, NeonB25, RoundedCornerShape(10.dp))
                            .padding(8.dp)
                    ) {
                        // Header: Camera Status & Close Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.CameraAlt,
                                    "Kamera",
                                    tint = NeonB25,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column {
                                    Text(
                                        "KAMERA LIVE SKANER",
                                        color = NeonB25,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 11.sp,
                                        letterSpacing = 0.5.sp
                                    )
                                    Text(
                                        if (cameraScanBehavior == "single") "Tryb pojedynczy (1 skan)"
                                        else "Tryb ciągły (odstęp ${scanDelayMs / 1000}s)",
                                        color = NeonZostaje,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Button(
                                onClick = { isLiveCameraActive = false },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonError),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    "⏹ ZAMKNIJ",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                        }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Row of Mode and Delay Selectors
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Scan Mode: POJEDYNCZY vs CIĄGŁY
                        Row(
                            modifier = Modifier
                                .background(DarkBackground, RoundedCornerShape(6.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(
                                "single" to "⚪ POJEDYNCZY",
                                "continuous" to "🟢 CIĄGŁY"
                            ).forEach { (modeKey, modeLabel) ->
                                val isSelected = cameraScanBehavior == modeKey
                                Box(
                                    modifier = Modifier
                                        .background(
                                            if (isSelected) (if (modeKey == "continuous") NeonZostaje else NeonB10).copy(alpha = 0.25f) else Color.Transparent,
                                            RoundedCornerShape(4.dp)
                                        )
                                        .border(
                                            1.dp,
                                            if (isSelected) (if (modeKey == "continuous") NeonZostaje else NeonB10) else Color.Transparent,
                                            RoundedCornerShape(4.dp)
                                        )
                                        .clickable { cameraScanBehavior = modeKey }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = modeLabel,
                                        color = if (isSelected) Color.White else TextSecondary,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }

                        // Delay / Cooldown Selector: 2s (MIN/BAZA) / 3s / 4s
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("ODSTĘP:", color = TextSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier
                                    .background(DarkBackground, RoundedCornerShape(6.dp))
                                    .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf(
                                    2000L to "2s (MIN)",
                                    3000L to "3s",
                                    4000L to "4s"
                                ).forEach { (delayVal, delayLabel) ->
                                    val isSelected = scanDelayMs == delayVal
                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (isSelected) NeonWc.copy(alpha = 0.25f) else Color.Transparent,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) NeonWc else Color.Transparent,
                                                RoundedCornerShape(4.dp)
                                            )
                                            .clickable { scanDelayMs = delayVal }
                                            .padding(horizontal = 5.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = delayLabel,
                                            color = if (isSelected) NeonWc else TextSecondary,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                            }
                        }
                    }

                        Spacer(modifier = Modifier.height(6.dp))
                        CameraScannerView(
                            isScanningActive = isLiveCameraActive,
                            scanMode = cameraScanBehavior,
                            scanDelayMs = scanDelayMs,
                            onDelayChanged = { scanDelayMs = it },
                            onBarcodeScanned = { scannedCode ->
                                viewModel.processScan(scannedCode)
                                if (cameraScanBehavior == "single") {
                                    coroutineScope.launch {
                                        kotlinx.coroutines.delay(2500L)
                                        isLiveCameraActive = false
                                    }
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Carrier Scan Filter Selector (DHL / FEDEX / WSZYSTKIE) + Multi-Colli Mode
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "ALL" to "🟢 WSZYSTKIE",
                        "DHL" to "🟡 DHL",
                        "FEDEX" to "🔵 FEDEX"
                    ).forEach { (filterKey, label) ->
                        val isSelected = carrierScanFilter == filterKey
                        val chipColor = when (filterKey) {
                            "DHL" -> NeonZostaje
                            "FEDEX" -> NeonB25
                            else -> NeonB10
                        }
                        Box(
                            modifier = Modifier
                                .weight(if (filterKey == "ALL") 0.9f else 0.8f)
                                .background(if (isSelected) chipColor.copy(alpha = 0.25f) else SurfaceDark, RoundedCornerShape(6.dp))
                                .border(1.dp, if (isSelected) chipColor else BorderDark, RoundedCornerShape(6.dp))
                                .clickable { viewModel.setCarrierScanFilter(filterKey) }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) chipColor else TextSecondary,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    // Multi-colli mode toggle chip
                    Box(
                        modifier = Modifier
                            .weight(1.3f)
                            .background(if (multiColliStepByStep) NeonB25.copy(alpha = 0.25f) else SurfaceDark, RoundedCornerShape(6.dp))
                            .border(1.dp, if (multiColliStepByStep) NeonB25 else BorderDark, RoundedCornerShape(6.dp))
                            .clickable { viewModel.toggleMultiColliMode() }
                            .padding(vertical = 5.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (multiColliStepByStep) "📦 WIELOPACZKI: 1/N" else "⚡ 1 SKAN = CAŁOŚĆ",
                            color = if (multiColliStepByStep) NeonB25 else TextSecondary,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                // Inline Barcode Input & Scan Button with Camera Button Right Next To It
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it.uppercase() },
                        placeholder = { Text("WPISZ LUB ZESKANUJ AWB...", color = TextSecondary, fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = NeonZostaje,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceDark,
                            unfocusedContainerColor = SurfaceDark.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (barcode.isNotBlank()) {
                                    viewModel.processScan(barcode)
                                    barcode = ""
                                }
                                keyboardController?.hide()
                                focusManager.clearFocus()
                            }
                        )
                    )

                    // Przycisk funkcji aparatu zaraz obok pola i przycisku SKANUJ
                    Button(
                        onClick = {
                            if (cameraPermissionState.status.isGranted) {
                                isLiveCameraActive = !isLiveCameraActive
                            } else {
                                cameraPermissionState.launchPermissionRequest()
                            }
                        },
                        modifier = Modifier
                            .height(52.dp)
                            .widthIn(min = 54.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLiveCameraActive) NeonError else NeonB25
                        ),
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = "Aparat",
                                tint = if (isLiveCameraActive) Color.White else Color.Black,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                if (isLiveCameraActive) "ZAMKNIJ" else "APARAT",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isLiveCameraActive) Color.White else Color.Black
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (barcode.isNotBlank()) {
                                viewModel.processScan(barcode)
                                barcode = ""
                            }
                            keyboardController?.hide()
                            focusManager.clearFocus()
                        },
                        modifier = Modifier
                            .height(52.dp)
                            .widthIn(min = 82.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "SKANUJ",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.Black,
                            letterSpacing = 0.5.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Unified Status Panel Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(16.dp, RoundedCornerShape(16.dp), ambientColor = statusColor.copy(alpha = 0.4f), spotColor = statusColor.copy(alpha = 0.6f))
                        .background(
                            if (scanStatus.isError) NeonError.copy(alpha = 0.15f)
                            else SurfaceDark,
                            RoundedCornerShape(16.dp)
                        )
                        .border(
                            if (scanStatus.isError) 2.dp else 1.5.dp,
                            statusColor,
                            RoundedCornerShape(16.dp)
                        )
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (scanStatus.isError) "⚠️ KOMUNIKAT BŁĘDU" else "STATUS SKANU",
                                color = if (scanStatus.isError) NeonError else TextSecondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                            if (scanStatus.timestamp.isNotEmpty()) {
                                Text(
                                    text = scanStatus.timestamp,
                                    color = if (scanStatus.isError) NeonError.copy(alpha = 0.8f) else TextSecondary.copy(alpha = 0.5f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = scanStatus.title,
                            color = if (scanStatus.isError) NeonError else TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black
                        )

                        if (scanStatus.detail.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = scanStatus.detail,
                                color = if (scanStatus.isError) Color.White else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (scanStatus.isError) FontWeight.Bold else FontWeight.Medium
                            )
                        }

                        // Piotr Admin Quick Copy Button in Status
                        if (isPiotrAdmin && scanStatus.awb.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = { viewModel.copySingleAwb(context, scanStatus.awb) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.height(28.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, "Kopiuj AWB", tint = Color.Black, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("KOPIUJ AWB (${scanStatus.awb})", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }
                        }

                        // Prominent Sektor / Zostaje Badge with Futuristic HUD styling & Luxury Glow
                        if (scanStatus.dest.isNotEmpty() && scanStatus.dest != "ERROR") {
                            val isDhl = AwbValidator.isDhl(scanStatus.awb)
                            val isFedex = AwbValidator.isFedEx(scanStatus.awb)
                            Spacer(modifier = Modifier.height(10.dp))
                            
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Carrier Badge
                                if (isDhl || isFedex) {
                                    val carrierColor = if (isDhl) NeonZostaje else NeonB25
                                    Box(
                                        modifier = Modifier
                                            .shadow(8.dp, RoundedCornerShape(10.dp), ambientColor = carrierColor, spotColor = carrierColor)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(carrierColor.copy(alpha = 0.25f), SurfaceDark)
                                                ),
                                                RoundedCornerShape(10.dp)
                                            )
                                            .border(1.2.dp, carrierColor, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = if (isDhl) "🟡 DHL EXPRESS" else "🔵 FEDEX GROUND",
                                            color = carrierColor,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 11.sp,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }

                                // Sector Badge (Grand Glowing Cyber Pill)
                                Box(
                                    modifier = Modifier
                                        .shadow(16.dp, RoundedCornerShape(10.dp), ambientColor = statusColor, spotColor = statusColor)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(statusColor.copy(alpha = 0.3f), DarkBackgroundElevated)
                                            ),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .border(
                                            BorderStroke(
                                                1.5.dp,
                                                Brush.linearGradient(
                                                    listOf(statusColor, statusColor.copy(alpha = 0.4f))
                                                )
                                            ),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 18.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = if (scanStatus.dest == "ZOSTAJE") "STAN: ZOSTAJE" else "SEKTOR: ${scanStatus.dest}",
                                        color = statusColor,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp,
                                        letterSpacing = 1.sp
                                    )
                                }
                            }
                        }

                        // Szybkie przyciski wyboru sektora, jeśli paczka jest na stanie
                        if (scanStatus.awb.isNotBlank() && scanStatus.dest == "ZOSTAJE" && !scanStatus.isError) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Szybkie wydanie do sektora:", color = TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                            Spacer(modifier = Modifier.height(5.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                listOf("PATON", "B25", "B10", "WC").forEach { sec ->
                                    val secColor = when (sec) {
                                        "PATON" -> NeonPaton
                                        "B25" -> NeonB25
                                        "B10" -> NeonB10
                                        "WC" -> NeonWc
                                        else -> NeonB10
                                    }
                                    Button(
                                        onClick = {
                                            viewModel.updateDestination(scanStatus.awb, sec)
                                            viewModel.processScan(scanStatus.awb)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = secColor.copy(alpha = 0.2f)),
                                        border = androidx.compose.foundation.BorderStroke(1.2.dp, secColor),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(sec, color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        if (scanStatus.colliTotal > 0) {
                            val safeScanned = maxOf(1, scanStatus.colliScanned)
                            val safeTotal = maxOf(1, scanStatus.colliTotal)
                            Spacer(modifier = Modifier.height(8.dp))

                            if (safeTotal > 1 && safeScanned < safeTotal && scanStatus.awb.isNotBlank() && !scanStatus.isError) {
                                // Kompaktowy, niezasłaniający ekranu panel przesyłki wielopaczkowej z opcją "Całość OK?"
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.5.dp, NeonB25, RoundedCornerShape(10.dp)),
                                    colors = CardDefaults.cardColors(containerColor = DarkBackground),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("📦", fontSize = 12.sp)
                                                Text(
                                                    "WIELOPACZKA: $safeScanned z $safeTotal szt.",
                                                    color = NeonB25,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Text(
                                                "Całość OK?",
                                                color = NeonZostaje,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 10.5.sp
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = if (scanStatus.dest == "ZOSTAJE" || scanStatus.dest.isBlank())
                                                "Zjazd na stan (ZOSTAJE). Skanuj kolejną sztukę lub zatwierdź całość:"
                                            else
                                                "Wydanie do sektora ${scanStatus.dest}. Skanuj kolejną sztukę lub zatwierdź całość:",
                                            fontSize = 9.sp,
                                            color = TextSecondary,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Button(
                                                onClick = { viewModel.acceptFullPackage(scanStatus.awb) },
                                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier.weight(1.3f).height(34.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) {
                                                Text(
                                                    "✔ CAŁOŚĆ OK ($safeTotal/$safeTotal)",
                                                    color = Color.Black,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Black
                                                )
                                            }

                                            Button(
                                                onClick = { viewModel.processScan(scanStatus.awb) },
                                                colors = ButtonDefaults.buttonColors(containerColor = DarkBackground),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, NeonB25),
                                                shape = RoundedCornerShape(6.dp),
                                                modifier = Modifier.weight(1.1f).height(34.dp),
                                                contentPadding = PaddingValues(horizontal = 4.dp)
                                            ) {
                                                Text(
                                                    "+1 SZTUKA (${safeScanned + 1}/$safeTotal)",
                                                    color = NeonB25,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "COLLI: $safeScanned/$safeTotal szt.",
                                        color = NeonB25,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )

                                    if (scanStatus.awb.isNotBlank() && safeScanned < safeTotal) {
                                        Button(
                                            onClick = { viewModel.acceptFullPackage(scanStatus.awb) },
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.height(26.dp)
                                        ) {
                                            Text(
                                                "⚡ WPROWADŹ CAŁOŚĆ ($safeTotal/$safeTotal)",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color.Black
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Shift Sector Stats Grid
                Text(
                    "PODSUMOWANIE WYDAŃ I SEKTORÓW",
                    color = NeonB25,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.fillMaxWidth(),
                    letterSpacing = 0.5.sp
                )
                Spacer(modifier = Modifier.height(6.dp))

                val doneCounts = historyPackages.groupBy { it.dest }
                val totalCounts = inboundPackages.groupBy { it.dest }
                val doneColli = historyPackages.groupBy { it.dest }.mapValues { entry -> entry.value.sumOf { it.colli ?: 1 } }
                val totalInboundColli = inboundPackages.groupBy { it.dest }.mapValues { entry -> entry.value.sumOf { it.colli ?: 1 } }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("PATON", "B25").forEach { sec ->
                            val sColor = when (sec) {
                                "PATON" -> NeonPaton
                                "B25" -> NeonB25
                                else -> NeonB10
                            }
                            val issued = doneCounts[sec]?.size ?: 0
                            val total = (totalCounts[sec]?.size ?: 0) + issued
                            val issuedC = doneColli[sec] ?: 0
                            val totalC = (totalInboundColli[sec] ?: 0) + issuedC

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .shadow(6.dp, RoundedCornerShape(12.dp), ambientColor = sColor, spotColor = sColor)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        androidx.compose.ui.graphics.Brush.verticalGradient(
                                            colors = listOf(SurfaceDark, DarkBackground)
                                        )
                                    )
                                    .border(1.dp, sColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(sec, color = sColor, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "$issued/$total ($issuedC/$totalC)",
                                        color = if (issued > 0 && issued == total) NeonZostaje else Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("B10", "WC").forEach { sec ->
                            val sColor = when (sec) {
                                "B10" -> NeonB10
                                "WC" -> NeonWc
                                else -> NeonB10
                            }
                            val issued = doneCounts[sec]?.size ?: 0
                            val total = (totalCounts[sec]?.size ?: 0) + issued
                            val issuedC = doneColli[sec] ?: 0
                            val totalC = (totalInboundColli[sec] ?: 0) + issuedC

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .shadow(6.dp, RoundedCornerShape(12.dp), ambientColor = sColor, spotColor = sColor)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        androidx.compose.ui.graphics.Brush.verticalGradient(
                                            colors = listOf(SurfaceDark, DarkBackground)
                                        )
                                    )
                                    .border(1.dp, sColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(sec, color = sColor, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "$issued/$total ($issuedC/$totalC)",
                                        color = if (issued > 0 && issued == total) NeonZostaje else Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "OSTATNIE OPERACJE SKANOWANIA",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        "${filteredHistory.size} z ${recentHistory.size}",
                        color = TextSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))

                // History Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("WSZYSTKIE", "DHL", "FEDEX", "PATON", "B25", "B10", "WC", "ZOSTAJE").forEach { chip ->
                        val isSelected = historyFilter == chip
                        val chipColor = when (chip) {
                            "DHL" -> NeonZostaje
                            "FEDEX" -> NeonB25
                            "PATON" -> NeonPaton
                            "B25" -> NeonB25
                            "B10" -> NeonB10
                            "WC" -> NeonWc
                            "ZOSTAJE" -> NeonZostaje
                            else -> NeonB10
                        }
                        Box(
                            modifier = Modifier
                                .background(if (isSelected) chipColor.copy(alpha = 0.25f) else SurfaceDark, RoundedCornerShape(6.dp))
                                .border(1.dp, if (isSelected) chipColor else BorderDark, RoundedCornerShape(6.dp))
                                .clickable { historyFilter = chip }
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (chip == "DHL") "🟡 DHL" else if (chip == "FEDEX") "🔵 FEDEX" else chip,
                                color = if (isSelected) chipColor else TextSecondary,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (filteredHistory.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, NeonB25.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                .shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = NeonB25, spotColor = NeonB10)
                        ) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.img_scanner_hud_1790634564601),
                                contentDescription = "Terminal gotowy do skanowania",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "TERMINAL SKANERA GOTOWY",
                            color = NeonB25,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            "Wpisz numer AWB powyżej lub kliknij APARAT aby skanować.",
                            color = TextSecondary.copy(alpha = 0.7f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                items(
                    items = filteredHistory,
                    key = { "${it.time}_${it.awb}_${it.dest}" }
                ) { entry ->
                    val entryColor = when (entry.dest) {
                        "PATON" -> NeonPaton
                        "B25" -> NeonB25
                        "B10" -> NeonB10
                        "WC" -> NeonWc
                        "ZOSTAJE" -> NeonZostaje
                        else -> NeonError
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .shadow(4.dp, RoundedCornerShape(12.dp), ambientColor = entryColor, spotColor = entryColor)
                            .background(SurfaceDark.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                            .clip(RoundedCornerShape(12.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Accent Bar indicating status/destination color
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .height(56.dp)
                                .background(entryColor)
                        )

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = isPiotrAdmin) {
                                        viewModel.copySingleAwb(context, entry.awb)
                                    }
                            ) {
                                // Circular Icon for Carrier or Default Package
                                val isDhl = AwbValidator.isDhl(entry.awb)
                                val isFedex = AwbValidator.isFedEx(entry.awb)
                                val carrierColor = if(isDhl) NeonZostaje else if (isFedex) NeonB25 else NeonB10
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(carrierColor.copy(alpha = 0.15f), CircleShape)
                                        .border(1.dp, carrierColor.copy(alpha = 0.4f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(if (isDhl) "DHL" else if (isFedex) "FDX" else "📦", fontSize = 8.sp, color = carrierColor, fontWeight = FontWeight.Black)
                                }
                                Spacer(modifier = Modifier.width(10.dp))

                                Column {
                                    Text(entry.time, color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        entry.awb,
                                        color = TextPrimary,
                                        style = AwbMonoStyle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                if (isPiotrAdmin) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    IconButton(
                                        onClick = { viewModel.copySingleAwb(context, entry.awb) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.ContentCopy,
                                            contentDescription = "Kopiuj AWB",
                                            tint = NeonZostaje,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }

                            val matchedInbound = inboundPackages.find { it.awb == entry.awb }
                            val hasPendingMultiColli = matchedInbound != null && (matchedInbound.colli ?: 1) > 1 && matchedInbound.scanned < (matchedInbound.colli ?: 1)
                            val multiTotal = matchedInbound?.colli ?: 1

                            if (hasPendingMultiColli) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Button(
                                    onClick = { viewModel.acceptFullPackage(entry.awb) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("✔ $multiTotal/$multiTotal", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }

                            Box(
                                modifier = Modifier
                                    .background(entryColor.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                                    .border(1.dp, entryColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = entry.dest,
                                    color = entryColor,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
