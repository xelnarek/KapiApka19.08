package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.*

import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.AuditLogDialog
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel

sealed class Screen(val route: String, val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    data object Scan : Screen("scan", "SKANUJ", Icons.Filled.QrCodeScanner)
    data object Import : Screen("import", "BUFOR", Icons.Filled.PhotoCamera)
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
            .background(SurfaceDark)
            .border(1.dp, BorderDark)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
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
                        .shadow(4.dp, CircleShape, ambientColor = NeonB25, spotColor = NeonB25)
                )
                Text(
                    text = "STATUS SEKTORÓW DZIŚ",
                    color = NeonB25,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp
                )
            }
            
            if (onClose != null) {
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Text("✕", color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("PATON", "B25", "B10", "WC").forEach { sector ->
                val t = totals[sector] ?: 0
                val d = done[sector] ?: 0
                val isComplete = t > 0 && d >= t
                val progress = if (t > 0) (d.toFloat() / t.toFloat()).coerceIn(0f, 1f) else 0f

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
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(SurfaceVariantDark, DarkBackgroundElevated)
                            )
                        )
                        .border(
                            BorderStroke(
                                1.dp,
                                if (isComplete) NeonZostaje.copy(alpha = 0.8f) else sectorColor.copy(alpha = 0.5f)
                            ),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = sector,
                            color = sectorColor,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = if (isComplete && t > 0) "✓ $d/$t" else "$d/$t",
                            color = if (isComplete && t > 0) NeonZostaje else TextPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 10.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape),
                        color = if (isComplete && t > 0) NeonZostaje else sectorColor,
                        trackColor = SurfaceInput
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
    var showSectorWidget by remember { mutableStateOf(false) }
    var showAuditLogDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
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
    val voiceMode by viewModel.voiceMode.collectAsState()
    val ttsMode by viewModel.ttsMode.collectAsState()
    val openAiKey by viewModel.openAiKey.collectAsState()
    val openAiVoice by viewModel.openAiVoice.collectAsState()
    val geminiKey by viewModel.geminiApiKey.collectAsState()
    val easterEggActive by viewModel.easterEggActive.collectAsState()
    val isCloudOnline by viewModel.isCloudOnline.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val activeUsersCount by viewModel.activeUsersCount.collectAsState()

    val items = listOf(
        Screen.Scan,
        Screen.Import,
        Screen.Database,
        Screen.Summary,
        Screen.WebAdmin
    )

    val inboundPackages by viewModel.inboundPackages.collectAsState()
    val stagingList by viewModel.stagingList.collectAsState()

    val totalDbColli = inboundPackages.sumOf { it.colli ?: 1 }
    val totalStagingColli = stagingList.sumOf { it.colli ?: 1 }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenWidth = maxWidth
        val isWideScreen = screenWidth > 600.dp
        val tileHeight = if (isWideScreen) 48.dp else 42.dp

        Scaffold(
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .background(DarkBackground)
            ) {
                val activeUser by viewModel.activeUser.collectAsState()

                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Brand Logo & Version
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "KapiKluska",
                                    color = NeonError,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp,
                                    letterSpacing = 0.5.sp
                                )
                                Box(
                                    modifier = Modifier
                                        .background(
                                            if (easterEggActive) NeonPaton.copy(alpha = 0.2f) else SurfaceDark,
                                            RoundedCornerShape(4.dp)
                                        )
                                        .border(1.dp, if (easterEggActive) NeonPaton else BorderDark, RoundedCornerShape(4.dp))
                                        .clickable { viewModel.registerEasterEggClick() }
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = if (easterEggActive) "DTA!" else "v10",
                                        color = if (easterEggActive) NeonPaton else NeonB25,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Clean Compact Cloud Sync Pill
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        when {
                                            isSyncing -> NeonWc.copy(alpha = 0.2f)
                                            isCloudOnline -> NeonZostaje.copy(alpha = 0.15f)
                                            else -> NeonError.copy(alpha = 0.2f)
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            isSyncing -> NeonWc.copy(alpha = 0.5f)
                                            isCloudOnline -> NeonZostaje.copy(alpha = 0.4f)
                                            else -> NeonError.copy(alpha = 0.5f)
                                        },
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { viewModel.toggleCloudOnlineMode() }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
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
                                        Text("SYNC", color = NeonWc, fontSize = 8.5.sp, fontWeight = FontWeight.Black)
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(if (isCloudOnline) NeonZostaje else NeonError, CircleShape)
                                        )
                                        Text(
                                            text = if (isCloudOnline) "CHMURA OK" else "LOKALNIE",
                                            color = if (isCloudOnline) NeonZostaje else NeonError,
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                }
                            }

                            // Operator Badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SurfaceDark)
                                    .border(1.dp, BorderDark, RoundedCornerShape(6.dp))
                                    .clickable { showProfileDialog = true }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "👤 $activeUser",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    actions = {
                        // Audit Logs Dialog Button
                        IconButton(
                            onClick = { showAuditLogDialog = true },
                            modifier = Modifier
                                .size(32.dp)
                                .background(if (showAuditLogDialog) NeonZostaje.copy(alpha = 0.22f) else SurfaceDark, RoundedCornerShape(8.dp))
                                .border(1.dp, if (showAuditLogDialog) NeonZostaje.copy(alpha = 0.8f) else BorderDark, RoundedCornerShape(8.dp))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "Dziennik zdarzeń",
                                tint = if (showAuditLogDialog) NeonZostaje else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Full Screen Mode Toggle Button
                        IconButton(
                            onClick = { toggleFullScreen() },
                            modifier = Modifier
                                .size(32.dp)
                                .background(if (isFullScreen) NeonPaton.copy(alpha = 0.22f) else SurfaceDark, RoundedCornerShape(8.dp))
                                .border(1.dp, if (isFullScreen) NeonPaton.copy(alpha = 0.8f) else BorderDark, RoundedCornerShape(8.dp))
                        ) {
                            Icon(
                                imageVector = if (isFullScreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                contentDescription = "Pełny ekran",
                                tint = if (isFullScreen) NeonPaton else TextSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Sector Widget Toggle Button
                        IconButton(
                            onClick = { showSectorWidget = !showSectorWidget },
                            modifier = Modifier
                                .size(32.dp)
                                .background(if (showSectorWidget) NeonB25.copy(alpha = 0.22f) else SurfaceDark, RoundedCornerShape(8.dp))
                                .border(1.dp, if (showSectorWidget) NeonB25.copy(alpha = 0.8f) else BorderDark, RoundedCornerShape(8.dp))
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BarChart,
                                contentDescription = "Statystyki sektorów",
                                tint = if (showSectorWidget) NeonB25 else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        // Audio Toggle Button
                        IconButton(
                            onClick = { viewModel.toggleAudio() },
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(32.dp)
                                .background(if (audioEnabled) NeonZostaje.copy(alpha = 0.15f) else SurfaceDark, RoundedCornerShape(8.dp))
                                .border(1.dp, if (audioEnabled) NeonZostaje.copy(alpha = 0.7f) else BorderDark, RoundedCornerShape(8.dp))
                        ) {
                            Icon(
                                imageVector = if (audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = "Dźwięk",
                                tint = if (audioEnabled) NeonZostaje else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = DarkBackground
                    )
                )

                // Slim Glow Status Accent Line
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(
                            when {
                                isSyncing -> NeonWc
                                isCloudOnline -> NeonZostaje.copy(alpha = 0.8f)
                                else -> NeonError.copy(alpha = 0.8f)
                            }
                        )
                )

                // TOP NAVIGATION TABS (Super Premium Pill Style)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkBackground)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = navBackStackEntry?.destination?.route ?: Screen.Scan.route

                    // Pill Container
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceDark)
                            .border(BorderStroke(1.2.dp, BorderLight), RoundedCornerShape(14.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEach { screen ->
                            val isSelected = currentRoute == screen.route
                            
                            val tileAccent = when (screen) {
                                Screen.Scan -> NeonB10
                                Screen.Import -> NeonB25
                                Screen.Database -> NeonPaton
                                Screen.Summary -> NeonZostaje
                                Screen.WebAdmin -> NeonB25
                            }
    
                            val count = when (screen) {
                                Screen.Import -> stagingList.size
                                Screen.Database -> inboundPackages.size
                                else -> 0
                            }
    
                            // Animated Selection Background
                            val animatedBgColor by androidx.compose.animation.animateColorAsState(
                                targetValue = if (isSelected) tileAccent.copy(alpha = 0.32f) else Color.Transparent,
                                label = "TabBackground"
                            )
                            val animatedBorderColor by androidx.compose.animation.animateColorAsState(
                                targetValue = if (isSelected) tileAccent else Color.Transparent,
                                label = "TabBorder"
                            )
                            val animatedTextColor by androidx.compose.animation.animateColorAsState(
                                targetValue = if (isSelected) Color.White else TextSecondary,
                                label = "TabText"
                            )
                            
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(animatedBgColor)
                                    .border(BorderStroke(1.2.dp, animatedBorderColor), RoundedCornerShape(10.dp))
                                    .then(
                                        if (isSelected) {
                                            Modifier.shadow(10.dp, RoundedCornerShape(10.dp), ambientColor = tileAccent, spotColor = tileAccent)
                                        } else Modifier
                                    )
                                    .clickable {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = screen.icon,
                                        contentDescription = screen.title,
                                        tint = if (isSelected) Color.White else TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = screen.title.uppercase(),
                                        color = animatedTextColor,
                                        fontSize = 9.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                                        letterSpacing = 0.4.sp,
                                        maxLines = 1
                                    )
                                    if (count > 0) {
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    if (isSelected) tileAccent else DarkBackgroundElevated,
                                                    RoundedCornerShape(6.dp)
                                                )
                                                .border(
                                                    0.8.dp,
                                                    if (isSelected) Color.White else BorderDark,
                                                    RoundedCornerShape(6.dp)
                                                )
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                text = if (count > 999) "999+" else "$count",
                                                color = if (isSelected) Color.Black else TextSecondary,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Black
                                            )
                                        }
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
            } // Close Column
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .background(DarkBackground)
        ) {
            NavHost(
                navController = navController,
                startDestination = Screen.Scan.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { fadeIn(animationSpec = androidx.compose.animation.core.tween(200)) },
                exitTransition = { fadeOut(animationSpec = androidx.compose.animation.core.tween(200)) }
            ) {
                composable(Screen.Scan.route) { ScanTab(viewModel) }
                composable(Screen.Import.route) { ImportTab(viewModel) }
                composable(Screen.Database.route) { DatabaseTab(viewModel) }
                composable(Screen.Summary.route) { SummaryTab(viewModel) }
                composable(Screen.WebAdmin.route) { WebAdminTab(viewModel) }
            }
        }
    }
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
                    Text("👤", fontSize = 18.sp)
                    Text("PROFIL I KONTO GOOGLE", fontWeight = FontWeight.Black, fontSize = 14.sp, color = TextPrimary)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Active Operator Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("ZALOGOWANY OPERATOR:", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                            Text(activeUser, fontSize = 14.sp, fontWeight = FontWeight.Black, color = NeonB25)
                            Text(
                                if (isAdmin) "Rola: Administrator (Pełny dostęp)" else "Rola: Operator Magazynu",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isAdmin) NeonError else NeonZostaje
                            )
                        }
                    }

                    // Google Account / Email Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackground, RoundedCornerShape(10.dp))
                            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("ADRES E-MAIL / KONTO GOOGLE:", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                            
                            if (isEditingEmail) {
                                OutlinedTextField(
                                    value = editEmailText,
                                    onValueChange = { editEmailText = it },
                                    label = { Text("E-mail powiadomień / Google", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = NeonB10,
                                        unfocusedBorderColor = BorderDark,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White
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
                                        colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text("ZAPISZ", fontSize = 10.sp, fontWeight = FontWeight.Black)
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
                                        fontWeight = FontWeight.Bold,
                                        color = if (userEmail != null) Color.White else TextSecondary
                                    )
                                    IconButton(
                                        onClick = {
                                            editEmailText = userEmail ?: ""
                                            isEditingEmail = true
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Text("✏️", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Switch account button
                    Button(
                        onClick = {
                            showProfileDialog = false
                            viewModel.logout()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonError.copy(alpha = 0.2f)),
                        border = BorderStroke(1.dp, NeonError),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Text("🔄 ZMIEŃ KONTO GOOGLE / WYLOGUJ", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProfileDialog = false }) {
                    Text("ZAMKNIJ", color = NeonB10, fontWeight = FontWeight.Black)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(16.dp)
        )
    }
}
