package com.tommasoberlose.anotherwidget.ui.compose.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Fallback Material 3 color schemes seeded from Another Widget's signature `#0092CA` accent
 * for devices or contexts where dynamic color is disabled or unavailable.
 */
object AnotherWidgetTokens {
    val BrandSeed = Color(0xFF0092CA)

    val PreviewCornerRadius = 24.dp
    val GroupCornerRadius = 16.dp
    val InnerItemCornerRadius = 4.dp
    val HorizontalPadding = 16.dp
    val SectionSpacing = 16.dp
    val MinRowHeight = 56.dp
    val MinTouchTarget = 48.dp

    val LightFallbackScheme: ColorScheme = lightColorScheme(
        primary = Color(0xFF00658E),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFC6E7FF),
        onPrimaryContainer = Color(0xFF001E2E),
        secondary = Color(0xFF4F616E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD2E5F5),
        onSecondaryContainer = Color(0xFF0B1D29),
        tertiary = Color(0xFF62597C),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE8DDFF),
        onTertiaryContainer = Color(0xFF1E1635),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        background = Color(0xFFF6FAFE),
        onBackground = Color(0xFF181C20),
        surface = Color(0xFFF6FAFE),
        onSurface = Color(0xFF181C20),
        surfaceVariant = Color(0xFFDDE3EA),
        onSurfaceVariant = Color(0xFF41484D),
        outline = Color(0xFF71787E),
        outlineVariant = Color(0xFFC1C7CE),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF0F4F8),
        surfaceContainer = Color(0xFFEAEFF3),
        surfaceContainerHigh = Color(0xFFE5E9ED),
        surfaceContainerHighest = Color(0xFFDFE3E7)
    )

    val DarkFallbackScheme: ColorScheme = darkColorScheme(
        primary = Color(0xFF83CFFF),
        onPrimary = Color(0xFF00344C),
        primaryContainer = Color(0xFF004C6C),
        onPrimaryContainer = Color(0xFFC6E7FF),
        secondary = Color(0xFFB6C9D8),
        onSecondary = Color(0xFF21323F),
        secondaryContainer = Color(0xFF374956),
        onSecondaryContainer = Color(0xFFD2E5F5),
        tertiary = Color(0xFFCCC0E9),
        onTertiary = Color(0xFF332B4B),
        tertiaryContainer = Color(0xFF4A4263),
        onTertiaryContainer = Color(0xFFE8DDFF),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        background = Color(0xFF101417),
        onBackground = Color(0xFFDFE3E7),
        surface = Color(0xFF101417),
        onSurface = Color(0xFFDFE3E7),
        surfaceVariant = Color(0xFF41484D),
        onSurfaceVariant = Color(0xFFC1C7CE),
        outline = Color(0xFF8B9198),
        outlineVariant = Color(0xFF41484D),
        surfaceContainerLowest = Color(0xFF0A0F12),
        surfaceContainerLow = Color(0xFF181C20),
        surfaceContainer = Color(0xFF1C2024),
        surfaceContainerHigh = Color(0xFF262B2E),
        surfaceContainerHighest = Color(0xFF313539)
    )

    val ExpressiveShapes = Shapes(
        extraSmall = RoundedCornerShape(4.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(28.dp)
    )

    val ExpressiveTypography = Typography(
        titleLarge = TextStyle(
            fontWeight = FontWeight.Medium,
            fontSize = 22.sp,
            lineHeight = 28.sp
        ),
        titleMedium = TextStyle(
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 24.sp
        ),
        bodyLarge = TextStyle(
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp
        ),
        bodyMedium = TextStyle(
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp
        ),
        labelLarge = TextStyle(
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
    )
}

/**
 * Root Material 3 Expressive theme for Another Widget configuration screens.
 * Uses Android dynamic color by default (API 31+ / minSdk 36) with `#0092CA`-seeded fallback.
 * Home-screen RemoteViews colors remain independent and unaffected.
 */
@Composable
fun AnotherWidgetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> AnotherWidgetTokens.DarkFallbackScheme
        else -> AnotherWidgetTokens.LightFallbackScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AnotherWidgetTokens.ExpressiveTypography,
        shapes = AnotherWidgetTokens.ExpressiveShapes,
        content = content
    )
}
