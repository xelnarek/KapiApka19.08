package com.example.ui.theme

import android.content.Context
import android.content.Intent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

val NeonZostaje = Color(0xFF00FF66)
val NeonError = Color(0xFFFF3366)
val NeonB25 = Color(0xFF00E5FF)
val NeonB10 = Color(0xFF3399FF)
val NeonPaton = Color(0xFFFF9900)
val NeonWc = Color(0xFFFF00CC)
val DarkBackground = Color(0xFF0A0E17)
val DarkBackgroundElevated = Color(0xFF121826)
val SurfaceInput = Color(0xFF1A2233)
val SurfaceDark = Color(0xFF121722)
val SurfaceVariantDark = Color(0xFF1E2738)
val SurfaceCardHighlight = Color(0xFF24304A)
val SurfaceGlass = Color(0x22FFFFFF)
val BorderDark = Color(0xFF2A374E)
val BorderSpecular = Color(0xFF3D4F6E)
val TextPrimary = Color(0xFFF0F4F8)
val TextSecondary = Color(0xFFB0C4DE)
val TextMuted = Color(0xFF7A8BA9)
val GlobalAmberGold = Color(0xFFFFC107)
val GlobalAmberBright = Color(0xFFFFD54F)
val CarrierDhlYellow = Color(0xFFFFCC00)
val CarrierFedExPurple = Color(0xFF4D148C)
val StatusWarning = Color(0xFFFF9800)
val AdrAmber = Color(0xFFFFB300)
val SectorB25 = NeonB25

val HeaderGradient = Brush.verticalGradient(
    listOf(Color(0xFF1E2738), Color(0xFF121722))
)

val SpaceGroteskFontFamily = FontFamily.Default
val JetBrainsMonoFontFamily = FontFamily.Monospace
val AwbMonoStyle = TextStyle(fontFamily = FontFamily.Monospace)
val MetricMonoStyle = TextStyle(fontFamily = FontFamily.Monospace)

@Composable fun KapiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = NeonB25,
            background = DarkBackground,
            surface = SurfaceDark
        ),
        content = content
    )
}

fun configureAppCheck(context: Context? = null, intent: Intent? = null) {}

object FirebaseAppBootstrap {
    fun initialize(context: Context): Boolean = com.example.FirebaseAppBootstrap.initialize(context)
}

@Composable fun FirebaseAppBootstrap(content: @Composable () -> Unit) { content() }
