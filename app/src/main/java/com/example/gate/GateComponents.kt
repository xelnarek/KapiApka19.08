package com.example.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.components.CameraScannerView
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun GateSectionCard(
    title: String,
    subtitle: String? = null,
    accent: Color = NeonB25,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderDark)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        color = accent,
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
                headerAction?.invoke()
            }
            content()
        }
    }
}

@Composable
internal fun GateTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    trailingIcon: (@Composable () -> Unit)? = null,
    testTagName: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier),
        label = { Text(label, fontSize = 11.sp) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        keyboardOptions = keyboardOptions,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SurfaceInput,
            unfocusedContainerColor = SurfaceInput,
            focusedBorderColor = NeonB25,
            unfocusedBorderColor = BorderDark,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedLabelColor = NeonB25,
            unfocusedLabelColor = TextMuted,
            cursorColor = NeonB25
        )
    )
}

@Composable
internal fun GateChoiceButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = NeonZostaje,
    testTagName: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else SurfaceInput)
            .border(
                width = 1.dp,
                color = if (selected) accent else BorderDark,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .then(if (testTagName != null) Modifier.testTag(testTagName) else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accent else TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GateStatusBadge(
    text: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun GateScannerDialog(
    title: String,
    subtitle: String,
    onCodeScanned: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderLight)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = NeonZostaje, modifier = Modifier.size(20.dp))
                        Column {
                            Text(title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(subtitle, color = TextMuted, fontSize = 11.sp)
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("gate_scanner_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Zamknij skaner", tint = TextPrimary)
                    }
                }
                CameraScannerView(
                    isScanningActive = true,
                    scanMode = "single",
                    onBarcodeScanned = onCodeScanned
                )
            }
        }
    }
}

@Composable
internal fun GatePhotoPreviewDialog(
    photo: GatePhoto,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val photoFile = resolveGatePhotoFile(context, photo.relativePath)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderLight)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(photo.displayName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(formatGateDateTime(photo.createdAt), color = TextMuted, fontSize = 10.sp)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Zamknij podgląd", tint = TextPrimary)
                    }
                }
                if (photoFile != null) {
                    AsyncImage(
                        model = photoFile,
                        contentDescription = photo.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 420.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(DarkBackground)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceInput),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Plik zdjęcia niedostępny na urządzeniu.", color = TextMuted, fontSize = 12.sp)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canDelete) {
                        OutlinedButton(
                            onClick = onDelete,
                            border = BorderStroke(1.dp, NeonError.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("gate_photo_delete_button")
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = NeonError, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("USUŃ ZDJĘCIE", color = NeonError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25, contentColor = DarkBackground),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("ZAMKNIJ", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GateUnitTraceDialog(
    trace: GateUnitTrace,
    onPrintLabel: () -> Unit,
    onOpenDelivery: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderLight)
        ) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ŚLEDZENIE JEDNOSTKI E-BRAMY", color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(trace.unit.externalCode, color = TextPrimary, style = AwbMonoStyle, fontSize = 16.sp)
                    }
                    GateStatusBadge(
                        text = gateUnitStateLabel(trace.unit.state),
                        color = gateUnitStateColor(trace.unit.state)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceInput)
                        .border(1.dp, BorderDark, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Typ: ${trace.unit.unitType} • Wymiary: ${formatUnitDimensions(trace.unit)}", color = TextPrimary, fontSize = 11.5.sp)
                    Text("Dostawa: ${trace.deliveryKind.name} • ${trace.deliveryReference} (${trace.supplier.ifBlank { "brak dostawcy" }})", color = TextSecondary, fontSize = 11.sp)
                    Text("Strefa / alejka: ${trace.alley} • Rampa: ${trace.ramp ?: "—"}", color = NeonWc, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Przyjęcie: ${trace.arrivedAt?.let(::formatGateDateTime) ?: "niepotwierdzony"}", color = TextMuted, fontSize = 10.5.sp)
                    if (!trace.dispatchReference.isNullOrBlank()) {
                        Text("Wydanie: ${trace.dispatchReference} • Pojazd: ${trace.vehicle ?: "—"}", color = NeonB10, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("Załadunek: ${trace.loadedAt?.let(::formatGateDateTime) ?: "oczekuje na skan załadunku"}", color = TextMuted, fontSize = 10.5.sp)
                    } else {
                        Text("Wydanie: nieprzypisana (dostępna w strefie)", color = NeonZostaje, fontSize = 10.5.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenDelivery,
                        border = BorderStroke(1.dp, BorderDark),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("OTWÓRZ DOSTAWĘ", color = TextPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onPrintLabel,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonB25, contentColor = DarkBackground),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("DRUKUJ ZEBRA", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = BorderDark)
                Text("HISTORIA OPERACYJNA", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                if (trace.history.isEmpty()) {
                    Text("Brak zapisanych zdarzeń dla tej jednostki.", color = TextMuted, fontSize = 11.sp)
                } else {
                    trace.history.take(12).forEach { ev ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(formatGateTimeShort(ev.createdAt), color = TextMuted, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.5.sp)
                            Text("${ev.action}: ${ev.details}", color = TextSecondary, fontSize = 10.5.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("ZAMKNIJ", color = NeonB25, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

internal fun gateUnitStateLabel(state: GateUnitState): String = when (state) {
    GateUnitState.IN_STAGING -> "W STREFIE"
    GateUnitState.ASSIGNED_TO_LOAD -> "DO WYDANIA"
    GateUnitState.LOADED -> "ZAŁADOWANA"
    GateUnitState.BLOCKED -> "ZABLOKOWANA"
}

internal fun gateUnitStateColor(state: GateUnitState): Color = when (state) {
    GateUnitState.IN_STAGING -> NeonZostaje
    GateUnitState.ASSIGNED_TO_LOAD -> NeonWc
    GateUnitState.LOADED -> NeonB10
    GateUnitState.BLOCKED -> NeonError
}

internal fun formatUnitDimensions(unit: GateUnit): String {
    val parts = listOf(unit.lengthCm, unit.widthCm, unit.heightCm)
    return if (parts.all { it == null }) {
        "brak wymiarów"
    } else {
        "${unit.lengthCm?.toInt() ?: "?"}×${unit.widthCm?.toInt() ?: "?"}×${unit.heightCm?.toInt() ?: "?"} cm"
    }
}

internal fun formatGateDateTime(millis: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(millis))

internal fun formatGateTimeShort(millis: Long): String =
    SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(millis))
