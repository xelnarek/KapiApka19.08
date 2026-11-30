package com.example.gate

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.components.HudReticleCornerOverlay
import com.example.ui.components.pulseGlowBorder
import com.example.ui.components.pulseLoading
import com.example.ui.theme.*
import java.io.File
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
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(SurfaceVariantDark.copy(alpha = 0.28f), SurfaceDark)
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(accent, CircleShape)
                        )
                        Text(
                            text = title,
                            color = accent,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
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
    color: Color,
    isPulsing: Boolean = false
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isPulsing) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(color, CircleShape)
                    .pulseLoading(isPulsing = true, minScale = 0.78f, maxScale = 1.25f, durationMillis = 900)
            )
        }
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
internal fun GateContainerZoneBadge(
    alleyLabel: String,
    showNoRackTag: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(ZoneViolet.copy(alpha = 0.14f))
            .border(1.dp, ZoneViolet.copy(alpha = 0.50f), RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Filled.Place, contentDescription = null, tint = ZoneViolet, modifier = Modifier.size(11.dp))
        Text(
            text = if (showNoRackTag) "STREFA $alleyLabel • BEZ REGAŁÓW" else "STREFA $alleyLabel",
            color = ZoneViolet,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GateCumulativeWeightBadge(
    weightSummary: GateDeliveryWeightSummary,
    modifier: Modifier = Modifier
) {
    val hasWeighed = weightSummary.weighedUnitsCount > 0
    val effectiveWeight = weightSummary.effectiveTotalWeightKg
    val accentColor = if (hasWeighed) NeonZostaje else if (effectiveWeight != null) NeonB25 else TextMuted
    val labelText = when {
        hasWeighed -> {
            val deltaText = weightSummary.weightDifferenceKg?.let { diff ->
                val sign = if (diff >= 0) "+" else ""
                " ($sign${formatGateWeightKg(diff)})"
            }.orEmpty()
            "SUMA ${formatGateWeightKg(weightSummary.unitsGrossWeightSumKg)} kg • ${weightSummary.weighedUnitsCount}/${weightSummary.totalUnitsCount}$deltaText"
        }
        effectiveWeight != null -> "DEKL. ${formatGateWeightKg(effectiveWeight)} kg"
        else -> "WAGA: —"
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(accentColor.copy(alpha = 0.13f))
            .border(1.dp, accentColor.copy(alpha = 0.48f), RoundedCornerShape(7.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Filled.Scale, contentDescription = null, tint = accentColor, modifier = Modifier.size(11.dp))
        Text(
            text = labelText,
            color = accentColor,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun GateStagingAgeBadge(age: GateStagingAgeInfo) {
    if (age.label.isBlank()) return
    val color = when (age.severity) {
        GateStagingAgeSeverity.OVERDUE -> NeonError
        GateStagingAgeSeverity.WARNING -> NeonWc
        GateStagingAgeSeverity.NORMAL -> NeonZostaje
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (age.severity != GateStagingAgeSeverity.NORMAL) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
        }
        Text(
            text = age.label,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun GateDeliverySlaBadge(timeliness: GateDeliveryTimeliness) {
    if (timeliness.status == GateSlaStatus.NO_SCHEDULE) return
    val color = when (timeliness.status) {
        GateSlaStatus.DELAYED, GateSlaStatus.OVERDUE_WAITING -> NeonError
        GateSlaStatus.ON_TIME -> NeonZostaje
        GateSlaStatus.NO_SCHEDULE -> TextMuted
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Filled.Schedule, contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
        Text(
            text = timeliness.label,
            color = color,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
internal fun GatePhotoThumbnail(
    photo: GatePhoto?,
    extraCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val localFile = remember(photo?.id, photo?.relativePath) {
        photo?.let { resolveGatePhotoFile(context, it.relativePath) }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceInput)
            .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (localFile != null) {
            AsyncImage(
                model = localFile,
                contentDescription = photo?.displayName ?: "Miniaturka zdjęcia",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = if (photo == null) "Brak zdjęcia" else photo.displayName,
                    tint = if (photo == null) TextMuted.copy(alpha = 0.5f) else NeonB25,
                    modifier = Modifier.size(18.dp)
                )
                if (photo != null) {
                    Text(
                        text = if (photo.syncStatus == GateSyncStatus.SYNCED) "CHMURA" else "BRAK",
                        color = TextMuted,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (extraCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(DarkBackground.copy(alpha = 0.85f))
                    .border(1.dp, NeonB25.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "+$extraCount",
                    color = NeonB25,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

internal enum class GateScannerStatus { OK, DUPLICATE, ERROR, INFO }

internal data class GateScannerFeedback(
    val code: String,
    val status: GateScannerStatus,
    val message: String,
    val progressLabel: String = ""
)

@Composable
internal fun GateScannerDialog(
    title: String,
    subtitle: String,
    continuousCapable: Boolean = false,
    defaultContinuousMode: Boolean = false,
    feedback: GateScannerFeedback? = null,
    progressBadge: String? = null,
    onCodeScanned: (code: String, isContinuous: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var isContinuous by remember(continuousCapable, defaultContinuousMode) {
        mutableStateOf(continuousCapable && defaultContinuousMode)
    }
    var scanDelayMs by remember { mutableLongStateOf(3000L) }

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
                    if (!progressBadge.isNullOrBlank()) {
                        GateStatusBadge(progressBadge, NeonB25)
                        Spacer(Modifier.width(4.dp))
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

                if (continuousCapable) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GateChoiceButton(
                            label = "POJEDYNCZY",
                            selected = !isContinuous,
                            modifier = Modifier.weight(1f),
                            accent = NeonB25,
                            testTagName = "gate_scanner_mode_single"
                        ) { isContinuous = false }
                        GateChoiceButton(
                            label = "CIĄGŁY",
                            selected = isContinuous,
                            modifier = Modifier.weight(1f),
                            accent = NeonZostaje,
                            testTagName = "gate_scanner_mode_continuous"
                        ) { isContinuous = true }
                    }

                    AnimatedVisibility(
                        visible = isContinuous,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Odstęp:", color = TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            listOf(2000L to "2s", 3000L to "3s", 4000L to "4s").forEach { (delayVal, delayLabel) ->
                                val selectedDelay = scanDelayMs == delayVal
                                FilterChip(
                                    selected = selectedDelay,
                                    onClick = { scanDelayMs = delayVal },
                                    label = {
                                        Text(
                                            text = delayLabel,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                val feedbackAccent by animateColorAsState(
                    targetValue = when (feedback?.status) {
                        GateScannerStatus.OK -> NeonZostaje
                        GateScannerStatus.DUPLICATE -> NeonWc
                        GateScannerStatus.ERROR -> NeonError
                        GateScannerStatus.INFO, null -> NeonB25
                    },
                    label = "gateScannerFeedbackColor"
                )
                val feedbackVerdictLabel = when (feedback?.status) {
                    GateScannerStatus.OK -> "OK • ZGODNE"
                    GateScannerStatus.DUPLICATE -> "DUPLIKAT / UWAGA"
                    GateScannerStatus.ERROR -> "BŁĄD / ODRZUCONO"
                    GateScannerStatus.INFO -> "INFO"
                    null -> null
                }

                CameraScannerView(
                    isScanningActive = true,
                    scanMode = if (isContinuous) "continuous" else "single",
                    scanDelayMs = scanDelayMs,
                    feedbackColor = if (feedback != null) feedbackAccent else null,
                    feedbackTriggerKey = feedback,
                    feedbackLabel = feedbackVerdictLabel,
                    onDelayChanged = { scanDelayMs = it },
                    onBarcodeScanned = { code -> onCodeScanned(code, isContinuous) }
                )

                AnimatedVisibility(
                    visible = feedback != null,
                    enter = expandVertically() + fadeIn(tween(180)),
                    exit = shrinkVertically() + fadeOut(tween(140))
                ) {
                    feedback?.let { fb ->
                        val fbColor = when (fb.status) {
                            GateScannerStatus.OK -> NeonZostaje
                            GateScannerStatus.DUPLICATE -> NeonWc
                            GateScannerStatus.ERROR -> NeonError
                            GateScannerStatus.INFO -> NeonB25
                        }
                        val fbLabel = when (fb.status) {
                            GateScannerStatus.OK -> "OK"
                            GateScannerStatus.DUPLICATE -> "DUPLIKAT"
                            GateScannerStatus.ERROR -> "BŁĄD"
                            GateScannerStatus.INFO -> "INFO"
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(fbColor.copy(alpha = 0.14f))
                                .pulseGlowBorder(
                                    isPulsing = true,
                                    glowColor = fbColor,
                                    minWidth = 1.dp,
                                    maxWidth = 2.dp,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .border(1.dp, fbColor.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        ) {
                            HudReticleCornerOverlay(
                                accentColor = fbColor,
                                cornerLength = 10.dp,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.matchParentSize()
                            )
                            AnimatedContent(
                                targetState = Triple(fb.code, fb.status, fb.message),
                                transitionSpec = {
                                    (fadeIn(tween(180)) + scaleIn(
                                        initialScale = 0.96f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )) togetherWith fadeOut(tween(120))
                                },
                                label = "gateScannerFeedbackTransition"
                            ) { _ ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = fb.code,
                                            color = TextPrimary,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.5.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (fb.progressLabel.isNotBlank()) {
                                                Text(
                                                    text = fb.progressLabel,
                                                    color = NeonB25,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            GateStatusBadge(fbLabel, fbColor)
                                        }
                                    }
                                    Text(
                                        text = fb.message,
                                        color = fbColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = SurfaceInput, contentColor = TextPrimary),
                    border = BorderStroke(1.dp, BorderLight),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("gate_scanner_done_button")
                ) {
                    Text(if (isContinuous) "GOTOWE / ZAMKNIJ SKANER" else "ZAMKNIJ", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }
            }
        }
    }
}

@Composable
internal fun GatePhotoPreviewDialog(
    photo: GatePhoto,
    canDelete: Boolean,
    onEnsureLocalFile: (suspend (GatePhoto) -> File?)? = null,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var resolvedFile by remember(photo.id, photo.relativePath) {
        mutableStateOf(resolveGatePhotoFile(context, photo.relativePath))
    }
    var downloading by remember(photo.id) { mutableStateOf(false) }

    LaunchedEffect(photo.id, resolvedFile) {
        if (resolvedFile == null && onEnsureLocalFile != null) {
            downloading = true
            resolvedFile = onEnsureLocalFile(photo)
            downloading = false
        }
    }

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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(formatGateDateTime(photo.createdAt), color = TextMuted, fontSize = 10.sp)
                            Icon(
                                imageVector = if (photo.syncStatus == GateSyncStatus.SYNCED) Icons.Filled.CloudDone else Icons.Filled.CloudUpload,
                                contentDescription = photo.syncStatus.name,
                                tint = when (photo.syncStatus) {
                                    GateSyncStatus.SYNCED -> NeonZostaje
                                    GateSyncStatus.ERROR -> NeonError
                                    else -> NeonWc
                                },
                                modifier = Modifier.size(13.dp)
                            )
                            Text(photo.syncStatus.name, color = TextMuted, fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Zamknij podgląd", tint = TextPrimary)
                    }
                }
                if (resolvedFile != null) {
                    AsyncImage(
                        model = resolvedFile,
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
                        if (downloading) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(color = NeonB25, modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                                Text("Pobieranie zdjęcia z chmury Firebase...", color = TextSecondary, fontSize = 11.sp)
                            }
                        } else {
                            Text("Plik zdjęcia niedostępny na urządzeniu.", color = TextMuted, fontSize = 12.sp)
                        }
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
internal fun GateBlockUnitDialog(
    unit: GateUnit,
    onConfirmBlock: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember(unit.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Block, contentDescription = null, tint = NeonError, modifier = Modifier.size(20.dp))
                Text("ZABLOKUJ JEDNOSTKĘ", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Jednostka ${unit.externalCode} zostanie oznaczona jako uszkodzona / zablokowana i odpięta od aktywnego wydania.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                GateTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = "Powód blokady (min. 3 znaki) *",
                    singleLine = false,
                    testTagName = "gate_block_reason_input"
                )
            }
        },
        confirmButton = {
            Button(
                enabled = reason.trim().length >= 3,
                onClick = { onConfirmBlock(reason.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonError, contentColor = Color.White),
                modifier = Modifier.testTag("gate_confirm_block_button")
            ) {
                Text("ZABLOKUJ", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("ANULUJ", color = TextMuted)
            }
        }
    )
}

@Composable
internal fun GateUnitTraceDialog(
    trace: GateUnitTrace,
    canModifyBlock: Boolean = false,
    onToggleBlockUnit: () -> Unit = {},
    onPreviewPhoto: (GatePhoto) -> Unit = {},
    onPrintLabel: () -> Unit,
    onOpenDelivery: () -> Unit,
    onDismiss: () -> Unit
) {
    val stagingAge = remember(trace.unit) { computeStagingAge(trace.unit) }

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

                if (trace.unit.state == GateUnitState.BLOCKED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NeonError.copy(alpha = 0.14f))
                            .border(1.dp, NeonError.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, tint = NeonError, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("JEDNOSTKA ZABLOKOWANA (KWARANTANNA)", color = NeonError, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = trace.unit.blockedReason ?: "Brak podanego powodu",
                                color = TextPrimary,
                                fontSize = 11.sp
                            )
                            trace.unit.blockedAt?.let {
                                Text("Od: ${formatGateDateTime(it)}", color = TextMuted, fontSize = 9.5.sp)
                            }
                        }
                    }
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
                    trace.plannedAt?.let { planned ->
                        Text("Planowane SLA dostawy: ${formatGateDateTime(planned)}", color = TextMuted, fontSize = 10.5.sp)
                    }
                    if (trace.unit.state == GateUnitState.IN_STAGING && stagingAge.label.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        GateStagingAgeBadge(stagingAge)
                    }
                    if (!trace.dispatchReference.isNullOrBlank()) {
                        Text("Wydanie: ${trace.dispatchReference} • Pojazd: ${trace.vehicle ?: "—"}", color = NeonB10, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("Załadunek: ${trace.loadedAt?.let(::formatGateDateTime) ?: "oczekuje na skan załadunku"}", color = TextMuted, fontSize = 10.5.sp)
                    } else if (trace.unit.state != GateUnitState.BLOCKED) {
                        Text("Wydanie: nieprzypisana (dostępna w strefie)", color = NeonZostaje, fontSize = 10.5.sp)
                    }
                }

                if (trace.photos.isNotEmpty()) {
                    Text("ZDJĘCIA DOSTAWY (${trace.photos.size})", color = NeonB25, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(trace.photos, key = { it.id }) { photo ->
                            GatePhotoThumbnail(
                                photo = photo,
                                modifier = Modifier.size(64.dp),
                                onClick = { onPreviewPhoto(photo) }
                            )
                        }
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

                if (canModifyBlock && trace.unit.state != GateUnitState.LOADED) {
                    val isBlocked = trace.unit.state == GateUnitState.BLOCKED
                    OutlinedButton(
                        onClick = onToggleBlockUnit,
                        border = BorderStroke(1.dp, if (isBlocked) NeonZostaje.copy(alpha = 0.7f) else NeonError.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("gate_trace_block_toggle")
                    ) {
                        Icon(
                            imageVector = if (isBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                            contentDescription = null,
                            tint = if (isBlocked) NeonZostaje else NeonError,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isBlocked) "ODBLOKUJ JEDNOSTKĘ DO STREFY" else "ZABLOKUJ USZKODZONĄ JEDNOSTKĘ",
                            color = if (isBlocked) NeonZostaje else NeonError,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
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
