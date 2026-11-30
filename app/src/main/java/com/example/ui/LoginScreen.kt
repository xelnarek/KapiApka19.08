package com.example.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun LoginScreen(
    viewModel: AppViewModel = viewModel(),
    selectedModule: String = "PACZKI",
    onModuleSelected: (String) -> Unit = {}
) {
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

    val allowedUsers by viewModel.allowedUsers.collectAsState()
    val nonAdminUsers = remember(allowedUsers) {
        val list = allowedUsers.filter { !it.equals("Piotr", ignoreCase = true) }
        if (list.isEmpty()) listOf("Użytkownik", "Użytkownik2") else list
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DarkBackground,
                        DarkBackgroundElevated,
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
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            SurfaceDark,
                            DarkBackgroundElevated
                        )
                    )
                )
                .border(
                    BorderStroke(1.dp, SpecularBorderBrush),
                    RoundedCornerShape(24.dp)
                )
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            // App Emblem (High-Contrast Crisp Ring, Zero Muddy Drop-Shadow)
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(DarkBackground)
                    .border(2.dp, NeonB25.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.kapi_logo_1786182765079),
                    contentDescription = "Logo KapiKluska",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                        .clip(CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                "KapiKluska",
                color = TextPrimary,
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp
            )

            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .background(NeonB25.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                    .border(1.dp, NeonB25.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    "SYSTEM OPERACYJNY MAGAZYNU V10",
                    color = NeonB25,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                "WYBIERZ OBSZAR PRACY",
                color = TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(9.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onModuleSelected("PACZKI") },
                    modifier = Modifier.weight(1f).height(58.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedModule == "PACZKI") NeonB25.copy(alpha = 0.22f) else SurfaceVariantDark
                    ),
                    border = BorderStroke(1.dp, if (selectedModule == "PACZKI") NeonB25 else BorderDark)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("PACZKI", color = if (selectedModule == "PACZKI") NeonB25 else TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        Text("SKANOWANIE • AWB", color = TextMuted, fontSize = 8.sp)
                    }
                }
                Button(
                    onClick = { onModuleSelected("GATE") },
                    modifier = Modifier.weight(1f).height(58.dp),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedModule == "GATE") Color(0xFF43D6B5).copy(alpha = 0.18f) else SurfaceVariantDark
                    ),
                    border = BorderStroke(1.dp, if (selectedModule == "GATE") Color(0xFF43D6B5) else BorderDark)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("GATE", color = if (selectedModule == "GATE") Color(0xFF43D6B5) else TextPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        Text("AWIZACJE • PALETY", color = TextMuted, fontSize = 8.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Quick Operator Profiles Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "SZYBKI WYBÓR OPERATORA",
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(NeonZostaje, CircleShape)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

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
                        containerColor = NeonError.copy(alpha = 0.14f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, NeonError.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                tint = NeonError,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Admin Piotr", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Box(
                            modifier = Modifier
                                .background(NeonError.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("HASŁO", color = NeonError, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                        }
                    }
                }

                // Operator Profiles Dynamic List
                nonAdminUsers.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEachIndexed { index, opName ->
                            val opBorderColor = if (index % 2 == 0) NeonB25.copy(alpha = 0.5f) else NeonPaton.copy(alpha = 0.5f)
                            val opIconTint = if (index % 2 == 0) NeonB25 else NeonPaton
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        val err = viewModel.loginWithCredentials(opName, "")
                                        if (err != null) {
                                            errorMsg = err
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SurfaceVariantDark.copy(alpha = 0.7f)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, opBorderColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = opIconTint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        opName,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = BorderDark)
                Text(
                    "  LUB WŁASNY LOGIN  ",
                    color = TextMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = BorderDark)
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Login Operatora (np. Użytkownik, Imię)", color = TextSecondary, fontSize = 11.5.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonB25,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SurfaceInput,
                    unfocusedContainerColor = SurfaceInput.copy(alpha = 0.7f)
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Hasło (wymagane tylko dla Admina)", color = TextSecondary, fontSize = 11.5.sp) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonB25,
                    unfocusedBorderColor = BorderDark,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SurfaceInput,
                    unfocusedContainerColor = SurfaceInput.copy(alpha = 0.7f)
                )
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (errorMsg.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NeonError.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                        .border(1.dp, NeonError.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(errorMsg, color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (isLoading) {
                CircularProgressIndicator(color = NeonB25, modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                Spacer(modifier = Modifier.height(10.dp))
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
                colors = ButtonDefaults.buttonColors(containerColor = NeonB25),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    "ZALOGUJ DO SYSTEMU",
                    color = Color(0xFF04101A),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.5.sp,
                    letterSpacing = 0.8.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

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
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, BorderDark),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceInput.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = "Konto Google",
                        tint = NeonB25,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "ZALOGUJ PRZEZ KONTO GOOGLE",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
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
                    Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = NeonError, modifier = Modifier.size(20.dp))
                    Text("LOGOWANIE ADMINISTRATORA", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextPrimary)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Podaj hasło administratora dla konta Piotr:", fontSize = 12.sp, color = TextSecondary)
                    OutlinedTextField(
                        value = adminPassInput,
                        onValueChange = { adminPassInput = it },
                        label = { Text("Hasło Admina", color = TextSecondary) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = NeonError,
                            unfocusedBorderColor = BorderDark
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (adminPassError.isNotEmpty()) {
                        Text(adminPassError, color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                    Text("ANULUJ", color = TextSecondary)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(18.dp)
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
        val webClientId = context.getString(R.string.google_oauth_web_client_id).trim()
        if (webClientId.isBlank()) {
            onError("Brak konfiguracji Google Web Client ID.")
            return
        }

        val googleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val result = credentialManager.getCredential(context = context, request = request)
        val credential = result.credential

        if (credential is androidx.credentials.CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val idToken = googleIdTokenCredential.idToken
            val authCredential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = FirebaseAuth.getInstance().signInWithCredential(authCredential).await()
            val user = authResult.user
            if (user == null || user.isAnonymous) {
                onError("Logowanie Google nie utworzyło prawidłowej sesji.")
                return
            }
            onSuccess(
                user.displayName ?: googleIdTokenCredential.displayName,
                user.email ?: googleIdTokenCredential.id
            )
        } else {
            onError("Nieobsługiwany typ poświadczeń Google.")
        }
    } catch (_: GetCredentialCancellationException) {
        Log.w("Auth", "Sign-in cancelled")
        onError("Logowanie przez Google zostało anulowane.")
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Throwable) {
        Log.e("Auth", "Google sign-in failed", e)
        onError("Nie udało się zalogować przez Google: ${e.localizedMessage ?: "sprawdź połączenie"}")
    }
}
