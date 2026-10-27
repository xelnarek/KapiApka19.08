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

                    if (isLoggedIn) {
                        MainScreen(viewModel = appViewModel)
                    } else {
                        LoginScreen(viewModel = appViewModel)
                    }
                }
            }
        }
    }
}


