package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.ProcessingHUDIndicator
import com.example.ui.components.ShiftSectorDonutChart
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.pulseLoading
import com.example.ui.components.shimmerLoading
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun SummaryTab(viewModel: AppViewModel) {
    val inboundPackages by viewModel.inboundPackages.collectAsState()
    val historyPackages by viewModel.historyPackages.collectAsState()
    val testResults by viewModel.testResults.collectAsState()
    val isGeneratingAuditPdf by viewModel.isGeneratingAuditPdf.collectAsState()
    val isSendingReportEmail by viewModel.isSendingReportEmail.collectAsState()
    val isReportProcessing by viewModel.isReportProcessing.collectAsState()

    val activeUser by viewModel.activeUser.collectAsState()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsState()
    val cloudConnectionStatus by viewModel.cloudConnectionStatus.collectAsState()
    val pendingLocalPackageSyncCount by viewModel.pendingLocalPackageSyncCount.collectAsState()
    val packageSyncStatus by viewModel.packageSyncStatus.collectAsState()
    val activeUsersCount by viewModel.activeUsersCount.collectAsState()
    val appUpdateState by viewModel.appUpdateState.collectAsState()
    val updateSourceUrl by viewModel.updateSourceUrl.collectAsState()
    val cloudAuthScope = rememberCoroutineScope()
    val geminiKey by viewModel.geminiApiKey.collectAsState()
    val isTestingGeminiKey by viewModel.isTestingGeminiKey.collectAsState()
    val geminiTestResult by viewModel.geminiTestResult.collectAsState()
    val openAiKey by viewModel.openAiKey.collectAsState()
    val isTestingOpenAiKey by viewModel.isTestingOpenAiKey.collectAsState()
    val openAiTestResult by viewModel.openAiTestResult.collectAsState()
    val voiceMode by viewModel.voiceMode.collectAsState()
    val ttsMode by viewModel.ttsMode.collectAsState()
    val audioEnabled by viewModel.audioEnabled.collectAsState()
    val multiColliStepByStep by viewModel.multiColliStepByStep.collectAsState()
    val allowOpenAiVision by viewModel.allowOpenAiVisionFallback.collectAsState()

    val totalPackages = remember(inboundPackages, historyPackages) { inboundPackages.size + historyPackages.size }
    val totalInboundWeight = remember(inboundPackages) { inboundPackages.sumOf { it.weight ?: 0.0 } }
    val totalHistoryWeight = remember(historyPackages) { historyPackages.sumOf { it.weight ?: 0.0 } }
    val totalInboundColli = remember(inboundPackages) { inboundPackages.sumOf { it.colli ?: 1 } }
    val totalHistoryColli = remember(historyPackages) { historyPackages.sumOf { it.colli ?: 1 } }
    val totalAllColli = remember(totalInboundColli, totalHistoryColli) { totalInboundColli + totalHistoryColli }
    val dispatchRate = remember(totalPackages, historyPackages) {
        if (totalPackages > 0) (historyPackages.size.toFloat() / totalPackages.toFloat()) * 100f else 0f
    }
    val sectorGroups = remember(historyPackages) { historyPackages.groupBy { it.dest } }

    val isAdmin by viewModel.isAdminState.collectAsState()
    val allowedUsers by viewModel.allowedUsers.collectAsState()
    val userEmail by viewModel.userEmail.collectAsState()
    val imapUserVal by viewModel.imapUser.collectAsState()

    val context = LocalContext.current
    var jsonImportText by remember { mutableStateOf("") }
    var showImportModal by remember { mutableStateOf(false) }
    var showDecryptedCodeModal by remember { mutableStateOf(false) }
    var showOptionsPanel by remember { mutableStateOf(false) }
    var showAuditLogModal by remember { mutableStateOf(false) }
    var showAdminPinDialog by remember { mutableStateOf(false) }
    var adminPinInput by remember { mutableStateOf("") }
    var adminPinError by remember { mutableStateOf("") }
    var newAllowedUserName by remember { mutableStateOf("") }
    var showInstallConfirmDialog by remember { mutableStateOf(false) }
    var showUpdateSourceEditor by remember { mutableStateOf(false) }
    var updateSourceDraft by remember(updateSourceUrl) { mutableStateOf(updateSourceUrl) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            // Command Center Hero Banner (Ultra-HD Optical Framing)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        accentColor = NeonB25,
                        highlighted = true
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_wms_hero_banner_1790634552699),
                    contentDescription = "WMS Command Center",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    DarkBackground.copy(alpha = 0.12f),
                                    DarkBackground.copy(alpha = 0.62f),
                                    DarkBackground.copy(alpha = 0.95f)
                                )
                            )
                        )
                )
                HudReticleCornerOverlay(
                    accentColor = NeonB25,
                    cornerLength = 14.dp,
                    strokeWidth = 1.6.dp,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                "KAPITAN KLUSKA WMS",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                "Centrala Danych & Analityka Magazynowa",
                                color = NeonB25,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(NeonZostaje.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                                .border(1.dp, NeonZostaje.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                "ENGINE V10",
                                color = NeonZostaje,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                "Analityka i Diagnostyka Engine",
                color = TextPrimary,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))

            // PANEL OPCJI I USTAWIEŃ
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .border(1.dp, if (showOptionsPanel) NeonB25.copy(alpha = 0.7f) else BorderDark, RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showOptionsPanel = !showOptionsPanel },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Settings, "Opcje", tint = NeonB25, modifier = Modifier.size(20.dp))
                            Text(
                                "PANEL OPCJI I USTAWIEŃ",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 0.4.sp
                            )
                        }

                        Button(
                            onClick = { showOptionsPanel = !showOptionsPanel },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (showOptionsPanel) NeonB25 else SurfaceInput
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(
                                if (showOptionsPanel) "UKRYJ OPCJE" else "POKAŻ OPCJE",
                                color = if (showOptionsPanel) Color(0xFF04101A) else NeonB25,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    AnimatedVisibility(visible = showOptionsPanel) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(color = BorderDark, thickness = 1.dp)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isAdmin) NeonZostaje.copy(alpha = 0.14f) else NeonError.copy(alpha = 0.14f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isAdmin) NeonZostaje.copy(alpha = 0.6f) else NeonError.copy(alpha = 0.6f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (isAdmin) Icons.Filled.Security else Icons.Filled.Lock,
                                        contentDescription = "Status",
                                        tint = if (isAdmin) NeonZostaje else NeonError,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            if (isAdmin) "UPRAWNIENIA ADMINA (PIOTR)" else "TRYB OPERATORA (ZABLOKOWANE)",
                                            color = if (isAdmin) NeonZostaje else NeonError,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (isAdmin) "Pełny dostęp do kluczy API, bazy i kodu" else "Edycja kluczy API wymaga PIN-u Admina",
                                            color = TextSecondary,
                                            fontSize = 9.5.sp
                                        )
                                    }
                                }

                                if (!isAdmin) {
                                    Button(
                                        onClick = { showAdminPinDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonError),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(48.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("PIN ADMINA", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }

                            val imapPassVal by viewModel.imapPassword.collectAsState()
                            val imapHostVal by viewModel.imapHost.collectAsState()
                            val imapPortVal by viewModel.imapPort.collectAsState()
                            val imapFilterVal by viewModel.imapSubjectFilter.collectAsState()
                            val isTestingImap by viewModel.isTestingImap.collectAsState()
                            val imapTestResult by viewModel.imapTestResult.collectAsState()

                            var emailInputState by remember { mutableStateOf(userEmail ?: imapUserVal) }
                            var imapPassState by remember { mutableStateOf(imapPassVal) }
                            var imapHostState by remember { mutableStateOf(imapHostVal) }
                            var imapPortState by remember { mutableStateOf(imapPortVal.toString()) }
                            var imapFilterState by remember { mutableStateOf(imapFilterVal) }
                            var showImapPassword by remember { mutableStateOf(false) }

                            LaunchedEffect(userEmail, imapUserVal) {
                                if (emailInputState.isBlank()) {
                                    emailInputState = userEmail ?: imapUserVal
                                }
                            }
                            LaunchedEffect(imapPassVal) {
                                if (imapPassState.isBlank()) {
                                    imapPassState = imapPassVal
                                }
                            }

                            Text("PROFIL OPERATORA I CHMURA", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SurfaceInput, RoundedCornerShape(12.dp))
                                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = activeUser,
                                        onValueChange = { viewModel.setActiveUser(it) },
                                        label = { Text("ID Operatora / Magazyniera", color = NeonB25, fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).height(58.dp),
                                        textStyle = LocalTextStyle.current.copy(color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = NeonB25,
                                            unfocusedBorderColor = BorderDark,
                                            focusedContainerColor = SurfaceDark,
                                            unfocusedContainerColor = SurfaceDark
                                        )
                                    )

                                    val statusAccent = when (cloudConnectionStatus) {
                                        "LIVE" -> NeonZostaje
                                        "RECONNECTING", "AUTH_REQUIRED" -> NeonWc
                                        else -> NeonError
                                    }
                                    val statusLabel = when (cloudConnectionStatus) {
                                        "LIVE" -> "ONLINE • LIVE"
                                        "NO_NETWORK" -> "OFFLINE (BRAK SIECI)"
                                        "RECONNECTING" -> "ŁĄCZENIE..."
                                        "AUTH_REQUIRED" -> "AKTYWUJ CHMURĘ"
                                        else -> "OFFLINE (LOKALNIE)"
                                    }
                                    val displayOnline = if (cloudConnectionStatus == "LIVE" && isNetworkOnline) activeUsersCount else 0
                                    Button(
                                        onClick = {
                                            if (cloudConnectionStatus == "AUTH_REQUIRED" && isNetworkOnline) {
                                                cloudAuthScope.launch {
                                                    performGoogleSignIn(
                                                        context = context,
                                                        onSuccess = { _, email ->
                                                            if (!email.isNullOrBlank()) {
                                                                viewModel.setUserEmail(email)
                                                            }
                                                        },
                                                        onError = { msg ->
                                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                        }
                                                    )
                                                }
                                            } else if (cloudConnectionStatus == "RECONNECTING" && isNetworkOnline) {
                                                viewModel.retryCloudSync()
                                                Toast.makeText(context, "Ponowiono synchronizację z Firebase", Toast.LENGTH_SHORT).show()
                                            } else {
                                                viewModel.toggleCloudOnlineMode()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = statusAccent.copy(alpha = 0.16f)
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .border(1.dp, statusAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                statusLabel,
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = statusAccent
                                            )
                                            Text("Online: $displayOnline", fontSize = 8.5.sp, color = TextSecondary)
                                        }
                                    }
                                }

                                if (pendingLocalPackageSyncCount > 0 || packageSyncStatus != "Gotowe") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SurfaceInput)
                                            .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = "PACZKI • OCZEKUJĄCE LOKALNIE: $pendingLocalPackageSyncCount",
                                            color = if (pendingLocalPackageSyncCount > 0) NeonWc else NeonZostaje,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = packageSyncStatus,
                                            color = TextSecondary,
                                            fontSize = 9.sp
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Instancja bazy: ${viewModel.getActiveFirestoreDatabaseName()}",
                                                color = TextSecondary,
                                                fontSize = 9.sp
                                            )
                                            TextButton(
                                                onClick = {
                                                    viewModel.retryCloudSync()
                                                    Toast.makeText(context, "Ponowiono synchronizację z Firebase", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.height(32.dp)
                                            ) {
                                                Text("PONÓW SYNCHRONIZACJĘ", color = NeonB25, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = emailInputState,
                                        onValueChange = { emailInputState = it },
                                        label = { Text("Adres E-mail / Raporty", color = TextSecondary, fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = BorderSpecular,
                                            unfocusedBorderColor = BorderDark,
                                            focusedContainerColor = SurfaceDark,
                                            unfocusedContainerColor = SurfaceDark
                                        )
                                    )

                                    Button(
                                        onClick = {
                                            val mail = emailInputState.trim().ifBlank { null }
                                            viewModel.setUserEmail(mail)
                                            if (mail != null) {
                                                viewModel.saveImapConfig(
                                                    host = imapHostState.trim().ifBlank { "imap.gmail.com" },
                                                    port = imapPortState.toIntOrNull() ?: 993,
                                                    user = mail,
                                                    pass = imapPassState.trim(),
                                                    filter = imapFilterState.trim()
                                                )
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("ZAPISZ", color = Color(0xFF0A0C10), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Button(
                                    onClick = { viewModel.logout() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.14f)),
                                    border = BorderStroke(1.dp, NeonError.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Sync, contentDescription = null, tint = NeonError, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("WYLOGUJ / PRZEŁĄCZ OPERATORA", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                }
                            }

                            Text("KONFIGURACJA POCZTY E-MAIL (IMAP / GMAIL / RAPORTY)", color = NeonWc, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SurfaceInput, RoundedCornerShape(12.dp))
                                    .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = imapPassState,
                                    onValueChange = { imapPassState = it },
                                    label = { Text("Hasło aplikacji Gmail / Hasło Poczty", color = TextSecondary, fontSize = 11.sp) },
                                    singleLine = true,
                                    visualTransformation = if (showImapPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showImapPassword = !showImapPassword }) {
                                            Icon(
                                                imageVector = if (showImapPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                contentDescription = "Pokaż hasło",
                                                tint = TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                        focusedBorderColor = NeonWc,
                                        unfocusedBorderColor = BorderDark,
                                        focusedContainerColor = SurfaceDark,
                                        unfocusedContainerColor = SurfaceDark
                                    )
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = imapHostState,
                                        onValueChange = { imapHostState = it },
                                        label = { Text("Serwer IMAP", color = TextSecondary, fontSize = 10.5.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(2f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = BorderSpecular,
                                            unfocusedBorderColor = BorderDark,
                                            focusedContainerColor = SurfaceDark,
                                            unfocusedContainerColor = SurfaceDark
                                        )
                                    )

                                    OutlinedTextField(
                                        value = imapPortState,
                                        onValueChange = { imapPortState = it },
                                        label = { Text("Port", color = TextSecondary, fontSize = 10.5.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = BorderSpecular,
                                            unfocusedBorderColor = BorderDark,
                                            focusedContainerColor = SurfaceDark,
                                            unfocusedContainerColor = SurfaceDark
                                        )
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            viewModel.saveImapConfig(
                                                host = imapHostState.trim().ifBlank { "imap.gmail.com" },
                                                port = imapPortState.toIntOrNull() ?: 993,
                                                user = emailInputState.trim(),
                                                pass = imapPassState.trim(),
                                                filter = imapFilterState.trim()
                                            )
                                            viewModel.testImapConnection()
                                        },
                                        enabled = !isTestingImap,
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonWc),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        if (isTestingImap) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF070B12), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("ŁĄCZENIE...", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF070B12))
                                        } else {
                                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = Color(0xFF070B12), modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("TESTUJ POCZTĘ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF070B12))
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            viewModel.saveImapConfig(
                                                host = imapHostState.trim().ifBlank { "imap.gmail.com" },
                                                port = imapPortState.toIntOrNull() ?: 993,
                                                user = emailInputState.trim(),
                                                pass = imapPassState.trim(),
                                                filter = imapFilterState.trim()
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Save, contentDescription = null, tint = Color(0xFF041710), modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("ZAPISZ POCZTĘ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF041710))
                                    }
                                }

                                if (imapTestResult != null) {
                                    Text(
                                        text = imapTestResult!!,
                                        color = if (imapTestResult!!.contains("🟢")) NeonZostaje else NeonError,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("KONFIGURACJA AI & SENSORÓW OCR/TTS", color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                if (!isAdmin) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Filled.Lock, contentDescription = null, tint = NeonError, modifier = Modifier.size(11.dp))
                                        Text("ZABLOKOWANE", color = NeonError, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = if (isAdmin) geminiKey else "••••••••••••••••••••",
                                onValueChange = { if (isAdmin) viewModel.setGeminiApiKey(it) else showAdminPinDialog = true },
                                label = { Text("Klucz Gemini 3.8 AI (AQ. / AIza / Firebase AI Logic)", color = TextSecondary, fontSize = 11.sp) },
                                singleLine = true,
                                enabled = isAdmin,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary,
                                    disabledTextColor = TextSecondary,
                                    focusedBorderColor = NeonB25,
                                    unfocusedBorderColor = BorderDark,
                                    disabledBorderColor = BorderDark
                                )
                            )

                            if (isAdmin) {
                                Button(
                                    onClick = { viewModel.testGeminiKey() },
                                    enabled = !isTestingGeminiKey,
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    if (isTestingGeminiKey) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF04101A), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("TESTOWANIE POŁĄCZENIA...", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF04101A))
                                    } else {
                                        Icon(Icons.Filled.Bolt, contentDescription = null, tint = Color(0xFF04101A), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("TESTUJ KLUCZ GEMINI API", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF04101A))
                                    }
                                }

                                if (geminiTestResult != null) {
                                    Text(
                                        text = geminiTestResult!!,
                                        color = if (geminiTestResult!!.contains("🟢")) NeonZostaje else NeonError,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = if (isAdmin) openAiKey else "••••••••••••••••••••",
                                    onValueChange = { if (isAdmin) viewModel.setOpenAiKey(it) else showAdminPinDialog = true },
                                    label = { Text("Klucz OpenAI API (GPT-4o Vision + Synteza głosu TTS)", color = TextSecondary, fontSize = 11.sp) },
                                    singleLine = true,
                                    enabled = isAdmin,
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                        disabledTextColor = TextSecondary,
                                        focusedBorderColor = BorderSpecular,
                                        unfocusedBorderColor = BorderDark,
                                        disabledBorderColor = BorderDark
                                    )
                                )
                            }

                            if (isAdmin) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.testOpenAiKey() },
                                        enabled = !isTestingOpenAiKey,
                                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                                        border = BorderStroke(1.dp, BorderSpecular),
                                        modifier = Modifier.weight(1.3f).height(48.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        if (isTestingOpenAiKey) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = TextPrimary, strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("TESTOWANIE...", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        } else {
                                            Icon(Icons.Filled.Bolt, contentDescription = null, tint = NeonB10, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("TESTUJ OPENAI API", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                        }
                                    }

                                    Button(
                                        onClick = { viewModel.speak("Połączenie z silnikiem mowy OpenAI działa prawidłowo") },
                                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                                        border = BorderStroke(1.dp, BorderDark),
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("TEST GŁOSU", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (openAiTestResult != null) {
                                    Text(
                                        text = openAiTestResult!!,
                                        color = if (openAiTestResult!!.contains("🟢")) NeonZostaje else NeonError,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                                    )
                                }
                            }

                            if (isAdmin) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (allowOpenAiVision) NeonWc.copy(alpha = 0.65f) else BorderDark,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { viewModel.setAllowOpenAiVisionFallback(!allowOpenAiVision) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = "ZAPASOWY OCR OPENAI VISION",
                                            color = if (allowOpenAiVision) NeonWc else TextPrimary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (allowOpenAiVision)
                                                "WŁĄCZONY: przy braku wyniku Gemini zdjęcia etykiet mogą być wysłane do OpenAI."
                                            else
                                                "WYŁĄCZONY (domyślnie): OpenAI obsługuje wyłącznie głos TTS, bez wysyłki zdjęć.",
                                            color = TextSecondary,
                                            fontSize = 9.5.sp,
                                            lineHeight = 13.sp
                                        )
                                    }
                                    Switch(
                                        checked = allowOpenAiVision,
                                        onCheckedChange = { viewModel.setAllowOpenAiVisionFallback(it) }
                                    )
                                }
                            }

                            // Dual-Engine Collaboration Banner
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceInput)
                                    .border(BorderStroke(1.dp, BorderDark), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (allowOpenAiVision)
                                        "DUAL-AI: Gemini (OCR & Vision) 🤝 OpenAI (Głos TTS & Zapasowy Vision)"
                                    else
                                        "AI: Gemini / ML Kit (OCR etykiet) + OpenAI (tylko głos TTS)",
                                    color = NeonB25,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (isAdmin) {
                                Button(
                                    onClick = {
                                        viewModel.saveSettings()
                                        Toast.makeText(context, "💾 Zapisano klucze Gemini i OpenAI w pamięci i skarbcu!", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null, tint = Color(0xFF0A0C10), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ZAPISZ KLUCZE API I USTAWIENIA W APCE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0A0C10))
                                }
                            }

                            Text("DŹWIĘKI, SYGNAŁY BEEP I POWIADOMIENIA GŁOSOWE", color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.toggleAudio() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (audioEnabled) NeonZostaje.copy(alpha = 0.16f) else SurfaceInput
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .border(1.dp, if (audioEnabled) NeonZostaje else BorderDark, RoundedCornerShape(10.dp)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                        contentDescription = null,
                                        tint = if (audioEnabled) NeonZostaje else TextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        if (audioEnabled) "WŁ" else "WYŁ",
                                        fontSize = 11.sp,
                                        color = if (audioEnabled) NeonZostaje else TextSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Button(
                                    onClick = { viewModel.toggleVoiceMode() },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .height(46.dp)
                                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Głos: ${if (voiceMode == "long") "PEŁNY" else "KRÓTKI"}", fontSize = 10.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        val nextMode = when (ttsMode) {
                                            "AUTO" -> "ONLINE"
                                            "ONLINE" -> "OFFLINE"
                                            else -> "AUTO"
                                        }
                                        viewModel.setTtsMode(nextMode)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("TTS: $ttsMode", fontSize = 10.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.testBeepSuccess() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje.copy(alpha = 0.14f)),
                                    border = BorderStroke(1.dp, NeonZostaje.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("OK", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NeonZostaje)
                                }

                                Button(
                                    onClick = { viewModel.testBeepDuplicate() },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusWarning.copy(alpha = 0.14f)),
                                    border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = StatusWarning, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("DUPLIKAT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = StatusWarning)
                                }

                                Button(
                                    onClick = { viewModel.testBeepError() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.14f)),
                                    border = BorderStroke(1.dp, NeonError.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = NeonError, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("BŁĄD", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NeonError)
                                }

                                Button(
                                    onClick = {
                                        viewModel.speak("Lektor KapiKluska działa prawidłowo. Skaner i brama gotowe do pracy.")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonB25.copy(alpha = 0.16f)),
                                    border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1.1f).heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = NeonB25, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("LEKTOR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = NeonB25)
                                }
                            }

                            Button(
                                onClick = { viewModel.toggleMultiColliMode() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (multiColliStepByStep) NeonB25.copy(alpha = 0.18f) else SurfaceInput
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .border(1.dp, if (multiColliStepByStep) NeonB25 else BorderDark, RoundedCornerShape(10.dp)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (multiColliStepByStep) Icons.Filled.Inventory2 else Icons.Filled.Bolt,
                                        contentDescription = null,
                                        tint = if (multiColliStepByStep) NeonB25 else TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (multiColliStepByStep)
                                            "WIELOPACZKI: KROK PO KROKU (1/N + CAŁOŚĆ OK)"
                                        else
                                            "WIELOPACZKI: 1 SKAN = OD RAZU CAŁOŚĆ",
                                        fontSize = 10.5.sp,
                                        color = if (multiColliStepByStep) NeonB25 else TextSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text("AKTUALIZACJA APLIKACJI (BEZ UTRATY DANYCH)", color = NeonZostaje, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SurfaceInput, RoundedCornerShape(12.dp))
                                    .border(1.dp, NeonZostaje.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Zainstalowana: v${com.example.BuildConfig.VERSION_NAME} (build ${com.example.BuildConfig.VERSION_CODE})",
                                            color = TextPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Nadpisuje aplikację z zachowaniem baz Room, kluczy i sesji Google.",
                                            color = TextSecondary,
                                            fontSize = 9.5.sp
                                        )
                                    }
                                    if (isAdmin) {
                                        TextButton(
                                            onClick = { showUpdateSourceEditor = !showUpdateSourceEditor },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text(
                                                if (showUpdateSourceEditor) "Ukryj URL" else "Źródło",
                                                color = NeonB25,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (isAdmin && showUpdateSourceEditor) {
                                    OutlinedTextField(
                                        value = updateSourceDraft,
                                        onValueChange = { updateSourceDraft = it },
                                        label = { Text("URL wydań GitHub / JSON / APK", fontSize = 10.5.sp, color = TextSecondary) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = NeonB25,
                                            unfocusedBorderColor = BorderDark,
                                            focusedContainerColor = SurfaceDark,
                                            unfocusedContainerColor = SurfaceDark
                                        )
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(
                                            onClick = {
                                                updateSourceDraft = com.example.service.AppUpdateService.DEFAULT_GITHUB_RELEASES_URL
                                                viewModel.setUpdateSourceUrl(updateSourceDraft)
                                                Toast.makeText(context, "Przywrócono domyślne wydania GitHub", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Text("Domyślne", fontSize = 10.sp, color = TextSecondary)
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Button(
                                            onClick = {
                                                viewModel.setUpdateSourceUrl(updateSourceDraft)
                                                Toast.makeText(context, "Zapisano źródło aktualizacji", Toast.LENGTH_SHORT).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("ZAPISZ URL", color = Color(0xFF04101A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                val isCheckingOrDownloading =
                                    appUpdateState is com.example.service.AppUpdateUiState.Checking ||
                                        appUpdateState is com.example.service.AppUpdateUiState.Downloading

                                Button(
                                    onClick = { viewModel.checkForAppUpdates() },
                                    enabled = !isCheckingOrDownloading,
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("check_updates_button")
                                ) {
                                    if (appUpdateState is com.example.service.AppUpdateUiState.Checking) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF04101A), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("SPRAWDZANIE AKTUALIZACJI...", color = Color(0xFF04101A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = Color(0xFF04101A), modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("SPRAWDŹ AKTUALIZACJE", color = Color(0xFF04101A), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                    }
                                }

                                when (val st = appUpdateState) {
                                    is com.example.service.AppUpdateUiState.UpToDate -> {
                                        Text(
                                            text = st.infoMessage,
                                            color = NeonZostaje,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    is com.example.service.AppUpdateUiState.UpdateAvailable -> {
                                        val rel = st.release
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(DarkBackground, RoundedCornerShape(10.dp))
                                                .border(1.dp, NeonZostaje.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "NOWA WERSJA: v${rel.versionName}${rel.versionCode?.let { " (build $it)" } ?: ""}",
                                                color = NeonZostaje,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (rel.apkSizeBytes != null && rel.apkSizeBytes > 0) {
                                                val mb = String.format(Locale.US, "%.1f MB", rel.apkSizeBytes / (1024.0 * 1024.0))
                                                Text("Rozmiar paczki APK: $mb", color = NeonB25, fontSize = 10.sp)
                                            }
                                            Text(
                                                text = rel.changelog.take(350),
                                                color = TextSecondary,
                                                fontSize = 10.sp,
                                                lineHeight = 14.sp
                                            )
                                            if (!rel.apkDownloadUrl.isNullOrBlank()) {
                                                Button(
                                                    onClick = { viewModel.downloadAvailableUpdate() },
                                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("download_update_button")
                                                ) {
                                                    Icon(Icons.Filled.Download, contentDescription = null, tint = Color(0xFF041710), modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("POBIERZ AKTUALIZACJĘ", color = Color(0xFF041710), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                                                }
                                            } else {
                                                Text(
                                                    text = "To wydanie nie ma załączonego pliku .apk — otwórz stronę wydań w przeglądarce.",
                                                    color = NeonWc,
                                                    fontSize = 10.sp
                                                )
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.openReleasePageInBrowser(context, rel.releasePageUrl) },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.fillMaxWidth().height(48.dp)
                                            ) {
                                                Text("OTWÓRZ WYDANIE W PRZEGLĄDARCE", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    is com.example.service.AppUpdateUiState.Downloading -> {
                                        val downloadedMb = String.format(Locale.US, "%.1f", st.downloadedBytes / (1024.0 * 1024.0))
                                        val totalLabel = if (st.totalBytes > 0L) {
                                            " / ${String.format(Locale.US, "%.1f MB", st.totalBytes / (1024.0 * 1024.0))}"
                                        } else " MB"
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = "Pobieranie v${st.release.versionName}: ${st.progressPercent}% ($downloadedMb$totalLabel)",
                                                color = NeonB25,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            LinearProgressIndicator(
                                                progress = { (st.progressPercent.coerceIn(0, 100)) / 100f },
                                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                                color = NeonZostaje,
                                                trackColor = BorderDark
                                            )
                                        }
                                    }
                                    is com.example.service.AppUpdateUiState.ReadyToInstall -> {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(NeonZostaje.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                                                .border(1.dp, NeonZostaje.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                                                Text(
                                                    text = "Pobrano APK v${st.release.versionName} • SHA: ${st.sha256Short}",
                                                    color = NeonZostaje,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            Button(
                                                onClick = { showInstallConfirmDialog = true },
                                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("install_update_button")
                                            ) {
                                                Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = Color(0xFF041710), modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("ZAINSTALUJ PO ZATWIERDZENIU", color = Color(0xFF041710), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                    is com.example.service.AppUpdateUiState.Error -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(st.message, color = NeonError, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                            OutlinedButton(
                                                onClick = { viewModel.openReleasePageInBrowser(context, com.example.service.AppUpdateService.DEFAULT_RELEASES_PAGE_URL) },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.fillMaxWidth().height(48.dp)
                                            ) {
                                                Text("SPRAWDŹ WYDANIA W PRZEGLĄDARCE", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    is com.example.service.AppUpdateUiState.Idle,
                                    is com.example.service.AppUpdateUiState.Checking -> Unit
                                }
                            }

                            if (showInstallConfirmDialog) {
                                val readyState = appUpdateState as? com.example.service.AppUpdateUiState.ReadyToInstall
                                if (readyState != null) {
                                    AlertDialog(
                                        onDismissRequest = { showInstallConfirmDialog = false },
                                        title = {
                                            Text(
                                                "ZATWIERDŹ AKTUALIZACJĘ APLIKACJI",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(
                                                    "Czy chcesz zaktualizować KapiKluska z v${com.example.BuildConfig.VERSION_NAME} do v${readyState.release.versionName}?",
                                                    color = TextPrimary,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    "Instalacja zaktualizuje aplikację bez usuwania danych: baza lokalna Room, klucze AI w SecureVault i sesja Google zostaną zachowane.",
                                                    color = TextSecondary,
                                                    fontSize = 11.sp
                                                )
                                                Text(
                                                    "Suma kontrolna SHA-256: ${readyState.sha256Short}",
                                                    color = NeonB25,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        },
                                        confirmButton = {
                                            Button(
                                                onClick = {
                                                    showInstallConfirmDialog = false
                                                    val err = viewModel.launchConfirmedApkInstall(context)
                                                    if (err != null) {
                                                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje)
                                            ) {
                                                Text("ZATWIERDŹ I ZAINSTALUJ", color = Color(0xFF041710), fontWeight = FontWeight.ExtraBold)
                                            }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showInstallConfirmDialog = false }) {
                                                Text("ANULUJ", color = TextSecondary)
                                            }
                                        },
                                        containerColor = SurfaceDark,
                                        shape = RoundedCornerShape(18.dp)
                                    )
                                } else {
                                    showInstallConfirmDialog = false
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text("KONSERWACJA DANYCH I PAMIĘCI PODRĘCZNEJ", color = NeonError, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)

                            OutlinedButton(
                                onClick = { viewModel.refreshAppAndTempCache() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("refresh_temp_cache_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Filled.Sync, contentDescription = "Odśwież cache", tint = NeonB25, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ODŚWIEŻ CACHE TYMCZASOWY (BEZPIECZNE)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = NeonB25)
                            }

                            Button(
                                onClick = { viewModel.wipeAllSessionAndCache() },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.14f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .border(1.dp, NeonError.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Filled.Delete, null, tint = NeonError, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("WYCZYŚĆ BAZĘ I BUFOR PRZESYŁEK", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = NeonError)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "W BUFORZE",
                    value = "${inboundPackages.size} ($totalInboundColli)",
                    subtext = "${String.format(Locale.US, "%.1f", totalInboundWeight)} kg",
                    color = NeonB25,
                    modifier = Modifier.weight(1f)
                )

                KpiCard(
                    title = "WYDANE DZIŚ",
                    value = "${historyPackages.size} ($totalHistoryColli)",
                    subtext = "${String.format(Locale.US, "%.1f", totalHistoryWeight)} kg",
                    color = NeonZostaje,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "SUMA PRZESYŁEK",
                    value = "$totalPackages ($totalAllColli)",
                    subtext = "AWB (Paczki)",
                    color = NeonB10,
                    modifier = Modifier.weight(1f)
                )

                KpiCard(
                    title = "WSKAŹNIK WYDAŃ",
                    value = "${String.format(Locale.US, "%.0f", dispatchRate)}%",
                    subtext = "Kompletacja shiftu",
                    color = NeonPaton,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Diagnostics Panel
            val isDiagRunning = remember(testResults) { testResults.any { it.status == "RUNNING" } }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = NeonB25,
                        highlighted = isDiagRunning
                    )
                    .then(
                        if (isDiagRunning) {
                            Modifier.pulseGlowBorder(
                                isPulsing = true,
                                glowColor = NeonB25,
                                minWidth = 1.dp,
                                maxWidth = 2.4.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .shimmerLoading(isLoading = isDiagRunning)
                    .padding(16.dp)
            ) {
                Column {
                    AnimatedVisibility(visible = isDiagRunning) {
                        Column {
                            ProcessingHUDIndicator(
                                text = "DIAGNOSTYKA MODUŁÓW W TOKU...",
                                detail = "Weryfikacja Room, Firestore, TTS, OCR i parsera",
                                accentColor = NeonB25
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "DIAGNOSTYKA KAPIKLUSKA ENGINE",
                            color = NeonB25,
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 0.5.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showAuditLogModal = true },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .border(1.dp, NeonZostaje.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Icon(Icons.Filled.History, null, tint = NeonZostaje, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("REJESTR AUDYTU", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = NeonZostaje)
                            }

                            Button(
                                onClick = { viewModel.runSystemTests() },
                                enabled = !isDiagRunning,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonB10,
                                    disabledContainerColor = NeonB10.copy(alpha = 0.6f)
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(42.dp)
                            ) {
                                Icon(Icons.Filled.PlayArrow, null, tint = Color(0xFF04101A), modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    if (isDiagRunning) "TESTOWANIE..." else "TESTY",
                                    color = Color(0xFF04101A),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (testResults.isEmpty()) {
                        Text(
                            "Kliknij TESTY, aby uruchomić pełną diagnostykę modułów.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            testResults.forEach { test ->
                                val isRunning = test.status == "RUNNING"
                                val badgeColor = when (test.status) {
                                    "PASS" -> NeonZostaje
                                    "RUNNING" -> NeonB25
                                    else -> NeonError
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SurfaceInput)
                                        .border(
                                            1.dp,
                                            if (isRunning) NeonB25.copy(alpha = 0.55f) else BorderDark,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .shimmerLoading(isLoading = isRunning)
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(test.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(test.detail, color = TextSecondary, fontSize = 10.sp)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(badgeColor.copy(alpha = 0.16f))
                                            .pulseLoading(isPulsing = isRunning, minScale = 0.94f, maxScale = 1.06f, durationMillis = 650)
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            test.status,
                                            color = badgeColor,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Sector Progress Breakdown Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Text(
                        "PODZIAŁ WYDAŃ NA SEKTORY",
                        color = TextPrimary,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 0.5.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    ShiftSectorDonutChart(
                        sectorCounts = sectorGroups.mapValues { it.value.size },
                        totalIssued = historyPackages.size
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    listOf("PATON", "B25", "B10", "WC").forEach { s ->
                        val count = sectorGroups[s]?.size ?: 0
                        val targetPercent = if (historyPackages.isNotEmpty()) (count.toFloat() / historyPackages.size.toFloat()) else 0f
                        val percent by animateFloatAsState(
                            targetValue = targetPercent,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "sectorProgress_$s"
                        )
                        val sColor = when (s) {
                            "PATON" -> NeonPaton
                            "B25" -> NeonB25
                            "B10" -> NeonB10
                            "WC" -> NeonWc
                            else -> NeonZostaje
                        }

                        Column(modifier = Modifier.padding(vertical = 5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(s, color = sColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(
                                    "$count paczek",
                                    color = TextPrimary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { percent },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape),
                                color = sColor,
                                trackColor = SurfaceInput,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // User Management Panel (Admin Piotr)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark)
                    .border(1.dp, if (isAdmin) NeonB25.copy(alpha = 0.6f) else BorderDark, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = "User Mgmt",
                            tint = if (isAdmin) NeonB25 else TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                "KONTROLA DOSTĘPU OPERATORÓW",
                                color = if (isAdmin) NeonB25 else TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isAdmin) "Lista pracowników z prawem do logowania" else "Tylko Admin Piotr decyduje kto się loguje",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }

                    if (!isAdmin) {
                        Button(
                            onClick = { showAdminPinDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonError),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("PIN ADMINA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                Text(
                    "UPRAWNIENI OPERATORZY SYSTEMU:",
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allowedUsers.forEach { user ->
                        Box(
                            modifier = Modifier
                                .background(SurfaceInput, RoundedCornerShape(8.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                .padding(start = 10.dp, end = if (isAdmin && user != "Użytkownik" && user != "Użytkownik2") 2.dp else 10.dp, top = 2.dp, bottom = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = NeonB25, modifier = Modifier.size(14.dp))
                                Text(user, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                if (isAdmin && user != "Użytkownik" && user != "Użytkownik2") {
                                    IconButton(
                                        onClick = { viewModel.removeAllowedUser(user) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Usuń użytkownika $user",
                                            tint = NeonError,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isAdmin) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newAllowedUserName,
                            onValueChange = { newAllowedUserName = it },
                            placeholder = { Text("Dodaj nazwisko/ID (np. Marek)", color = TextMuted, fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonB25,
                                unfocusedBorderColor = BorderDark,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                        Button(
                            onClick = {
                                if (newAllowedUserName.isNotBlank()) {
                                    viewModel.addAllowedUser(newAllowedUserName)
                                    newAllowedUserName = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Text("+ DODAJ", color = Color(0xFF04101A), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Administrator Piotr - Code Decryption Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        accentColor = if (isAdmin) NeonZostaje else NeonB10,
                        highlighted = isAdmin
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Code,
                            contentDescription = "Code Decrypt",
                            tint = if (isAdmin) NeonZostaje else NeonB10,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                "ODSZYFROWANIE KODU APKI I BAZY",
                                color = if (isAdmin) NeonZostaje else TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isAdmin) "Piotr: Pełny dostęp do zdekodowanego manifestu i bazy" else "Wymagane uprawnienia Admina Piotr",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }

                    if (!isAdmin) {
                        Button(
                            onClick = { showAdminPinDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonError),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("PIN ADMINA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (isAdmin) {
                                viewModel.copyFullAppCodeAndDataToClipboard(context)
                            } else {
                                showAdminPinDialog = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                        modifier = Modifier.weight(1.3f).height(44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, null, tint = Color(0xFF041710), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("KOPIUJ KOD I BAZĘ", fontSize = 10.5.sp, color = Color(0xFF041710), fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            if (isAdmin) {
                                showDecryptedCodeModal = true
                            } else {
                                showAdminPinDialog = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Visibility, null, tint = Color(0xFF04101A), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("PODGLĄD", fontSize = 10.5.sp, color = Color(0xFF04101A), fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Centrum Raportów (Unified Dark Slate Card with Shimmer/Pulse Processing)
            val isReportBusy = isReportProcessing || isSendingReportEmail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(SurfaceVariantDark.copy(alpha = 0.45f), SurfaceDark)
                        )
                    )
                    .then(
                        if (isReportBusy) {
                            Modifier.pulseGlowBorder(
                                isPulsing = true,
                                glowColor = NeonZostaje,
                                minWidth = 1.dp,
                                maxWidth = 2.4.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier.border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                        }
                    )
                    .shimmerLoading(isLoading = isReportBusy)
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AnimatedVisibility(visible = isReportBusy) {
                        ProcessingHUDIndicator(
                            text = if (isGeneratingAuditPdf) "GENEROWANIE DOKUMENTU PDF..." else "PRZYGOTOWANIE RAPORTU / E-MAIL...",
                            detail = "Kompilacja stanów magazynowych i załączników CSV",
                            accentColor = NeonZostaje
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "CENTRUM RAPORTÓW, EKSPORTU I WYSYŁKI E-MAIL",
                            color = NeonZostaje,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val recipient = (userEmail ?: imapUserVal).trim().ifBlank { null }
                                viewModel.sendWarehouseReportViaEmail(context, recipient)
                            },
                            enabled = !isReportBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonZostaje,
                                disabledContainerColor = NeonZostaje.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Email, null, tint = Color(0xFF041710), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (isSendingReportEmail) "PRZYGOTOWANIE..." else "WYŚLIJ RAPORT E-MAIL",
                                fontSize = 10.sp,
                                color = Color(0xFF041710),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = {
                                val recipient = (userEmail ?: imapUserVal).trim().ifBlank { null }
                                viewModel.sendCsvExportViaEmail(context, recipient)
                            },
                            enabled = !isReportBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonB10,
                                disabledContainerColor = NeonB10.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier.weight(1f).height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Download, null, tint = Color(0xFF04101A), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (isSendingReportEmail) "GENEROWANIE..." else "WYŚLIJ CSV E-MAIL",
                                fontSize = 10.sp,
                                color = Color(0xFF04101A),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.copyReportToClipboard(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                            modifier = Modifier.weight(1f).height(42.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, null, tint = NeonB25, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("KOPIUJ TEKST", fontSize = 9.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                val json = viewModel.exportBackupJSON()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Kopia JSON KapiKluska", json)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Kopia JSON bazy skopiowana do schowka!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                            modifier = Modifier.weight(1.1f).height(42.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Download, null, tint = NeonPaton, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("KOPIA JSON", fontSize = 9.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { showImportModal = true },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                            modifier = Modifier.weight(1f).height(42.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Upload, null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("PRZYWRÓĆ", fontSize = 9.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Card: MASTER AUDYT TECHNICZNY & WYCENA RYNKOWA (PDF - 15 STRON)
            val isMasterAuditBusy = isGeneratingAuditPdf || isSendingReportEmail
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
                        if (isMasterAuditBusy) {
                            Modifier.pulseGlowBorder(
                                isPulsing = true,
                                glowColor = NeonB25,
                                minWidth = 1.dp,
                                maxWidth = 2.4.dp,
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier.border(1.dp, NeonB25.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                        }
                    )
                    .shimmerLoading(isLoading = isMasterAuditBusy)
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isGeneratingAuditPdf || isSendingReportEmail) {
                        ProcessingHUDIndicator(
                            text = if (isGeneratingAuditPdf) "GENEROWANIE MASTER PDF (15 STRON)..." else "WYSYŁANIE RAPORTU E-MAIL...",
                            detail = "Kompresja graficzna Canvas i szyfrowanie SMTPS",
                            accentColor = NeonB25
                        )
                    }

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
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonB25, modifier = Modifier.size(20.dp))
                            Text(
                                "MASTER AUDYT & WYCENA (15 STRON)",
                                color = TextPrimary,
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(NeonZostaje.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                                .border(1.dp, NeonZostaje.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text("FULL SUITE", color = NeonZostaje, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        "Kompletna monografia inżynierska Q4 2026 (~53 150 LOC Kotlin): Gate CFS (alejki, waga, E-Brama, rampy), Paczki (Room SyncQueue) & T1/MRN, Firestore LIVE + auto token-refresh, Dual-AI OCR, GPU Compose 120 Hz, 6-PCM AudioTrack + TTS, Zebra ZPL II, Credential/SecureVault AES-GCM oraz kosztorys WBS Wrocław.",
                        fontSize = 10.5.sp,
                        color = TextSecondary,
                        lineHeight = 15.sp
                    )

                    // 4 Kafelki Metryk
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AuditMetricPill("CZAS IT", "1 240 h", TextPrimary, Modifier.weight(1f))
                        AuditMetricPill("WYCENA NETTO", "291 400 zł", NeonZostaje, Modifier.weight(1.35f))
                        AuditMetricPill("TCO 3 LATA", "305 tys. zł", TextSecondary, Modifier.weight(1.2f))
                        AuditMetricPill("ZWROT ROI", "< 3.8 mies", NeonZostaje, Modifier.weight(1.1f))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.generateAndOpenAuditPdf(context) },
                            enabled = !isGeneratingAuditPdf,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                            modifier = Modifier.weight(1.1f).height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Download, null, tint = Color(0xFF0A0C10), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (isGeneratingAuditPdf) "TWORZENIE..." else "POBIERZ MASTER PDF", fontSize = 10.sp, color = Color(0xFF0A0C10), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { viewModel.sendAuditPdfViaEmail(context) },
                            enabled = !isSendingReportEmail,
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput),
                            border = BorderStroke(1.dp, BorderSpecular),
                            modifier = Modifier.weight(1.2f).height(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Email, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(if (isSendingReportEmail) "WYSYŁANIE..." else "WYŚLIJ NA E-MAIL", fontSize = 10.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                "OSTATNIE ZREALIZOWANE WYDANIA",
                color = TextPrimary,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(),
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (historyPackages.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Brak wydanych przesyłek dzisiaj",
                        color = TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            itemsIndexed(historyPackages.take(15), key = { idx, h -> "${idx}_${h.id}_${h.awb}" }) { _, h ->
                val sColor = when (h.dest) {
                    "PATON" -> NeonPaton
                    "B25" -> NeonB25
                    "B10" -> NeonB10
                    "WC" -> NeonWc
                    "ZOSTAJE" -> NeonZostaje
                    else -> NeonB25
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.5.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(52.dp)
                            .background(sColor)
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                h.awb,
                                color = TextPrimary,
                                style = AwbMonoStyle,
                                fontSize = 13.sp
                            )
                            Text("Czas wydania: ${h.historyTime ?: "--:--"}", color = TextSecondary, fontSize = 10.sp)
                        }

                        Box(
                            modifier = Modifier
                                .background(sColor.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .border(1.dp, sColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(h.dest, color = sColor, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, letterSpacing = 0.4.sp)
                        }
                    }
                }
            }
        }
    }

    if (showImportModal) {
        AlertDialog(
            onDismissRequest = { showImportModal = false },
            title = { Text("Wczytaj Kopię Zapasową (JSON)", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = jsonImportText,
                    onValueChange = { jsonImportText = it },
                    placeholder = { Text("Wklej zawartość pliku JSON...") },
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (jsonImportText.isNotBlank()) {
                            viewModel.importBackupJSON(jsonImportText)
                            jsonImportText = ""
                            showImportModal = false
                        }
                    }
                ) {
                    Text("PRZYWRÓĆ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportModal = false }) {
                    Text("ANULUJ")
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showAdminPinDialog) {
        AlertDialog(
            onDismissRequest = {
                showAdminPinDialog = false
                adminPinInput = ""
                adminPinError = ""
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Lock, "Lock", tint = NeonError)
                    Text("AUTORYZACJA ADMINISTRATORA", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = NeonError)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Podaj PIN Administratora (domyślny: 1234), aby odblokować edycję kluczy API, opcji bazy i ustawień deweloperskich.", fontSize = 12.sp, color = TextPrimary)
                    OutlinedTextField(
                        value = adminPinInput,
                        onValueChange = { adminPinInput = it },
                        label = { Text("PIN lub Hasło Admina", color = TextSecondary) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = NeonB10,
                            unfocusedBorderColor = BorderDark
                        )
                    )
                    if (adminPinError.isNotEmpty()) {
                        Text(adminPinError, color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val success = viewModel.promoteToAdminWithPassword(adminPinInput)
                        if (success) {
                            showAdminPinDialog = false
                            adminPinInput = ""
                            adminPinError = ""
                        } else {
                            adminPinError = "Błędne hasło! Tylko pasujące hasło administratora odblokowuje pełne uprawnienia."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonError)
                ) {
                    Text("ODBLOKUJ ADMINA", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAdminPinDialog = false
                    adminPinInput = ""
                    adminPinError = ""
                }) {
                    Text("ANULUJ", color = TextSecondary)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showAuditLogModal) {
        com.example.ui.components.AuditLogDialog(
            viewModel = viewModel,
            onDismissRequest = { showAuditLogModal = false }
        )
    }

    if (showDecryptedCodeModal) {
        val decryptedText = remember { viewModel.generateFullDecryptedAppCodeAndDataReport() }
        AlertDialog(
            onDismissRequest = { showDecryptedCodeModal = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Code, null, tint = NeonZostaje)
                    Text("ODSZYFROWANY KOD I MANIFEST APKI", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Odszyfrowana struktura kodu, opis modułów oraz baza danych dla Admina Piotr:", fontSize = 11.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = decryptedText,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp),
                        textStyle = LocalTextStyle.current.copy(fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = NeonZostaje,
                            unfocusedBorderColor = BorderDark
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.copyFullAppCodeAndDataToClipboard(context)
                        showDecryptedCodeModal = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje)
                ) {
                    Text("KOPIUJ DO SCHOWKA", fontWeight = FontWeight.Bold, color = Color(0xFF041710))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDecryptedCodeModal = false }) {
                    Text("ZAMKNIJ", color = TextSecondary)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }
}

@Composable
private fun AuditMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(SurfaceInput, RoundedCornerShape(8.dp))
            .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column {
            Text(label, fontSize = 7.5.sp, color = TextMuted, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, fontSize = 11.sp, color = accent, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun KpiCard(
    title: String,
    value: String,
    subtext: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .uhdGlassSurface(
                shape = RoundedCornerShape(16.dp),
                accentColor = color,
                highlighted = true
            )
            .padding(16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(color, CircleShape)
                )
                Text(
                    text = title,
                    color = color,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                color = TextPrimary,
                fontSize = 22.sp,
                style = MetricMonoStyle
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtext,
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
