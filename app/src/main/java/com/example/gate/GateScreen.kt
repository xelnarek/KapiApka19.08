package com.example.gate

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val GATE_BG = Color(0xFF0B1118)
private val GATE_CARD = Color(0xFF151F2B)
private val GATE_ACCENT = Color(0xFF43D6B5)
private val GATE_TEXT = Color(0xFFE8F0F6)
private val GATE_MUTED = Color(0xFF9BAAB8)

@Composable
fun GateScreen(
    onLogout: () -> Unit = {},
    activeUser: String = "Użytkownik",
    isAdmin: Boolean = false,
    canReceive: Boolean = false,
    canDispatch: Boolean = false,
    canManage: Boolean = false,
    users: List<String> = emptyList(),
    roleAssignments: Map<String, Set<String>> = emptyMap(),
    onAssignRoles: (String, Set<String>) -> Boolean = { _, _ -> false }
) {
    val context = LocalContext.current
    val store = remember(context) { GateStore(context) }
    val scope = rememberCoroutineScope()
    var deliveries by remember { mutableStateOf(emptyList<GateDelivery>()) }
    var selected by remember { mutableStateOf<GateDelivery?>(null) }
    var units by remember { mutableStateOf(emptyList<GateUnit>()) }
    var kind by remember { mutableStateOf(GateDeliveryKind.IMPORT) }
    var reference by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var planned by remember { mutableStateOf("0") }
    var weight by remember { mutableStateOf("") }
    var alley by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var unitType by remember { mutableStateOf("PALETA") }
    var length by remember { mutableStateOf("") }
    var width by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var dispatchRef by remember { mutableStateOf("") }
    var vehicle by remember { mutableStateOf("") }
    var dispatchCodes by remember { mutableStateOf("") }
    var activeDispatch by remember { mutableStateOf<String?>(null) }
    var loadCode by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("GATE gotowy — osobny lokalny rejestr operacyjny.") }
    var busy by remember { mutableStateOf(false) }
    var ramp by remember { mutableStateOf("") }
    var photos by remember { mutableStateOf(emptyList<GatePhoto>()) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(emptyList<GateUnit>()) }
    var auditEvents by remember { mutableStateOf(emptyList<GateAuditEvent>()) }
    var dispatches by remember { mutableStateOf(emptyList<GateDispatch>()) }
    var selectedReopenDispatch by remember { mutableStateOf<GateDispatch?>(null) }
    var reopenReason by remember { mutableStateOf("") }
    var reopenHistory by remember { mutableStateOf(emptyList<GateDispatchReopenEvent>()) }
    var allReopenHistory by remember { mutableStateOf(emptyList<GateDispatchReopenEvent>()) }
    var roleAssignmentsLocal by remember { mutableStateOf(roleAssignments) }
    var roleUser by remember(users) { mutableStateOf(users.firstOrNull().orEmpty()) }
    var roleReceive by remember(roleUser, roleAssignmentsLocal) { mutableStateOf("RECEIVING" in roleAssignmentsLocal[roleUser].orEmpty()) }
    var roleDispatch by remember(roleUser, roleAssignmentsLocal) { mutableStateOf("DISPATCH" in roleAssignmentsLocal[roleUser].orEmpty()) }
    var roleManager by remember(roleUser, roleAssignmentsLocal) { mutableStateOf("MANAGER" in roleAssignmentsLocal[roleUser].orEmpty()) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val deliveryId = selected?.id
        if (uri != null && deliveryId != null) {
            scope.launch {
                busy = true
                val result = withContext(Dispatchers.IO) {
                    val relativePath = copyGatePhotoToPrivateStorage(context, uri)
                    if (relativePath == null) GateResult.Error("Nie udało się skopiować zdjęcia do pamięci aplikacji.")
                    else store.addDeliveryPhoto(deliveryId, relativePath, uri.lastPathSegment ?: "Zdjęcie dostawy")
                }
                busy = false
                when (result) {
                    is GateResult.Success -> message = "Dodano zdjęcie do dokumentacji dostawy."
                    is GateResult.Error -> message = result.message
                }
                photos = withContext(Dispatchers.IO) { store.listDeliveryPhotos(deliveryId) }
                auditEvents = withContext(Dispatchers.IO) { store.listAudit() }
            }
        }
    }

    fun refresh() {
        scope.launch {
            deliveries = withContext(Dispatchers.IO) { store.listDeliveries() }
            val current = selected
            units = if (current == null) emptyList() else withContext(Dispatchers.IO) { store.listUnits(current.id) }
            photos = if (current == null) emptyList() else withContext(Dispatchers.IO) { store.listDeliveryPhotos(current.id) }
            auditEvents = withContext(Dispatchers.IO) { store.listAudit() }
            dispatches = withContext(Dispatchers.IO) { store.listDispatches() }
            allReopenHistory = withContext(Dispatchers.IO) { store.listRecentDispatchReopenHistory() }
            selected = current?.let { old -> deliveries.firstOrNull { it.id == old.id } }
        }
    }
    LaunchedEffect(Unit) { refresh() }

    MaterialTheme(colorScheme = darkColorScheme(primary = GATE_ACCENT, background = GATE_BG, surface = GATE_CARD, onPrimary = GATE_BG, onBackground = GATE_TEXT, onSurface = GATE_TEXT)) {
        Column(Modifier.fillMaxSize().background(GATE_BG).padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("GATE / BRAMA", style = MaterialTheme.typography.titleLarge, color = GATE_TEXT, fontWeight = FontWeight.Black)
                    Text("DOSTAWY • KODY E-BRAMY • WYDANIA • ZAŁADUNEK", color = GATE_ACCENT, style = MaterialTheme.typography.labelSmall)
                    Text("Operator: $activeUser • " + when {
                        isAdmin -> "ADMINISTRATOR"
                        canManage -> "KIEROWNIK"
                        canReceive && canDispatch -> "PRZYJĘCIE + WYDANIE"
                        canReceive -> "PRZYJĘCIE"
                        else -> "WYDANIE"
                    }, color = GATE_MUTED, style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onLogout, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("WYLOGUJ", color = GATE_ACCENT, style = MaterialTheme.typography.labelMedium)
                }
            }
            Text(message, color = GATE_MUTED, style = MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (canReceive) item {
                    GatePanel("01 / NOWA AWIZACJA") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GateChoice("IMPORT", kind == GateDeliveryKind.IMPORT, Modifier.weight(1f)) { kind = GateDeliveryKind.IMPORT }
                            GateChoice("EXPORT", kind == GateDeliveryKind.EXPORT, Modifier.weight(1f)) { kind = GateDeliveryKind.EXPORT }
                        }
                        GateField(reference, { reference = it }, "Numer awizacji / referencja")
                        GateField(supplier, { supplier = it }, "Dostawca / kontrahent")
                        GateField(planned, { planned = it.filter(Char::isDigit) }, "Planowana liczba jednostek")
                        GateField(weight, { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, "Waga całkowita dostawy (kg)")
                        GateField(alley, { alley = it }, "Alejka / strefa tymczasowa")
                        Button(enabled = !busy && reference.isNotBlank() && alley.isNotBlank(), onClick = {
                            busy = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    store.createDelivery(reference, kind, supplier, planned.toIntOrNull() ?: 0, weight.replace(',', '.').toDoubleOrNull(), alley, "")
                                }
                                busy = false
                                when (result) {
                                    is GateResult.Success -> { message = "Zapisano awizację " + result.value.reference; reference = ""; supplier = ""; planned = "0"; weight = ""; alley = ""; refresh() }
                                    is GateResult.Error -> message = result.message
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("ZAPISZ AWIZACJĘ") }
                    }
                }
                item {
                    GatePanel("02 / DOSTAWY — " + deliveries.size) {
                        if (deliveries.isEmpty()) Text("Brak dostaw.", color = GATE_MUTED)
                        deliveries.forEach { d ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).border(1.dp, if (selected?.id == d.id) GATE_ACCENT else Color(0xFF405064), RoundedCornerShape(9.dp)).clickable {
                                selected = d
                                scope.launch { units = withContext(Dispatchers.IO) { store.listUnits(d.id) } }
                            }.padding(9.dp)) {
                                Text(d.kind.name + " • " + d.reference, color = GATE_ACCENT, fontWeight = FontWeight.Bold)
                                Text(d.supplier + " | Strefa: " + d.alley, color = GATE_MUTED, style = MaterialTheme.typography.bodySmall)
                                Text("Rzeczywiste: " + d.actualUnits + " / Plan: " + d.plannedUnits + " | Waga: " + (d.grossWeightKg?.toString() ?: "—") + " kg", color = GATE_TEXT, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                item {
                    GatePanel("03 / WYSZUKIWARKA KODÓW E-BRAMY") {
                        GateField(searchQuery, { searchQuery = it }, "Szukaj kodu E-Bramy lub numeru awizacji")
                        Button(enabled = searchQuery.isNotBlank(), onClick = {
                            scope.launch { searchResults = withContext(Dispatchers.IO) { store.searchUnits(searchQuery) } }
                        }, modifier = Modifier.fillMaxWidth()) { Text("SZUKAJ W CAŁYM REJESTRZE") }
                        searchResults.forEach { found ->
                            Column(Modifier.fillMaxWidth().clickable {
                                selected = deliveries.firstOrNull { it.id == found.deliveryId }
                                scope.launch {
                                    units = withContext(Dispatchers.IO) { store.listUnits(found.deliveryId) }
                                    photos = withContext(Dispatchers.IO) { store.listDeliveryPhotos(found.deliveryId) }
                                }
                            }.padding(vertical = 5.dp)) {
                                Text(found.externalCode + " • " + found.unitType + " • " + found.state.name, color = GATE_TEXT)
                                Text("Otwórz dostawę: " + (deliveries.firstOrNull { it.id == found.deliveryId }?.reference ?: found.deliveryId), color = GATE_MUTED, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if (canReceive && selected != null) item {
                    GatePanel("04 / PRZYJAZD, RAMPA I ZDJĘCIA — " + selected!!.reference) {
                        Text(if (selected!!.arrivedAt == null) "Przyjazd niepotwierdzony" else "Przyjazd potwierdzony • rampa: " + (selected!!.ramp ?: "—"), color = if (selected!!.arrivedAt == null) GATE_MUTED else GATE_ACCENT)
                        GateField(ramp, { ramp = it }, "Numer rampy")
                        Button(enabled = !busy && ramp.isNotBlank() && selected!!.arrivedAt == null, onClick = {
                            val deliveryId = selected!!.id
                            busy = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) { store.confirmArrival(deliveryId, ramp) }
                                busy = false
                                when (result) {
                                    is GateResult.Success -> { message = "Potwierdzono przyjazd. Rampa: " + ramp; ramp = ""; refresh() }
                                    is GateResult.Error -> message = result.message
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("POTWIERDŹ PRZYJAZD") }
                        OutlinedButton(enabled = selected!!.arrivedAt != null, onClick = { photoPicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                            Text("DODAJ ZDJĘCIE DOSTAWY")
                        }
                        photos.forEach { photo ->
                            Text("• " + photo.displayName, color = GATE_MUTED, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (canReceive && selected != null) item {
                    GatePanel("03 / JEDNOSTKI — " + selected!!.reference) {
                        Text("Rejestrujemy wyłącznie istniejące kody E-Bramy. Jeden kod = jedna paleta albo jeden karton.", color = GATE_MUTED, style = MaterialTheme.typography.bodySmall)
                        GateField(code, { code = it }, "Skan / kod E-Bramy")
                        GateField(unitType, { unitType = it }, "Typ jednostki")
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            GateField(length, { length = it }, "Dł. cm", Modifier.weight(1f))
                            GateField(width, { width = it }, "Szer. cm", Modifier.weight(1f))
                            GateField(height, { height = it }, "Wys. cm", Modifier.weight(1f))
                        }
                        Button(enabled = !busy && code.isNotBlank(), onClick = {
                            val deliveryId = selected!!.id
                            busy = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    store.addUnit(deliveryId, code, unitType, length.replace(',', '.').toDoubleOrNull(), width.replace(',', '.').toDoubleOrNull(), height.replace(',', '.').toDoubleOrNull())
                                }
                                busy = false
                                when (result) {
                                    is GateResult.Success -> { message = "Dodano kod " + result.value.externalCode; code = ""; length = ""; width = ""; height = ""; refresh() }
                                    is GateResult.Error -> message = result.message
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("DODAJ ZESKANOWANĄ JEDNOSTKĘ") }
                        units.forEach { u ->
                            Text(u.externalCode + " • " + u.unitType + " • " + u.state.name, color = GATE_TEXT, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (canDispatch) item {
                    GatePanel("04 / WYDANIE I ZAŁADUNEK") {
                        GateField(dispatchRef, { dispatchRef = it }, "Numer wydania")
                        GateField(vehicle, { vehicle = it }, "Pojazd / kontener")
                        GateField(dispatchCodes, { dispatchCodes = it }, "Kody E-Bramy do wydania — oddziel przecinkiem")
                        Button(enabled = !busy && dispatchRef.isNotBlank() && vehicle.isNotBlank() && dispatchCodes.isNotBlank(), onClick = {
                            busy = true
                            scope.launch {
                                val result = withContext(Dispatchers.IO) { store.createDispatch(dispatchRef, vehicle, "", dispatchCodes.split(',')) }
                                busy = false
                                when (result) {
                                    is GateResult.Success -> { activeDispatch = result.value.id; message = "Wydanie utworzone. Jednostek: " + result.value.unitCount; dispatchCodes = "" }
                                    is GateResult.Error -> message = result.message
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("UTWÓRZ WYDANIE") }
                        if (activeDispatch != null) {
                            GateField(loadCode, { loadCode = it }, "Skanuj kod podczas załadunku")
                            Button(onClick = {
                                busy = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) { store.scanForDispatch(activeDispatch!!, loadCode) }
                                    busy = false
                                    when (result) {
                                        is GateResult.Success -> { message = "Potwierdzono załadunek: " + result.value.externalCode; loadCode = "" }
                                        is GateResult.Error -> message = result.message
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("POTWIERDŹ SKAN ZAŁADUNKU") }
                            OutlinedButton(onClick = {
                                busy = true
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) { store.completeDispatch(activeDispatch!!) }
                                    busy = false
                                    when (result) {
                                        is GateResult.Success -> { message = "Wydanie zamknięte — wszystkie jednostki zeskanowane."; activeDispatch = null; dispatchRef = ""; vehicle = "" }
                                        is GateResult.Error -> message = result.message
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("ZAMKNIJ WYDANIE") }
                        }
                    }
                }
                if (canManage) item {
                    GatePanel("05 / KONTROLA KIEROWNIKA — PONOWNE OTWARCIE WYDANIA") {
                        Text("Ponowne otwarcie resetuje potwierdzenia skanów załadunku. Wszystkie jednostki danego wydania trzeba zeskanować ponownie. Powód i osoba kierownika zostaną zapisane w historii.", color = GATE_MUTED, style = MaterialTheme.typography.bodySmall)
                        val closedDispatches = dispatches.filter { it.completedAt != null }
                        if (closedDispatches.isEmpty()) Text("Brak zamkniętych wydań.", color = GATE_MUTED)
                        closedDispatches.forEach { dispatch ->
                            GateChoice(
                                dispatch.reference + " • " + dispatch.loadedCount + "/" + dispatch.unitCount,
                                selectedReopenDispatch?.id == dispatch.id,
                                Modifier.fillMaxWidth()
                            ) {
                                selectedReopenDispatch = dispatch
                                reopenReason = ""
                                scope.launch { reopenHistory = withContext(Dispatchers.IO) { store.listDispatchReopenHistory(dispatch.id) } }
                            }
                        }
                        if (selectedReopenDispatch != null) {
                            GateField(reopenReason, { reopenReason = it }, "Powód ponownego otwarcia")
                            Button(
                                enabled = !busy && reopenReason.trim().length >= 8,
                                onClick = {
                                    val dispatchId = selectedReopenDispatch!!.id
                                    busy = true
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            store.reopenDispatch(dispatchId, reopenReason, activeUser)
                                        }
                                        busy = false
                                        when (result) {
                                            is GateResult.Success -> {
                                                activeDispatch = dispatchId
                                                message = "Wydanie ponownie otwarte. Wymagane ponowne skanowanie wszystkich jednostek."
                                                selectedReopenDispatch = null
                                                reopenReason = ""
                                                refresh()
                                            }
                                            is GateResult.Error -> message = result.message
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("OTWÓRZ PONOWNIE JAKO KIEROWNIK") }
                            reopenHistory.forEach { event ->
                                Text(
                                    event.reopenedBy + " • " + event.reason + " • " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(event.reopenedAt)),
                                    color = GATE_MUTED,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        if (allReopenHistory.isNotEmpty()) {
                            Divider(color = Color(0xFF405064))
                            Text("HISTORIA PONOWNYCH OTWARĆ", color = GATE_ACCENT, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                            allReopenHistory.forEach { event ->
                                Text(
                                    "Wydanie " + event.dispatchId.take(8) + " • " + event.reopenedBy + " • " + event.reason + " • " +
                                        java.text.DateFormat.getDateTimeInstance().format(java.util.Date(event.reopenedAt)),
                                    color = GATE_MUTED,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                if (isAdmin) item {
                    GatePanel("06 / ADMINISTRACJA RÓL GATE") {
                        Text("Przypisuj dostęp niezależnie od uprawnień do części paczkowej. Zmiany zapisują się lokalnie na tym urządzeniu.", color = GATE_MUTED, style = MaterialTheme.typography.bodySmall)
                        users.forEach { user ->
                            GateChoice(user, roleUser == user, Modifier.fillMaxWidth()) { roleUser = user }
                        }
                        if (roleUser.isNotBlank()) {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Checkbox(checked = roleReceive, onCheckedChange = { roleReceive = it })
                                Text("PRZYJĘCIE", color = GATE_TEXT)
                            }
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Checkbox(checked = roleDispatch, onCheckedChange = { roleDispatch = it })
                                Text("WYDANIE / ZAŁADUNEK", color = GATE_TEXT)
                            }
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Checkbox(checked = roleManager, onCheckedChange = { roleManager = it })
                                Text("KIEROWNIK (pełne uprawnienia GATE)", color = GATE_TEXT)
                            }
                            Button(
                                onClick = {
                                    val roles = buildSet {
                                        if (roleReceive) add("RECEIVING")
                                        if (roleDispatch) add("DISPATCH")
                                        if (roleManager) add("MANAGER")
                                    }
                                    message = if (onAssignRoles(roleUser, roles)) {
                                        roleAssignmentsLocal = roleAssignmentsLocal + (roleUser to roles)
                                        "Zapisano role GATE dla: $roleUser"
                                    } else {
                                        "Nie udało się zapisać ról GATE."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("ZAPISZ UPRAWNIENIA") }
                        }
                    }
                }
            }
            GatePanel("07 / DZIENNIK OPERACYJNY — ostatnie zdarzenia") {
                if (auditEvents.isEmpty()) Text("Brak zarejestrowanych zdarzeń.", color = GATE_MUTED)
                auditEvents.take(15).forEach { event ->
                    Text(event.action + " • " + event.details, color = GATE_TEXT, style = MaterialTheme.typography.bodySmall)
                }
            }
            Text("GATE LOCAL • zdjęcia w pamięci prywatnej aplikacji • brak zapisu do baz KapiKluska / T1.", color = GATE_MUTED, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun GatePanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(GATE_CARD, RoundedCornerShape(13.dp)).border(1.dp, Color(0xFF2C3B4B), RoundedCornerShape(13.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, color = GATE_ACCENT, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        content()
    }
}

@Composable
private fun GateField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, onValueChange, modifier = modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = GATE_ACCENT, unfocusedBorderColor = Color(0xFF405064), focusedTextColor = GATE_TEXT, unfocusedTextColor = GATE_TEXT))
}

@Composable
private fun GateChoice(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = modifier.background(if (selected) GATE_ACCENT.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(8.dp)).border(1.dp, if (selected) GATE_ACCENT else Color(0xFF405064), RoundedCornerShape(8.dp))) {
        Text(label, color = if (selected) GATE_ACCENT else GATE_MUTED, fontWeight = FontWeight.Bold)
    }
}
