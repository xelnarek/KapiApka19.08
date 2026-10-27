package com.example.ui.components

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.example.ui.theme.*
import com.google.mlkit.vision.common.InputImage

@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraScannerView(
    modifier: Modifier = Modifier,
    isScanningActive: Boolean = true,
    scanMode: String = "continuous", // "continuous" or "single"
    scanDelayMs: Long = 2000L,
    onDelayChanged: (Long) -> Unit = {},
    onBarcodeScanned: (String) -> Unit
) {
    val context = LocalContext.current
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

    // Flash green pulse when barcode scanned
    LaunchedEffect(scanSuccessPulse) {
        if (scanSuccessPulse) {
            kotlinx.coroutines.delay(400)
            scanSuccessPulse = false
        }
    }

    // Cooldown countdown tracker for continuous mode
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

    // Laser Animation Sweep
    val infiniteTransition = rememberInfiniteTransition(label = "laser")
    val laserOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laserSweep"
    )

    val cameraExecutor = remember { java.util.concurrent.Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember { BarcodeScanning.getClient() }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            try {
                val cameraProvider = ProcessCameraProvider.getInstance(context).get()
                cameraProvider.unbindAll()
            } catch (_: Exception) {}
            try {
                cameraExecutor.shutdown()
            } catch (_: Exception) {}
            try {
                barcodeScanner.close()
            } catch (_: Exception) {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .border(2.dp, if (scanSuccessPulse) NeonZostaje else BorderDark, RoundedCornerShape(16.dp))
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
                                                            onBarcodeScanned(rawValue)
                                                        }
                                                    } else {
                                                        // Tryb ciągły - min. 2 sekundy (2s / 3s / 4s)
                                                        val effectiveDelay = maxOf(2000L, continuousDelayMs)
                                                        if ((currentTime - lastScanTime) >= effectiveDelay) {
                                                            lastScannedAwb = rawValue
                                                            lastScanTime = currentTime
                                                            scanSuccessPulse = true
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

            // Bounding Target Frame Overlay with Reticle Brackets and Laser Sweep
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                val frameColor = if (scanSuccessPulse) NeonZostaje else NeonB25
                Box(
                    modifier = Modifier
                        .width(280.dp)
                        .height(150.dp)
                        .drawWithContent {
                            drawContent()
                            val w = size.width
                            val h = size.height
                            val cornerLen = 28.dp.toPx()
                            val strokeW = 4.dp.toPx()
                            val cColor = frameColor.copy(alpha = if (scanSuccessPulse) 1f else 0.9f)

                            // Subtle ambient reticle frame
                            drawRoundRect(
                                color = frameColor.copy(alpha = 0.12f),
                                size = size,
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(14.dp.toPx(), 14.dp.toPx())
                            )

                            // Top-Left Corner Bracket
                            drawLine(cColor, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(cornerLen, 0f), strokeW)
                            drawLine(cColor, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(0f, cornerLen), strokeW)

                            // Top-Right Corner Bracket
                            drawLine(cColor, androidx.compose.ui.geometry.Offset(w, 0f), androidx.compose.ui.geometry.Offset(w - cornerLen, 0f), strokeW)
                            drawLine(cColor, androidx.compose.ui.geometry.Offset(w, 0f), androidx.compose.ui.geometry.Offset(w, cornerLen), strokeW)

                            // Bottom-Left Corner Bracket
                            drawLine(cColor, androidx.compose.ui.geometry.Offset(0f, h), androidx.compose.ui.geometry.Offset(cornerLen, h), strokeW)
                            drawLine(cColor, androidx.compose.ui.geometry.Offset(0f, h), androidx.compose.ui.geometry.Offset(0f, h - cornerLen), strokeW)

                            // Bottom-Right Corner Bracket
                            drawLine(cColor, androidx.compose.ui.geometry.Offset(w, h), androidx.compose.ui.geometry.Offset(w - cornerLen, h), strokeW)
                            drawLine(cColor, androidx.compose.ui.geometry.Offset(w, h), androidx.compose.ui.geometry.Offset(w, h - cornerLen), strokeW)

                            // Laser scanning line with vertical glow
                            val laserY = h * laserOffset
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        frameColor.copy(alpha = 0.3f),
                                        frameColor,
                                        frameColor.copy(alpha = 0.3f),
                                        Color.Transparent
                                    )
                                ),
                                start = androidx.compose.ui.geometry.Offset(0f, laserY),
                                end = androidx.compose.ui.geometry.Offset(w, laserY),
                                strokeWidth = 5.dp.toPx()
                            )
                        }
                ) {
                    // Status Badge overlay inside frame
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (lastScannedAwb.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .background(SurfaceDark.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
                                    .border(1.dp, if (scanSuccessPulse) NeonZostaje else NeonB10.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "OSTATNI: $lastScannedAwb",
                                    color = NeonB25,
                                    fontSize = 10.sp,
                                    style = AwbMonoStyle
                                )
                            }
                        }

                        // Mode & Cooldown HUD indicator
                        Box(
                            modifier = Modifier
                                .background(
                                    if (scanMode == "single" && isSingleScanned) NeonZostaje.copy(alpha = 0.95f)
                                    else if (remainingCooldownMs > 0L) StatusWarning.copy(alpha = 0.90f)
                                    else SurfaceDark.copy(alpha = 0.88f),
                                    RoundedCornerShape(8.dp)
                                )
                                .border(
                                    1.dp,
                                    if (scanMode == "single" && isSingleScanned) NeonZostaje
                                    else if (remainingCooldownMs > 0L) StatusWarning
                                    else BorderDark,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable(enabled = scanMode == "single" && isSingleScanned) {
                                    isSingleScanned = false
                                }
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = when {
                                    scanMode == "single" && isSingleScanned -> "✅ ZESKANOWANO • KLIKNIJ ABY PONOWIĆ"
                                    scanMode == "single" -> "⚪ TRYB POJEDYNCZY • SKANUJ 1 KOD"
                                    remainingCooldownMs > 0L -> "⏳ ODSTĘP: ${String.format(java.util.Locale.US, "%.1f", remainingCooldownMs / 1000f)}s"
                                    else -> "🟢 TRYB CIĄGŁY • GOTOWY (${continuousDelayMs / 1000}s)"
                                },
                                color = if ((scanMode == "single" && isSingleScanned) || remainingCooldownMs > 0L) Color.Black else TextPrimary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Top Control Bar: Collapsible Flashlight, Zoom, Resolution, and Delay Controls
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(6.dp)
            ) {
                if (!showSettingsOverlay) {
                    // Compact Mode: Small floating pills for minimal view obstruction
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Quick Toggle Button to expand settings
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .border(1.dp, NeonB25.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                                .clickable { showSettingsOverlay = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("⚙️ OPCJE KAMERY", color = NeonB25, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                Text("${zoomRatio.toInt()}x • $selectedResolution", color = Color.White.copy(alpha = 0.8f), fontSize = 9.sp)
                            }
                        }

                        // Quick Flashlight Button
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isTorchOn) NeonWc else Color.Black.copy(alpha = 0.75f))
                                .border(1.dp, BorderDark, RoundedCornerShape(20.dp))
                                .clickable {
                                    isTorchOn = !isTorchOn
                                    cameraControl?.enableTorch(isTorchOn)
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (isTorchOn) "💡 LATARKA" else "🔦 OFF",
                                color = if (isTorchOn) Color.Black else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    // Expanded Settings Overlay Panel
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.88f), RoundedCornerShape(12.dp))
                            .border(1.dp, NeonB25.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Title Bar with Hide Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "⚙️ USTAWIENIA KADRU & SKANOWANIA",
                                color = NeonB25,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NeonB10.copy(alpha = 0.3f))
                                    .border(1.dp, NeonB10, RoundedCornerShape(14.dp))
                                    .clickable { showSettingsOverlay = false }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    "🙈 SCHOWAJ ✕",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }

                        // Row 1: Zoom Ratio & Flashlight
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("ZOOM:", color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .background(Color.DarkGray.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    listOf(1.0f to "1x", 2.0f to "2x", 3.0f to "3x").forEach { (ratio, label) ->
                                        val isSelected = zoomRatio == ratio
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSelected) NeonB10 else Color.Transparent)
                                                .clickable {
                                                    zoomRatio = ratio
                                                    cameraControl?.setZoomRatio(ratio)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black
                                            )
                                        }
                                    }
                                }
                            }

                            // Flashlight button
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isTorchOn) NeonWc else Color.DarkGray.copy(alpha = 0.5f))
                                    .clickable {
                                        isTorchOn = !isTorchOn
                                        cameraControl?.enableTorch(isTorchOn)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (isTorchOn) "💡 ON" else "🔦 OFF",
                                    color = if (isTorchOn) Color.Black else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Row 2: Resolution Selection & Continuous Delay Configuration
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("JAKOŚĆ:", color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .background(Color.DarkGray.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    listOf("720p", "1080p").forEach { res ->
                                        val isSelected = selectedResolution == res
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isSelected) NeonB10 else Color.Transparent)
                                                .clickable { selectedResolution = res }
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = res,
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Black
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
                                    Text("OPÓŹN.:", color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Row(
                                        modifier = Modifier
                                            .background(Color.DarkGray.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                            .padding(2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        listOf(2000L to "2s (BAZA)", 3000L to "3s", 4000L to "4s").forEach { (ms, label) ->
                                            val isSelected = continuousDelayMs == ms
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (isSelected) NeonWc else Color.Transparent)
                                                    .clickable {
                                                        continuousDelayMs = ms
                                                        onDelayChanged(ms)
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (isSelected) Color.Black else Color.White,
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Black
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
