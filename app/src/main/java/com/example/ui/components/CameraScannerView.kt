package com.example.ui.components

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.*
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage

@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraScannerView(
    modifier: Modifier = Modifier,
    isScanningActive: Boolean = true,
    scanMode: String = "continuous", // "continuous" or "single"
    scanDelayMs: Long = 2000L,
    feedbackColor: Color? = null,
    feedbackTriggerKey: Any? = null,
    feedbackLabel: String? = null,
    onDelayChanged: (Long) -> Unit = {},
    onBarcodeScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var lastScannedAwb by remember { mutableStateOf("") }
    var lastScanTime by remember { mutableLongStateOf(0L) }
    var isTorchOn by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1.0f) }
    var cameraControl by remember { mutableStateOf<CameraControl?>(null) }
    var scanSuccessPulse by remember { mutableStateOf(false) }
    var selectedResolution by remember { mutableStateOf("720p") }
    var continuousDelayMs by remember(scanDelayMs) { mutableLongStateOf(maxOf(2000L, scanDelayMs)) }
    var isSingleScanned by remember(scanMode) { mutableStateOf(false) }
    var remainingCooldownMs by remember { mutableLongStateOf(0L) }

    var showSettingsOverlay by remember { mutableStateOf(false) }
    val flashAlpha = remember { Animatable(0f) }

    LaunchedEffect(scanSuccessPulse) {
        if (scanSuccessPulse) {
            flashAlpha.snapTo(0.34f)
            flashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing))
            scanSuccessPulse = false
        }
    }

    LaunchedEffect(feedbackTriggerKey) {
        if (feedbackTriggerKey != null) {
            scanSuccessPulse = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            flashAlpha.snapTo(0.38f)
            flashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing))
        }
    }

    LaunchedEffect(lastScanTime, continuousDelayMs, scanMode) {
        if (scanMode == "continuous" && lastScanTime > 0L) {
            while (true) {
                val elapsed = System.currentTimeMillis() - lastScanTime
                val remaining = continuousDelayMs - elapsed
                if (remaining <= 0) {
                    remainingCooldownMs = 0L
                    break
                } else {
                    remainingCooldownMs = remaining
                }
                kotlinx.coroutines.delay(100L)
            }
        } else {
            remainingCooldownMs = 0L
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    val laserOffsetState = infiniteTransition.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laserSweep"
    )

    val cameraExecutor = remember { java.util.concurrent.Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember { BarcodeScanning.getClient() }
    var activeCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            try {
                activeCameraProvider?.unbindAll()
            } catch (_: Exception) {}
            try {
                cameraExecutor.shutdown()
            } catch (_: Exception) {}
            try {
                barcodeScanner.close()
            } catch (_: Exception) {}
        }
    }

    val isScanningOrProcessing = scanSuccessPulse || remainingCooldownMs > 0L
    val activePulseColor = feedbackColor ?: NeonZostaje
    val effectiveGlowColor = if (scanSuccessPulse) activePulseColor else NeonB25

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .pulseGlowBorder(
                isPulsing = isScanningOrProcessing,
                glowColor = effectiveGlowColor,
                minWidth = 1.dp,
                maxWidth = 2.6.dp,
                shape = RoundedCornerShape(16.dp)
            )
            .border(
                width = if (scanSuccessPulse) 1.5.dp else 1.dp,
                color = if (scanSuccessPulse) activePulseColor else BorderDark,
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        if (isScanningActive) {
            key(selectedResolution) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }

                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            activeCameraProvider = cameraProvider

                            val targetSize = if (selectedResolution == "1080p") {
                                android.util.Size(1920, 1080)
                            } else {
                                android.util.Size(1280, 720)
                            }

                            @Suppress("DEPRECATION")
                            val preview = Preview.Builder()
                                .setTargetResolution(targetSize)
                                .build().also {
                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                }

                            @Suppress("DEPRECATION")
                            val imageAnalysis = ImageAnalysis.Builder()
                                .setTargetResolution(targetSize)
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                                .build()

                            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                val mediaImage = imageProxy.image
                                if (mediaImage != null) {
                                    try {
                                        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                                        barcodeScanner.process(image)
                                            .addOnSuccessListener { barcodes ->
                                                for (barcode in barcodes) {
                                                    val rawValue = barcode.rawValue ?: continue
                                                    val currentTime = System.currentTimeMillis()

                                                    if (scanMode == "single") {
                                                        if (!isSingleScanned && (currentTime - lastScanTime) > 600L) {
                                                            isSingleScanned = true
                                                            lastScannedAwb = rawValue
                                                            lastScanTime = currentTime
                                                            scanSuccessPulse = true
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onBarcodeScanned(rawValue)
                                                        }
                                                    } else {
                                                        val effectiveDelay = maxOf(2000L, continuousDelayMs)
                                                        if ((currentTime - lastScanTime) >= effectiveDelay) {
                                                            lastScannedAwb = rawValue
                                                            lastScanTime = currentTime
                                                            scanSuccessPulse = true
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onBarcodeScanned(rawValue)
                                                        }
                                                    }
                                                }
                                            }
                                            .addOnCompleteListener {
                                                try {
                                                    imageProxy.close()
                                                } catch (_: Exception) {}
                                            }
                                    } catch (e: Exception) {
                                        imageProxy.close()
                                    }
                                } else {
                                    imageProxy.close()
                                }
                            }

                            try {
                                cameraProvider.unbindAll()
                                val camera = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageAnalysis
                                )
                                cameraControl = camera.cameraControl
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }, ContextCompat.getMainExecutor(ctx))

                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Brief colored result flash overlay inside camera viewfinder (Draw-phase only)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val a = flashAlpha.value
                        if (a > 0.01f) {
                            drawRect(activePulseColor.copy(alpha = a))
                        }
                    }
            )

            // Precision Viewfinder Reticle Overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val frameColor = if (scanSuccessPulse) activePulseColor else NeonB25
                Box(
                    modifier = Modifier
                        .width(280.dp)
                        .height(152.dp)
                        .drawWithContent {
                            drawContent()
                            val w = size.width
                            val h = size.height
                            val cornerLen = 26.dp.toPx()
                            val strokeW = 3.dp.toPx()
                            val cColor = frameColor.copy(alpha = if (scanSuccessPulse) 1f else 0.92f)

                            drawRoundRect(
                                color = frameColor.copy(alpha = 0.08f),
                                size = size,
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx(), 12.dp.toPx())
                            )

                            // Crisp rounded-cap corner brackets
                            drawLine(cColor, Offset(0f, 0f), Offset(cornerLen, 0f), strokeW, cap = StrokeCap.Round)
                            drawLine(cColor, Offset(0f, 0f), Offset(0f, cornerLen), strokeW, cap = StrokeCap.Round)

                            drawLine(cColor, Offset(w, 0f), Offset(w - cornerLen, 0f), strokeW, cap = StrokeCap.Round)
                            drawLine(cColor, Offset(w, 0f), Offset(w, cornerLen), strokeW, cap = StrokeCap.Round)

                            drawLine(cColor, Offset(0f, h), Offset(cornerLen, h), strokeW, cap = StrokeCap.Round)
                            drawLine(cColor, Offset(0f, h), Offset(0f, h - cornerLen), strokeW, cap = StrokeCap.Round)

                            drawLine(cColor, Offset(w, h), Offset(w - cornerLen, h), strokeW, cap = StrokeCap.Round)
                            drawLine(cColor, Offset(w, h), Offset(w, h - cornerLen), strokeW, cap = StrokeCap.Round)

                            // Optical HDR scanning beam + atmospheric bloom ribbon
                            val laserY = h * laserOffsetState.value
                            val haloHalf = 10.dp.toPx()
                            val padX = 8.dp.toPx()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        frameColor.copy(alpha = 0.24f),
                                        Color.Transparent
                                    ),
                                    startY = laserY - haloHalf,
                                    endY = laserY + haloHalf
                                ),
                                topLeft = Offset(padX, (laserY - haloHalf).coerceAtLeast(0f)),
                                size = Size((w - padX * 2f).coerceAtLeast(0f), haloHalf * 2f)
                            )
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        frameColor.copy(alpha = 0.45f),
                                        Color.White.copy(alpha = 0.95f),
                                        frameColor.copy(alpha = 0.45f),
                                        Color.Transparent
                                    )
                                ),
                                start = Offset(padX, laserY),
                                end = Offset(w - padX, laserY),
                                strokeWidth = 2.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!feedbackLabel.isNullOrBlank() && (scanSuccessPulse || flashAlpha.value > 0.02f)) {
                            Box(
                                modifier = Modifier
                                    .background(activePulseColor, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = feedbackLabel,
                                    color = DarkBackground,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                        if (lastScannedAwb.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .background(SurfaceGlass, RoundedCornerShape(8.dp))
                                    .border(1.dp, if (scanSuccessPulse) activePulseColor else NeonB25.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "OSTATNI: $lastScannedAwb",
                                    color = if (scanSuccessPulse) activePulseColor else NeonB25,
                                    fontSize = 10.5.sp,
                                    style = AwbMonoStyle
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .background(
                                    if (scanMode == "single" && isSingleScanned) NeonZostaje
                                    else if (remainingCooldownMs > 0L) StatusWarning
                                    else SurfaceGlass,
                                    RoundedCornerShape(8.dp)
                                )
                                .border(
                                    1.dp,
                                    if (scanMode == "single" && isSingleScanned) NeonZostaje
                                    else if (remainingCooldownMs > 0L) StatusWarning
                                    else BorderDark,
                                    RoundedCornerShape(8.dp)
                                )
                                .pulseLoading(
                                    isPulsing = isScanningOrProcessing,
                                    minScale = 0.96f,
                                    maxScale = 1.04f,
                                    durationMillis = 600
                                )
                                .shimmerLoading(isLoading = isScanningOrProcessing)
                                .clickable(enabled = scanMode == "single" && isSingleScanned) {
                                    isSingleScanned = false
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                when {
                                    scanMode == "single" && isSingleScanned -> {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF041710), modifier = Modifier.size(12.dp))
                                    }
                                    remainingCooldownMs > 0L -> {
                                        Icon(Icons.Filled.Schedule, contentDescription = null, tint = Color(0xFF1A1002), modifier = Modifier.size(12.dp))
                                    }
                                    else -> {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(if (scanMode == "single") TextSecondary else NeonZostaje, CircleShape)
                                        )
                                    }
                                }
                                Text(
                                    text = when {
                                        scanMode == "single" && isSingleScanned -> "ZESKANOWANO • KLIKNIJ ABY PONOWIĆ"
                                        scanMode == "single" -> "TRYB POJEDYNCZY • 1 KOD"
                                        remainingCooldownMs > 0L -> "ODSTĘP: ${String.format(java.util.Locale.US, "%.1f", remainingCooldownMs / 1000f)}s"
                                        else -> "TRYB CIĄGŁY • GOTOWY (${continuousDelayMs / 1000}s)"
                                    },
                                    color = if ((scanMode == "single" && isSingleScanned) || remainingCooldownMs > 0L) Color(0xFF070B12) else TextPrimary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Top HUD Control Bar
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                AnimatedVisibility(
                    visible = !showSettingsOverlay,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(140))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(SurfaceGlass)
                                .border(1.dp, NeonB25.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                                .clickable { showSettingsOverlay = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Filled.Tune, contentDescription = "Opcje kamery", tint = NeonB25, modifier = Modifier.size(14.dp))
                                Text("OPCJE KAMERY", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${zoomRatio.toInt()}x • $selectedResolution",
                                    color = TextSecondary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.5.sp
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isTorchOn) NeonWc else SurfaceGlass)
                                .border(1.dp, if (isTorchOn) NeonWc else BorderDark, RoundedCornerShape(20.dp))
                                .clickable {
                                    isTorchOn = !isTorchOn
                                    cameraControl?.enableTorch(isTorchOn)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isTorchOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                                    contentDescription = "Latarka",
                                    tint = if (isTorchOn) Color(0xFF070B12) else TextPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (isTorchOn) "LATARKA" else "OFF",
                                    color = if (isTorchOn) Color(0xFF070B12) else TextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showSettingsOverlay,
                    enter = expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(200)),
                    exit = shrinkVertically() + fadeOut(tween(150))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkBackgroundElevated.copy(alpha = 0.94f), RoundedCornerShape(12.dp))
                            .border(1.dp, NeonB25.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Tune, contentDescription = null, tint = NeonB25, modifier = Modifier.size(14.dp))
                                Text(
                                    "USTAWIENIA KADRU & SKANOWANIA",
                                    color = NeonB25,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SurfaceVariantDark)
                                    .border(1.dp, BorderDark, RoundedCornerShape(14.dp))
                                    .clickable { showSettingsOverlay = false }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("SCHOWAJ", color = TextPrimary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    Icon(Icons.Filled.Close, contentDescription = "Schowaj", tint = TextPrimary, modifier = Modifier.size(12.dp))
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("ZOOM:", color = TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .background(SurfaceInput, RoundedCornerShape(16.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    listOf(1.0f to "1x", 2.0f to "2x", 3.0f to "3x").forEach { (ratio, label) ->
                                        val isSelected = zoomRatio == ratio
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSelected) NeonB25 else Color.Transparent)
                                                .clickable {
                                                    zoomRatio = ratio
                                                    cameraControl?.setZoomRatio(ratio)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) Color(0xFF04101A) else TextPrimary,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isTorchOn) NeonWc else SurfaceInput)
                                    .border(1.dp, if (isTorchOn) NeonWc else BorderDark, RoundedCornerShape(16.dp))
                                    .clickable {
                                        isTorchOn = !isTorchOn
                                        cameraControl?.enableTorch(isTorchOn)
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(
                                        imageVector = if (isTorchOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                                        contentDescription = null,
                                        tint = if (isTorchOn) Color(0xFF070B12) else TextPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (isTorchOn) "ON" else "OFF",
                                        color = if (isTorchOn) Color(0xFF070B12) else TextPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("JAKOŚĆ:", color = TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .background(SurfaceInput, RoundedCornerShape(16.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    listOf("720p", "1080p").forEach { res ->
                                        val isSelected = selectedResolution == res
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSelected) NeonB25 else Color.Transparent)
                                                .clickable { selectedResolution = res }
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = res,
                                                color = if (isSelected) Color(0xFF04101A) else TextPrimary,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            if (scanMode == "continuous") {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("OPÓŹN.:", color = TextSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    Row(
                                        modifier = Modifier
                                            .background(SurfaceInput, RoundedCornerShape(16.dp))
                                            .padding(2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        listOf(2000L to "2s", 3000L to "3s", 4000L to "4s").forEach { (ms, label) ->
                                            val isSelected = continuousDelayMs == ms
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (isSelected) NeonWc else Color.Transparent)
                                                    .clickable {
                                                        continuousDelayMs = ms
                                                        onDelayChanged(ms)
                                                    }
                                                    .padding(horizontal = 7.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (isSelected) Color(0xFF070B12) else TextPrimary,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "SKANER KAMERY ZATRZYMANY",
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
}
