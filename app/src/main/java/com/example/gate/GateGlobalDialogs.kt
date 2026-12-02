package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.components.uhdGlassSurface
import com.example.ui.theme.*

private data class AdrPreset(
    val label: String,
    val unCode: String,
    val adrClass: String,
    val packingGroup: String
)

private val ADR_PRESETS = listOf(
    AdrPreset("UN 3481 • Li-Ion (C:9, P:II)", "3481", "9", "II"),
    AdrPreset("UN 1263 • Farby (C:3, P:II)", "1263", "3", "II"),
    AdrPreset("UN 1950 • Aerozole (C:2.1)", "1950", "2.1", ""),
    AdrPreset("UN 3082 • Środow. (C:9, P:III)", "3082", "9", "III"),
    AdrPreset("UN 1993 • Ciecz palna (C:3, P:III)", "1993", "3", "III")
)

@Composable
internal fun GateEditDossierDialog(
    delivery: GateDelivery,
    onDismiss: () -> Unit,
    onSave: (
        principal: String,
        bookingRef: String,
        fileHbl: String,
        shipper: String,
        consignee: String,
        etd: String,
        originKind: String,
        sealNumbers: String,
        supplier: String,
        plannedUnits: Int,
        grossWeightKg: Double?,
        notes: String
    ) -> Unit
) {
    var principal by remember(delivery.id) { mutableStateOf(delivery.principal) }
    var bookingRef by remember(delivery.id) { mutableStateOf(delivery.bookingRef) }
    var fileHbl by remember(delivery.id) { mutableStateOf(delivery.fileHbl) }
    var shipper by remember(delivery.id) { mutableStateOf(delivery.shipper) }
    var consignee by remember(delivery.id) { mutableStateOf(delivery.consignee) }
    var etd by remember(delivery.id) { mutableStateOf(delivery.etd) }
    var originKind by remember(delivery.id) { mutableStateOf(delivery.originKind.ifBlank { "PIERWOTNE" }) }
    var sealNumbers by remember(delivery.id) { mutableStateOf(delivery.sealNumbers) }
    var supplier by remember(delivery.id) { mutableStateOf(delivery.supplier) }
    var plannedUnits by remember(delivery.id) { mutableStateOf(delivery.plannedUnits.toString()) }
    var grossWeight by remember(delivery.id) { mutableStateOf(delivery.grossWeightKg?.toString().orEmpty()) }
    var notes by remember(delivery.id) { mutableStateOf(delivery.notes) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .uhdGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    accentColor = NeonZostaje,
                    borderWidth = 1.dp
                )
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("KARTOTEKA PRZESYŁKI CFS", color = NeonZostaje, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                        Text(delivery.reference, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Zamknij", tint = TextPrimary)
                    }
                }

                GateTextField(principal, { principal = it }, "Zleceniodawca (Spedycja / Klient)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(bookingRef, { bookingRef = it }, "Booking", Modifier.weight(1f))
                    GateTextField(fileHbl, { fileHbl = it }, "File / HBL", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(shipper, { shipper = it }, "Nadawca", Modifier.weight(1f))
                    GateTextField(consignee, { consignee = it }, "Odbiorca", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(etd, { etd = it }, "ETD (np. 2026-12-05)", Modifier.weight(1f))
                    GateTextField(sealNumbers, { sealNumbers = it }, "Plomby (oddziel przecinkiem)", Modifier.weight(1f))
                }
                Text("Pochodzenie przesyłki:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton("PIERWOTNE", originKind == "PIERWOTNE", Modifier.weight(1f), NeonZostaje) { originKind = "PIERWOTNE" }
                    GateChoiceButton("OBCE", originKind == "OBCE", Modifier.weight(1f), NeonB25) { originKind = "OBCE" }
                }
                GateTextField(supplier, { supplier = it }, "Przewoźnik / Transport")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(
                        value = plannedUnits,
                        onValueChange = { plannedUnits = it.filter(Char::isDigit) },
                        label = "Deklarowana ilość (szt.)",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    GateTextField(
                        value = grossWeight,
                        onValueChange = { grossWeight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = "Deklarowana waga (kg)",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
                GateTextField(notes, { notes = it }, "Uwagi operacyjne", singleLine = false)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("ANULUJ", color = TextMuted, fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = {
                            onSave(
                                principal,
                                bookingRef,
                                fileHbl,
                                shipper,
                                consignee,
                                etd,
                                originKind,
                                sealNumbers,
                                supplier,
                                plannedUnits.toIntOrNull() ?: 0,
                                grossWeight.replace(',', '.').toDoubleOrNull(),
                                notes
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("gate_save_dossier_btn")
                    ) { Text("ZAPISZ DANE", fontWeight = FontWeight.ExtraBold) }
                }
            }
        }
    }
}

@Composable
internal fun GateAdrDialog(
    delivery: GateDelivery,
    onDismiss: () -> Unit,
    onSaveAdr: (unCode: String?, adrClass: String?, packingGroup: String?, adrNotes: String) -> Unit
) {
    var unCode by remember(delivery.id) { mutableStateOf(delivery.adrUnCode.orEmpty()) }
    var adrClass by remember(delivery.id) { mutableStateOf(delivery.adrClass.orEmpty()) }
    var packingGroup by remember(delivery.id) { mutableStateOf(delivery.adrPackingGroup.orEmpty()) }
    var adrNotes by remember(delivery.id) { mutableStateOf(delivery.adrNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlobalAdrDiamondBadge()
                Column {
                    Text("UZUPEŁNIJ UN / ADR", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Przesyłka ${delivery.reference}", color = TextMuted, fontSize = 11.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Szybkie szablony ADR:", color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ADR_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = unCode == preset.unCode,
                            onClick = {
                                unCode = preset.unCode
                                adrClass = preset.adrClass
                                packingGroup = preset.packingGroup
                            },
                            label = { Text(preset.label, fontSize = 10.sp) }
                        )
                    }
                }
                GateTextField(
                    value = unCode,
                    onValueChange = { unCode = it.filter(Char::isDigit).take(4) },
                    label = "4-cyfrowy numer UN (np. 3481) *",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    testTagName = "gate_adr_un_input"
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(
                        value = adrClass,
                        onValueChange = { adrClass = it.take(8) },
                        label = "Klasa ADR (np. 9, 3)",
                        modifier = Modifier.weight(1f)
                    )
                    GateTextField(
                        value = packingGroup,
                        onValueChange = { packingGroup = it.uppercase().take(4) },
                        label = "Grupa pak. (I / II / III)",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("I", "II", "III").forEach { pg ->
                        GateChoiceButton(
                            label = "Grupa $pg",
                            selected = packingGroup == pg,
                            modifier = Modifier.weight(1f),
                            accent = Color(0xFFFF8F00)
                        ) { packingGroup = pg }
                    }
                }
                GateTextField(
                    value = adrNotes,
                    onValueChange = { adrNotes = it },
                    label = "Opis techniczny / nalepki ostrzegawcze",
                    singleLine = false
                )
                if (delivery.hasAdr) {
                    TextButton(
                        onClick = { onSaveAdr(null, null, null, "") },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("USUŃ OZNACZENIE ADR", color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = unCode.length == 4,
                onClick = { onSaveAdr(unCode, adrClass, packingGroup, adrNotes) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF8F00), contentColor = DarkBackground),
                modifier = Modifier.height(48.dp).testTag("gate_save_adr_btn")
            ) { Text("ZAPISZ ADR", fontWeight = FontWeight.ExtraBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
internal fun GateCirReportDialog(
    delivery: GateDelivery,
    onDismiss: () -> Unit,
    onSaveCir: (cirStatus: String?, cirNotes: String) -> Unit
) {
    var status by remember(delivery.id) { mutableStateOf(delivery.cirStatus ?: "OK") }
    var notes by remember(delivery.id) { mutableStateOf(delivery.cirNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.EditNote, contentDescription = null, tint = NeonB25, modifier = Modifier.size(22.dp))
                Column {
                    Text("RAPORT C.I.R.", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Kontrola stanu opakowań / kontenera (${delivery.reference})", color = TextMuted, fontSize = 11.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton(
                        label = "OK • BEZ UWAG",
                        selected = status == "OK",
                        modifier = Modifier.weight(1f),
                        accent = NeonZostaje
                    ) { status = "OK" }
                    GateChoiceButton(
                        label = "NIEZGODNOŚĆ",
                        selected = status == "IRREGULARITY",
                        modifier = Modifier.weight(1f),
                        accent = NeonError
                    ) { status = "IRREGULARITY" }
                }
                GateTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = if (status == "IRREGULARITY") "Opis uszkodzeń / braków (min. 3 znaki) *" else "Uwagi kontrolne C.I.R. (opcjonalnie)",
                    singleLine = false,
                    testTagName = "gate_cir_notes_input"
                )
            }
        },
        confirmButton = {
            Button(
                enabled = status == "OK" || notes.trim().length >= 3,
                onClick = { onSaveCir(status, notes) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonB25, contentColor = DarkBackground),
                modifier = Modifier.height(48.dp).testTag("gate_save_cir_btn")
            ) { Text("ZAPISZ C.I.R.", fontWeight = FontWeight.ExtraBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
internal fun GateAdminReportDialog(
    delivery: GateDelivery,
    units: List<GateUnit>,
    photos: List<GatePhoto>,
    onDismiss: () -> Unit,
    onConfirmSendReport: (reportNote: String) -> Unit
) {
    var reportNote by remember(delivery.id) { mutableStateOf("") }
    val actualWeightSum = remember(units) {
        val weights = units.mapNotNull { it.grossWeightKg }
        if (weights.isEmpty()) delivery.grossWeightKg else weights.sum()
    }
    val discrepancy = units.size - delivery.plannedUnits

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(22.dp))
                Column {
                    Text("DANE RAPORTU (100%)", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Przekazanie raportu przyjęcia do administracji / klienta", color = TextMuted, fontSize = 11.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Przesyłka: ${delivery.reference} (${delivery.kind.name})", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    if (delivery.bookingRef.isNotBlank()) {
                        Text("Booking: ${delivery.bookingRef} • HBL: ${delivery.fileHbl.ifBlank { "—" }}", color = NeonB25, fontSize = 11.sp)
                    }
                    Text("Ilość na paletach: ${units.size} / deklarowano ${delivery.plannedUnits} szt.", color = NeonZostaje, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Rzeczywista waga brutto: ${actualWeightSum?.let { "${it} kg" } ?: "Nie podano"}", color = TextSecondary, fontSize = 11.sp)
                    Text("Dokumentacja zdjęciowa: ${photos.size} zdj. • C.I.R.: ${delivery.cirStatus ?: "Nie uzupełniono"}", color = TextSecondary, fontSize = 11.sp)
                    if (delivery.hasAdr) {
                        Text("ADR: ${delivery.formatAdrBadge()}", color = Color(0xFFFF8F00), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (discrepancy != 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = NeonWc, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Rozbieżność ilościowa (${if (discrepancy > 0) "+$discrepancy" else "$discrepancy"} szt.) zostanie uwzględniona w raporcie.",
                            color = NeonWc,
                            fontSize = 10.5.sp
                        )
                    }
                }
                GateTextField(
                    value = reportNote,
                    onValueChange = { reportNote = it },
                    label = "Adnotacja dla administracji / spedytora (opcjonalnie)",
                    singleLine = false
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSendReport(reportNote) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                modifier = Modifier.height(48.dp).testTag("gate_confirm_send_report_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("WYŚLIJ RAPORT 100%", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("ZAMKNIJ", color = TextMuted) }
        }
    )
}

@Composable
internal fun GateRelocateDeliveryDialog(
    delivery: GateDelivery,
    stagingUnitsCount: Int,
    onDismiss: () -> Unit,
    onConfirmRelocate: (newLocation: String, applyToUnits: Boolean) -> Unit
) {
    var location by remember(delivery.id) { mutableStateOf(delivery.alley) }
    var applyToUnits by remember(delivery.id) { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Place, contentDescription = null, tint = Color(0xFFB388FF), modifier = Modifier.size(22.dp))
                Column {
                    Text("ZMIEŃ LOKACJĘ MAGAZYNOWĄ", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Przesyłka ${delivery.reference} (obecnie: ${delivery.alley})", color = TextMuted, fontSize = 11.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GATE_STANDARD_ALLEYS.forEach { loc ->
                        FilterChip(
                            selected = location.equals(loc, ignoreCase = true),
                            onClick = { location = loc },
                            label = { Text(loc, fontSize = 10.5.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
                GateTextField(
                    value = location,
                    onValueChange = { location = it.uppercase() },
                    label = "Nowa alejka / strefa kontenerowa (bez regałów, np. ML-10) *",
                    testTagName = "gate_relocate_input"
                )
                findGateAlleyZoneInfo(location)?.let { zone ->
                    Text(
                        text = "${zone.title}: ${zone.description}",
                        color = Color(0xFFB388FF),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = applyToUnits,
                        onCheckedChange = { applyToUnits = it }
                    )
                    Text(
                        text = "Przenieś również palety na stanie ($stagingUnitsCount szt.) do tej lokacji",
                        color = TextSecondary,
                        fontSize = 11.5.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = location.trim().isNotBlank(),
                onClick = { onConfirmRelocate(location.trim(), applyToUnits) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB388FF), contentColor = DarkBackground),
                modifier = Modifier.height(48.dp).testTag("gate_confirm_relocate_btn")
            ) { Text("ZMIEŃ LOKACJĘ", fontWeight = FontWeight.ExtraBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
internal fun GateUnitSealDialog(
    unit: GateUnit,
    defaultLocation: String,
    onDismiss: () -> Unit,
    onSave: (sealNumber: String?, location: String, packageCount: Int, grossWeightKg: Double?, origin: String) -> Unit
) {
    var seal by remember(unit.id) { mutableStateOf(unit.sealNumber.orEmpty()) }
    var location by remember(unit.id) { mutableStateOf(unit.location.ifBlank { defaultLocation }) }
    var packageCount by remember(unit.id) { mutableStateOf(unit.packageCount.toString()) }
    var grossWeight by remember(unit.id) { mutableStateOf(unit.grossWeightKg?.toString().orEmpty()) }
    var origin by remember(unit.id) { mutableStateOf(unit.origin.ifBlank { "OBCE" }) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.LocalOffer, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(22.dp))
                Column {
                    Text("PLOMBA I PARAMETRY PALETY", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("${unit.externalCode} • ${unit.formatDimensionsStar() ?: "brak wymiarów"}", color = NeonZostaje, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.5.sp)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GateTextField(
                    value = seal,
                    onValueChange = { seal = it },
                    label = "Numer plomby zabezpieczającej (np. PL-984120)",
                    testTagName = "gate_unit_seal_input"
                )
                GateTextField(
                    value = location,
                    onValueChange = { location = it.uppercase() },
                    label = "Lokacja palety (np. ML-10)"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GATE_STANDARD_ALLEYS.forEach { loc ->
                        FilterChip(
                            selected = location.equals(loc, ignoreCase = true),
                            onClick = { location = loc },
                            label = { Text(loc, fontSize = 10.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(
                        value = packageCount,
                        onValueChange = { packageCount = it.filter(Char::isDigit) },
                        label = "Ilość opakowań",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    GateTextField(
                        value = grossWeight,
                        onValueChange = { grossWeight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                        label = "Waga brutto (kg)",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton("OBCE", origin == "OBCE", Modifier.weight(1f), NeonB25) { origin = "OBCE" }
                    GateChoiceButton("PIERWOTNE", origin == "PIERWOTNE", Modifier.weight(1f), NeonZostaje) { origin = "PIERWOTNE" }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        seal.trim().ifBlank { null },
                        location.trim(),
                        packageCount.toIntOrNull() ?: 1,
                        grossWeight.replace(',', '.').toDoubleOrNull(),
                        origin
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground),
                modifier = Modifier.height(48.dp).testTag("gate_save_unit_seal_btn")
            ) { Text("ZAPISZ PLOMBĘ", fontWeight = FontWeight.ExtraBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) { Text("ANULUJ", color = TextMuted) }
        }
    )
}
