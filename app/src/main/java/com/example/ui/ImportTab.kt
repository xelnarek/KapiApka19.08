package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoveToInbox
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.ProcessingHUDIndicator
import com.example.ui.components.ShimmerSkeletonCard
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.shimmerLoading
import com.example.ui.components.uhdAmbientBackdrop
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.util.FileImportHelper
import com.example.viewmodel.AppViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.launch

import java.io.File
import androidx.core.content.FileProvider

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

fun createTempImageUri(context: android.content.Context): Uri {
    val file = File(context.cacheDir, "camera_images").apply { mkdirs() }
    val image = File(file, "scan_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", image)
}

fun decodeSampledBitmapFromUri(context: android.content.Context, uri: Uri, maxDim: Int = 1800): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        var inSampleSize = 1
        val height = options.outHeight
        val width = options.outWidth
        if (height > maxDim || width > maxDim) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= maxDim || (halfWidth / inSampleSize) >= maxDim) {
                inSampleSize *= 2
            }
        }
        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = maxOf(1, inSampleSize)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ImportTab(viewModel: AppViewModel) {
    val context = LocalContext.current
    val geminiKey by viewModel.geminiApiKey.collectAsState()
    val openAiKey by viewModel.openAiKey.collectAsState()
    val allowOpenAiVision by viewModel.allowOpenAiVisionFallback.collectAsState()
    var isAnalyzing by remember { mutableStateOf(false) }

    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var lastAnalyzedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val recentBitmaps = remember { mutableStateListOf<Bitmap>() }
    var selectedBitmapForModal by remember { mutableStateOf<Bitmap?>(null) }

    val ocrDebugReport by viewModel.lastOcrDebugReport.collectAsState()
    var showOcrDebugModal by remember { mutableStateOf(false) }

    // Status states for all import methods (OCZEKIWANIE vs ZOSTAJE)
    var globalDefaultStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var isGlobalHelperVisible by remember { mutableStateOf(true) }

    var imapImportStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var bulkPackageStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var fileImportStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var ocrPackageStatus by remember { mutableStateOf("OCZEKIWANIE") }

    var packagePasteText by remember { mutableStateOf("") }
    var sectorPasteText by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var ocrTargetMode by remember { mutableStateOf("PACZKI") }

    fun setGlobalStatus(newStatus: String) {
        globalDefaultStatus = newStatus
        imapImportStatus = newStatus
        bulkPackageStatus = newStatus
        fileImportStatus = newStatus
        ocrPackageStatus = newStatus
    }

    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val cameraPermissionState = rememberPermissionState(android.Manifest.permission.CAMERA)
    val stagingList by viewModel.stagingList.collectAsState()
    val inboundPackages by viewModel.inboundPackages.collectAsState()
    val historyPackages by viewModel.historyPackages.collectAsState()
    val showImapDialog by viewModel.showImapConfigDialog.collectAsState()

    var activeImportTarget by remember { mutableStateOf("inbound") }

    // File picker launcher for Excel / CSV / TXT files
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    val content = FileImportHelper.readStreamToText(inputStream)
                    if (content.isNotBlank()) {
                        viewModel.parseSmartPaste(content, activeImportTarget, defaultStatus = fileImportStatus)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Photo Picker launcher (zero-permission Google Play compliant)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val bitmap = decodeSampledBitmapFromUri(context, uri, 1600)
                if (bitmap != null) {
                    isAnalyzing = true
                    lastAnalyzedBitmap = bitmap
                    if (recentBitmaps.size >= 3) {
                        val removed = recentBitmaps.removeLastOrNull()
                        if (removed != null && !removed.isRecycled && removed != bitmap) {
                            removed.recycle()
                        }
                    }
                    recentBitmaps.add(0, bitmap)
                    coroutineScope.launch {
                        val analysisResult = com.example.service.analyzePackageImageWithDebug(bitmap, geminiKey, openAiKey, allowOpenAiVision)
                        val targetStatus = if (ocrTargetMode == "SEKTORY") "SEKTOR" else ocrPackageStatus
                        viewModel.addParsedImagePackages(analysisResult.items, defaultStatus = targetStatus, debugReport = analysisResult.debugReport)
                        isAnalyzing = false
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // Camera launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && photoUri != null) {
            isAnalyzing = true
            try {
                val bitmap = decodeSampledBitmapFromUri(context, photoUri!!, 1600)
                if (bitmap != null) {
                    lastAnalyzedBitmap = bitmap
                    if (recentBitmaps.size >= 3) {
                        val removed = recentBitmaps.removeLastOrNull()
                        if (removed != null && !removed.isRecycled && removed != bitmap) {
                            removed.recycle()
                        }
                    }
                    recentBitmaps.add(0, bitmap)
                    coroutineScope.launch {
                        val analysisResult = com.example.service.analyzePackageImageWithDebug(bitmap, geminiKey, openAiKey, allowOpenAiVision)
                        val targetStatus = if (ocrTargetMode == "SEKTORY") "SEKTOR" else ocrPackageStatus
                        viewModel.addParsedImagePackages(analysisResult.items, defaultStatus = targetStatus, debugReport = analysisResult.debugReport)
                        isAnalyzing = false
                    }
                } else {
                    isAnalyzing = false
                }
            } catch (e: Exception) {
                e.printStackTrace()
                isAnalyzing = false
            }
        } else {
            isAnalyzing = false
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .uhdAmbientBackdrop()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            // Header Section: Wprowadzanie do Podglądu
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(NeonB25.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .border(1.dp, NeonB25.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = NeonB25,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        "WPROWADZANIE & IMPORT AUTOMATYCZNY",
                        color = TextPrimary,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Obsługiwane separatory: spacja, przecinek, średnik, tabulator oraz ułamki. Wpisuj od razu do bazy lub prześlij do bufora.",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }

            // Collapsible Master Default Status Panel
            val globalStatusColor = if (globalDefaultStatus == "OCZEKIWANIE") NeonWc else NeonZostaje
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = globalStatusColor
                    )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Tune,
                                contentDescription = null,
                                tint = globalStatusColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                "DOMYŚLNY STATUS:",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                            Surface(
                                color = globalStatusColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, globalStatusColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    globalDefaultStatus,
                                    color = globalStatusColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { isGlobalHelperVisible = !isGlobalHelperVisible },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                if (isGlobalHelperVisible) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (isGlobalHelperVisible) "Zwiń" else "Rozwiń",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (isGlobalHelperVisible) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Wybierz bazowy status dla wszystkich metod (Poczta, Pliki, Wklejanie, Skaner zdjęć/OCR). Możesz też zmienić status pojedynczo poniżej.",
                            fontSize = 10.sp,
                            color = TextMuted,
                            lineHeight = 14.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                                val isSel = globalDefaultStatus == st
                                val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) color.copy(alpha = 0.16f) else SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (isSel) color else BorderDark,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { setGlobalStatus(st) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            if (st == "OCZEKIWANIE") Icons.Filled.Schedule else Icons.Filled.Inventory2,
                                            contentDescription = null,
                                            tint = if (isSel) color else TextMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            if (st == "OCZEKIWANIE") "OCZEKIWANIE (Awiz.)" else "ZOSTAJE (Mag.)",
                                            color = if (isSel) color else TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Box: IMAP Automated Inbox Sync & Verification
            val isSyncing by viewModel.isSyncing.collectAsState()
            val imapUser by viewModel.imapUser.collectAsState()
            val imapHost by viewModel.imapHost.collectAsState()
            val lastSyncSummary by viewModel.lastSyncSummary.collectAsState()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = NeonZostaje,
                        highlighted = isSyncing
                    )
                    .then(
                        if (isSyncing) {
                            Modifier.pulseGlowBorder(
                                isPulsing = true,
                                glowColor = NeonZostaje,
                                minWidth = 1.dp,
                                maxWidth = 2.4.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .shimmerLoading(isLoading = isSyncing)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(visible = isSyncing) {
                        ProcessingHUDIndicator(
                            text = "SYNCHRONIZACJA POCZTY IMAP...",
                            detail = "Pobieranie wiadomości i załączników CSV/PDF/Excel",
                            accentColor = NeonZostaje
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(NeonZostaje.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                    .border(1.dp, NeonZostaje.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.Email,
                                    contentDescription = null,
                                    tint = NeonZostaje,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                "AUTOMATYCZNY IMPORT Z POCZTY (IMAP)",
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = NeonZostaje,
                                letterSpacing = 0.4.sp
                            )
                        }
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = NeonZostaje,
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(
                                onClick = { viewModel.showImapConfigDialog.value = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = "Ustawienia IMAP",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$imapUser ($imapHost:993)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NeonB10,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { viewModel.showImapConfigDialog.value = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SERWER / HASŁO", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        "Pobiera wiadomości i załączniki z awizacją bezpośrednio ze skrzynki pocztowej.",
                        fontSize = 11.sp,
                        color = TextSecondary,
                        lineHeight = 14.sp
                    )

                    // IMAP Status Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = imapImportStatus == st
                            val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) color.copy(alpha = 0.16f) else SurfaceInput)
                                    .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(10.dp))
                                    .clickable { imapImportStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        if (st == "OCZEKIWANIE") Icons.Filled.Schedule else Icons.Filled.Inventory2,
                                        contentDescription = null,
                                        tint = if (isSel) color else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        st,
                                        color = if (isSel) color else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (!lastSyncSummary.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceInput, RoundedCornerShape(8.dp))
                                .border(1.dp, NeonZostaje.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                lastSyncSummary!!,
                                fontSize = 10.sp,
                                color = NeonZostaje,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.syncFromInbox(directToDb = true, defaultStatus = imapImportStatus) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("imap_fetch_button"),
                            shape = RoundedCornerShape(10.dp),
                            enabled = !isSyncing
                        ) {
                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("ODBIERZ ($imapImportStatus)", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = DarkBackground)
                        }

                        Button(
                            onClick = { viewModel.syncFromInbox(directToDb = false, defaultStatus = imapImportStatus) },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderDark),
                            enabled = !isSyncing
                        ) {
                            Icon(Icons.Filled.MoveToInbox, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("DO BUFORA", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = TextPrimary)
                        }
                    }
                }
            }

            // Box 1: Paczki / E-maile / Linie (Wklejanie elastyczne)
            Surface(
                color = SurfaceDark,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "1. WKLEJANIE PACZEK Z MAILA",
                            color = NeonZostaje,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.5.sp
                        )

                        TextButton(
                            onClick = {
                                val clipText = clipboard.getText()?.text
                                if (!clipText.isNullOrBlank()) {
                                    packagePasteText = clipText
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("WKLEJ SCHOWEK", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Separatory (spacja, przecinek, średnik, pipe):\n• 111111111111 1 20  |  111111111111,1,30  |  111111111111;1;10  |  111111111111|1|10\n• 111111111111;2  |  111111111111 (min. 1 sztuka, waga opcjonalna)",
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextMuted,
                        lineHeight = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Status selector for pasted packages
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = bulkPackageStatus == st
                            val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) color.copy(alpha = 0.16f) else SurfaceInput)
                                    .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(10.dp))
                                    .clickable { bulkPackageStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        if (st == "OCZEKIWANIE") Icons.Filled.Schedule else Icons.Filled.Inventory2,
                                        contentDescription = null,
                                        tint = if (isSel) color else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        st,
                                        color = if (isSel) color else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = packagePasteText,
                        onValueChange = { packagePasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        textStyle = AwbMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        placeholder = {
                            Text(
                                "Wklej treść maila lub listę:\n111111111111 1 20\n111111111111,1,30\n111111111111;2",
                                color = TextMuted.copy(alpha = 0.65f),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = NeonZostaje,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (packagePasteText.isNotBlank()) {
                                    viewModel.parseAndImportFlexible(packagePasteText, importTarget = "package", directToDb = true, defaultStatus = bulkPackageStatus)
                                    packagePasteText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (bulkPackageStatus == "OCZEKIWANIE") NeonWc else NeonZostaje),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("paste_to_db_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("BAZA ($bulkPackageStatus)", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = DarkBackground)
                        }

                        Button(
                            onClick = {
                                if (packagePasteText.isNotBlank()) {
                                    viewModel.parseAndImportFlexible(packagePasteText, importTarget = "package", directToDb = false, defaultStatus = bulkPackageStatus)
                                    packagePasteText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BorderDark)
                        ) {
                            Icon(Icons.Filled.MoveToInbox, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("DO BUFORA", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = TextPrimary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Box 2: Sektory & Pliki
            Surface(
                color = SurfaceDark,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, BorderDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "2. SEKTORY I PLIKI (EXCEL / CSV / TXT)",
                        color = NeonB25,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Separatory sektorów: 111111111111 WC | 111111111111,WC | 111111111111;WC | 111111111111|WC (PATON, B25, B10)",
                        fontSize = 10.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = TextMuted,
                        lineHeight = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = sectorPasteText,
                        onValueChange = { sectorPasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        textStyle = AwbMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        placeholder = {
                            Text(
                                "Wklej sektory:\n111111111111 WC\n111111111111;PATON",
                                color = TextMuted.copy(alpha = 0.65f),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = NeonB25,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = SurfaceInput,
                            unfocusedContainerColor = SurfaceInput
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            if (sectorPasteText.isNotBlank()) {
                                viewModel.parseSmartPaste(sectorPasteText, "sector")
                                sectorPasteText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Explore, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("DODAJ SEKTORY", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = DarkBackground)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // File Status Selector
                    Text("Status dla paczek z wczytywanych plików:", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = fileImportStatus == st
                            val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) color.copy(alpha = 0.16f) else SurfaceInput)
                                    .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(10.dp))
                                    .clickable { fileImportStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        if (st == "OCZEKIWANIE") Icons.Filled.Schedule else Icons.Filled.Inventory2,
                                        contentDescription = null,
                                        tint = if (isSel) color else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        st,
                                        color = if (isSel) color else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Mode & File Buttons Box
                    var autoDetectMode by remember { mutableStateOf("AUTO-DETEKCJA") }
                    var modeExpanded by remember { mutableStateOf(false) }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceInput)
                                .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                .clickable { modeExpanded = true }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(autoDetectMode, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }

                        DropdownMenu(
                            expanded = modeExpanded,
                            onDismissRequest = { modeExpanded = false },
                            modifier = Modifier.background(SurfaceVariantDark)
                        ) {
                            listOf("AUTO-DETEKCJA", "WYMUSZAJ BAZĘ (PACZKI)", "WYMUSZAJ SEKTORY").forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        autoDetectMode = m
                                        activeImportTarget = when (m) {
                                            "WYMUSZAJ BAZĘ (PACZKI)" -> "inbound"
                                            "WYMUSZAJ SEKTORY" -> "sector"
                                            else -> "auto"
                                        }
                                        modeExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                activeImportTarget = "inbound"
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (fileImportStatus == "OCZEKIWANIE") NeonWc else NeonZostaje),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PLIK DO BAZY ($fileImportStatus)", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = DarkBackground)
                        }

                        Button(
                            onClick = {
                                activeImportTarget = "sector"
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                            border = BorderStroke(1.dp, BorderSpecular),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.Explore, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PLIK DO SEKTORÓW", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = TextPrimary)
                        }

                        OutlinedButton(
                            onClick = {
                                activeImportTarget = when (autoDetectMode) {
                                    "WYMUSZAJ BAZĘ (PACZKI)" -> "inbound"
                                    "WYMUSZAJ SEKTORY" -> "sector"
                                    else -> "auto"
                                }
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceInput),
                            border = BorderStroke(1.dp, BorderSpecular),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("WCZYTAJ CSV / EXCEL ($fileImportStatus)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Tryb auto rozpoznaje układ kolumn. Wybrany status trafia do bazy dla wszystkich importowanych wierszy.",
                        color = TextMuted,
                        fontSize = 10.sp,
                        lineHeight = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // SKANER ZDJĘĆ / OCR Card
            Surface(
                color = SurfaceDark,
                shape = RoundedCornerShape(16.dp),
                border = if (isAnalyzing) null else BorderStroke(1.dp, NeonB25.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .pulseGlowBorder(
                        isPulsing = isAnalyzing,
                        glowColor = NeonB25,
                        minWidth = 1.dp,
                        maxWidth = 2.4.dp,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .shimmerLoading(isLoading = isAnalyzing)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(NeonB25.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                    .border(1.dp, NeonB25.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.DocumentScanner,
                                    contentDescription = null,
                                    tint = NeonB25,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                "SKANER ZDJĘĆ / OCR",
                                color = NeonB25,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                letterSpacing = 0.5.sp
                            )
                        }

                        Surface(
                            color = (if (geminiKey.isNotBlank()) NeonZostaje else TextSecondary).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, (if (geminiKey.isNotBlank()) NeonZostaje else BorderSpecular).copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(if (geminiKey.isNotBlank()) NeonZostaje else TextSecondary, CircleShape)
                                )
                                Text(
                                    text = if (geminiKey.isNotBlank()) "AI Vision Gemini" else "MLKit Barcode",
                                    color = if (geminiKey.isNotBlank()) NeonZostaje else TextSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Target Mode Toggle: PACZKI / SEKTORY
                        listOf("PACZKI", "SEKTORY").forEach { mode ->
                            val selected = ocrTargetMode == mode
                            val btnColor = if (mode == "PACZKI") NeonZostaje else NeonB25
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) btnColor.copy(alpha = 0.18f) else SurfaceInput)
                                    .border(1.dp, if (selected) btnColor else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { ocrTargetMode = mode },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        if (mode == "PACZKI") Icons.Filled.Inventory2 else Icons.Filled.Explore,
                                        contentDescription = null,
                                        tint = if (selected) btnColor else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        mode,
                                        color = if (selected) btnColor else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (ocrTargetMode == "PACZKI") {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Status rozpoznanych paczek ze zdjęcia:", fontSize = 10.sp, color = TextSecondary, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                                val isSel = ocrPackageStatus == st
                                val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSel) color.copy(alpha = 0.16f) else SurfaceInput)
                                        .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(10.dp))
                                        .clickable { ocrPackageStatus = st },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            if (st == "OCZEKIWANIE") Icons.Filled.Schedule else Icons.Filled.Inventory2,
                                            contentDescription = null,
                                            tint = if (isSel) color else TextMuted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            st,
                                            color = if (isSel) color else TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (cameraPermissionState.status.isGranted) {
                                    val uri = createTempImageUri(context)
                                    photoUri = uri
                                    cameraLauncher.launch(uri)
                                } else {
                                    cameraPermissionState.launchPermissionRequest()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("APARAT", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = DarkBackground)
                        }

                        OutlinedButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceInput),
                            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GALERIA", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }

                    if (recentBitmaps.isNotEmpty() || lastAnalyzedBitmap != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "SKANOWANE ZDJĘCIA (${recentBitmaps.size})",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            Text(
                                "Dotknij, aby powiększyć",
                                color = TextMuted,
                                fontSize = 10.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))

                        val displayList = if (recentBitmaps.isNotEmpty()) recentBitmaps else listOfNotNull(lastAnalyzedBitmap)

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(
                                items = displayList,
                                key = { index, bmp -> "${index}_${bmp.generationId}" }
                            ) { index, bmp ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 140.dp, height = 100.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (bmp == lastAnalyzedBitmap) NeonB25 else BorderDark,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            selectedBitmapForModal = bmp
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.foundation.Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Skanowana etykieta $index",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (bmp == lastAnalyzedBitmap) {
                                        Surface(
                                            color = NeonB25,
                                            shape = RoundedCornerShape(bottomStart = 6.dp),
                                            modifier = Modifier.align(Alignment.TopEnd)
                                        ) {
                                            Text(
                                                "OSTATNIE",
                                                color = DarkBackground,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 8.sp,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Modal Dialog for Enlarged Image Inspection
                    if (selectedBitmapForModal != null) {
                        Dialog(onDismissRequest = { selectedBitmapForModal = null }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                                    .padding(8.dp)
                                    .uhdGlassSurface(
                                        shape = RoundedCornerShape(18.dp),
                                        accentColor = NeonB25,
                                        highlighted = true
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .padding(16.dp)
                                        .fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "PODGLĄD ETYKIETY",
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            fontSize = 14.sp
                                        )
                                        IconButton(
                                            onClick = { selectedBitmapForModal = null },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Filled.Clear, contentDescription = "Zamknij", tint = TextPrimary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 200.dp, max = 380.dp)
                                            .background(SurfaceInput, RoundedCornerShape(12.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.foundation.Image(
                                            bitmap = selectedBitmapForModal!!.asImageBitmap(),
                                            contentDescription = "Powiększone zdjęcie etykiety",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(6.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                val bmp = selectedBitmapForModal
                                                if (bmp != null) {
                                                    isAnalyzing = true
                                                    lastAnalyzedBitmap = bmp
                                                    coroutineScope.launch {
                                                        val analysisResult = com.example.service.analyzePackageImageWithDebug(bmp, geminiKey, openAiKey, allowOpenAiVision)
                                                        val targetStatus = if (ocrTargetMode == "SEKTORY") "SEKTOR" else ocrPackageStatus
                                                        viewModel.addParsedImagePackages(analysisResult.items, defaultStatus = targetStatus, debugReport = analysisResult.debugReport)
                                                        isAnalyzing = false
                                                    }
                                                }
                                                selectedBitmapForModal = null
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("ANALIZUJ AI", color = DarkBackground, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { selectedBitmapForModal = null },
                                            modifier = Modifier
                                                .weight(0.75f)
                                                .height(48.dp),
                                            border = BorderStroke(1.dp, BorderDark),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("ZAMKNIJ", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isAnalyzing) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ProcessingHUDIndicator(
                                text = "ANALIZA AI VISION / OCR...",
                                detail = "Rozpoznawanie numerów AWB, colli i wagi z etykiety",
                                accentColor = NeonB25
                            )
                            ShimmerSkeletonCard(height = 58.dp)
                        }
                    }

                    // OCR Parsing Debug Report Card
                    ocrDebugReport?.let { report ->
                        Spacer(modifier = Modifier.height(10.dp))
                        val diagColor = if (report.chosenTrackingNumber != null) NeonZostaje else StatusWarning
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .uhdGlassSurface(
                                    shape = RoundedCornerShape(12.dp),
                                    accentColor = diagColor
                                )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Filled.Science, contentDescription = null, tint = NeonB25, modifier = Modifier.size(15.dp))
                                        Text("DIAGNOSTYKA OCR & PARSERA", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        report.statusSummary,
                                        color = diagColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Przewoźnik: ${report.detectedCarrier} (${(report.carrierConfidence * 100).toInt()}%)",
                                        color = TextSecondary,
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        "Kandydatów: ${report.allCandidates.size}",
                                        color = TextSecondary,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    )
                                }

                                if (report.chosenTrackingNumber != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Wybrany AWB: ${report.chosenTrackingNumber}",
                                        style = AwbMonoStyle.copy(color = NeonZostaje, fontSize = 12.sp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { showOcrDebugModal = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                    border = BorderStroke(1.dp, BorderDark),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text("Szczegóły kandydatów i reguł (${report.allCandidates.size})", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (showOcrDebugModal && ocrDebugReport != null) {
                val report = ocrDebugReport!!
                Dialog(
                    onDismissRequest = { showOcrDebugModal = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .fillMaxHeight(0.85f)
                            .padding(12.dp)
                            .uhdGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                accentColor = NeonB25,
                                highlighted = true
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp)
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
                                    Icon(Icons.Filled.Science, contentDescription = null, tint = NeonB25, modifier = Modifier.size(18.dp))
                                    Text("RAPORT PARSERA DOKUMENTU", fontFamily = SpaceGroteskFontFamily, color = NeonB25, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { showOcrDebugModal = false }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Filled.Close, contentDescription = "Zamknij", tint = TextPrimary)
                                }
                            }

                            Text(
                                "Rozpoznany przewoźnik: ${report.detectedCarrier} (Pewność: ${(report.carrierConfidence * 100).toInt()}%)",
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Wybrany numer AWB: ${report.chosenTrackingNumber ?: "Brak (wymaga potwierdzenia)"}",
                                color = if (report.chosenTrackingNumber != null) NeonZostaje else NeonError,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Text("KANDYDACI LICZB & WYNIKI WALIDACJI:", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)

                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(
                                    items = report.allCandidates,
                                    key = { index, candidate -> "${index}_${candidate.trackingNumber}_${candidate.source}" }
                                ) { _, candidate ->
                                    val isChosen = candidate.trackingNumber == report.chosenTrackingNumber
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .uhdGlassSurface(
                                                shape = RoundedCornerShape(10.dp),
                                                accentColor = if (isChosen) NeonZostaje else if (candidate.isValid) NeonB25 else BorderDark,
                                                highlighted = isChosen
                                            )
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    candidate.trackingNumber,
                                                    style = AwbMonoStyle.copy(
                                                        color = if (isChosen) NeonZostaje else TextPrimary,
                                                        fontSize = 13.sp
                                                    )
                                                )
                                                Text(
                                                    "Wynik: ${candidate.score}/100",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    color = if (candidate.score >= 50) NeonZostaje else NeonError,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text("Przewoźnik: ${candidate.carrier}", color = TextSecondary, fontSize = 10.sp)
                                                Text("Źródło: ${candidate.source}", color = TextSecondary, fontSize = 10.sp)
                                                Text("Pewność: ${(candidate.confidence * 100).toInt()}%", color = TextSecondary, fontSize = 10.sp)
                                            }

                                            if (candidate.contextExcerpt.isNotBlank()) {
                                                Text(
                                                    "Kontekst: ${candidate.contextExcerpt}",
                                                    color = TextMuted,
                                                    fontSize = 9.sp,
                                                    maxLines = 2
                                                )
                                            }

                                            if (candidate.rejectionReason != null) {
                                                Text(
                                                    "Powód odrzucenia: ${candidate.rejectionReason}",
                                                    color = NeonError,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            } else if (isChosen) {
                                                Text(
                                                    "ZAAKCEPTOWANO JAKO GŁÓWNY AWB",
                                                    color = NeonZostaje,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = { showOcrDebugModal = false },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(46.dp)
                            ) {
                                Text("ZAMKNIJ RAPORT", color = DarkBackground, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Staging Preview Header and Filters
            val zostajeCount = stagingList.count { it.flowStatus == "ZOSTAJE" }
            val oczekiwanieCount = stagingList.count { it.flowStatus == "OCZEKIWANIE" }
            val totalStagingColli = remember(stagingList) { stagingList.sumOf { it.colli ?: 1 } }
            val zostajeColli = remember(stagingList) { stagingList.filter { it.flowStatus == "ZOSTAJE" }.sumOf { it.colli ?: 1 } }
            val oczekiwanieColli = remember(stagingList) { stagingList.filter { it.flowStatus == "OCZEKIWANIE" }.sumOf { it.colli ?: 1 } }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = NeonB25
                    )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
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
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(NeonB25, CircleShape)
                            )
                            Text(
                                text = "BUFOR PRZESYŁEK (${stagingList.size} / $totalStagingColli szt.)",
                                fontFamily = SpaceGroteskFontFamily,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp
                            )
                        }

                        if (stagingList.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { viewModel.acceptAllStaging() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ZATWIERDŹ ($totalStagingColli)", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = DarkBackground)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.clearStaging() },
                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = NeonError.copy(alpha = 0.14f)),
                                    border = BorderStroke(1.dp, NeonError.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("WYCZYŚĆ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NeonError)
                                }
                            }
                        }
                    }

                    if (stagingList.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        // Summary breakdown & bulk buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .background(NeonZostaje.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                        .border(1.dp, NeonZostaje.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text("Zostaje: $zostajeCount ($zostajeColli)", fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = NeonZostaje, fontWeight = FontWeight.Bold)
                                }
                                Box(
                                    modifier = Modifier
                                        .background(NeonWc.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                        .border(1.dp, NeonWc.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text("Oczekuje: $oczekiwanieCount ($oczekiwanieColli)", fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = NeonWc, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(NeonWc.copy(alpha = 0.16f))
                                        .border(1.dp, NeonWc.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                        .clickable { viewModel.setAllStagingStatus("OCZEKIWANIE") }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text("ALL OCZEKUJE", fontSize = 8.5.sp, color = NeonWc, fontWeight = FontWeight.Bold)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(NeonZostaje.copy(alpha = 0.16f))
                                        .border(1.dp, NeonZostaje.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                        .clickable { viewModel.setAllStagingStatus("ZOSTAJE") }
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Text("ALL ZOSTAJE", fontSize = 8.5.sp, color = NeonZostaje, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filtruj AWB lub sektor...", color = TextMuted, fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Filled.Search, null, tint = NeonB25, modifier = Modifier.size(16.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Filled.Clear, "Wyczyść", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = NeonB25,
                                unfocusedBorderColor = BorderDark,
                                focusedContainerColor = SurfaceInput,
                                unfocusedContainerColor = SurfaceInput
                            ),
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }
        }

        val filteredStaging = stagingList.filter {
            searchQuery.isBlank() || it.awb.contains(searchQuery, ignoreCase = true) || it.dest.contains(searchQuery, ignoreCase = true)
        }

        if (filteredStaging.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.MoveToInbox, contentDescription = null, tint = TextMuted, modifier = Modifier.size(32.dp))
                        Text(
                            if (stagingList.isEmpty()) "Bufor przesyłek jest pusty" else "Brak przesyłek dla podanego filtra",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Wczytaj plik, zrób zdjęcie etykiety lub wklej dane powyżej.",
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = filteredStaging,
                key = { index, item -> "${index}_${item.id}_${item.type}" }
            ) { _, item ->
                val isNeedsConfirm = item.flowStatus == "WYMAGA POTWIERDZENIA" || item.status == "review"
                val isPending = item.flowStatus == "OCZEKIWANIE"
                val statusBadgeColor = when {
                    isNeedsConfirm -> StatusWarning
                    isPending -> NeonWc
                    else -> NeonZostaje
                }
                val isDhl = item.awb.length == 10 && item.awb.all { it.isDigit() }
                val isFedex = item.awb.length == 12 && item.awb.all { it.isDigit() }
                val isSector = item.type == "sector"

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .uhdGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            accentColor = statusBadgeColor
                        )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        // Top Row: Carrier & Monospace AWB & Actions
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
                                val carrierBadgeColor = when {
                                    isSector -> NeonB10
                                    isDhl -> NeonWc
                                    isFedex -> NeonPaton
                                    else -> NeonB25
                                }
                                Box(
                                    modifier = Modifier
                                        .background(carrierBadgeColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                        .border(1.dp, carrierBadgeColor.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isSector -> "SEKTOR"
                                            isDhl -> "DHL · 10"
                                            isFedex -> "FEDEX · 12"
                                            else -> "INNE"
                                        },
                                        color = carrierBadgeColor,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }

                                Text(
                                    text = item.awb,
                                    style = AwbMonoStyle.copy(
                                        color = TextPrimary,
                                        fontSize = 14.sp
                                    )
                                )

                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(item.awb))
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Kopiuj AWB", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }

                            // Quick Action Buttons (Accept / Reject) - Glove friendly 48dp
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { viewModel.acceptStagingItem(item.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = DarkBackground, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("ZATWIERDŹ", color = DarkBackground, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Button(
                                    onClick = { viewModel.rejectStagingItem(item.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.14f)),
                                    border = BorderStroke(1.dp, NeonError.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Odrzuć", tint = NeonError, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        if (isNeedsConfirm && item.issues.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(StatusWarning.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                    .border(1.dp, StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(14.dp))
                                Text(
                                    text = item.issues.joinToString(" • "),
                                    color = StatusWarning,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 12.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Middle row: Logistics parameters & Interactive Status Pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isSector) {
                                    val colliText = item.colli?.let { "$it szt." } ?: "—"
                                    val weightText = item.weight?.let { "$it kg" } ?: "—"
                                    Box(
                                        modifier = Modifier
                                            .background(SurfaceInput, RoundedCornerShape(6.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Icon(Icons.Filled.Inventory2, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                                            Text(colliText, color = TextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .background(SurfaceInput, RoundedCornerShape(6.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Icon(Icons.Filled.Scale, contentDescription = null, tint = TextMuted, modifier = Modifier.size(11.dp))
                                            Text(weightText, color = TextPrimary, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                val sectorColor = when (item.dest) {
                                    "PATON" -> NeonPaton
                                    "B25" -> NeonB25
                                    "B10" -> NeonB10
                                    "WC" -> NeonWc
                                    else -> NeonZostaje
                                }
                                Box(
                                    modifier = Modifier
                                        .background(sectorColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                        .border(1.dp, sectorColor.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text("SEKTOR: ${item.dest}", color = sectorColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (!isSector) {
                                // Big interactive status pill toggle button
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(statusBadgeColor.copy(alpha = 0.16f))
                                        .border(1.dp, statusBadgeColor.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                                        .clickable { viewModel.toggleStagingItemStatus(item.id) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            when {
                                                isNeedsConfirm -> Icons.Filled.Warning
                                                isPending -> Icons.Filled.Schedule
                                                else -> Icons.Filled.Inventory2
                                            },
                                            contentDescription = null,
                                            tint = statusBadgeColor,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = when {
                                                isNeedsConfirm -> "DO POTW."
                                                isPending -> "OCZEKIWANIE"
                                                else -> "ZOSTAJE"
                                            },
                                            color = statusBadgeColor,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = statusBadgeColor, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImapDialog) {
        ImapConfigDialog(
            viewModel = viewModel,
            onDismiss = { viewModel.showImapConfigDialog.value = false }
        )
    }
}

@Composable
fun ImapConfigDialog(
    viewModel: AppViewModel,
    onDismiss: () -> Unit
) {
    val currentHost by viewModel.imapHost.collectAsState()
    val currentPort by viewModel.imapPort.collectAsState()
    val currentUser by viewModel.imapUser.collectAsState()
    val currentPass by viewModel.imapPassword.collectAsState()
    val currentFilter by viewModel.imapSubjectFilter.collectAsState()
    val isTesting by viewModel.isTestingImap.collectAsState()
    val testResult by viewModel.imapTestResult.collectAsState()

    var host by remember { mutableStateOf(currentHost) }
    var portText by remember { mutableStateOf(currentPort.toString()) }
    var user by remember { mutableStateOf(currentUser) }
    var pass by remember { mutableStateOf(currentPass) }
    var filter by remember { mutableStateOf(currentFilter) }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Email, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(18.dp))
                Text(
                    "Konfiguracja Poczty IMAP",
                    fontFamily = SpaceGroteskFontFamily,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Aplikacja łączy się bezpośrednio ze skrzynką pocztową przez protokół IMAP SSL, pobiera maile z awizacją i automatycznie dodaje paczki do bazy.",
                    fontSize = 11.sp,
                    color = TextSecondary,
                    lineHeight = 14.sp
                )

                // Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            host = "imap.gmail.com"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Text("Gmail (993)", fontSize = 9.sp, color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            host = "outlook.office365.com"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Text("Outlook (993)", fontSize = 9.sp, color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            host = "poczta.onet.pl"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, BorderDark),
                        contentPadding = PaddingValues(4.dp)
                    ) {
                        Text("Onet / WP", fontSize = 9.sp, color = TextPrimary)
                    }
                }

                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Serwer IMAP (Host)", fontSize = 10.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonZostaje,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("Adres E-mail / Login", fontSize = 10.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonZostaje,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Hasło / Hasło Aplikacji Google", fontSize = 10.sp) },
                    singleLine = true,
                    visualTransformation = if (showPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "Pokaż hasło",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonZostaje,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    label = { Text("Filtr (np. DTA numery paczek)", fontSize = 10.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonZostaje,
                        unfocusedBorderColor = BorderDark,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceInput,
                        unfocusedContainerColor = SurfaceInput
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Aplikacja automatycznie przeszukuje Temat, Treść oraz Nazwy Załączników. Fraza 'DTA numery paczek' zawęzi import do właściwych wiadomości.",
                    fontSize = 10.sp,
                    color = NeonZostaje,
                    lineHeight = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                // Info card for Gmail App Passwords
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceInput, RoundedCornerShape(8.dp))
                        .border(1.dp, NeonWc.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Filled.Lightbulb, contentDescription = null, tint = NeonWc, modifier = Modifier.size(16.dp))
                    Text(
                        "Wskazówka Gmail: Włącz weryfikację 2-etapową na koncie Google, wejdź w 'Hasła do aplikacji' i wygeneruj 16-znakowe hasło dla tej aplikacji.",
                        fontSize = 10.sp,
                        color = NeonWc,
                        lineHeight = 13.sp
                    )
                }

                if (!testResult.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceInput, RoundedCornerShape(8.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(testResult!!, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                }

                Button(
                    onClick = {
                        val p = portText.toIntOrNull() ?: 993
                        viewModel.saveImapConfig(host, p, user, pass, filter)
                        viewModel.testImapConnection()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                    border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    enabled = !isTesting
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = NeonZostaje)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sprawdzanie...", fontSize = 10.sp, color = NeonZostaje)
                    } else {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("TESTUJ POŁĄCZENIE ZE SKRZYNKĄ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NeonZostaje)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = portText.toIntOrNull() ?: 993
                    viewModel.saveImapConfig(host, p, user, pass, filter)
                    viewModel.showImapConfigDialog.value = false
                    viewModel.syncFromInbox(directToDb = true)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("ZAPISZ I POBIERZ", fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = DarkBackground)
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    val p = portText.toIntOrNull() ?: 993
                    viewModel.saveImapConfig(host, p, user, pass, filter)
                    onDismiss()
                }
            ) {
                Text("ZAPISZ", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceDark
    )
}

