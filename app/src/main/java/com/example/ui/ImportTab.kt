package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.analyzePackageImage
import com.example.ui.theme.*
import com.example.util.FileImportHelper
import com.example.viewmodel.AppViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

import java.io.File
import androidx.core.content.FileProvider

import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog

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

    // Manual Form states
    var manualAwb by remember { mutableStateOf("") }
    var manualColli by remember { mutableStateOf("") }
    var manualWeight by remember { mutableStateOf("") }
    var manualSector by remember { mutableStateOf("BRAK") }
    var manualStatus by remember { mutableStateOf("OCZEKIWANIE") }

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

    // Photo Gallery picker launcher
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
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
                        val analysisResult = com.example.service.analyzePackageImageWithDebug(bitmap, geminiKey)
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
                        val analysisResult = com.example.service.analyzePackageImageWithDebug(bitmap, geminiKey)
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
            .background(DarkBackground)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            // Header Section: Wprowadzanie do Podglądu
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("⚡", fontSize = 14.sp)
                    Text(
                        "WPROWADZANIE & IMPORT AUTOMATYCZNY",
                        color = NeonB25,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Obsługiwane są separatory: spacja, przecinek, średnik, tabulator oraz ułamki. Wpisuj od razu do bazy lub prześlij do bufora.",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    lineHeight = 13.sp
                )
            }

            // Collapsible Master Default Status Panel (Opcja schowania/pokazania)
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, if (globalDefaultStatus == "OCZEKIWANIE") NeonWc else NeonZostaje),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).shadow(8.dp, RoundedCornerShape(16.dp), ambientColor = if (globalDefaultStatus == "OCZEKIWANIE") NeonWc.copy(alpha=0.3f) else NeonZostaje.copy(alpha=0.3f), spotColor = if (globalDefaultStatus == "OCZEKIWANIE") NeonWc.copy(alpha=0.5f) else NeonZostaje.copy(alpha=0.5f))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("🎯", fontSize = 13.sp)
                            Text(
                                "DOMYŚLNY STATUS IMPORTU:",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                globalDefaultStatus,
                                color = if (globalDefaultStatus == "OCZEKIWANIE") NeonWc else NeonZostaje,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                        IconButton(
                            onClick = { isGlobalHelperVisible = !isGlobalHelperVisible },
                            modifier = Modifier.size(46.dp)
                        ) {
                            Text(
                                if (isGlobalHelperVisible) "▲ ZWIŃ" else "▼ ROZWIŃ",
                                color = TextSecondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (isGlobalHelperVisible) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Wybierz bazowy status dla wszystkich metod (Poczta, Pliki, Wklejanie, Skaner zdjęć/OCR). Możesz też zmienić status pojedynczo w każdej sekcji poniżej.",
                            fontSize = 9.sp,
                            color = TextSecondary,
                            lineHeight = 12.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                                val isSel = globalDefaultStatus == st
                                val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .background(
                                            if (isSel) color.copy(alpha = 0.25f) else DarkBackground,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .border(
                                            1.dp,
                                            if (isSel) color else BorderDark,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { setGlobalStatus(st) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(if (st == "OCZEKIWANIE") "⏳" else "📦", fontSize = 12.sp)
                                        Text(
                                            if (st == "OCZEKIWANIE") "OCZEKIWANIE (Awizacja)" else "ZOSTAJE (Magazyn)",
                                            color = if (isSel) color else TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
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

            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, NeonZostaje.copy(alpha=0.6f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = NeonZostaje.copy(alpha=0.3f), spotColor = NeonZostaje.copy(alpha=0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("📩", fontSize = 14.sp)
                            Text("AUTOMATYCZNY IMPORT Z POCZTY (IMAP)", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color(0xFF10B981))
                        }
                        if (isSyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF10B981), strokeWidth = 2.dp)
                        } else {
                            IconButton(
                                onClick = { viewModel.showImapConfigDialog.value = true },
                                modifier = Modifier.size(46.dp)
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = "Ustawienia IMAP", tint = TextSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Skrzynka: $imapUser ($imapHost:993)",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = NeonB10
                        )
                        TextButton(
                            onClick = { viewModel.showImapConfigDialog.value = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Text("⚙️ ZMIEŃ HASŁO / SERWER", fontSize = 9.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        "Pobiera wiadomości i załączniki z awizacją bezpośrednio ze skrzynki pocztowej.",
                        fontSize = 10.sp,
                        color = TextSecondary,
                        lineHeight = 13.sp
                    )

                    // IMAP Status Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = imapImportStatus == st
                            val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .background(if (isSel) color.copy(alpha = 0.22f) else DarkBackground, RoundedCornerShape(8.dp))
                                    .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { imapImportStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (st == "OCZEKIWANIE") "⏳ OCZEKIWANIE" else "📦 ZOSTAJE",
                                    color = if (isSel) color else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    if (!lastSyncSummary.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DarkBackground, RoundedCornerShape(6.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                .padding(8.dp)
                        ) {
                            Text(lastSyncSummary!!, fontSize = 9.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { viewModel.syncFromInbox(directToDb = true, defaultStatus = imapImportStatus) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            modifier = Modifier.weight(1.3f).height(48.dp),
                            shape = RoundedCornerShape(8.dp),
                            enabled = !isSyncing
                        ) {
                            Text("⚡ ODBIERZ ($imapImportStatus)", fontWeight = FontWeight.Black, fontSize = 11.sp, color = Color.White)
                        }

                        Button(
                            onClick = { viewModel.syncFromInbox(directToDb = false, defaultStatus = imapImportStatus) },
                            colors = ButtonDefaults.buttonColors(containerColor = DarkBackground),
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderDark),
                            enabled = !isSyncing
                        ) {
                            Text("📋 DO BUFORA", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = TextPrimary)
                        }
                    }
                }
            }



            // Box 1: Paczki / E-maile / Linie (Wklejanie elastyczne)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(12.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "1. Wklejanie Paczek z Maila (Dowolne Separatory)",
                            color = NeonZostaje,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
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
                            modifier = Modifier.height(40.dp)
                        ) {
                            Text("📋 WKLEJ ZE SCHOWKA", fontSize = 10.sp, fontWeight = FontWeight.Black, color = NeonB10)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Obsługiwane separatory (spacja, przecinek, średnik, pipe):\n• 111111111111 1 20  |  111111111111,1,30  |  111111111111;1;10  |  111111111111|1|10\n• 111111111111;2  |  111111111111,2  |  111111111111 2  |  111111111111|2  (ilość podpaczek)\n• 111111111111 (domyślnie min. 1 sztuka, waga jest opcjonalna)",
                        fontSize = 9.sp,
                        color = TextSecondary,
                        lineHeight = 13.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    // Status selector for pasted packages
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = bulkPackageStatus == st
                            val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .background(if (isSel) color.copy(alpha = 0.22f) else DarkBackground, RoundedCornerShape(8.dp))
                                    .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { bulkPackageStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (st == "OCZEKIWANIE") "⏳ OCZEKIWANIE" else "📦 ZOSTAJE",
                                    color = if (isSel) color else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = packagePasteText,
                        onValueChange = { packagePasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(95.dp),
                        placeholder = { Text("Wklej treść maila lub listę:\n111111111111 1 20\n111111111111,1,30\n111111111111;1;10\n111111111111|1|10\n111111111111;2\n111111111111", color = TextSecondary.copy(alpha = 0.5f), fontSize = 10.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = NeonZostaje,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = DarkBackground.copy(alpha = 0.5f),
                            unfocusedContainerColor = DarkBackground.copy(alpha = 0.3f)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                if (packagePasteText.isNotBlank()) {
                                    viewModel.parseAndImportFlexible(packagePasteText, importTarget = "package", directToDb = true, defaultStatus = bulkPackageStatus)
                                    packagePasteText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (bulkPackageStatus == "OCZEKIWANIE") NeonWc else NeonZostaje),
                            modifier = Modifier.weight(1.3f).height(48.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("⚡ BAZA ($bulkPackageStatus)", fontWeight = FontWeight.Black, fontSize = 11.sp, color = Color.Black)
                        }

                        Button(
                            onClick = {
                                if (packagePasteText.isNotBlank()) {
                                    viewModel.parseAndImportFlexible(packagePasteText, importTarget = "package", directToDb = false, defaultStatus = bulkPackageStatus)
                                    packagePasteText = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DarkBackground),
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BorderDark)
                        ) {
                            Text("📋 DO BUFORA", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = TextPrimary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Box 2: Sektory & Pliki
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(12.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        "2. SEKTORY I PLIKI (EXCEL / CSV / TXT)",
                        color = NeonB25,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Separatory sektorów: 111111111111 WC | 111111111111,WC | 111111111111;WC | 111111111111|WC (lub PATON, B25, B10)",
                        fontSize = 9.sp,
                        color = TextSecondary,
                        lineHeight = 12.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = sectorPasteText,
                        onValueChange = { sectorPasteText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(75.dp),
                        placeholder = { Text("Wklej sektory:\n111111111111 WC\n111111111111,WC\n111111111111;WC\n111111111111|WC\n111111111111;PATON", color = TextSecondary.copy(alpha = 0.5f), fontSize = 10.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = NeonB25,
                            unfocusedBorderColor = BorderDark,
                            focusedContainerColor = DarkBackground.copy(alpha = 0.5f),
                            unfocusedContainerColor = DarkBackground.copy(alpha = 0.3f)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Button(
                        onClick = {
                            if (sectorPasteText.isNotBlank()) {
                                viewModel.parseSmartPaste(sectorPasteText, "sector")
                                sectorPasteText = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("DODAJ SEKTORY", fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // File Status Selector
                    Text("Status dla paczek z wczytywanych plików:", fontSize = 9.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                            val isSel = fileImportStatus == st
                            val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .background(if (isSel) color.copy(alpha = 0.22f) else DarkBackground, RoundedCornerShape(8.dp))
                                    .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { fileImportStatus = st },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (st == "OCZEKIWANIE") "⏳ OCZEKIWANIE" else "📦 ZOSTAJE",
                                    color = if (isSel) color else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Mode & File Buttons Box
                    var autoDetectMode by remember { mutableStateOf("AUTO-DETEKCJA") }
                    var modeExpanded by remember { mutableStateOf(false) }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .background(DarkBackground, RoundedCornerShape(8.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                .clickable { modeExpanded = true }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(autoDetectMode, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                Text("▼", color = TextSecondary, fontSize = 9.sp)
                            }
                        }

                        DropdownMenu(
                            expanded = modeExpanded,
                            onDismissRequest = { modeExpanded = false },
                            modifier = Modifier.background(SurfaceDark)
                        ) {
                            listOf("AUTO-DETEKCJA", "WYMUSZAJ BAZĘ (PACZKI)", "WYMUSZAJ SEKTORY").forEach { m ->
                                DropdownMenuItem(
                                    text = { Text(m, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        autoDetectMode = m
                                        modeExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                activeImportTarget = "inbound"
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (fileImportStatus == "OCZEKIWANIE") NeonWc else NeonZostaje),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("📄 PLIK DO BAZY ($fileImportStatus)", fontWeight = FontWeight.Black, fontSize = 11.sp, color = Color.Black)
                        }

                        Button(
                            onClick = {
                                activeImportTarget = "sector"
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("🧭 PLIK DO SEKTORÓW", fontWeight = FontWeight.Black, fontSize = 11.sp)
                        }

                        Button(
                            onClick = {
                                activeImportTarget = "auto"
                                filePickerLauncher.launch("*/*")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                            border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(brush = androidx.compose.ui.graphics.SolidColor(NeonB10)),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("⬆ WCZYTAJ CSV / EXCEL ($fileImportStatus)", color = NeonB10, fontWeight = FontWeight.Black, fontSize = 11.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Tryb auto rozpoznaje układ kolumn. Wybrany status trafia do bazy dla wszystkich importowanych wierszy.",
                        color = TextSecondary,
                        fontSize = 9.sp,
                        lineHeight = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // SKANER ZDJĘĆ / OCR Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(12.dp))
                    .border(1.dp, NeonB25.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("🔵", fontSize = 12.sp)
                            Text(
                                "SKANER ZDJĘĆ / OCR",
                                color = NeonB25,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                letterSpacing = 0.5.sp
                            )
                        }

                        Text(
                            text = if (geminiKey.isNotBlank()) "🟢 AI Vision Gemini" else "⚡ MLKit Barcode",
                            color = if (geminiKey.isNotBlank()) NeonZostaje else NeonB10,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Target Mode Toggle: PACZKI / SEKTORY
                        listOf("PACZKI", "SEKTORY").forEach { mode ->
                            val selected = ocrTargetMode == mode
                            val btnColor = if (mode == "PACZKI") NeonZostaje else NeonB25
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .background(if (selected) btnColor.copy(alpha = 0.25f) else DarkBackground, RoundedCornerShape(6.dp))
                                    .border(1.dp, if (selected) btnColor else BorderDark, RoundedCornerShape(6.dp))
                                    .clickable { ocrTargetMode = mode },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (mode == "PACZKI") "📦 PACZKI" else "🧭 SEKTORY",
                                    color = if (selected) btnColor else TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    if (ocrTargetMode == "PACZKI") {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Status rozpoznanych paczek ze zdjęcia:", fontSize = 9.sp, color = TextSecondary, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("OCZEKIWANIE", "ZOSTAJE").forEach { st ->
                                val isSel = ocrPackageStatus == st
                                val color = if (st == "OCZEKIWANIE") NeonWc else NeonZostaje
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .background(if (isSel) color.copy(alpha = 0.22f) else DarkBackground, RoundedCornerShape(8.dp))
                                        .border(1.dp, if (isSel) color else BorderDark, RoundedCornerShape(8.dp))
                                        .clickable { ocrPackageStatus = st },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (st == "OCZEKIWANIE") "⏳ OCZEKIWANIE" else "📦 ZOSTAJE",
                                        color = if (isSel) color else TextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("📸 APARAT", fontWeight = FontWeight.Black, fontSize = 11.sp)
                        }

                        Button(
                            onClick = { galleryLauncher.launch("image/*") },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                            border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(brush = androidx.compose.ui.graphics.SolidColor(NeonB25)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("📁 GALERIA", color = NeonB25, fontWeight = FontWeight.Black, fontSize = 11.sp)
                        }
                    }

                    if (recentBitmaps.isNotEmpty() || lastAnalyzedBitmap != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "🖼️ SKANOWANE ZDJĘCIA (${recentBitmaps.size})",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            Text(
                                "Dotknij, aby powiększyć 🔍",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))

                        val displayList = if (recentBitmaps.isNotEmpty()) recentBitmaps else listOfNotNull(lastAnalyzedBitmap)

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(displayList) { index, bmp ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 140.dp, height = 100.dp)
                                        .background(DarkBackground, RoundedCornerShape(8.dp))
                                        .border(
                                            1.dp,
                                            if (bmp == lastAnalyzedBitmap) NeonB25 else BorderDark,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            selectedBitmapForModal = bmp
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.foundation.Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Skanowana etykieta $index",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp)
                                    )
                                    if (bmp == lastAnalyzedBitmap) {
                                        Surface(
                                            color = NeonB25,
                                            shape = RoundedCornerShape(bottomStart = 6.dp),
                                            modifier = Modifier.align(Alignment.TopEnd)
                                        ) {
                                            Text(
                                                "OSTATNIE",
                                                color = Color.Black,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 8.sp,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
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
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                                    .padding(8.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = SurfaceDark)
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
                                            "🖼️ PODGLĄD ETYKIETY",
                                            fontWeight = FontWeight.Black,
                                            color = Color.White,
                                            fontSize = 14.sp
                                        )
                                        IconButton(
                                            onClick = { selectedBitmapForModal = null },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Filled.Clear, contentDescription = "Zamknij", tint = Color.White)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 200.dp, max = 380.dp)
                                            .background(DarkBackground, RoundedCornerShape(10.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.foundation.Image(
                                            bitmap = selectedBitmapForModal!!.asImageBitmap(),
                                            contentDescription = "Powiększone zdjęcie etykiety",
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
                                                        val analysisResult = com.example.service.analyzePackageImageWithDebug(bmp, geminiKey)
                                                        val targetStatus = if (ocrTargetMode == "SEKTORY") "SEKTOR" else ocrPackageStatus
                                                        viewModel.addParsedImagePackages(analysisResult.items, defaultStatus = targetStatus, debugReport = analysisResult.debugReport)
                                                        isAnalyzing = false
                                                    }
                                                }
                                                selectedBitmapForModal = null
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("⚡ ANALIZUJ GEMINI AI", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 11.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { selectedBitmapForModal = null },
                                            modifier = Modifier.weight(0.7f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("ZAMKNIJ", color = TextPrimary, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isAnalyzing) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = NeonB25,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Gemini AI analizuje etykietę...", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // OCR Parsing Debug Report Card
                    ocrDebugReport?.let { report ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DarkBackground),
                            border = BorderStroke(1.dp, if (report.chosenTrackingNumber != null) NeonZostaje.copy(alpha = 0.6f) else Color(0xFFF59E0B)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("🔬", fontSize = 12.sp)
                                        Text("DIAGNOSTYKA OCR & PARSERA", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                    }
                                    Text(
                                        report.statusSummary,
                                        color = if (report.chosenTrackingNumber != null) NeonZostaje else Color(0xFFF59E0B),
                                        fontSize = 9.sp,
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
                                        "Wykryto kandydatów: ${report.allCandidates.size}",
                                        color = TextSecondary,
                                        fontSize = 10.sp
                                    )
                                }

                                if (report.chosenTrackingNumber != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Wybrany AWB: ${report.chosenTrackingNumber}",
                                        color = NeonZostaje,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Button(
                                    onClick = { showOcrDebugModal = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                    border = BorderStroke(1.dp, BorderDark),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.fillMaxWidth().height(32.dp)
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
                androidx.compose.ui.window.Dialog(
                    onDismissRequest = { showOcrDebugModal = false },
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                        border = BorderStroke(1.dp, NeonB25),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.95f)
                            .fillMaxHeight(0.85f)
                            .padding(12.dp)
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
                                Text("🔬 RAPORT PARSERA DOKUMENTU", color = NeonB25, fontSize = 13.sp, fontWeight = FontWeight.Black)
                                IconButton(onClick = { showOcrDebugModal = false }) {
                                    Text("✕", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Text(
                                "Rozpoznany przewoźnik: ${report.detectedCarrier} (Pewność: ${(report.carrierConfidence * 100).toInt()}%)",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Wybrany numer AWB: ${report.chosenTrackingNumber ?: "Brak (wymaga potwierdzenia)"}",
                                color = if (report.chosenTrackingNumber != null) NeonZostaje else Color(0xFFEF4444),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Text("KANDYDACI LICZB & WYNIKI WALIDACJI:", color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)

                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(report.allCandidates) { candidate ->
                                    val isChosen = candidate.trackingNumber == report.chosenTrackingNumber
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isChosen) NeonZostaje.copy(alpha = 0.15f) else DarkBackground
                                        ),
                                        border = BorderStroke(
                                             1.dp,
                                             if (isChosen) NeonZostaje else if (candidate.isValid) NeonB25.copy(alpha = 0.5f) else BorderDark
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    candidate.trackingNumber,
                                                    color = if (isChosen) NeonZostaje else Color.White,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Black
                                                )
                                                Text(
                                                    "Wynik: ${candidate.score}/100",
                                                    color = if (candidate.score >= 50) NeonZostaje else Color(0xFFEF4444),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text("Przewoźnik: ${candidate.carrier}", color = TextSecondary, fontSize = 9.sp)
                                                Text("Źródło: ${candidate.source}", color = TextSecondary, fontSize = 9.sp)
                                                Text("Pewność: ${(candidate.confidence * 100).toInt()}%", color = TextSecondary, fontSize = 9.sp)
                                            }

                                            if (candidate.contextExcerpt.isNotBlank()) {
                                                Text(
                                                    "Kontekst: ${candidate.contextExcerpt}",
                                                    color = TextSecondary,
                                                    fontSize = 9.sp,
                                                    maxLines = 2
                                                )
                                            }

                                            if (candidate.rejectionReason != null) {
                                                Text(
                                                    "Powód odrzucenia: ${candidate.rejectionReason}",
                                                    color = Color(0xFFEF4444),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            } else if (isChosen) {
                                                Text(
                                                    "✓ ZAAKCEPTOWANO JAKO GŁÓWNY AWB",
                                                    color = NeonZostaje,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Black
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = { showOcrDebugModal = false },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ZAMKNIJ RAPORT", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Staging Preview Header and Filters
            val zostajeCount = stagingList.count { it.flowStatus == "ZOSTAJE" }
            val oczekiwanieCount = stagingList.count { it.flowStatus == "OCZEKIWANIE" }
            val totalStagingColli = remember(stagingList) { stagingList.sumOf { it.colli ?: 1 } }
            val zostajeColli = remember(stagingList) { stagingList.filter { it.flowStatus == "ZOSTAJE" }.sumOf { it.colli ?: 1 } }
            val oczekiwanieColli = remember(stagingList) { stagingList.filter { it.flowStatus == "OCZEKIWANIE" }.sumOf { it.colli ?: 1 } }

            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp).shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = NeonB25.copy(alpha=0.3f), spotColor = NeonB25.copy(alpha=0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(NeonB25, CircleShape)
                            )
                            Text(
                                text = "BUFOR PRZESYŁEK (${stagingList.size} przesyłek / $totalStagingColli paczek)",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }

                        if (stagingList.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { viewModel.acceptAllStaging() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("⚡ ZATWIERDŹ WSZYSTKO ($totalStagingColli)", fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color.Black)
                                }
                                Button(
                                    onClick = { viewModel.clearStaging() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.2f)),
                                    border = BorderStroke(1.dp, NeonError),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("WYCZYŚĆ", fontSize = 9.sp, fontWeight = FontWeight.Black, color = NeonError)
                                }
                            }
                        }
                    }

                    if (stagingList.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        // Summary breakdown & bulk buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .background(NeonZostaje.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                        .border(1.dp, NeonZostaje.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                    Text("📦 Zostaje: $zostajeCount ($zostajeColli paczek)", fontSize = 9.sp, color = NeonZostaje, fontWeight = FontWeight.Black)
                                }
                                Box(
                                    modifier = Modifier
                                        .background(NeonWc.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                        .border(1.dp, NeonWc.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("⏳ Oczekuje: $oczekiwanieCount ($oczekiwanieColli paczek)", fontSize = 9.sp, color = NeonWc, fontWeight = FontWeight.Black)
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .background(NeonWc.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                        .border(1.dp, NeonWc, RoundedCornerShape(6.dp))
                                        .clickable { viewModel.setAllStagingStatus("OCZEKIWANIE") }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text("⏳ WSZYSTKO OCZEKUJE", fontSize = 8.sp, color = NeonWc, fontWeight = FontWeight.Black)
                                }
                                Box(
                                    modifier = Modifier
                                        .background(NeonZostaje.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                        .border(1.dp, NeonZostaje, RoundedCornerShape(6.dp))
                                        .clickable { viewModel.setAllStagingStatus("ZOSTAJE") }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text("📦 WSZYSTKO ZOSTAJE", fontSize = 8.sp, color = NeonZostaje, fontWeight = FontWeight.Black)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filtruj AWB lub sektor...", color = TextSecondary, fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Filled.Search, null, tint = NeonB25, modifier = Modifier.size(16.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                        Icon(Icons.Filled.Clear, "Wyczyść", tint = TextSecondary, modifier = Modifier.size(14.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = NeonB25,
                                unfocusedBorderColor = BorderDark,
                                focusedContainerColor = DarkBackground,
                                unfocusedContainerColor = DarkBackground
                            ),
                            shape = RoundedCornerShape(8.dp)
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
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("📥", fontSize = 28.sp)
                        Text(
                            if (stagingList.isEmpty()) "Bufor przesyłek jest pusty" else "Brak przesyłek dla podanego filtra",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Wczytaj plik, zrób zdjęcie etykiety lub wklej dane powyżej.",
                            color = TextSecondary.copy(alpha = 0.7f),
                            fontSize = 10.sp
                        )
                    }
                }
            }
        } else {
            items(filteredStaging) { item ->
                val isPending = item.flowStatus == "OCZEKIWANIE"
                val statusBadgeColor = if (isPending) NeonWc else NeonZostaje
                val isDhl = item.awb.length == 10 && item.awb.all { it.isDigit() }
                val isFedex = item.awb.length == 12 && item.awb.all { it.isDigit() }
                val isSector = item.type == "sector"

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = statusBadgeColor.copy(alpha = 0.2f), spotColor = statusBadgeColor.copy(alpha = 0.4f)),
                    colors = CardDefaults.cardColors(containerColor = SurfaceGlass),
                    border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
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
                                Box(
                                    modifier = Modifier
                                        .background(
                                            when {
                                                isSector -> NeonB10.copy(alpha = 0.2f)
                                                isDhl -> NeonWc.copy(alpha = 0.2f)
                                                isFedex -> NeonPaton.copy(alpha = 0.2f)
                                                else -> NeonB25.copy(alpha = 0.2f)
                                            },
                                            RoundedCornerShape(4.dp)
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                isSector -> NeonB10
                                                isDhl -> NeonWc
                                                isFedex -> NeonPaton
                                                else -> NeonB25
                                            },
                                            RoundedCornerShape(4.dp)
                                        )
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = when {
                                            isSector -> "🧭 SEKTOR"
                                            isDhl -> "🟡 DHL (10)"
                                            isFedex -> "🔵 FEDEX (12)"
                                            else -> "📦 INNE"
                                        },
                                        color = when {
                                            isSector -> NeonB10
                                            isDhl -> NeonWc
                                            isFedex -> NeonPaton
                                            else -> NeonB25
                                        },
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }

                                Text(
                                    text = item.awb,
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    letterSpacing = 0.5.sp
                                )

                                IconButton(
                                    onClick = {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(item.awb))
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Text("📋", fontSize = 14.sp)
                                }
                            }

                            // Quick Action Buttons (Accept / Reject) - Glove friendly 46dp
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(
                                    onClick = { viewModel.acceptStagingItem(item.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(46.dp)
                                ) {
                                    Text("✔ ZATWIERDŹ", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                Button(
                                    onClick = { viewModel.rejectStagingItem(item.id) },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.15f)),
                                    border = BorderStroke(1.dp, NeonError),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.height(46.dp)
                                ) {
                                    Text("✕", color = NeonError, fontSize = 14.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Middle row: Logistics parameters & Interactive Status Pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isSector) {
                                    val colliText = item.colli?.let { "$it szt." } ?: "—"
                                    val weightText = item.weight?.let { "$it kg" } ?: "—"
                                    Box(
                                        modifier = Modifier
                                            .background(DarkBackground, RoundedCornerShape(4.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("📦 Colli: $colliText", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .background(DarkBackground, RoundedCornerShape(4.dp))
                                            .border(1.dp, BorderDark, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("⚖️ $weightText", color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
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
                                        .background(sectorColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                        .border(1.dp, sectorColor, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("🧭 SEKTOR: ${item.dest}", color = sectorColor, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                            }

                            if (!isSector) {
                                // Big interactive status pill toggle button
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(statusBadgeColor.copy(alpha = 0.2f))
                                        .border(1.dp, statusBadgeColor, RoundedCornerShape(6.dp))
                                        .clickable { viewModel.toggleStagingItemStatus(item.id) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = if (isPending) "⏳ OCZEKIWANIE" else "📦 ZOSTAJE",
                                            color = statusBadgeColor,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                        Text("↻", color = statusBadgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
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
                Text("📩", fontSize = 16.sp)
                Text("Konfiguracja Poczty IMAP (Automat)", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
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
                    fontSize = 10.sp,
                    color = TextSecondary,
                    lineHeight = 13.sp
                )

                // Presets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            host = "imap.gmail.com"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).height(28.dp),
                        contentPadding = PaddingValues(2.dp)
                    ) {
                        Text("Gmail (993)", fontSize = 8.sp, color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            host = "outlook.office365.com"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).height(28.dp),
                        contentPadding = PaddingValues(2.dp)
                    ) {
                        Text("Outlook (993)", fontSize = 8.sp, color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            host = "poczta.onet.pl"
                            portText = "993"
                        },
                        modifier = Modifier.weight(1f).height(28.dp),
                        contentPadding = PaddingValues(2.dp)
                    ) {
                        Text("Onet / WP", fontSize = 8.sp, color = TextPrimary)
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
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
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
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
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
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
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
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Aplikacja automatycznie przeszukuje Temat, Treść oraz Nazwy Załączników. Użycie frazy 'DTA numery paczek' zawęzi import tylko do właściwych wiadomości.",
                    fontSize = 9.sp,
                    color = NeonZostaje,
                    lineHeight = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )

                // Info card for Gmail App Passwords
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkBackground, RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    Text(
                        "💡 Wskazówka Gmail: Włącz weryfikację 2-etapową na koncie Google, wejdź w 'Hasła do aplikacji' i wygeneruj 16-znakowe hasło dla tej aplikacji.",
                        fontSize = 9.sp,
                        color = Color(0xFFFBBF24),
                        lineHeight = 12.sp
                    )
                }

                if (!testResult.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(6.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Text(testResult!!, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Button(
                    onClick = {
                        val p = portText.toIntOrNull() ?: 993
                        viewModel.saveImapConfig(host, p, user, pass, filter)
                        viewModel.testImapConnection()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, NeonZostaje),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().height(36.dp),
                    enabled = !isTesting
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = NeonZostaje)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sprawdzanie...", fontSize = 10.sp, color = NeonZostaje)
                    } else {
                        Text("🔍 TESTUJ POŁĄCZENIE ZE SKRZYNKĄ", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NeonZostaje)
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
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("ZAPISZ I POBIERZ MAILE", fontWeight = FontWeight.Black, fontSize = 10.sp, color = Color.White)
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

