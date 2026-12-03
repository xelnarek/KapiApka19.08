package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.PrinterStatusKind
import com.example.ui.components.AuditLogDialog
import com.example.ui.components.LabelPrintEditorDialog
import com.example.ui.components.SectorRingGauge
import com.example.ui.components.ZebraPrinterConfigDialog
import com.example.ui.components.opticalSweepSheen
import com.example.ui.components.pulseLoading
import com.example.ui.components.shimmerLoading
import com.example.ui.components.tactilePressScale
import com.example.ui.components.uhdAmbientBackdrop
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch

sealed class Screen(val route: String, val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    data object Scan : Screen("scan", "SKANUJ", Icons.Filled.QrCodeScanner)
    data object Import : Screen("import", "BUFOR", Icons.Filled.PhotoCamera)
    data object Atypical : Screen("t1", "T1", Icons.Filled.Description)
    data object Database : Screen("db", "BAZA", Icons.AutoMirrored.Filled.List)
    data object Summary : Screen("summary", "RAPORT", Icons.Filled.Summarize)
    data object WebAdmin : Screen("web", "WEB", Icons.Filled.Language)
}

@Composable
fun SectorWidgetPanel(viewModel: AppViewModel, onClose: (() -> Unit)? = null) {
    val inbound by viewModel.inboundPackages.collectAsState()
    val history by viewModel.historyPackages.collectAsState()

    val totals = mutableMapOf("PATON" to 0, "B25" to 0, "B10" to 0, "WC" to 0)
    inbound.forEach { pkg ->
        if (totals.containsKey(pkg.dest)) {
            totals[pkg.dest] = totals[pkg.dest]!! + 1
        }
    }

    val done = mutableMapOf("PATON" to 0, "B25" to 0, "B10" to 0, "WC" to 0)
    history.forEach { h ->
        if (done.containsKey(h.dest)) {
            done[h.dest] = done[h.dest]!! + 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .uhdGlassSurface(shape = RoundedCornerShape(0.dp), accentColor = NeonB25)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(NeonB25, CircleShape)
                        .pulseLoading(isPulsing = true, minScale = 0.8f, maxScale = 1.25f, durationMillis = 1000)
                )
                Text(
                    text = "STATUS SEKTORÓW DZIŚ",
                    color = NeonB25,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }

            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Zamknij panel", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("PATON", "B25", "B10", "WC").forEach { sector ->
                val t = totals[sector] ?: 0
                val d = done[sector] ?: 0
                val totalAll = t + d
                val isComplete = totalAll > 0 && d >= totalAll
                val progress = if (totalAll > 0) (d.toFloat() / totalAll.toFloat()).coerceIn(0f, 1f) else 0f

                val sectorColor = when (sector) {
                    "PATON" -> NeonPaton
                    "B25" -> NeonB25
                    "B10" -> NeonB10
                    "WC" -> NeonWc
                    else -> NeonZostaje
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .uhdGlassSurface(
                            shape = RoundedCornerShape(13.dp),
                            accentColor = if (isComplete) NeonZostaje else sectorColor,
                            highlighted = isComplete
                        )
                        .padding(horizontal = 7.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = sector,
                            color = sectorColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.4.sp
                        )
                        if (isComplete) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(11.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    SectorRingGauge(
                        progress = progress,
                        accentColor = sectorColor,
                        centerLabel = "${(progress * 100).toInt()}%",
                        size = 40.dp,
                        strokeWidth = 3.5.dp,
                        isComplete = isComplete
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "$d/$totalAll",
                        color = if (isComplete) NeonZostaje else TextPrimary,
                        style = MetricMonoStyle,
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: AppViewModel = viewModel()) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showSectorWidget by remember { mutableStateOf(false) }
    var showAuditLogDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showOnlineUsersDialog by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }

    fun toggleFullScreen() {
        val window = (context as? android.app.Activity)?.window ?: return
        isFullScreen = !isFullScreen
        val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        if (isFullScreen) {
            insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            insetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            insetsController.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }

    val audioEnabled by viewModel.audioEnabled.collectAsState()
    val easterEggActive by viewModel.easterEggActive.collectAsState()
    val isNetworkOnline by viewModel.isNetworkOnline.collectAsState()
    val cloudConnectionStatus by viewModel.cloudConnectionStatus.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val activeUsersCount by viewModel.activeUsersCount.collectAsState()
    val onlineUsersList by viewModel.onlineUsersList.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    // Ensure one-time Google Cloud auth is restored automatically for all local operators in PACZKI too
    LaunchedEffect(Unit) {
        if (cloudConnectionStatus == "AUTH_REQUIRED") {
            attemptSilentGoogleSignIn(
                context = context,
                onSuccess = { _, email ->
                    if (!email.isNullOrBlank()) {
                        viewModel.setUserEmail(email)
                    }
                },
                onUnauthenticated = { /* User can connect via header pill or Summary tab */ }
            )
        }
    }

    val items = listOf(
        Screen.Scan,
        Screen.Import,
        Screen.Atypical,
        Screen.Database,
        Screen.Summary,
        Screen.WebAdmin
    )

    val inboundPackages by viewModel.inboundPackages.collectAsState()
    val historyPackages by viewModel.historyPackages.collectAsState()
    val stagingList by viewModel.stagingList.collectAsState()
    val zebraConfig by viewModel.zebraConfig.collectAsState()
    val zebraTemplates by viewModel.labelTemplates.collectAsState()
    val printerStatus by viewModel.printerStatus.collectAsState()
    val activePrintDraft by viewModel.activePrintDraft.collectAsState()
    val showPrinterConfigDialog by viewModel.showPrinterConfigDialog.collectAsState()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            containerColor = DarkBackground,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .background(HeaderGradient)
                ) {
                    val activeUser by viewModel.activeUser.collectAsState()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Brand, Version Easter Egg & Cloud Status
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "KapiKluska",
                                    color = TextPrimary,
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    letterSpacing = (-0.3).sp,
                                    maxLines = 1
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (easterEggActive) NeonPaton.copy(alpha = 0.2f) else SurfaceVariantDark)
                                        .border(1.dp, if (easterEggActive) NeonPaton else BorderDark, RoundedCornerShape(6.dp))
                                        .clickable { viewModel.registerEasterEggClick() }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (easterEggActive) "DTA!" else "v10",
                                        color = if (easterEggActive) NeonPaton else NeonB25,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Real Online / Offline Signal Pill
                            val isCloudAuthRequired = cloudConnectionStatus == "AUTH_REQUIRED"
                            val isCloudReconnecting = cloudConnectionStatus == "RECONNECTING"
                            val isNoNetwork = cloudConnectionStatus == "NO_NETWORK"
                            val isCloudLive = cloudConnectionStatus == "LIVE"
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            isSyncing -> NeonWc.copy(alpha = 0.16f)
                                            isCloudLive -> NeonZostaje.copy(alpha = 0.14f)
                                            isCloudAuthRequired || isCloudReconnecting -> NeonWc.copy(alpha = 0.16f)
                                            else -> NeonError.copy(alpha = 0.16f)
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            isSyncing -> NeonWc.copy(alpha = 0.45f)
                                            isCloudLive -> NeonZostaje.copy(alpha = 0.45f)
                                            isCloudAuthRequired || isCloudReconnecting -> NeonWc.copy(alpha = 0.50f)
                                            else -> NeonError.copy(alpha = 0.45f)
                                        },
                                        RoundedCornerShape(8.dp)
                                    )
                                    .shimmerLoading(isLoading = isSyncing)
                                    .clickable {
                                        if (isCloudAuthRequired && isNetworkOnline) {
                                            coroutineScope.launch {
                                                performGoogleSignIn(
                                                    context = context,
                                                    onSuccess = { _, email ->
                                                        if (!email.isNullOrBlank()) {
                                                            viewModel.setUserEmail(email)
                                                        }
                                                        android.widget.Toast.makeText(context, "Chmura Google ONLINE LIVE aktywna", android.widget.Toast.LENGTH_SHORT).show()
                                                    },
                                                    onError = { err ->
                                                        android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_LONG).show()
                                                    }
                                                )
                                            }
                                        } else if (isCloudReconnecting && isNetworkOnline) {
                                            viewModel.retryCloudSync()
                                            android.widget.Toast.makeText(context, "Ponowiono synchronizację z Firebase", android.widget.Toast.LENGTH_SHORT).show()
                                        } else {
                                            viewModel.toggleCloudOnlineMode()
                                        }
                                    }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                    .testTag("header_cloud_status_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(8.dp),
                                            color = NeonWc,
                                            strokeWidth = 1.5.dp
                                        )
                                        Text("SYNC", color = NeonWc, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                                    } else {
                                        val pillColor = when {
                                            isCloudLive -> NeonZostaje
                                            isCloudAuthRequired || isCloudReconnecting -> NeonWc
                                            else -> NeonError
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(pillColor, CircleShape)
                                                .pulseLoading(
                                                    isPulsing = isCloudLive,
                                                    minScale = 0.8f,
                                                    maxScale = 1.25f,
                                                    durationMillis = 900
                                                )
                                        )
                                        Text(
                                            text = when {
                                                isCloudLive -> "ONLINE"
                                                isNoNetwork -> "OFFLINE"
                                                isCloudAuthRequired -> "POŁĄCZ"
                                                isCloudReconnecting -> "ŁĄCZENIE"
                                                else -> "OFFLINE"
                                            },
                                            color = pillColor,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            // Real Active Online Users Presence Pill (0 when offline/no network)
                            val displayOnlineCount = if (isCloudLive && isNetworkOnline) activeUsersCount else 0
                            val presenceColor = if (isCloudLive && isNetworkOnline && displayOnlineCount > 0) NeonB25 else NeonError.copy(alpha = 0.85f)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(presenceColor.copy(alpha = 0.12f))
                                    .border(1.dp, presenceColor.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
                                    .clickable { showOnlineUsersDialog = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("header_online_users_pill")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Group,
                                        contentDescription = "Użytkownicy online",
                                        tint = presenceColor,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "$displayOnlineCount",
                                        color = presenceColor,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Right: Quick Action Buttons (Accessible 48dp touch targets)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            HeaderActionButton(
                                icon = Icons.Filled.History,
                                contentDescription = "Dziennik zdarzeń",
                                active = showAuditLogDialog,
                                activeColor = NeonZostaje,
                                onClick = { showAuditLogDialog = true }
                            )
                            HeaderActionButton(
                                icon = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = "Pełny ekran",
                                active = isFullScreen,
                                activeColor = NeonPaton,
                                onClick = { toggleFullScreen() }
                            )
                            HeaderActionButton(
                                icon = Icons.Filled.BarChart,
                                contentDescription = "Statystyki sektorów",
                                active = showSectorWidget,
                                activeColor = NeonB25,
                                onClick = { showSectorWidget = !showSectorWidget }
                            )
                            HeaderActionButton(
                                icon = if (audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = "Dźwięk",
                                active = audioEnabled,
                                activeColor = NeonZostaje,
                                onClick = { viewModel.toggleAudio() }
                            )
                        }
                    }

                    // Cockpit Operator, Zebra Printer & Live Telemetry Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceDark)
                                    .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
                                    .clickable { showProfileDialog = true }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = "Operator",
                                        tint = NeonB25,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = activeUser,
                                        color = TextPrimary,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            val zebraChipColor = when {
                                printerStatus.status == PrinterStatusKind.ONLINE -> NeonZostaje
                                printerStatus.status == PrinterStatusKind.ERROR -> NeonError
                                printerStatus.status == PrinterStatusKind.CHECKING || printerStatus.status == PrinterStatusKind.PRINTING -> NeonWc
                                zebraConfig.ipAddress.isNotBlank() -> NeonB25
                                else -> NeonWc
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(zebraChipColor.copy(alpha = 0.14f))
                                    .border(1.dp, zebraChipColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable { viewModel.openPrinterConfigDialog() }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                    .testTag("header_zebra_config_chip")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(zebraChipColor, CircleShape)
                                    )
                                    Text(
                                        text = if (zebraConfig.ipAddress.isNotBlank()) "ZEBRA ${zebraConfig.ipAddress}" else "ZEBRA IP",
                                        color = zebraChipColor,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceVariantDark)
                                    .border(1.dp, NeonB25.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    .clickable { viewModel.openManualPrintEditor() }
                                    .padding(horizontal = 7.dp, vertical = 5.dp)
                                    .testTag("header_manual_label_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(Icons.Filled.Print, contentDescription = "Edytor etykiety", tint = NeonB25, modifier = Modifier.size(12.dp))
                                    Text(
                                        text = "KODY / ETYK",
                                        color = NeonB25,
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "BAZA:${inboundPackages.size}",
                                color = NeonB25,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "WYD:${historyPackages.size}",
                                color = NeonZostaje,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Crisp 2dp Luminous Operational Telemetry Line
                    val telemetryLineColor = when {
                        isSyncing -> NeonWc
                        cloudConnectionStatus == "LIVE" -> NeonZostaje
                        cloudConnectionStatus == "RECONNECTING" || cloudConnectionStatus == "AUTH_REQUIRED" -> NeonWc
                        else -> NeonError
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        telemetryLineColor.copy(alpha = 0.85f),
                                        NeonB25.copy(alpha = 0.65f),
                                        telemetryLineColor.copy(alpha = 0.85f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .opticalSweepSheen(enabled = true, accentColor = telemetryLineColor, cycleDurationMillis = 5200)
                    )

                    // TOP NAVIGATION TABS (Ultra-HD Scrollable Architectural Dock on Mobile, Full-Width on Tablet)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val navBackStackEntry by navController.currentBackStackEntryAsState()
                        val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Scan.route
                        val tabScrollState = rememberScrollState()

                        Row(
                            modifier = Modifier
                                .then(
                                    if (isWideScreen) Modifier.widthIn(max = 760.dp)
                                    else Modifier.fillMaxWidth()
                                )
                                .height(54.dp)
                                .uhdGlassSurface(shape = RoundedCornerShape(15.dp))
                                .then(if (!isWideScreen) Modifier.horizontalScroll(tabScrollState) else Modifier)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items.forEach { screen ->
                                val isSelected = currentRoute == screen.route
                                val count = when (screen) {
                                    Screen.Import -> stagingList.size
                                    Screen.Database -> inboundPackages.size
                                    else -> 0
                                }
                                val tabAccent = when (screen) {
                                    Screen.Scan -> NeonZostaje
                                    Screen.Atypical -> NeonPaton
                                    Screen.Summary -> NeonWc
                                    else -> NeonB25
                                }

                                val animatedBgColor by androidx.compose.animation.animateColorAsState(
                                    targetValue = if (isSelected) tabAccent.copy(alpha = 0.16f) else Color.Transparent,
                                    label = "TabBackground"
                                )
                                val animatedBorderColor by androidx.compose.animation.animateColorAsState(
                                    targetValue = if (isSelected) tabAccent.copy(alpha = 0.72f) else Color.Transparent,
                                    label = "TabBorder"
                                )
                                val animatedTextColor by androidx.compose.animation.animateColorAsState(
                                    targetValue = if (isSelected) TextPrimary else TextMuted,
                                    label = "TabText"
                                )

                                val tabInteraction = remember(screen.route) { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .then(
                                            if (isWideScreen) Modifier.weight(1f)
                                            else Modifier.defaultMinSize(minWidth = 82.dp)
                                        )
                                        .fillMaxHeight()
                                        .tactilePressScale(tabInteraction, pressedScale = 0.95f)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(animatedBgColor)
                                        .border(BorderStroke(1.dp, animatedBorderColor), RoundedCornerShape(11.dp))
                                        .clickable(
                                            interactionSource = tabInteraction,
                                            indication = androidx.compose.foundation.LocalIndication.current
                                        ) {
                                            if (currentRoute != screen.route) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.playUiTap()
                                            }
                                            navController.navigate(screen.route) {
                                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = screen.icon,
                                                contentDescription = screen.title,
                                                tint = if (isSelected) tabAccent else TextMuted,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = screen.title,
                                                color = animatedTextColor,
                                                fontSize = 10.sp,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                letterSpacing = 0.4.sp,
                                                maxLines = 1
                                            )
                                            if (count > 0) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .background(
                                                            if (isSelected) tabAccent else SurfaceVariantDark,
                                                            RoundedCornerShape(6.dp)
                                                        )
                                                        .padding(horizontal = 4.5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        text = if (count > 999) "999+" else "$count",
                                                        color = if (isSelected) DarkBackground else TextSecondary,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                        }
                                        if (isSelected) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Box(
                                                modifier = Modifier
                                                    .width(22.dp)
                                                    .height(2.dp)
                                                    .clip(CircleShape)
                                                    .background(tabAccent)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Expandable Top Sector Status Panel
                    AnimatedVisibility(visible = showSectorWidget) {
                        SectorWidgetPanel(viewModel = viewModel, onClose = { showSectorWidget = false })
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .fillMaxSize()
                    .uhdAmbientBackdrop(),
                contentAlignment = Alignment.TopCenter
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Screen.Scan.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (isWideScreen) Modifier.widthIn(max = 840.dp) else Modifier),
                    enterTransition = {
                        fadeIn(animationSpec = tween(220)) +
                            scaleIn(initialScale = 0.985f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                    },
                    exitTransition = { fadeOut(animationSpec = tween(160)) }
                ) {
                    composable(Screen.Scan.route) { ScanTab(viewModel) }
                    composable(Screen.Import.route) { ImportTab(viewModel) }
                    composable(Screen.Atypical.route) { AtypicalTab(viewModel) }
                    composable(Screen.Database.route) { DatabaseTab(viewModel) }
                    composable(Screen.Summary.route) { SummaryTab(viewModel) }
                    composable(Screen.WebAdmin.route) { WebAdminTab(viewModel) }
                }
            }
        }
    }

    if (showOnlineUsersDialog) {
        val isLive = cloudConnectionStatus == "LIVE"
        val statusText = when (cloudConnectionStatus) {
            "LIVE" -> "ONLINE LIVE (Połączono z Firestore i siecią)"
            "NO_NETWORK" -> "OFFLINE — Brak połączenia z internetem (Wi-Fi/LTE)"
            "AUTH_REQUIRED" -> "OFFLINE — Wymagane jednorazowe połączenie Google"
            "RECONNECTING" -> "ŁĄCZENIE — Oczekiwanie na odpowiedź serwera Firestore..."
            else -> "OFFLINE — Tryb pracy lokalnej wybrany przez operatora"
        }
        AlertDialog(
            onDismissRequest = { showOnlineUsersDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Filled.Group,
                        contentDescription = null,
                        tint = if (isLive) NeonZostaje else NeonError,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        "STATUS SIECI I UŻYTKOWNICY ONLINE",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TextPrimary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(
                                1.dp,
                                if (isLive) NeonZostaje.copy(alpha = 0.6f) else NeonError.copy(alpha = 0.6f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isNetworkOnline) "SIEĆ: ONLINE (Internet aktywny)" else "SIEĆ: OFFLINE (Brak internetu)",
                                color = if (isNetworkOnline) NeonZostaje else NeonError,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                            Text(statusText, color = TextSecondary, fontSize = 11.sp)
                        }
                    }

                    Text(
                        text = "AKTYWNI W CHMURZE (${if (isLive && isNetworkOnline) activeUsersCount else 0}):",
                        color = NeonB25,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (!isLive || !isNetworkOnline || onlineUsersList.isEmpty()) {
                        Text(
                            text = if (!isNetworkOnline) "Brak internetu — licznik użytkowników online wynosi 0."
                            else if (!isLive) "Połącz chmurę Google LIVE, aby widzieć aktywnych użytkowników w czasie rzeczywistym."
                            else "Oczekiwanie na pierwszy sygnał obecności z chmury...",
                            color = TextSecondary,
                            fontSize = 11.5.sp
                        )
                    } else {
                        val now = System.currentTimeMillis()
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            onlineUsersList.forEach { user ->
                                val agoSec = ((now - user.lastActive) / 1000L).coerceAtLeast(0L)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(SurfaceVariantDark, RoundedCornerShape(8.dp))
                                        .border(1.dp, NeonZostaje.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(modifier = Modifier.size(7.dp).background(NeonZostaje, CircleShape))
                                        Text(user.username, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        text = if (agoSec <= 5L) "teraz" else "${agoSec}s temu",
                                        color = NeonZostaje,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOnlineUsersDialog = false }) {
                    Text("ZAMKNIJ", color = NeonB25, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    if (showAuditLogDialog) {
        AuditLogDialog(
            viewModel = viewModel,
            onDismissRequest = { showAuditLogDialog = false }
        )
    }

    if (showProfileDialog) {
        val activeUser by viewModel.activeUser.collectAsState()
        val userEmail by viewModel.userEmail.collectAsState()
        val isAdmin by viewModel.isAdminState.collectAsState()
        var editEmailText by remember { mutableStateOf(userEmail ?: "") }
        var isEditingEmail by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = NeonB25, modifier = Modifier.size(20.dp))
                    Text("PROFIL I KONTO GOOGLE", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("ZALOGOWANY OPERATOR", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                            Text(activeUser, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = NeonB25)
                            Text(
                                if (isAdmin) "Rola: Administrator (Pełny dostęp)" else "Rola: Operator Magazynu",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isAdmin) NeonError else NeonZostaje
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ADRES E-MAIL / KONTO GOOGLE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextMuted)

                            if (isEditingEmail) {
                                OutlinedTextField(
                                    value = editEmailText,
                                    onValueChange = { editEmailText = it },
                                    label = { Text("E-mail powiadomień / Google", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = BorderSpecular,
                                        unfocusedBorderColor = BorderDark,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary
                                    )
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { isEditingEmail = false }) {
                                        Text("Anuluj", fontSize = 11.sp, color = TextSecondary)
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Button(
                                        onClick = {
                                            viewModel.setUserEmail(editEmailText.trim().ifBlank { null })
                                            isEditingEmail = false
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("ZAPISZ", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0A0C10))
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = userEmail ?: "Brak przypisanego adresu e-mail",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (userEmail != null) TextPrimary else TextSecondary
                                    )
                                    IconButton(
                                        onClick = {
                                            editEmailText = userEmail ?: ""
                                            isEditingEmail = true
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edytuj e-mail", tint = NeonB25, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Button(
                        onClick = {
                            showProfileDialog = false
                            viewModel.logout()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25.copy(alpha = 0.16f)),
                        border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PRZEŁĄCZ OPERATORA (CHMURA LIVE)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            showProfileDialog = false
                            viewModel.disconnectGoogleCloud()
                            viewModel.logout()
                        },
                        border = BorderStroke(1.dp, NeonError.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("ROZŁĄCZ / ZMIEŃ KONTO GOOGLE", color = NeonError, fontWeight = FontWeight.Bold, fontSize = 10.5.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProfileDialog = false }) {
                    Text("ZAMKNIJ", color = NeonB25, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
        )
    }

    activePrintDraft?.let { draft ->
        LabelPrintEditorDialog(
            draft = draft,
            templates = zebraTemplates,
            printerConfig = zebraConfig,
            connectionState = printerStatus,
            onUpdateDraft = { viewModel.updatePrintDraft(it) },
            onApplyTemplate = { viewModel.applyTemplateToDraft(it) },
            onSaveTemplate = { name -> viewModel.saveCurrentDraftAsTemplate(name) },
            onDeleteTemplate = { id -> viewModel.deleteLabelTemplate(id) },
            onOpenPrinterConfig = { viewModel.openPrinterConfigDialog() },
            onPrint = { viewModel.printCurrentLabelDraft() },
            onDismiss = { viewModel.closePrintEditor() }
        )
    }

    if (showPrinterConfigDialog) {
        ZebraPrinterConfigDialog(
            config = zebraConfig,
            connectionState = printerStatus,
            onDismiss = { viewModel.closePrinterConfigDialog() },
            onSaveConfig = { viewModel.saveZebraConfig(it) },
            onAddProfile = { name, ip, port -> viewModel.addZebraProfile(name, ip, port) },
            onSelectProfile = { viewModel.selectZebraProfile(it) },
            onDeleteProfile = { viewModel.deleteZebraProfile(it) },
            onTestConnection = { ip, port -> viewModel.testZebraConnection(ip, port) },
            onPrintTestLabel = { cfg -> viewModel.printTestZebraLabel(cfg) }
        )
    }
}

@Composable
private fun HeaderActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .tactilePressScale(interactionSource, pressedScale = 0.90f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (active) activeColor.copy(alpha = 0.18f) else SurfaceDark)
                .border(
                    1.dp,
                    if (active) activeColor.copy(alpha = 0.7f) else BorderDark,
                    RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) activeColor else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
