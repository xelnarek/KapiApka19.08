package com.example.ui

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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import java.util.Locale

@Composable
fun SummaryTab(viewModel: AppViewModel) {
    val inboundPackages by viewModel.inboundPackages.collectAsState()
    val historyPackages by viewModel.historyPackages.collectAsState()
    val testResults by viewModel.testResults.collectAsState()

    val activeUser by viewModel.activeUser.collectAsState()
    val isCloudOnline by viewModel.isCloudOnline.collectAsState()
    val activeUsersCount by viewModel.activeUsersCount.collectAsState()
    val geminiKey by viewModel.geminiApiKey.collectAsState()
    val isTestingGeminiKey by viewModel.isTestingGeminiKey.collectAsState()
    val geminiTestResult by viewModel.geminiTestResult.collectAsState()
    val openAiKey by viewModel.openAiKey.collectAsState()
    val voiceMode by viewModel.voiceMode.collectAsState()
    val ttsMode by viewModel.ttsMode.collectAsState()
    val audioEnabled by viewModel.audioEnabled.collectAsState()
    val multiColliStepByStep by viewModel.multiColliStepByStep.collectAsState()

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            // Futuristic Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, NeonB25.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .shadow(12.dp, RoundedCornerShape(16.dp), ambientColor = NeonB25, spotColor = NeonB10)
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(id = com.example.R.drawable.img_wms_hero_banner_1790634552699),
                    contentDescription = "WMS Command Center",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    DarkBackground.copy(alpha = 0.85f)
                                )
                            )
                        )
                        .padding(12.dp),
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
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                            Text(
                                "Centrala Danych & Analityka Magazynowa",
                                color = NeonB10,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(NeonZostaje.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                .border(1.dp, NeonZostaje, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("ENGINE V10", color = NeonZostaje, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                "Analityka i Diagnostyka Engine",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.fillMaxWidth(),
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(14.dp))

            // PANEL OPCJI I USTAWIŃ (OSTATNIA ZAKŁADKA - MOŻLIWOŚĆ POKAZANIA/SCHOWANIA)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(16.dp))
                    .border(1.5.dp, if (showOptionsPanel) NeonB10 else BorderDark, RoundedCornerShape(16.dp))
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
                            Icon(Icons.Filled.Settings, "Opcje", tint = NeonB10, modifier = Modifier.size(20.dp))
                            Text(
                                "PANEL OPCJI I USTAWIŃ",
                                color = TextPrimary,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                letterSpacing = 1.sp
                            )
                        }

                        Button(
                            onClick = { showOptionsPanel = !showOptionsPanel },
                            colors = ButtonDefaults.buttonColors(containerColor = if (showOptionsPanel) NeonB10 else DarkBackground),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Text(
                                if (showOptionsPanel) "▲ UKRYJ OPCJE" else "▼ POKAŻ OPCJE",
                                color = if (showOptionsPanel) DarkBackground else NeonB10,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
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

                            // Security Role Status Banner
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isAdmin) NeonZostaje.copy(alpha = 0.15f) else NeonError.copy(alpha = 0.15f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isAdmin) NeonZostaje else NeonError,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        if (isAdmin) Icons.Filled.Security else Icons.Filled.Lock,
                                        contentDescription = "Status",
                                        tint = if (isAdmin) NeonZostaje else NeonError,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            if (isAdmin) "UPRAWNIENIA ADMINISTRATORA (PIOTR)" else "TRYB OPERATORA (OPCJE ZABLOKOWANE)",
                                            color = if (isAdmin) NeonZostaje else NeonError,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                        Text(
                                            if (isAdmin) "Pełny dostęp do kluczy API, bazy i kodu" else "Zapis i edycja kluczy API wymagają PIN-u Admina",
                                            color = TextSecondary,
                                            fontSize = 9.sp
                                        )
                                    }
                                }

                                if (!isAdmin) {
                                    Button(
                                        onClick = { showAdminPinDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonError),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(44.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("PIN ADMINA", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    }
                                }
                            }

                            // 1. Profil Operatora & Tryb Chmury & Konto Google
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

                            Text("PROFIL OPERATORA I KONTO GOOGLE", color = NeonB25, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(DarkBackground, RoundedCornerShape(10.dp))
                                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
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
                                        label = { Text("ID Operatora / Magazyniera", color = NeonB25, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).height(58.dp),
                                        textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = NeonB25,
                                            unfocusedBorderColor = NeonB25.copy(alpha = 0.5f),
                                            focusedContainerColor = SurfaceDark,
                                            unfocusedContainerColor = SurfaceDark
                                        )
                                    )

                                    Button(
                                        onClick = { viewModel.toggleCloudOnlineMode() },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isCloudOnline) NeonZostaje.copy(alpha = 0.2f) else NeonError.copy(alpha = 0.2f)
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .border(1.dp, if (isCloudOnline) NeonZostaje else NeonError, RoundedCornerShape(8.dp))
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                if (isCloudOnline) "CHMURA: ONLINE" else "CHMURA: OFFLINE",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (isCloudOnline) NeonZostaje else NeonError
                                            )
                                            Text("Aktywnych: $activeUsersCount", fontSize = 8.sp, color = TextSecondary)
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
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = NeonB10,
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
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("ZAPISZ", fontSize = 10.sp, fontWeight = FontWeight.Black)
                                    }
                                }

                                Button(
                                    onClick = { viewModel.logout() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.15f)),
                                    border = BorderStroke(1.dp, NeonError),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth().height(38.dp)
                                ) {
                                    Text("🔄 ZMIEŃ KONTO GOOGLE / PRZEŁĄCZ UŻYTKOWNIKA", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                                }
                            }

                            // 2. Konfiguracja Skrzynki E-mail (IMAP & Gmail)
                            Text("KONFIGURACJA POCZTY E-MAIL (IMAP / GMAIL / RAPORTY)", color = NeonWc, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(DarkBackground, RoundedCornerShape(10.dp))
                                    .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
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
                                            Text(if (showImapPassword) "👁️" else "🔒", fontSize = 14.sp)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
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
                                        label = { Text("Serwer IMAP", color = TextSecondary, fontSize = 10.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(2f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = NeonB10,
                                            unfocusedBorderColor = BorderDark,
                                            focusedContainerColor = SurfaceDark,
                                            unfocusedContainerColor = SurfaceDark
                                        )
                                    )

                                    OutlinedTextField(
                                        value = imapPortState,
                                        onValueChange = { imapPortState = it },
                                        label = { Text("Port", color = TextSecondary, fontSize = 10.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = NeonB10,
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
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        if (isTestingImap) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black, strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("ŁĄCZENIE...", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.Black)
                                        } else {
                                            Text("⚡ TESTUJ POCZTĘ", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.Black)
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
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text("💾 ZAPISZ POCZTĘ", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.Black)
                                    }
                                }

                                if (imapTestResult != null) {
                                    Text(
                                        text = imapTestResult!!,
                                        color = if (imapTestResult!!.contains("🟢")) NeonZostaje else NeonError,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // 3. Klucze API (Gemini & OpenAI) - Dostępne tylko dla Admina (Piotr)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("KONFIGURACJA AI & SENSORÓW OCR/TTS", color = NeonB10, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                if (!isAdmin) {
                                    Text("🔒 ZABLOKOWANE DLA OPERATORA", color = NeonError, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedTextField(
                                value = if (isAdmin) geminiKey else "••••••••••••••••••••",
                                onValueChange = { if (isAdmin) viewModel.setGeminiApiKey(it) else showAdminPinDialog = true },
                                label = { Text("Klucz Gemini AI (OCR skanów z kamery)", color = TextSecondary, fontSize = 11.sp) },
                                singleLine = true,
                                enabled = isAdmin,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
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
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    if (isTestingGeminiKey) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("TESTOWANIE POŁĄCZENIA...", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                    } else {
                                        Text("⚡ TESTUJ KLUCZ GEMINI API", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    }
                                }

                                if (geminiTestResult != null) {
                                    Text(
                                        text = geminiTestResult!!,
                                        color = if (geminiTestResult!!.contains("🟢")) NeonZostaje else NeonError,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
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
                                    label = { Text("Klucz OpenAI API (Synteza głosu TTS)", color = TextSecondary, fontSize = 11.sp) },
                                    singleLine = true,
                                    enabled = isAdmin,
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        disabledTextColor = TextSecondary,
                                        focusedBorderColor = NeonB10,
                                        unfocusedBorderColor = BorderDark,
                                        disabledBorderColor = BorderDark
                                    )
                                )

                                Button(
                                    onClick = { viewModel.speak("Test mowy silnika KapiKluska") },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("TEST", fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                            }

                            if (isAdmin) {
                                Button(
                                    onClick = { viewModel.saveSettings() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("💾 ZAPISZ KLUCZE API I USTAWIENIA W APCE", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.Black)
                                }
                            }

                            // 4. Tryby Głosu, Dźwięki i Sygnały Akustyczne (Beep)
                            Text("DŹWIĘKI, SYGNAŁY BEEP I POWIADOMIENIA GŁOSOWE", color = NeonPaton, fontSize = 11.sp, fontWeight = FontWeight.Black)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.toggleAudio() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (audioEnabled) NeonZostaje.copy(alpha = 0.2f) else DarkBackground
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .border(1.dp, if (audioEnabled) NeonZostaje else BorderDark, RoundedCornerShape(8.dp)),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(if (audioEnabled) "🔊 DŹWIĘK: WŁ" else "🔇 DŹWIĘK: WYŁ", fontSize = 11.sp, color = if (audioEnabled) NeonZostaje else TextSecondary, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = { viewModel.toggleVoiceMode() },
                                    colors = ButtonDefaults.buttonColors(containerColor = DarkBackground),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .border(1.dp, BorderDark, RoundedCornerShape(8.dp)),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Głos: ${if (voiceMode == "long") "PEŁNY" else "KRÓTKI"}", fontSize = 11.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        viewModel.ttsMode.value = when (ttsMode) {
                                             "AUTO" -> "ONLINE"
                                             "ONLINE" -> "OFFLINE"
                                             else -> "AUTO"
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = DarkBackground),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .border(1.dp, BorderDark, RoundedCornerShape(8.dp)),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("TTS: $ttsMode", fontSize = 11.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                                }
                            }

                            // Sound Testing Quick Buttons
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.testBeepSuccess() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje.copy(alpha = 0.15f)),
                                    border = BorderStroke(1.dp, NeonZostaje),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(42.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Text("🔔 BEEP: OK", fontSize = 10.sp, fontWeight = FontWeight.Black, color = NeonZostaje)
                                }

                                Button(
                                    onClick = { viewModel.testBeepDuplicate() },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusWarning.copy(alpha = 0.15f)),
                                    border = BorderStroke(1.dp, StatusWarning),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(42.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Text("⚠️ DUPLIKAT", fontSize = 10.sp, fontWeight = FontWeight.Black, color = StatusWarning)
                                }

                                Button(
                                    onClick = { viewModel.testBeepError() },
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.15f)),
                                    border = BorderStroke(1.dp, NeonError),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(42.dp),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Text("❌ BŁĄD", fontSize = 10.sp, fontWeight = FontWeight.Black, color = NeonError)
                                }
                            }

                            // Tryb skanowania przesyłek wielopaczkowych (Multi-Colli)
                            Button(
                                onClick = { viewModel.toggleMultiColliMode() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (multiColliStepByStep) NeonB25.copy(alpha = 0.2f) else DarkBackground
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .border(1.dp, if (multiColliStepByStep) NeonB25 else BorderDark, RoundedCornerShape(8.dp)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (multiColliStepByStep)
                                            "📦 WIELOPACZKI: KROK PO KROKU (1/N + CAŁOŚĆ OK)"
                                        else
                                            "⚡ WIELOPACZKI: 1 SKAN = OD RAZU CAŁOŚĆ",
                                        fontSize = 11.sp,
                                        color = if (multiColliStepByStep) NeonB25 else TextSecondary,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }

                            // 4. Konserwacja Bazy & Czyszczenie Pamięci Podręcznej (Wipe Cache)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("KONSERWACJA DANYCH I PAMIĘCI PODRĘCZNEJ", color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.Black)

                            Button(
                                onClick = {
                                    viewModel.wipeAllSessionAndCache()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.15f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .border(1.dp, NeonError, RoundedCornerShape(8.dp)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Filled.Delete, null, tint = NeonError, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("🗑️ WYCZYŚĆ BAZĘ I BUFOR PRZESYŁEK", fontSize = 11.sp, fontWeight = FontWeight.Black, color = NeonError)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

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

            Spacer(modifier = Modifier.height(24.dp))

            // Diagnostics Panel (Netlify Diagnostic Engine)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(16.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                    .padding(18.dp)
            ) {
                Column {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "DIAGNOSTYKA KAPIKLUSKA ENGINE",
                            color = NeonB25,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp,
                            letterSpacing = 1.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showAuditLogModal = true },
                                colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.border(1.dp, NeonZostaje, RoundedCornerShape(8.dp)).weight(1f)
                            ) {
                                Icon(Icons.Filled.History, null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("REJESTR AUDYTU", fontSize = 11.sp, fontWeight = FontWeight.Black, color = NeonZostaje)
                            }

                            Button(
                                onClick = { viewModel.runSystemTests() },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("TESTY", fontSize = 11.sp, fontWeight = FontWeight.Black)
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
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(DarkBackground.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(test.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(test.detail, color = TextSecondary, fontSize = 10.sp)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .background(
                                                if (test.status == "PASS") NeonZostaje.copy(alpha = 0.2f) else NeonError.copy(alpha = 0.2f),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            test.status,
                                            color = if (test.status == "PASS") NeonZostaje else NeonError,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Sector Progress Breakdown Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(16.dp))
                    .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
                    .padding(18.dp)
            ) {
                Column {
                    Text(
                        "PODZIAŁ WYDAŃ NA SEKTORY",
                        color = TextPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    listOf("PATON", "B25", "B10", "WC").forEach { s ->
                        val count = sectorGroups[s]?.size ?: 0
                        val percent = if (historyPackages.isNotEmpty()) (count.toFloat() / historyPackages.size.toFloat()) else 0f
                        val sColor = when (s) {
                            "PATON" -> NeonPaton
                            "B25" -> NeonB25
                            "B10" -> NeonB10
                            "WC" -> NeonWc
                            else -> NeonZostaje
                        }

                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(s, color = sColor, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                Text("$count paczek", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { percent },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape),
                                color = sColor,
                                trackColor = DarkBackground,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // User Management Panel (Admin Piotr)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(14.dp))
                    .border(1.5.dp, if (isAdmin) NeonB25 else BorderDark, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                                color = if (isAdmin) NeonB25 else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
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
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("PIN ADMINA", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White)
                        }
                    }
                }

                Text(
                    "UPRAWNIENI OPERATORZY SYSTEMU:",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )

                // List of allowed users
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allowedUsers.forEach { user ->
                        Box(
                            modifier = Modifier
                                .background(DarkBackground, RoundedCornerShape(8.dp))
                                .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("👤 $user", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                if (isAdmin && user != "Użytkownik" && user != "Użytkownik2") {
                                    IconButton(
                                        onClick = { viewModel.removeAllowedUser(user) },
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Remove User",
                                            tint = NeonError,
                                            modifier = Modifier.size(12.dp)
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
                            placeholder = { Text("Dodaj nazwisko/ID (np. Marek)", color = TextSecondary, fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonB25,
                                unfocusedBorderColor = BorderDark,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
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
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Text("+ DODAJ", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 11.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Administrator Piotr - Odszyfrowanie Kodu i Bazy Danych Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(14.dp))
                    .border(1.5.dp, if (isAdmin) NeonZostaje else BorderDark, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Code,
                            contentDescription = "Code Decrypt",
                            tint = if (isAdmin) NeonZostaje else NeonB10,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                "ODSZYFROWANIE KODU APKI I BAZY DANYCH",
                                color = if (isAdmin) NeonZostaje else Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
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
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("PIN ADMINA", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White)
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
                        modifier = Modifier.weight(1.3f).height(42.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.ContentCopy, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("📋 KOPIUJ KOD I BAZĘ", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Black)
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
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Visibility, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("👁️ PODGLĄD", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Black)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Centrum Raportów, Zestawień CSV i Wysyłki E-mail
            Text(
                "CENTRUM RAPORTÓW, EKSPORTU I WYSYŁKI E-MAIL",
                color = TextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)
            )

            // Rząd 1: Wysyłka e-mailowa (Raport text + Wykaz CSV)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val recipient = (userEmail ?: imapUserVal).trim().ifBlank { null }
                        viewModel.sendWarehouseReportViaEmail(context, recipient)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje),
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.Email, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("✉️ WYŚLIJ RAPORT E-MAIL", fontSize = 10.sp, color = Color.Black, fontWeight = FontWeight.Black)
                }

                Button(
                    onClick = {
                        val recipient = (userEmail ?: imapUserVal).trim().ifBlank { null }
                        viewModel.sendCsvExportViaEmail(context, recipient)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                    modifier = Modifier.weight(1f).height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.Download, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("📊 WYŚLIJ CSV E-MAIL", fontSize = 10.sp, color = Color.Black, fontWeight = FontWeight.Black)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Rząd 2: Schowek i Kopia JSON
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        viewModel.copyReportToClipboard(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                    modifier = Modifier.weight(1f).height(40.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, null, tint = NeonB25, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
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
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                    modifier = Modifier.weight(1.1f).height(40.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.Download, null, tint = NeonPaton, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("KOPIA JSON", fontSize = 9.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { showImportModal = true },
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark),
                    modifier = Modifier.weight(1f).height(40.dp).border(1.dp, BorderDark, RoundedCornerShape(10.dp)),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Filled.Upload, null, tint = NeonZostaje, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("PRZYWRÓĆ", fontSize = 9.5.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Card: MASTER AUDYT TECHNICZNY & WYCENA RYNKOWA (PDF - 12 STRON)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(16.dp))
                    .border(1.dp, NeonB25.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonB25, modifier = Modifier.size(20.dp))
                            Text(
                                "MASTER AUDYT & WYCENA (12 STRON)",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(NeonZostaje.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                .border(1.dp, NeonZostaje.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("PROD-READY MASTER", color = NeonZostaje, fontSize = 8.sp, fontWeight = FontWeight.Black)
                        }
                    }

                    Text(
                        "Zintegrowana monografia inżynierska łącząca kod, diagramy klas, silnik separatorów, analizę ciągłości BCP, protokoły IoT (BLE/ZPL), zgodność z NIS-2/RODO, analizę zalet/wad (Comarch, Asseco, Zebra, SAP) oraz 3-letni model TCO i pakiety umów SLA we Wrocławiu.",
                        fontSize = 10.sp,
                        color = TextSecondary,
                        lineHeight = 14.sp
                    )

                    // 4 Kafelki Metryk
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(DarkBackground, RoundedCornerShape(8.dp))
                                .padding(6.dp)
                        ) {
                            Column {
                                Text("CZAS IT", fontSize = 7.sp, color = TextMuted, fontWeight = FontWeight.Bold)
                                Text("680 h", fontSize = 11.sp, color = NeonPaton, fontWeight = FontWeight.Black)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.3f)
                                .background(DarkBackground, RoundedCornerShape(8.dp))
                                .padding(6.dp)
                        ) {
                            Column {
                                Text("WYCENA NETTO", fontSize = 7.sp, color = TextMuted, fontWeight = FontWeight.Bold)
                                Text("149 600 zł", fontSize = 11.sp, color = NeonZostaje, fontWeight = FontWeight.Black)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.2f)
                                .background(DarkBackground, RoundedCornerShape(8.dp))
                                .padding(6.dp)
                        ) {
                            Column {
                                Text("TCO 3 LATA", fontSize = 7.sp, color = TextMuted, fontWeight = FontWeight.Bold)
                                Text("158 tys. zł", fontSize = 11.sp, color = NeonB25, fontWeight = FontWeight.Black)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1.1f)
                                .background(DarkBackground, RoundedCornerShape(8.dp))
                                .padding(6.dp)
                        ) {
                            Column {
                                Text("ZWROT ROI", fontSize = 7.sp, color = TextMuted, fontWeight = FontWeight.Bold)
                                Text("< 4.2 mies", fontSize = 11.sp, color = NeonZostaje, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                viewModel.generateAndOpenAuditPdf(context)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                            modifier = Modifier.weight(1.1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Download, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("📄 POBIERZ MASTER PDF", fontSize = 9.5.sp, color = Color.Black, fontWeight = FontWeight.Black)
                        }

                        Button(
                            onClick = {
                                viewModel.sendAuditPdfViaEmail(context)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurfaceVariantDark),
                            border = BorderStroke(1.dp, NeonZostaje),
                            modifier = Modifier.weight(1.2f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Filled.Email, null, tint = NeonZostaje, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("✉️ WYŚLIJ NA E-MAIL", fontSize = 9.sp, color = NeonZostaje, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                "OSTATNIE ZREALIZOWANE WYDANIA",
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.fillMaxWidth(),
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (historyPackages.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Brak wydanych przesyłek dzisiaj",
                        color = TextSecondary.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            items(historyPackages.take(15), key = { h -> h.id }) { h ->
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
                        .padding(vertical = 3.dp)
                        .background(SurfaceDark, RoundedCornerShape(10.dp))
                        .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(50.dp)
                            .background(sColor)
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                .background(sColor.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                                .border(1.dp, sColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(h.dest, color = sColor, fontWeight = FontWeight.Black, fontSize = 10.5.sp, letterSpacing = 0.5.sp)
                        }
                    }
                }
            }
        }
    }

    if (showImportModal) {
        AlertDialog(
            onDismissRequest = { showImportModal = false },
            title = { Text("Wczytaj Kopię Zapasową (JSON)", fontWeight = FontWeight.Black) },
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
            }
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
                    Text("AUTORYZACJA ADMINISTRATORA", fontWeight = FontWeight.Black, fontSize = 15.sp, color = NeonError)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Podaj PIN Administratora (Piotr), aby odblokować edycję kluczy API, opcji bazy i ustawień deweloperskich.", fontSize = 12.sp, color = TextPrimary)
                    OutlinedTextField(
                        value = adminPinInput,
                        onValueChange = { adminPinInput = it },
                        label = { Text("PIN lub Hasło Admina", color = TextSecondary) },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = NeonB10,
                            unfocusedBorderColor = BorderDark
                        )
                    )
                    if (adminPinError.isNotEmpty()) {
                        Text(adminPinError, color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                    Text("ANULUJ")
                }
            }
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
                    Text("ODSZYFROWANY KOD I MANIFEST APKI", fontWeight = FontWeight.Black, fontSize = 14.sp)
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
                        textStyle = LocalTextStyle.current.copy(fontSize = 10.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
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
                    Text("📋 KOPIUJ DO SCHOWKA", fontWeight = FontWeight.Bold, color = Color.Black)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDecryptedCodeModal = false }) {
                    Text("ZAMKNIJ")
                }
            }
        )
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
            .shadow(14.dp, RoundedCornerShape(16.dp), spotColor = color, ambientColor = color.copy(alpha = 0.35f))
            .clip(RoundedCornerShape(16.dp))
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(SurfaceDark, DarkBackgroundElevated)
                )
            )
            .border(
                BorderStroke(
                    1.5.dp,
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(color, color.copy(alpha = 0.25f))
                    )
                ),
                RoundedCornerShape(16.dp)
            )
            .padding(16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(color, CircleShape)
                        .shadow(4.dp, CircleShape, ambientColor = color, spotColor = color)
                )
                Text(
                    text = title,
                    color = color,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                color = Color.White,
                fontSize = 24.sp,
                style = MetricMonoStyle
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtext,
                color = TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
