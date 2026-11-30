package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.LoginScreen
import com.example.ui.MainScreen
import com.example.ui.theme.KapiTheme
import com.example.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KapiTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val isLoggedIn by appViewModel.isLoggedIn.collectAsState()
                    var selectedModule by rememberSaveable { mutableStateOf("PACZKI") }

                    if (isLoggedIn) {
                        if (selectedModule == "GATE") {
                            if (appViewModel.hasGateAccess()) {
                                com.example.gate.GateScreen(
                                    onLogout = { appViewModel.logout() },
                                    activeUser = appViewModel.activeUser.value,
                                    isAdmin = appViewModel.isAdmin(),
                                    canReceive = appViewModel.canReceiveGate(),
                                    canDispatch = appViewModel.canDispatchGate(),
                                    canManage = appViewModel.canManageGate(),
                                    users = (appViewModel.allowedUsers.value + appViewModel.activeUser.value).distinct().sorted(),
                                    roleAssignments = (appViewModel.allowedUsers.value + appViewModel.activeUser.value).associateWith { appViewModel.gateRolesFor(it) },
                                    onAssignRoles = { user, roles -> appViewModel.assignGateRoles(user, roles) }
                                )
                            } else {
                                androidx.compose.foundation.layout.Column(
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
                                ) {
                                    androidx.compose.material3.Text("BRAK UPRAWNIEŃ DO MODUŁU GATE")
                                    androidx.compose.material3.Text("Poproś administratora o przypisanie roli przyjęcia, wydania lub kierownika.")
                                    androidx.compose.material3.Button(onClick = { appViewModel.logout() }) {
                                        androidx.compose.material3.Text("WRÓĆ DO LOGOWANIA")
                                    }
                                }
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


