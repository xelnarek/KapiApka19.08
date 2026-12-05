package com.example.gate

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.components.CameraScannerView
import com.example.ui.theme.*
import java.io.File

@Composable
fun GateEditDossierDialog(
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
    var principal by remember { mutableStateOf(delivery.principal) }
    var bookingRef by remember { mutableStateOf(delivery.bookingRef) }
    var fileHbl by remember { mutableStateOf(delivery.fileHbl) }
    var shipper by remember { mutableStateOf(delivery.shipper) }
    var consignee by remember { mutableStateOf(delivery.consignee) }
    var etd by remember { mutableStateOf(delivery.etd) }
    var originKind by remember { mutableStateOf(delivery.originKind) }
    var sealNumbers by remember { mutableStateOf(delivery.sealNumbers) }
    var supplier by remember { mutableStateOf(delivery.supplier) }
    var plannedUnits by remember { mutableStateOf(delivery.plannedUnits.toString()) }
    var grossWeightKg by remember { mutableStateOf(delivery.grossWeightKg?.toString().orEmpty()) }
    var notes by remember { mutableStateOf(delivery.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("KARTOTEKA PRZESYŁKI • ${delivery.reference}", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GateTextField(supplier, { supplier = it }, "Przewoźnik / Dostawca *")
                GateTextField(principal, { principal = it }, "Zleceniodawca")
                GateTextField(bookingRef, { bookingRef = it }, "Booking / Referencja")
                GateTextField(fileHbl, { fileHbl = it }, "Plik / HBL / T1")
                GateTextField(shipper, { shipper = it }, "Nadawca")
                GateTextField(consignee, { consignee = it }, "Odbiorca")
                GateTextField(etd, { etd = it }, "ETD (RRRR-MM-DD)")
                GateTextField(originKind, { originKind = it }, "Pochodzenie (PIERWOTNE / OBCE)")
                GateTextField(sealNumbers, { sealNumbers = it }, "Plomby")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(plannedUnits, { plannedUnits = it }, "Plan jedn.", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    GateTextField(grossWeightKg, { grossWeightKg = it }, "Waga kg", Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                }
                GateTextField(notes, { notes = it }, "Uwagi", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        principal.trim(),
                        bookingRef.trim(),
                        fileHbl.trim(),
                        shipper.trim(),
                        consignee.trim(),
                        etd.trim(),
                        originKind.trim().ifBlank { "PIERWOTNE" },
                        sealNumbers.trim(),
                        supplier.trim(),
                        plannedUnits.toIntOrNull()?.coerceAtLeast(1) ?: delivery.plannedUnits,
                        grossWeightKg.replace(',', '.').toDoubleOrNull(),
                        notes.trim()
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground)
            ) {
                Text("ZAPISZ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
fun GateAdrDialog(
    delivery: GateDelivery,
    onDismiss: () -> Unit,
    onSaveAdr: (unCode: String?, adrClass: String?, packingGroup: String?, adrNotes: String) -> Unit
) {
    var unCode by remember { mutableStateOf(delivery.adrUnCode.orEmpty()) }
    var adrClass by remember { mutableStateOf(delivery.adrClass.orEmpty()) }
    var packingGroup by remember { mutableStateOf(delivery.adrPackingGroup.orEmpty()) }
    var adrNotes by remember { mutableStateOf(delivery.adrNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("DANE TOWARU NIEBEZPIECZNEGO (ADR)", color = AdrAmber, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GateTextField(unCode, { unCode = it }, "Kod UN (np. 3481)")
                GateTextField(adrClass, { adrClass = it }, "Klasa ADR (np. 9)")
                GateTextField(packingGroup, { packingGroup = it }, "Grupa pakowania (I / II / III)")
                GateTextField(adrNotes, { adrNotes = it }, "Uwagi ADR", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveAdr(
                        unCode.trim().ifBlank { null },
                        adrClass.trim().ifBlank { null },
                        packingGroup.trim().ifBlank { null },
                        adrNotes.trim()
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = AdrAmber, contentColor = DarkBackground)
            ) {
                Text("ZAPISZ ADR", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
fun GateCirReportDialog(
    delivery: GateDelivery,
    onDismiss: () -> Unit,
    onSaveCir: (cirStatus: String?, cirNotes: String) -> Unit
) {
    var cirStatus by remember { mutableStateOf(delivery.cirStatus ?: "OK") }
    var cirNotes by remember { mutableStateOf(delivery.cirNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("RAPORT STANU ŁADUNKU C.I.R.", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateChoiceButton("OK", cirStatus == "OK", Modifier.weight(1f), NeonZostaje) { cirStatus = "OK" }
                    GateChoiceButton("NIEZGODNOŚĆ", cirStatus == "IRREGULARITY", Modifier.weight(1f), NeonError) { cirStatus = "IRREGULARITY" }
                }
                GateTextField(cirNotes, { cirNotes = it }, "Opis oględzin / uwag C.I.R.", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveCir(cirStatus, cirNotes.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonB25, contentColor = DarkBackground)
            ) {
                Text("ZAPISZ C.I.R.", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
fun GateAdminReportDialog(
    delivery: GateDelivery,
    units: List<GateUnit>,
    photos: List<GatePhoto>,
    onDismiss: () -> Unit,
    onConfirmSendReport: (String) -> Unit
) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("PRZEKAZANIE RAPORTU 100%", color = NeonZostaje, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Przesyłka ${delivery.reference} (${delivery.supplier}): ${units.size}/${delivery.plannedUnits} jednostek, zdjęć: ${photos.size}.",
                    color = TextPrimary,
                    fontSize = 12.sp
                )
                GateTextField(note, { note = it }, "Dodatkowa uwaga dla administracji", singleLine = false)
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSendReport(note.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonZostaje, contentColor = DarkBackground)
            ) {
                Text("WYŚLIJ RAPORT 100%", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
fun GateRelocateDeliveryDialog(
    delivery: GateDelivery,
    stagingUnitsCount: Int,
    onDismiss: () -> Unit,
    onConfirmRelocate: (newLocation: String, applyToUnits: Boolean) -> Unit
) {
    var newLoc by remember { mutableStateOf(delivery.alley) }
    var applyToUnits by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("ZMIANA STREFY • ${delivery.reference}", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GateTextField(newLoc, { newLoc = it }, "Nowa strefa / alejka *")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GATE_STANDARD_ALLEYS.take(4).forEach { alley ->
                        GateChoiceButton(alley, newLoc == alley, Modifier.weight(1f)) { newLoc = alley }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = applyToUnits, onCheckedChange = { applyToUnits = it })
                    Text("Przenieś także $stagingUnitsCount jedn. w buforze", color = TextSecondary, fontSize = 11.5.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmRelocate(newLoc.trim(), applyToUnits) },
                enabled = newLoc.isNotBlank()
            ) {
                Text("PRZENIEŚ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
fun GateUnitSealDialog(
    unit: GateUnit,
    defaultLocation: String,
    onDismiss: () -> Unit,
    onSave: (sealNumber: String, location: String, packageCount: Int, grossWeightKg: Double?, origin: String) -> Unit
) {
    var seal by remember { mutableStateOf(unit.sealNumber) }
    var loc by remember { mutableStateOf(unit.location.ifBlank { defaultLocation }) }
    var pkgs by remember { mutableStateOf(unit.packageCount.toString()) }
    var weight by remember { mutableStateOf(unit.grossWeightKg?.toString().orEmpty()) }
    var origin by remember { mutableStateOf(unit.origin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("PLOMBA I PARAMETRY • ${unit.externalCode}", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GateTextField(seal, { seal = it }, "Numer plomby")
                GateTextField(loc, { loc = it }, "Strefa / lokalizacja")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GateTextField(pkgs, { pkgs = it }, "Liczba colli", Modifier.weight(1f), keyboardType = KeyboardType.Number)
                    GateTextField(weight, { weight = it }, "Waga kg", Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
                }
                GateTextField(origin, { origin = it }, "Pochodzenie")
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    seal.trim(),
                    loc.trim(),
                    pkgs.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                    weight.replace(',', '.').toDoubleOrNull(),
                    origin.trim().ifBlank { "OBCE" }
                )
            }) {
                Text("ZAPISZ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANULUJ", color = TextMuted) }
        }
    )
}

@Composable
fun GateScannerDialog(
    title: String,
    subtitle: String,
    continuousCapable: Boolean,
    defaultContinuousMode: Boolean,
    feedback: GateScannerFeedback?,
    progressBadge: String?,
    onCodeScanned: (code: String, isContinuous: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var continuous by remember { mutableStateOf(defaultContinuousMode) }
    var manualInput by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SurfaceDark,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, NeonB25.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (!progressBadge.isNullOrBlank()) {
                        GateStatusBadge(progressBadge, NeonZostaje)
                    }
                }
                Text(subtitle, color = TextSecondary, fontSize = 11.sp)

                if (continuousCapable) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = continuous, onCheckedChange = { continuous = it })
                        Spacer(Modifier.width(8.dp))
                        Text("Tryb ciągły (bez zamykania okna)", color = TextPrimary, fontSize = 11.sp)
                    }
                }

                CameraScannerView(
                    isScanningActive = true,
                    scanMode = if (continuous) "continuous" else "single",
                    scanDelayMs = 800L,
                    feedbackColor = when (feedback?.status) {
                        GateScannerStatus.OK -> NeonZostaje
                        GateScannerStatus.DUPLICATE -> NeonWc
                        GateScannerStatus.ERROR -> NeonError
                        null -> NeonB25
                    },
                    feedbackTriggerKey = feedback?.code,
                    feedbackLabel = feedback?.message,
                    onBarcodeScanned = { code -> onCodeScanned(code, continuous) }
                )

                if (feedback != null) {
                    val fColor = when (feedback.status) {
                        GateScannerStatus.OK -> NeonZostaje
                        GateScannerStatus.DUPLICATE -> NeonWc
                        GateScannerStatus.ERROR -> NeonError
                    }
                    Surface(
                        color = fColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, fColor.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "${feedback.code}: ${feedback.message}",
                            color = fColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GateTextField(
                        value = manualInput,
                        onValueChange = { manualInput = it },
                        label = "Kod ręczny / kolektor",
                        modifier = Modifier.weight(1f),
                        testTagName = "gate_scanner_manual_input"
                    )
                    Button(
                        onClick = {
                            if (manualInput.isNotBlank()) {
                                onCodeScanned(manualInput.trim(), continuous)
                                manualInput = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("OK")
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End).heightIn(min = 48.dp)
                ) {
                    Text("ZAMKNIJ", color = TextMuted)
                }
            }
        }
    }
}

@Composable
fun GatePhotoPreviewDialog(
    photo: GatePhoto,
    canDelete: Boolean,
    onEnsureLocalFile: suspend (GatePhoto) -> File?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var localFile by remember(photo.id) { mutableStateOf<File?>(null) }
    var loading by remember(photo.id) { mutableStateOf(true) }

    LaunchedEffect(photo.id) {
        loading = true
        localFile = onEnsureLocalFile(photo)
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("${photo.category.label} • ${photo.displayName}", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 13.sp) },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .background(SurfaceVariantDark, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                val file = localFile
                val bmp = remember(file?.absolutePath) {
                    if (file != null && file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
                }
                when {
                    loading -> CircularProgressIndicator(color = NeonB25)
                    bmp != null -> Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    else -> Text("Brak lokalnego pliku zdjęcia lub synchronizacja w toku.", color = TextMuted, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("ZAMKNIJ", color = NeonB25) }
        },
        dismissButton = if (canDelete) {
            {
                TextButton(onClick = onDelete) {
                    Text("USUŃ", color = NeonError, fontWeight = FontWeight.Bold)
                }
            }
        } else null
    )
}

@Composable
fun GateUnitTraceDialog(
    trace: GateUnitTrace,
    canModifyBlock: Boolean,
    onToggleBlockUnit: () -> Unit,
    onPreviewPhoto: (GatePhoto) -> Unit,
    onPrintLabel: () -> Unit,
    onOpenDelivery: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("HISTORIA JEDNOSTKI • ${trace.unit.externalCode}", color = NeonB25, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Status: ${trace.unit.state.name}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Przesyłka: ${trace.deliveryReference} (${trace.supplier})", color = TextSecondary, fontSize = 11.sp)
                Text("Strefa: ${trace.unit.location.ifBlank { trace.alley }} • Rampa: ${trace.ramp ?: "—"}", color = TextSecondary, fontSize = 11.sp)
                trace.dispatchReference?.let {
                    Text("Wydanie: $it • Pojazd: ${trace.vehicle.orEmpty()}", color = NeonZostaje, fontSize = 11.sp)
                }
                if (trace.photos.isNotEmpty()) {
                    TextButton(onClick = { onPreviewPhoto(trace.photos.first()) }) {
                        Text("PODGLĄD ZDJĘĆ (${trace.photos.size})", color = NeonB25)
                    }
                }
                HorizontalDivider(color = BorderDark)
                trace.history.forEach { ev ->
                    Text("${formatGateTimeShort(ev.createdAt)} • ${ev.action}: ${ev.details}", color = TextMuted, fontSize = 10.sp)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onOpenDelivery) { Text("PRZESYŁKA", color = NeonB25) }
                TextButton(onClick = onPrintLabel) { Text("DRUKUJ", color = NeonZostaje) }
                if (canModifyBlock && trace.unit.state != GateUnitState.LOADED) {
                    TextButton(onClick = onToggleBlockUnit) {
                        Text(if (trace.unit.state == GateUnitState.BLOCKED) "ODBLOKUJ" else "BLOKUJ", color = NeonError)
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ZAMKNIJ", color = TextMuted) }
        }
    )
}

@Composable
fun GateBlockUnitDialog(
    unit: GateUnit,
    onConfirmBlock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("BLOKADA KWARANTANNA • ${unit.externalCode}", color = NeonError, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Podaj powód blokady jednostki (min. 4 znaki):", color = TextSecondary, fontSize = 12.sp)
                GateTextField(reason, { reason = it }, "Powód blokady *", singleLine = false, testTagName = "gate_block_reason_input")
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmBlock(reason.trim()) },
                enabled = reason.trim().length >= 4,
                colors = ButtonDefaults.buttonColors(containerColor = NeonError, contentColor = TextPrimary)
            ) {
                Text("ZABLOKUJ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("ANULUJ", color = TextMuted) }
        }
    )
}
