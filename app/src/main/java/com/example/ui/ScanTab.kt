package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AwbValidator
import com.example.ui.components.CameraScannerView
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.ProcessingHUDIndicator
import com.example.ui.components.SectorRingGauge
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.shimmerLoading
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
    var cameraScanBehavior by remember { mutableStateOf("continuous") }
    var scanDelayMs by remember { mutableLongStateOf(2000L) }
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

    val isScanProcessing by viewModel.isScanProcessing.collectAsState()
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

    if (showQuickPasteDialog) {
        AlertDialog(
            onDismissRequest = { showQuickPasteDialog = false },
            title = {
                Text(
                    "Wklejanie Paczek Masowo",
                    color = TextPrimary,
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Wklej listę numerów lub treść z maila. Wybierz status docelowy:",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        lineHeight = 14.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = quickPasteStatus == st
                            val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) color.copy(alpha = 0.18f) else SurfaceInput)
                                    .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { quickPasteStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(
                                        imageVector = if (st == "OCZEKIWANIE") Icons.Filled.Schedule else Icons.Filled.Inventory2,
                                        contentDescription = null,
                                        tint = if (isSel) color else TextSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        st,
                                        color = if (isSel) color else TextSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = quickPasteText,
                        onValueChange = { quickPasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp),
                        placeholder = {
                            Text(
                                "Wklej numery lub wiersze:\n1234567890\n0987654321;2;15.5\n1122334455;PATON",
                                color = TextMuted,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        },
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = if (quickPasteStatus == "OCZEKIWANIE") NeonWc else NeonZostaje,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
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
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = NeonB25, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("WKLEJ ZE SCHOWKA", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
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
                    colors = ButtonDefaults.buttonColors(containerColor = if (quickPasteStatus == "OCZEKIWANIE") NeonWc else NeonZostaje),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        if (quickPasteStatus == "OCZEKIWANIE") "ZAPISZ (OCZEKIWANIE)" else "ZAPISZ (ZOSTAJE)",
                        color = Color(0xFF04101A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickPasteDialog = false }) {
                    Text("ANULUJ", color = TextSecondary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                // Header: Precision Workflow Stats (OCZEKUJE -> ZOSTAJE -> WYDANE)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WorkflowStatCard(
                        label = "OCZEKUJE",
                        count = pendingCount,
                        accent = NeonWc,
                        modifier = Modifier.weight(1f)
                    )
                    WorkflowStatCard(
                        label = "ZOSTAJE",
                        count = zostajeCount,
                        accent = NeonZostaje,
                        modifier = Modifier.weight(1f)
                    )
                    WorkflowStatCard(
                        label = "WYDANE",
                        count = issuedCount,
                        accent = NeonB25,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Quick Action Bar: Wklej Masowo, Cofnij, Dyktuj
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1.35f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.65f)), RoundedCornerShape(12.dp))
                            .clickable { showQuickPasteDialog = true },
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.ContentPaste, "Wklej masowo", tint = NeonZostaje, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("WKLEJ MASOWO", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = NeonZostaje, letterSpacing = 0.3.sp)
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(BorderStroke(1.dp, NeonWc.copy(alpha = 0.55f)), RoundedCornerShape(12.dp))
                            .clickable { viewModel.undoLastScan() },
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, "Cofnij", tint = NeonWc, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("COFNIJ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(BorderStroke(1.dp, NeonB25.copy(alpha = 0.55f)), RoundedCornerShape(12.dp))
                            .clickable {
                                if (micPermissionState.status.isGranted) viewModel.startListening()
                                else micPermissionState.launchPermissionRequest()
                            },
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Mic, "Mikrofon", tint = NeonB25, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("DYKTUJ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                }

                // Embedded Camera Scanner Box
                AnimatedVisibility(
                    visible = isLiveCameraActive,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .background(SurfaceDark, RoundedCornerShape(14.dp))
                            .border(1.dp, NeonB25.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.CameraAlt, "Kamera", tint = NeonB25, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(
                                        "KAMERA LIVE SKANER",
                                        color = NeonB25,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp,
                                        letterSpacing = 0.4.sp
                                    )
                                    Text(
                                        if (cameraScanBehavior == "single") "Tryb pojedynczy (1 skan)"
                                        else "Tryb ciągły (odstęp ${scanDelayMs / 1000}s)",
                                        color = NeonZostaje,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Button(
                                onClick = { isLiveCameraActive = false },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonError),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 40.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ZAMKNIJ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(SurfaceInput, RoundedCornerShape(8.dp))
                                    .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                listOf(
                                    "single" to "POJEDYNCZY",
                                    "continuous" to "CIĄGŁY"
                                ).forEach { (modeKey, modeLabel) ->
                                    val isSelected = cameraScanBehavior == modeKey
                                    val selColor = if (modeKey == "continuous") NeonZostaje else NeonB25
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSelected) selColor.copy(alpha = 0.2f) else Color.Transparent)
                                            .border(1.dp, if (isSelected) selColor else Color.Transparent, RoundedCornerShape(6.dp))
                                            .clickable { cameraScanBehavior = modeKey }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = modeLabel,
                                            color = if (isSelected) selColor else TextSecondary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("ODSTĘP:", color = TextMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .background(SurfaceInput, RoundedCornerShape(8.dp))
                                        .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    listOf(
                                        2000L to "2s",
                                        3000L to "3s",
                                        4000L to "4s"
                                    ).forEach { (delayVal, delayLabel) ->
                                        val isSelected = scanDelayMs == delayVal
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (isSelected) NeonWc.copy(alpha = 0.2f) else Color.Transparent)
                                                .border(1.dp, if (isSelected) NeonWc else Color.Transparent, RoundedCornerShape(6.dp))
                                                .clickable { scanDelayMs = delayVal }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = delayLabel,
                                                color = if (isSelected) NeonWc else TextSecondary,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        CameraScannerView(
                            isScanningActive = isLiveCameraActive,
                            scanMode = cameraScanBehavior,
                            scanDelayMs = scanDelayMs,
                            feedbackColor = statusColor,
                            feedbackTriggerKey = scanStatus.timestamp.takeIf { it.isNotBlank() },
                            feedbackLabel = if (scanStatus.timestamp.isNotBlank()) {
                                if (scanStatus.isError) scanStatus.title else scanStatus.dest
                            } else null,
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

                // Carrier Scan Filter Selector (DHL / FEDEX / WSZYSTKIE) + Multi-Colli Mode (48dp touch targets)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "ALL" to "WSZYSTKIE",
                        "DHL" to "DHL",
                        "FEDEX" to "FEDEX"
                    ).forEach { (filterKey, label) ->
                        val isSelected = carrierScanFilter == filterKey
                        val chipColor = when (filterKey) {
                            "DHL" -> CarrierDhlYellow
                            "FEDEX" -> CarrierFedExPurple
                            else -> NeonB25
                        }
                        val chipBg by animateColorAsState(
                            targetValue = if (isSelected) chipColor.copy(alpha = 0.18f) else SurfaceDark,
                            label = "carrierFilterBg"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (isSelected) chipColor else BorderDark,
                            label = "carrierFilterBorder"
                        )
                        Box(
                            modifier = Modifier
                                .weight(if (filterKey == "ALL") 0.95f else 0.8f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(chipBg)
                                .border(1.dp, chipBorder, RoundedCornerShape(10.dp))
                                .clickable { viewModel.setCarrierScanFilter(filterKey) }
                                .testTag("carrier_filter_${filterKey.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (filterKey != "ALL") {
                                    Box(modifier = Modifier.size(6.dp).background(chipColor, CircleShape))
                                }
                                Text(
                                    text = label,
                                    color = if (isSelected) chipColor else TextSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    val multiBg by animateColorAsState(
                        targetValue = if (multiColliStepByStep) NeonB10.copy(alpha = 0.18f) else SurfaceDark,
                        label = "multiColliBg"
                    )
                    val multiBorder by animateColorAsState(
                        targetValue = if (multiColliStepByStep) NeonB10 else BorderDark,
                        label = "multiColliBorder"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1.45f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(multiBg)
                            .border(1.dp, multiBorder, RoundedCornerShape(10.dp))
                            .clickable { viewModel.toggleMultiColliMode() }
                            .padding(horizontal = 6.dp)
                            .testTag("multi_colli_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (multiColliStepByStep) "WIELOPACZKI: 1/N" else "1 SKAN = CAŁOŚĆ",
                            color = if (multiColliStepByStep) NeonB10 else TextSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                // Inline Barcode Input & Scan / Camera Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it.uppercase() },
                        placeholder = {
                            Text(
                                "WPISZ LUB ZESKANUJ AWB...",
                                color = TextMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        trailingIcon = {
                            if (barcode.isNotEmpty()) {
                                IconButton(
                                    onClick = { barcode = "" },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("clear_awb_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Wyczyść numer AWB",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("awb_input"),
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = TextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = NeonB25,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceDark
                        ),
                        shape = RoundedCornerShape(12.dp),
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

                    Button(
                        onClick = {
                            if (cameraPermissionState.status.isGranted) {
                                isLiveCameraActive = !isLiveCameraActive
                            } else {
                                cameraPermissionState.launchPermissionRequest()
                            }
                        },
                        modifier = Modifier
                            .height(56.dp)
                            .widthIn(min = 60.dp)
                            .testTag("camera_toggle_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isLiveCameraActive) NeonError else NeonB25
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Filled.CameraAlt,
                                contentDescription = "Aparat",
                                tint = if (isLiveCameraActive) Color.White else Color(0xFF04101A),
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                if (isLiveCameraActive) "ZAMKNIJ" else "APARAT",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isLiveCameraActive) Color.White else Color(0xFF04101A)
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
                        enabled = !isScanProcessing,
                        modifier = Modifier
                            .height(56.dp)
                            .widthIn(min = 88.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .shimmerLoading(isLoading = isScanProcessing)
                            .testTag("scan_submit_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonZostaje,
                            disabledContainerColor = NeonZostaje.copy(alpha = 0.72f)
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "SKANUJ",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF041710),
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Unified Status Panel Box (Crisp Multi-Tier Slate HUD with Canvas Reticle)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(SurfaceVariantDark.copy(alpha = 0.65f), SurfaceDark)
                            )
                        )
                        .then(
                            if (isScanProcessing) {
                                Modifier.pulseGlowBorder(
                                    isPulsing = true,
                                    glowColor = NeonB25,
                                    minWidth = 1.2.dp,
                                    maxWidth = 2.6.dp,
                                    shape = RoundedCornerShape(16.dp)
                                )
                            } else {
                                Modifier.border(1.2.dp, statusColor, RoundedCornerShape(16.dp))
                            }
                        )
                        .shimmerLoading(isLoading = isScanProcessing),
                    contentAlignment = Alignment.Center
                ) {
                    HudReticleCornerOverlay(
                        accentColor = if (isScanProcessing) NeonB25 else statusColor,
                        modifier = Modifier.matchParentSize()
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        androidx.compose.animation.AnimatedVisibility(visible = isScanProcessing) {
                            Column {
                                ProcessingHUDIndicator(
                                    text = "PRZETWARZANIE SKANU AWB...",
                                    detail = "Weryfikacja przewoźnika, sumy kontrolnej i sektorów",
                                    accentColor = NeonB25
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (scanStatus.isError) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = NeonError, modifier = Modifier.size(14.dp))
                                } else {
                                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = NeonB25, modifier = Modifier.size(14.dp))
                                }
                                Text(
                                    if (scanStatus.isError) "KOMUNIKAT BŁĘDU" else "STATUS SKANU",
                                    color = if (scanStatus.isError) NeonError else NeonB25,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                )
                            }
                            if (scanStatus.timestamp.isNotEmpty()) {
                                Text(
                                    text = scanStatus.timestamp,
                                    color = if (scanStatus.isError) NeonError else TextMuted,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        AnimatedContent(
                            targetState = Triple(scanStatus.awb, scanStatus.dest, scanStatus.title),
                            transitionSpec = {
                                (fadeIn(tween(200)) + scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                )) togetherWith fadeOut(tween(150))
                            },
                            label = "scanStatusContentTransition"
                        ) { _ ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = scanStatus.title,
                                    color = if (scanStatus.isError) NeonError else TextPrimary,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 17.5.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                if (scanStatus.detail.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = scanStatus.detail,
                                        color = if (scanStatus.isError) TextPrimary else TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                if (scanStatus.awb.isNotBlank() && !scanStatus.isError) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isPiotrAdmin) {
                                            Button(
                                                onClick = { viewModel.copySingleAwb(context, scanStatus.awb) },
                                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 42.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Filled.ContentCopy, "Kopiuj AWB", tint = Color(0xFF041710), modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text("KOPIUJ AWB", color = Color(0xFF041710), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        Button(
                                            onClick = { viewModel.openPrintEditorFromScan() },
                                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                                            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.85f)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .heightIn(min = 42.dp)
                                                .testTag("scan_print_label_button"),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Filled.Print, "Drukuj etykietę", tint = NeonB25, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("DRUKUJ ETYKIETĘ", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (scanStatus.dest.isNotEmpty() && scanStatus.dest != "ERROR") {
                                    val isDhl = AwbValidator.isDhl(scanStatus.awb)
                                    val isFedex = AwbValidator.isFedEx(scanStatus.awb)
                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isDhl || isFedex) {
                                            val carrierColor = if (isDhl) CarrierDhlYellow else CarrierFedExPurple
                                            Box(
                                                modifier = Modifier
                                                    .background(carrierColor.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                                                    .border(1.dp, carrierColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                    Box(modifier = Modifier.size(7.dp).background(carrierColor, CircleShape))
                                                    Text(
                                                        text = if (isDhl) "DHL EXPRESS" else "FEDEX GROUND",
                                                        color = carrierColor,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        letterSpacing = 0.4.sp
                                                    )
                                                }
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .background(statusColor.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                                                .border(1.2.dp, statusColor, RoundedCornerShape(10.dp))
                                                .padding(horizontal = 18.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = if (scanStatus.dest == "ZOSTAJE") "STAN: ZOSTAJE" else "SEKTOR: ${scanStatus.dest}",
                                                color = statusColor,
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.5.sp,
                                                letterSpacing = 0.8.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (scanStatus.awb.isNotBlank() && scanStatus.dest == "ZOSTAJE" && !scanStatus.isError) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Szybkie wydanie do sektora:", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                                        colors = ButtonDefaults.buttonColors(containerColor = secColor.copy(alpha = 0.18f)),
                                        border = BorderStroke(1.2.dp, secColor.copy(alpha = 0.85f)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Text(sec, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.4.sp)
                                    }
                                }
                            }
                        }

                        if (scanStatus.colliTotal > 0) {
                            val safeScanned = maxOf(1, scanStatus.colliScanned)
                            val safeTotal = maxOf(1, scanStatus.colliTotal)
                            Spacer(modifier = Modifier.height(10.dp))

                            if (safeTotal > 1 && safeScanned < safeTotal && scanStatus.awb.isNotBlank() && !scanStatus.isError) {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, NeonB25.copy(alpha = 0.7f), RoundedCornerShape(12.dp)),
                                    colors = CardDefaults.cardColors(containerColor = SurfaceInput),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                Icon(Icons.Filled.Inventory2, contentDescription = null, tint = NeonB25, modifier = Modifier.size(14.dp))
                                                Text(
                                                    "WIELOPACZKA: $safeScanned z $safeTotal szt.",
                                                    color = NeonB25,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.5.sp
                                                )
                                            }
                                            Text(
                                                "Całość OK?",
                                                color = NeonZostaje,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = if (scanStatus.dest == "ZOSTAJE" || scanStatus.dest.isBlank())
                                                "Zjazd na stan (ZOSTAJE). Skanuj kolejną sztukę lub zatwierdź całość:"
                                            else
                                                "Wydanie do sektora ${scanStatus.dest}. Skanuj kolejną sztukę lub zatwierdź całość:",
                                            fontSize = 10.sp,
                                            color = TextSecondary,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Button(
                                                onClick = { viewModel.acceptFullPackage(scanStatus.awb) },
                                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1.3f)
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 44.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp)
                                            ) {
                                                Text(
                                                    "CAŁOŚĆ OK ($safeTotal/$safeTotal)",
                                                    color = Color(0xFF041710),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Button(
                                                onClick = { viewModel.processScan(scanStatus.awb) },
                                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                                border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.8f)),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .weight(1.1f)
                                                    .minimumInteractiveComponentSize()
                                                    .heightIn(min = 44.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp)
                                            ) {
                                                Text(
                                                    "+1 SZTUKA (${safeScanned + 1}/$safeTotal)",
                                                    color = NeonB25,
                                                    fontSize = 9.5.sp,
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
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    )

                                    if (scanStatus.awb.isNotBlank() && safeScanned < safeTotal) {
                                        Button(
                                            onClick = { viewModel.acceptFullPackage(scanStatus.awb) },
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .heightIn(min = 40.dp)
                                        ) {
                                            Text(
                                                "WPROWADŹ CAŁOŚĆ ($safeTotal/$safeTotal)",
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF041710)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Shift Sector Stats Grid with Canvas Ring Gauges
                Text(
                    "PODSUMOWANIE WYDAŃ I SEKTORÓW",
                    color = NeonB25,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    letterSpacing = 0.6.sp
                )
                Spacer(modifier = Modifier.height(8.dp))

                val doneCounts = historyPackages.groupBy { it.dest }
                val totalCounts = inboundPackages.groupBy { it.dest }
                val doneColli = historyPackages.groupBy { it.dest }.mapValues { entry -> entry.value.sumOf { it.colli ?: 1 } }
                val totalInboundColli = inboundPackages.groupBy { it.dest }.mapValues { entry -> entry.value.sumOf { it.colli ?: 1 } }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(listOf("PATON", "B25"), listOf("B10", "WC")).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { sec ->
                                val sColor = when (sec) {
                                    "PATON" -> NeonPaton
                                    "B25" -> NeonB25
                                    "B10" -> NeonB10
                                    "WC" -> NeonWc
                                    else -> NeonB10
                                }
                                val issued = doneCounts[sec]?.size ?: 0
                                val total = (totalCounts[sec]?.size ?: 0) + issued
                                val issuedC = doneColli[sec] ?: 0
                                val totalC = (totalInboundColli[sec] ?: 0) + issuedC
                                val complete = issued > 0 && issued == total
                                val progress = if (total > 0) issued.toFloat() / total.toFloat() else 0f
                                val pct = (progress * 100f).toInt()

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(SurfaceVariantDark.copy(alpha = 0.55f), SurfaceDark)
                                            )
                                        )
                                        .border(
                                            1.dp,
                                            if (complete) NeonZostaje.copy(alpha = 0.65f) else sColor.copy(alpha = 0.4f),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SectorRingGauge(
                                        progress = progress,
                                        accentColor = sColor,
                                        centerLabel = "$pct%",
                                        size = 44.dp,
                                        strokeWidth = 4.5.dp,
                                        isComplete = complete
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = sec,
                                            color = if (complete) NeonZostaje else sColor,
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp
                                        )
                                        Text(
                                            text = "$issued/$total szt.",
                                            color = if (complete) NeonZostaje else TextPrimary,
                                            style = MetricMonoStyle,
                                            fontSize = 13.5.sp
                                        )
                                        Text(
                                            text = "colli $issuedC/$totalC",
                                            color = TextSecondary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "OSTATNIE OPERACJE SKANOWANIA",
                        color = TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        "${filteredHistory.size} z ${recentHistory.size}",
                        color = TextMuted,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("WSZYSTKIE", "DHL", "FEDEX", "PATON", "B25", "B10", "WC", "ZOSTAJE").forEach { chip ->
                        val isSelected = historyFilter == chip
                        val chipColor = when (chip) {
                            "DHL" -> CarrierDhlYellow
                            "FEDEX" -> CarrierFedExPurple
                            "PATON" -> NeonPaton
                            "B25" -> NeonB25
                            "B10" -> NeonB10
                            "WC" -> NeonWc
                            "ZOSTAJE" -> NeonZostaje
                            else -> NeonB10
                        }
                        val histChipBg by animateColorAsState(
                            targetValue = if (isSelected) chipColor.copy(alpha = 0.18f) else SurfaceDark,
                            label = "histChipBg"
                        )
                        val histChipBorder by animateColorAsState(
                            targetValue = if (isSelected) chipColor else BorderDark,
                            label = "histChipBorder"
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(histChipBg)
                                .border(1.dp, histChipBorder, RoundedCornerShape(8.dp))
                                .clickable { historyFilter = chip }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (chip == "DHL" || chip == "FEDEX") {
                                    Box(modifier = Modifier.size(6.dp).background(chipColor, CircleShape))
                                }
                                Text(
                                    text = chip,
                                    color = if (isSelected) chipColor else TextSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (filteredHistory.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, NeonB25.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        ) {
                            androidx.compose.foundation.Image(
                                painter = painterResource(id = R.drawable.img_scanner_hud_1790634564601),
                                contentDescription = "Terminal gotowy do skanowania",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            HudReticleCornerOverlay(
                                accentColor = NeonB25,
                                cornerLength = 10.dp,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "TERMINAL SKANERA GOTOWY",
                            color = NeonB25,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Wpisz numer AWB powyżej lub kliknij APARAT aby skanować.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredHistory,
                    key = { index, entry -> "${index}_${entry.time}_${entry.awb}_${entry.dest}" }
                ) { _, entry ->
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceDark)
                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height(58.dp)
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
                                val isDhl = AwbValidator.isDhl(entry.awb)
                                val isFedex = AwbValidator.isFedEx(entry.awb)
                                val carrierColor = if (isDhl) CarrierDhlYellow else if (isFedex) CarrierFedExPurple else NeonB10
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(carrierColor.copy(alpha = 0.14f), CircleShape)
                                        .border(1.dp, carrierColor.copy(alpha = 0.45f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isDhl || isFedex) {
                                        Text(
                                            if (isDhl) "DHL" else "FDX",
                                            fontSize = 8.5.sp,
                                            color = carrierColor,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        )
                                    } else {
                                        Icon(Icons.Filled.Inventory2, contentDescription = null, tint = carrierColor, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))

                                Column {
                                    Text(
                                        entry.time,
                                        color = TextMuted,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        entry.awb,
                                        color = TextPrimary,
                                        style = AwbMonoStyle,
                                        fontSize = 14.sp
                                    )
                                }
                                if (isPiotrAdmin) {
                                    Spacer(modifier = Modifier.width(2.dp))
                                    IconButton(
                                        onClick = { viewModel.copySingleAwb(context, entry.awb) },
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
                            }

                            val matchedInbound = inboundPackages.find { it.awb == entry.awb }
                            val hasPendingMultiColli = matchedInbound != null && (matchedInbound.colli ?: 1) > 1 && matchedInbound.scanned < (matchedInbound.colli ?: 1)
                            val multiTotal = matchedInbound?.colli ?: 1

                            if (hasPendingMultiColli) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Button(
                                    onClick = { viewModel.acceptFullPackage(entry.awb) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 38.dp)
                                ) {
                                    Text("$multiTotal/$multiTotal OK", color = Color(0xFF041710), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                            }

                            Box(
                                modifier = Modifier
                                    .background(entryColor.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                    .border(1.dp, entryColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = entry.dest,
                                    color = entryColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    letterSpacing = 0.4.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowStatCard(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val animatedCount by animateIntAsState(
        targetValue = count,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "workflowStatCount"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(SurfaceVariantDark.copy(alpha = 0.6f), SurfaceDark)
                )
            )
            .border(
                BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(3.dp)
        ) {
            drawLine(
                color = accent.copy(alpha = 0.85f),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = size.height,
                cap = StrokeCap.Round
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(accent, CircleShape)
            )
            Text(
                text = label,
                fontSize = 9.5.sp,
                color = accent,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "$animatedCount",
            fontSize = 24.sp,
            style = MetricMonoStyle,
            color = TextPrimary
        )
    }
}
