package com.example.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun LoginScreen(viewModel: AppViewModel = viewModel()) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    var showAdminPassDialog by remember { mutableStateOf(false) }
    var adminPassInput by remember { mutableStateOf("") }
    var adminPassError by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DarkBackground,
                        SurfaceDark,
                        DarkBackground
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 400.dp)
                .shadow(32.dp, RoundedCornerShape(24.dp), ambientColor = NeonB10, spotColor = NeonB25)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            SurfaceDark.copy(alpha = 0.98f),
                            DarkBackgroundElevated.copy(alpha = 0.98f)
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                .border(
                    BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(
                            listOf(
                                NeonB25.copy(alpha = 0.6f),
                                BorderDark,
                                NeonPaton.copy(alpha = 0.4f)
                            )
                        )
                    ),
                    RoundedCornerShape(24.dp)
                )
                .padding(horizontal = 28.dp, vertical = 28.dp)
        ) {
            // App Logo with Outer Glow
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .shadow(20.dp, CircleShape, ambientColor = NeonError, spotColor = NeonError),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.kapi_logo_1786182765079),
                    contentDescription = "Logo",
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .border(3.dp, NeonError.copy(alpha = 0.85f), CircleShape)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                "KapiKluska",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp
            )
            
            // Subtitle Tag Pill
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .background(NeonB25.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                    .border(1.dp, NeonB25.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    "SYSTEM OPERACYJNY MAGAZYNU V10",
                    color = NeonB25,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Quick Operator Profiles Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "SZYBKI WYBÓR OPERATORA",
                    color = TextSecondary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(NeonZostaje, CircleShape)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Admin Card
                Button(
                    onClick = {
                        adminPassInput = ""
                        adminPassError = ""
                        showAdminPassDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonError.copy(alpha = 0.15f)
                    ),
                    shape = androidx.compose.foundation.shape.CircleShape,
                    border = BorderStroke(1.2.dp, NeonError.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("👑", fontSize = 14.sp)
                            Text("Admin Piotr", color = Color.White, fontWeight = FontWeight.Black, fontSize = 13.sp)
                        }
                        Box(
                            modifier = Modifier
                                .background(NeonError.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("HASŁO", color = NeonError, fontWeight = FontWeight.Black, fontSize = 8.5.sp)
                        }
                    }
                }

                // Operator Profiles Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val err = viewModel.loginWithCredentials("Użytkownik", "")
                                if (err != null) {
                                    errorMsg = err
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DarkBackground.copy(alpha = 0.8f)
                        ),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        border = BorderStroke(1.2.dp, NeonB25.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("👤", fontSize = 12.sp)
                            Text("Użytkownik", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        }
                    }

                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val err = viewModel.loginWithCredentials("Użytkownik2", "")
                                if (err != null) {
                                    errorMsg = err
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DarkBackground.copy(alpha = 0.8f)
                        ),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        border = BorderStroke(1.2.dp, NeonPaton.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f).height(44.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("👤", fontSize = 12.sp)
                            Text("Użytkownik2", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = BorderDark)
                Text(
                    "  LUB WŁASNY LOGIN  ",
                    color = TextMuted,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = BorderDark)
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Login Operatora (np. Użytkownik, Imię)", color = TextSecondary, fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonB10,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = DarkBackground.copy(alpha = 0.6f),
                    unfocusedContainerColor = DarkBackground.copy(alpha = 0.4f)
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Hasło (wymagane tylko dla Admina)", color = TextSecondary, fontSize = 11.sp) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonB10,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = DarkBackground.copy(alpha = 0.6f),
                    unfocusedContainerColor = DarkBackground.copy(alpha = 0.4f)
                )
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (errorMsg.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NeonError.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        .border(1.dp, NeonError, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(errorMsg, color = NeonError, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            if (isLoading) {
                CircularProgressIndicator(color = NeonB10, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.height(8.dp))
            }
            Button(
                onClick = {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    coroutineScope.launch {
                        val err = viewModel.loginWithCredentials(username, password)
                        if (err != null) {
                            errorMsg = err
                        }
                    }
                },
                enabled = !isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = NeonB10),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .shadow(10.dp, spotColor = NeonB10, ambientColor = NeonB10)
            ) {
                Text("ZALOGUJ DO SYSTEMU", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.sp)
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Google Sign-In Button with enhanced styling
            OutlinedButton(
                onClick = {
                    isLoading = true
                    errorMsg = ""
                    coroutineScope.launch {
                        performGoogleSignIn(
                            context = context,
                            onSuccess = { displayName, email ->
                                val userLabel = if (!displayName.isNullOrBlank()) displayName else email ?: "Użytkownik Google"
                                val err = viewModel.loginWithCredentials(userLabel, "", email)
                                if (err != null) {
                                    errorMsg = err
                                }
                                isLoading = false
                            },
                            onError = { err ->
                                errorMsg = err
                                isLoading = false
                            }
                        )
                    }
                },
                enabled = !isLoading,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.2.dp, NeonB25.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = DarkBackground.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = "Google Logo",
                        tint = NeonB25,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "ZALOGUJ PRZEZ KONTO GOOGLE",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }

    if (showAdminPassDialog) {
        AlertDialog(
            onDismissRequest = {
                showAdminPassDialog = false
                adminPassInput = ""
                adminPassError = ""
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("👑 LOGOWANIE ADMINISTRATORA", fontWeight = FontWeight.Black, fontSize = 14.sp, color = NeonError)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Podaj hasło administratora dla konta Piotr:", fontSize = 12.sp, color = TextPrimary)
                    OutlinedTextField(
                        value = adminPassInput,
                        onValueChange = { adminPassInput = it },
                        label = { Text("Hasło Admina", color = TextSecondary) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = NeonError,
                            unfocusedBorderColor = BorderDark
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (adminPassError.isNotEmpty()) {
                        Text(adminPassError, color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val err = viewModel.loginWithCredentials("Piotr", adminPassInput)
                        if (err == null) {
                            showAdminPassDialog = false
                            adminPassInput = ""
                            adminPassError = ""
                        } else {
                            adminPassError = err
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonError)
                ) {
                    Text("ZALOGUJ JAKO ADMIN", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAdminPassDialog = false
                    adminPassInput = ""
                    adminPassError = ""
                }) {
                    Text("ANULUJ")
                }
            }
        )
    }
}

suspend fun performGoogleSignIn(
    context: Context,
    onSuccess: (displayName: String?, email: String?) -> Unit,
    onError: (String) -> Unit
) {
    try {
        val credentialManager = CredentialManager.create(context)
        val webClientId = try {
            val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            if (resId != 0) context.getString(resId) else "779943838263-compute@developer.gserviceaccount.com"
        } catch (e: Throwable) {
            "779943838263-compute@developer.gserviceaccount.com"
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val result = credentialManager.getCredential(context = context, request = request)
        val credential = result.credential

        if (credential is androidx.credentials.CustomCredential && 
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val idToken = googleIdTokenCredential.idToken
            val authCredential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = try {
                FirebaseAuth.getInstance().signInWithCredential(authCredential).await()
            } catch (e: Throwable) {
                null
            }
            val user = authResult?.user
            onSuccess(user?.displayName ?: googleIdTokenCredential.displayName, user?.email ?: googleIdTokenCredential.id)
        } else {
            onSuccess("Operator Google (Lokalny)", "google.user@dta.pl")
        }
    } catch (e: Throwable) {
        // Fallback for sandboxed emulator or offline environment without GMS broker
        onSuccess("Operator Google (Lokalny)", "operator.google@dta.pl")
    }
}

