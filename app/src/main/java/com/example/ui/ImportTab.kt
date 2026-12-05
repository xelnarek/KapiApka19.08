package com.example.ui

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.OpenAiService
import com.example.ui.components.uhdAmbientBackdrop
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImportTab(viewModel: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stagingList by viewModel.stagingList.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val lastSyncSummary by viewModel.lastSyncSummary.collectAsState()
    val allowOpenAiFallback by viewModel.allowOpenAiVisionFallback.collectAsState()
    val openAiKey by viewModel.openAiKey.collectAsState()
    val openAiModel by viewModel.openAiModel.collectAsState()

    var pasteInput by remember { mutableStateOf("") }
    var importTarget by remember { mutableStateOf("auto") }
    var defaultStatus by remember { mutableStateOf("OCZEKIWANIE") }
    var visionFeedback by remember { mutableStateOf<String?>(null) }
    var visionBusy by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!allowOpenAiFallback || openAiKey.isBlank() || OpenAiService.isPlaceholderKey(openAiKey)) {
            visionFeedback = "Aby rozpoznać zdjęcie etykiet przez Vision AI, włącz opcję OpenAI Vision Fallback i podaj klucz API w zakładce RAPORT."
            return@rememberLauncherForActivityResult
        }
        visionBusy = true
        visionFeedback = "Analiza obrazu przez Vision AI..."
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Nie udało się odczytać wybranego obrazu.")
                    val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    OpenAiService.analyzeImageBase64(b64, openAiKey, openAiModel).getOrThrow()
                }
            }
            visionBusy = false
            res.onSuccess { items ->
                if (items.isEmpty()) {
                    visionFeedback = "Vision AI nie rozpoznał numerów AWB na zdjęciu."
                } else {
                    viewModel.addParsedImagePackages(items, defaultStatus)
                    visionFeedback = "Rozpoznano ${items.size} przesyłek i dodano do bufora."
                }
            }.onFailure { err ->
                visionFeedback = "Błąd Vision AI: ${err.localizedMessage ?: "nieznany"}"
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .uhdAmbientBackdrop()
            .padding(horizontal = 12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "import_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .uhdGlassSurface(shape = RoundedCornerShape(16.dp), accentColor = NeonB25, highlighted = true)
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("SMART PASTE, POCZTA IMAP I BUFOR STAGING", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to "AUTO", "awb" to "LISTA AWB", "sector" to "SEKTORY").forEach { (key, lbl) ->
                            FilterChip(
                                selected = importTarget == key,
                                onClick = { importTarget = key },
                                label = { Text(lbl, fontSize = 10.5.sp) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("OCZEKIWANIE" to "OCZEKIWANIE", "ZOSTAJE" to "ZOSTAJE").forEach { (st, lbl) ->
                            FilterChip(
                                selected = defaultStatus == st,
                                onClick = { defaultStatus = st },
                                label = { Text(lbl, fontSize = 10.5.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = pasteInput,
                        onValueChange = { pasteInput = it },
                        label = { Text("Wklej tekst z maila / Excela / CSV (AWB;colli;waga;sektor)", fontSize = 11.sp) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("import_smart_paste_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (pasteInput.isNotBlank()) {
                                    viewModel.parseSmartPaste(pasteInput, importTarget, defaultStatus)
                                    pasteInput = ""
                                }
                            },
                            enabled = pasteInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("import_parse_paste_button")
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("DODAJ DO BUFORA", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }

                        OutlinedButton(
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = !visionBusy,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = "Skanuj list/etykietę z galerii", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("FOTO AI", fontSize = 11.sp)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.syncFromInbox(directToDb = false, defaultStatus = defaultStatus) },
                            enabled = !isSyncing,
                            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.55f)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Email, contentDescription = null, tint = NeonB25, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSyncing) "POBIERANIE..." else "POBIERZ Z POCZTY IMAP", fontSize = 11.sp, color = NeonB25)
                        }
                    }

                    if (!visionFeedback.isNullOrBlank()) {
                        Text(visionFeedback.orEmpty(), color = NeonPaton, fontSize = 11.sp)
                    }
                    if (!lastSyncSummary.isNullOrBlank()) {
                        Text(lastSyncSummary.orEmpty(), color = TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        if (stagingList.isNotEmpty()) {
            item(key = "staging_bulk_actions") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .uhdGlassSurface(shape = RoundedCornerShape(14.dp), accentColor = NeonZostaje)
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("BUFOR PRZYJĘĆ (${stagingList.size})", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.setAllStagingStatus("OCZEKIWANIE") },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("WSZYSTKIE: OCZEK.", fontSize = 10.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.setAllStagingStatus("ZOSTAJE") },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("WSZYSTKIE: ZOSTAJE", fontSize = 10.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.acceptAllStaging() },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("import_accept_all_button")
                            ) {
                                Icon(Icons.Filled.PlaylistAddCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ZATWIERDŹ CAŁY BUFOR", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.clearStaging() },
                                border = BorderStroke(1.dp, NeonError.copy(alpha = 0.6f)),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "Wyczyść bufor", tint = NeonError, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            items(stagingList, key = { "${it.id}_${it.flowStatus}" }) { item ->
                val needsReview = item.flowStatus == "WYMAGA POTWIERDZENIA" || item.status == "review"
                val accent = if (needsReview) NeonWc else NeonB25
                Surface(
                    color = SurfaceDark,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                item.awb,
                                color = TextPrimary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(item.flowStatus, color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Sektor: ${item.dest} • Colli: ${item.colli ?: 1} • Waga: ${item.weight ?: "—"} kg",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                        if (item.issues.isNotEmpty()) {
                            Text(item.issues.joinToString("; "), color = NeonWc, fontSize = 10.5.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.toggleStagingItemStatus(item.id) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("ZMIEŃ STATUS", fontSize = 10.sp)
                            }
                            Button(
                                onClick = { viewModel.acceptStagingItem(item.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ZATWIERDŹ", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(
                                onClick = { viewModel.rejectStagingItem(item.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Odrzuć wpis", tint = NeonError)
                            }
                        }
                    }
                }
            }
        }
    }
}
