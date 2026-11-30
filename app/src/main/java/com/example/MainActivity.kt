package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.gate.GateScreen
import com.example.ui.LoginScreen
import com.example.ui.MainScreen
import com.example.ui.components.LabelPrintEditorDialog
import com.example.ui.components.ZebraPrinterConfigDialog
import com.example.ui.theme.KapiTheme
import com.example.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseAppBootstrap.initialize(this)
        enableEdgeToEdge()
        setContent {
            KapiTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val isLoggedIn by appViewModel.isLoggedIn.collectAsState()
                    var selectedModule by rememberSaveable { mutableStateOf("PACZKI") }

                    if (isLoggedIn) {
                        if (selectedModule == "GATE") {
                            val gateRolesRev by appViewModel.gateRolesRevision.collectAsState()
                            val activeUser by appViewModel.activeUser.collectAsState()
                            val isAdmin by appViewModel.isAdminState.collectAsState()
                            val allowedUsers by appViewModel.allowedUsers.collectAsState()
                            val zebraConfig by appViewModel.zebraConfig.collectAsState()
                            val zebraTemplates by appViewModel.labelTemplates.collectAsState()
                            val activePrintDraft by appViewModel.activePrintDraft.collectAsState()
                            val showPrinterConfigDialog by appViewModel.showPrinterConfigDialog.collectAsState()
                            val printerStatus by appViewModel.printerStatus.collectAsState()

                            val usersList = remember(allowedUsers, activeUser) {
                                (allowedUsers + activeUser).distinct().sorted()
                            }
                            val assignments = remember(usersList, gateRolesRev) {
                                usersList.associateWith { appViewModel.gateRolesFor(it) }
                            }
                            val canReceive = remember(activeUser, isAdmin, gateRolesRev) {
                                isAdmin || appViewModel.canReceiveGate(activeUser)
                            }
                            val canDispatch = remember(activeUser, isAdmin, gateRolesRev) {
                                isAdmin || appViewModel.canDispatchGate(activeUser)
                            }
                            val canManage = remember(activeUser, isAdmin, gateRolesRev) {
                                isAdmin || appViewModel.canManageGate(activeUser)
                            }

                            GateScreen(
                                onLogout = { appViewModel.logout() },
                                activeUser = activeUser,
                                isAdmin = isAdmin,
                                canReceive = canReceive,
                                canDispatch = canDispatch,
                                canManage = canManage,
                                users = usersList,
                                roleAssignments = assignments,
                                onAssignRoles = { user, roles -> appViewModel.assignGateRoles(user, roles) },
                                showStandaloneHeader = true,
                                zebraIp = zebraConfig.ipAddress,
                                onOpenPrinterConfig = { appViewModel.openPrinterConfigDialog() },
                                onPrintUnitLabel = { code, unitType, sector, weightKg, note ->
                                    appViewModel.openPrintEditorForGate(code, unitType, sector, weightKg, note)
                                },
                                onPrintDispatchManifest = { dispatch, dispatchUnits ->
                                    appViewModel.openPrintEditorForGateDispatch(dispatch, dispatchUnits)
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
                            onModuleSelected = { selectedModule = it }
                        )
                    }
                }
            }
        }
    }
}
