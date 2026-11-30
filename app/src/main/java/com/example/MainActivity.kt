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
                            com.example.gate.GateScreen(onLogout = { appViewModel.logout() })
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


