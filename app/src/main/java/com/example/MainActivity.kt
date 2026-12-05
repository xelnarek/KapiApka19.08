package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.gate.GateScreen
import com.example.ui.LoginScreen
import com.example.ui.MainScreen
import com.example.ui.attemptSilentGoogleSignIn
import com.example.ui.components.LabelPrintEditorDialog
import com.example.ui.components.ZebraPrinterConfigDialog
import com.example.ui.theme.KapiTheme
import com.example.ui.theme.configureAppCheck
import com.example.ui.theme.FirebaseAppBootstrap
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        appViewModel.onAppForegroundResume()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        FirebaseAppBootstrap.initialize(this)
        enableEdgeToEdge()
        setContent {
            KapiTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val context = LocalContext.current
                    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
                    val isLoggedIn by appViewModel.isLoggedIn.collectAsState()
                    var selectedModule by rememberSaveable { mutableStateOf(appViewModel.getSavedWorkspaceModule()) }
                    var hasExplicitlyLoggedOut by rememberSaveable { mutableStateOf(false) }

                    // Online-first & offline-resilient startup:
                    // 1) If a verified Google session already exists (including Xelnarek@gmail.com or employee Google account),
                    //    refresh token when online and enter the workspace automatically.
                    // 2) Otherwise attempt silent Google Sign-In via Credential Manager if authorized on device.
                    LaunchedEffect(Unit) {
                        if (!hasExplicitlyLoggedOut && !appViewModel.isExplicitlyLoggedOut()) {
                            val restored = appViewModel.restoreVerifiedGoogleSession(
                                forceTokenRefresh = true,
                                autoEnterIfLoggedOut = true
                            )
                            if (!restored) {
                                attemptSilentGoogleSignIn(
                                    context = context,
                                    onSuccess = { _, _ ->
                                        coroutineScope.launch {
                                            appViewModel.restoreVerifiedGoogleSession(
                                                forceTokenRefresh = true,
                                                autoEnterIfLoggedOut = true
                                            )
                                        }
                                    },
                                    onUnauthenticated = {
                                        // Stay cleanly on LoginScreen for first-time account selection
                                    }
                                )
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = if (isLoggedIn) selectedModule else "LOGIN",
                        transitionSpec = {
                            (fadeIn(tween(240)) + scaleIn(
                                initialScale = 0.985f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )) togetherWith fadeOut(tween(170))
                        },
                        label = "rootWorkspaceTransition"
                    ) { workspaceState ->
                        if (workspaceState != "LOGIN") {
                            if (workspaceState == "GATE") {
                            val gateRolesRev by appViewModel.gateRolesRevision.collectAsState()
                            val activeUser by appViewModel.activeUser.collectAsState()
                            val userEmail by appViewModel.userEmail.collectAsState()
                            val isAdmin by appViewModel.isAdminState.collectAsState()
                            val allowedUsers by appViewModel.allowedUsers.collectAsState()
                            val zebraConfig by appViewModel.zebraConfig.collectAsState()
                            val zebraTemplates by appViewModel.labelTemplates.collectAsState()
                            val activePrintDraft by appViewModel.activePrintDraft.collectAsState()
                            val showPrinterConfigDialog by appViewModel.showPrinterConfigDialog.collectAsState()
                            val printerStatus by appViewModel.printerStatus.collectAsState()
                            val audioEnabled by appViewModel.audioEnabled.collectAsState()
                            val activeUsersCount by appViewModel.activeUsersCount.collectAsState()
                            val isNetworkOnline by appViewModel.isNetworkOnline.collectAsState()
                            val cloudConnectionStatus by appViewModel.cloudConnectionStatus.collectAsState()
                            val onlineUsersList by appViewModel.onlineUsersList.collectAsState()

                            val usersList = remember(allowedUsers, activeUser) {
                                (allowedUsers + activeUser).distinct().sorted()
                            }
                            val assignments = remember(usersList, gateRolesRev, userEmail) {
                                usersList.associateWith { appViewModel.gateRolesFor(it) }
                            }
                            val canReceive = remember(activeUser, isAdmin, gateRolesRev, userEmail) {
                                isAdmin || appViewModel.canReceiveGate(activeUser)
                            }
                            val canDispatch = remember(activeUser, isAdmin, gateRolesRev, userEmail) {
                                isAdmin || appViewModel.canDispatchGate(activeUser)
                            }
                            val canManage = remember(activeUser, isAdmin, gateRolesRev, userEmail) {
                                isAdmin || appViewModel.canManageGate(activeUser)
                            }

                            GateScreen(
                                onLogout = {
                                    hasExplicitlyLoggedOut = true
                                    appViewModel.logout()
                                },
                                activeUser = activeUser,
                                isAdmin = isAdmin,
                                canReceive = canReceive,
                                canDispatch = canDispatch,
                                canManage = canManage,
                                users = usersList,
                                roleAssignments = assignments,
                                onAssignRoles = { user, roles -> appViewModel.assignGateRoles(user, roles) },
                                showStandaloneHeader = true,
                                activeUsersCount = activeUsersCount,
                                isNetworkOnline = isNetworkOnline,
                                cloudConnectionStatus = cloudConnectionStatus,
                                onlineUsers = onlineUsersList,
                                zebraIp = zebraConfig.ipAddress,
                                audioEnabled = audioEnabled,
                                onToggleAudio = { appViewModel.toggleAudio() },
                                onPlayTone = { kind -> appViewModel.playGateTone(kind) },
                                onSpeak = { text -> appViewModel.speak(text) },
                                onOpenPrinterConfig = { appViewModel.openPrinterConfigDialog() },
                                onPrintUnitLabel = { code, unitType, sector, weightKg, note ->
                                    appViewModel.openPrintEditorForGate(code, unitType, sector, weightKg, note)
                                },
                                onPrintDispatchManifest = { dispatch, dispatchUnits ->
                                    appViewModel.openPrintEditorForGateDispatch(dispatch, dispatchUnits)
                                },
                                onCloudAccountConnected = { email ->
                                    val trimmed = email?.trim().orEmpty()
                                    if (trimmed.contains("@")) {
                                        appViewModel.setUserEmail(trimmed)
                                        coroutineScope.launch {
                                            appViewModel.restoreVerifiedGoogleSession(
                                                forceTokenRefresh = false,
                                                autoEnterIfLoggedOut = false
                                            )
                                        }
                                    }
                                }
                            )

                            activePrintDraft?.let { draft ->
                                LabelPrintEditorDialog(
                                    draft = draft,
                                    templates = zebraTemplates,
                                    printerConfig = zebraConfig,
                                    connectionState = printerStatus,
                                    onUpdateDraft = { appViewModel.updatePrintDraft(it) },
                                    onApplyTemplate = { appViewModel.applyTemplateToDraft(it) },
                                    onSaveTemplate = { name -> appViewModel.saveCurrentDraftAsTemplate(name) },
                                    onDeleteTemplate = { id -> appViewModel.deleteLabelTemplate(id) },
                                    onOpenPrinterConfig = { appViewModel.openPrinterConfigDialog() },
                                    onPrint = { appViewModel.printCurrentLabelDraft() },
                                    onDismiss = { appViewModel.closePrintEditor() }
                                )
                            }

                            if (showPrinterConfigDialog) {
                                ZebraPrinterConfigDialog(
                                    config = zebraConfig,
                                    connectionState = printerStatus,
                                    onDismiss = { appViewModel.closePrinterConfigDialog() },
                                    onSaveConfig = { appViewModel.saveZebraConfig(it) },
                                    onAddProfile = { name, ip, port -> appViewModel.addZebraProfile(name, ip, port) },
                                    onSelectProfile = { appViewModel.selectZebraProfile(it) },
                                    onDeleteProfile = { appViewModel.deleteZebraProfile(it) },
                                    onTestConnection = { ip, port -> appViewModel.testZebraConnection(ip, port) },
                                    onPrintTestLabel = { cfg -> appViewModel.printTestZebraLabel(cfg) }
                                )
                            }
                        } else {
                            MainScreen(viewModel = appViewModel)
                        }
                    } else {
                        LoginScreen(
                            viewModel = appViewModel,
                            selectedModule = selectedModule,
                            onModuleSelected = {
                                selectedModule = it
                                appViewModel.setSavedWorkspaceModule(it)
                            }
                        )
                    }
                    }
                }
            }
        }
    }
}
