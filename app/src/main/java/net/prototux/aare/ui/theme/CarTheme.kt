package net.prototux.aare.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Mereview's in-car identity: deep ink surfaces, electric aqua controls and warm amber highlights.
 *
 * Car screens are viewed from ~70 cm at a glance, so sizes follow the car-UI rule of thumb:
 * touch targets ≥ 76 dp, body text ≥ 24 sp, and no more than two text styles per card.
 */
@Immutable
data class CarDimens(
    val touchTarget: Dp = 80.dp,
    val railWidth: Dp = 104.dp,
    val gutter: Dp = 16.dp,
    val cardRadius: Dp = 30.dp,
    val iconSize: Dp = 38.dp,
    val scale: Float = 1f,
)

fun carDimensForScale(scale: Float): CarDimens {
    val s = scale.coerceIn(0.68f, 1f)
    return CarDimens(
        touchTarget = (80f * s).dp,
        railWidth = (104f * s).dp,
        gutter = (16f * s).dp,
        cardRadius = (30f * s).dp,
        iconSize = (38f * s).dp,
        scale = s,
    )
}

private fun TextStyle.scaled(scale: Float) = copy(fontSize = fontSize * scale, lineHeight = lineHeight * scale)

private fun carTypography(scale: Float) = CarType.copy(
    displaySmall = CarType.displaySmall.scaled(scale),
    headlineMedium = CarType.headlineMedium.scaled(scale),
    headlineSmall = CarType.headlineSmall.scaled(scale),
    titleLarge = CarType.titleLarge.scaled(scale),
    titleMedium = CarType.titleMedium.scaled(scale),
    bodyLarge = CarType.bodyLarge.scaled(scale),
    bodyMedium = CarType.bodyMedium.scaled(scale),
    labelLarge = CarType.labelLarge.scaled(scale),
    labelMedium = CarType.labelMedium.scaled(scale),
)

val LocalCarDimens = staticCompositionLocalOf { CarDimens() }

/** Optional custom background shared by the car navigation rail/dock and dashboard header. */
val LocalCarBarColor = staticCompositionLocalOf<Color?> { null }

/** Mereview cockpit palette: deep ink, electric aqua and warm amber. */
private val MereviewAqua = Color(0xFF54E5D5)
private val MereviewAmber = Color(0xFFFFB86B)

private val NightColors: ColorScheme = darkColorScheme(
    primary = MereviewAqua,
    onPrimary = Color(0xFF00201D),
    primaryContainer = Color(0xFF123B3A),
    onPrimaryContainer = Color(0xFFB9FFF5),
    secondary = Color(0xFFB5C8D8),
    onSecondary = Color(0xFF172632),
    secondaryContainer = Color(0xFF243746),
    onSecondaryContainer = Color(0xFFE0F0FA),
    tertiary = MereviewAmber,
    onTertiary = Color(0xFF2A1600),
    background = Color(0xFF080E17),
    onBackground = Color(0xFFEAF3F8),
    surface = Color(0xFF0B1420),
    onSurface = Color(0xFFEAF3F8),
    surfaceVariant = Color(0xFF192A38),
    onSurfaceVariant = Color(0xFFB0C2CF),
    surfaceContainerLowest = Color(0xFF050A11),
    surfaceContainerLow = Color(0xFF0E1A27),
    surfaceContainer = Color(0xFF142433),
    surfaceContainerHigh = Color(0xFF1B3040),
    surfaceContainerHighest = Color(0xFF263D4D),
    outline = Color(0xFF557080),
    outlineVariant = Color(0xFF2B4555),
    error = Color(0xFFFF8B83),
)

private val DayColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF087F78),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC7F4EC),
    onPrimaryContainer = Color(0xFF00201D),
    secondary = Color(0xFF456170),
    secondaryContainer = Color(0xFFDDEBF0),
    onSecondaryContainer = Color(0xFF132B36),
    tertiary = Color(0xFF9A5A16),
    onTertiary = Color.White,
    background = Color(0xFFF0F5F7),
    onBackground = Color(0xFF101D27),
    surface = Color(0xFFF5F8FA),
    onSurface = Color(0xFF101D27),
    surfaceVariant = Color(0xFFDCE7EC),
    onSurfaceVariant = Color(0xFF405460),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFEAF1F4),
    surfaceContainer = Color(0xFFE1EBEF),
    surfaceContainerHigh = Color(0xFFD7E4E9),
    surfaceContainerHighest = Color(0xFFCBDCE3),
    outline = Color(0xFF617985),
    outlineVariant = Color(0xFFB7C9D1),
)

private val CarType = Typography(
    displaySmall = TextStyle(fontSize = 46.sp, lineHeight = 54.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 29.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 24.sp, lineHeight = 32.sp),
    bodyMedium = TextStyle(fontSize = 22.sp, lineHeight = 30.sp),
    labelLarge = TextStyle(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
)

private val CarShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(38.dp),
)

@Composable
fun CarTheme(
    night: Boolean,
    palette: String = "mereview",
    accentColor: Color? = null,
    scale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val presetAccent = when (palette) {
        "blue" -> Color(0xFF64B5F6)
        "violet" -> Color(0xFFB39DDB)
        "amber" -> Color(0xFFFFB74D)
        "green" -> Color(0xFF81C784)
        else -> if (night) MereviewAqua else Color(0xFF087F78)
    }
    val accent = accentColor ?: presetAccent
    val context = LocalContext.current
    val fallbackBase = if (night) NightColors else DayColors
    val base = remember(context, night, palette) {
        if (palette == "material_you" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (night) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }.getOrDefault(fallbackBase)
        } else fallbackBase
    }
    val preset = when (palette) {
        "android_auto" -> if (night) darkColorScheme(
            primary = Color(0xFF8AB4F8), onPrimary = Color(0xFF062E6F),
            secondary = Color(0xFFFDD663), onSecondary = Color(0xFF332600),
            tertiary = Color(0xFFF28B82), background = Color.Black, onBackground = Color(0xFFF5F5F5),
            surface = Color(0xFF121212), onSurface = Color(0xFFF5F5F5),
            surfaceVariant = Color(0xFF303134), onSurfaceVariant = Color(0xFFB8B8B8),
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF202124),
            surfaceContainer = Color(0xFF303134), surfaceContainerHigh = Color(0xFF3C4043),
            surfaceContainerHighest = Color(0xFF484A4D), outline = Color(0xFF5F6368),
            outlineVariant = Color(0xFF3C4043), error = Color(0xFFF28B82),
        ) else lightColorScheme(
            primary = Color(0xFF1A73E8), onPrimary = Color.White,
            secondary = Color(0xFF188038), onSecondary = Color.White,
            tertiary = Color(0xFFD93025), background = Color(0xFFF8F9FA), onBackground = Color(0xFF202124),
            surface = Color.White, onSurface = Color(0xFF202124),
            surfaceVariant = Color(0xFFF1F3F4), onSurfaceVariant = Color(0xFF5F6368),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F9FA),
            surfaceContainer = Color(0xFFF1F3F4), surfaceContainerHigh = Color(0xFFE8EAED),
            surfaceContainerHighest = Color(0xFFDADCE0), outline = Color(0xFF80868B),
            outlineVariant = Color(0xFFDADCE0), error = Color(0xFFD93025),
        )
        "android_auto_2019" -> if (night) darkColorScheme(
            primary = Color(0xFF8AB4F8), onPrimary = Color(0xFF062E6F),
            secondary = Color(0xFF81C995), onSecondary = Color(0xFF00210B),
            tertiary = Color(0xFFFDD663), background = Color.Black, onBackground = Color.White,
            surface = Color(0xFF161719), onSurface = Color.White,
            surfaceVariant = Color(0xFF202124), onSurfaceVariant = Color(0xFFBDC1C6),
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF202124),
            surfaceContainer = Color(0xFF292A2E), surfaceContainerHigh = Color(0xFF303134),
            surfaceContainerHighest = Color(0xFF3C4043), outline = Color(0xFF5F6368),
            outlineVariant = Color(0xFF3C4043), error = Color(0xFFF28B82),
        ) else lightColorScheme(
            primary = Color(0xFF4285F4), onPrimary = Color.White,
            secondary = Color(0xFF34A853), onSecondary = Color(0xFF062E16),
            tertiary = Color(0xFFFBBC04), background = Color(0xFFF5F5F5), onBackground = Color(0xFF202124),
            surface = Color.White, onSurface = Color(0xFF202124),
            surfaceVariant = Color(0xFFE8EAED), onSurfaceVariant = Color(0xFF5F6368),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F9FA),
            surfaceContainer = Color(0xFFF1F3F4), surfaceContainerHigh = Color(0xFFE8EAED),
            surfaceContainerHighest = Color(0xFFDADCE0), outline = Color(0xFF80868B),
            outlineVariant = Color(0xFFDADCE0), error = Color(0xFFD93025),
        )
        "carplay" -> if (night) darkColorScheme(
            primary = Color(0xFF0A84FF), onPrimary = Color.White,
            secondary = Color(0xFFFF9F0A), onSecondary = Color(0xFF1C1C1E),
            tertiary = Color(0xFFFFD60A), background = Color(0xFF000000), onBackground = Color.White,
            surface = Color(0xFF1C1C1E), onSurface = Color.White,
            surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = Color(0xFFAEAEB2),
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF1C1C1E),
            surfaceContainer = Color(0xFF2C2C2E), surfaceContainerHigh = Color(0xFF38383A),
            surfaceContainerHighest = Color(0xFF48484A), outline = Color(0xFF636366),
            outlineVariant = Color(0xFF38383A), error = Color(0xFFFF453A),
        ) else lightColorScheme(
            primary = Color(0xFF007AFF), onPrimary = Color.White,
            secondary = Color(0xFFFF9500), onSecondary = Color(0xFF1C1C1E),
            tertiary = Color(0xFFFFCC00), background = Color(0xFFF2F2F7), onBackground = Color(0xFF1C1C1E),
            surface = Color.White, onSurface = Color(0xFF1C1C1E),
            surfaceVariant = Color(0xFFE5E5EA), onSurfaceVariant = Color(0xFF636366),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F2F7),
            surfaceContainer = Color(0xFFE5E5EA), surfaceContainerHigh = Color(0xFFD1D1D6),
            surfaceContainerHighest = Color(0xFFC7C7CC), outline = Color(0xFF8E8E93),
            outlineVariant = Color(0xFFD1D1D6), error = Color(0xFFFF3B30),
        )
        "high_contrast" -> if (night) darkColorScheme(
            primary = Color(0xFFFFD600), onPrimary = Color.Black,
            secondary = Color(0xFF80D8FF), onSecondary = Color.Black,
            tertiary = Color(0xFFFFD600), background = Color.Black, onBackground = Color.White,
            surface = Color(0xFF080808), onSurface = Color.White,
            surfaceVariant = Color(0xFF141414), onSurfaceVariant = Color(0xFFE6E6E6),
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF101010),
            surfaceContainer = Color(0xFF141414), surfaceContainerHigh = Color(0xFF1F1F1F),
            surfaceContainerHighest = Color(0xFF292929), outline = Color.White,
            outlineVariant = Color(0xFFBDBDBD), error = Color(0xFFFF6B6B),
        ) else lightColorScheme(
            primary = Color(0xFF5A4300), onPrimary = Color.White,
            secondary = Color(0xFF004D66), onSecondary = Color.White,
            background = Color.White, onBackground = Color.Black,
            surface = Color.White, onSurface = Color.Black,
            surfaceVariant = Color(0xFFF1F1F1), onSurfaceVariant = Color(0xFF202020),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F7F7),
            surfaceContainer = Color(0xFFF0F0F0), surfaceContainerHigh = Color(0xFFE5E5E5),
            surfaceContainerHighest = Color(0xFFDADADA), outline = Color.Black,
            outlineVariant = Color(0xFF555555), error = Color(0xFFB00020),
        )
        "night" -> darkColorScheme(
            primary = Color(0xFFFFB000), onPrimary = Color(0xFF2A1A00),
            secondary = Color(0xFFFFDEA6), onSecondary = Color(0xFF2A1A00),
            tertiary = Color(0xFFFF5A4E), background = Color.Black, onBackground = Color(0xFFFFDEA6),
            surface = Color(0xFF1A1200), onSurface = Color(0xFFFFDEA6),
            surfaceVariant = Color(0xFF261A00), onSurfaceVariant = Color(0xFFB38A3A),
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF1A1200),
            surfaceContainer = Color(0xFF261A00), surfaceContainerHigh = Color(0xFF332200),
            surfaceContainerHighest = Color(0xFF402B00), outline = Color(0xFF805A16),
            outlineVariant = Color(0xFF4A3200), error = Color(0xFFFF5A4E),
        )
        "retro" -> darkColorScheme(
            primary = Color(0xFF33FF66), onPrimary = Color(0xFF002910),
            secondary = Color(0xFF2EF2D0), onSecondary = Color(0xFF002820),
            tertiary = Color(0xFFFFB000), background = Color.Black, onBackground = Color(0xFFB8FFC8),
            surface = Color(0xFF04140A), onSurface = Color(0xFFB8FFC8),
            surfaceVariant = Color(0xFF08200F), onSurfaceVariant = Color(0xFF4FBF6E),
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF04140A),
            surfaceContainer = Color(0xFF08200F), surfaceContainerHigh = Color(0xFF0B2A14),
            surfaceContainerHighest = Color(0xFF103A1D), outline = Color(0xFF2A8A48),
            outlineVariant = Color(0xFF0F3D1E), error = Color(0xFFFF5A4E),
        )
        "material_you" -> base
        else -> base
    }
    val paletteAccent = palette in setOf("blue", "violet", "amber", "green")
    val accentOverride = accentColor ?: presetAccent.takeIf { paletteAccent }
    val scheme = preset.copy(
        primary = accentOverride ?: preset.primary,
        onPrimary = if (accentOverride != null) {
            if (night) Color(0xFF07151A) else Color.White
        } else preset.onPrimary,
        primaryContainer = if (accentOverride != null) accent.copy(alpha = if (night) 0.22f else 0.18f) else preset.primaryContainer,
        onPrimaryContainer = if (accentOverride != null) {
            if (night) Color(0xFFEAF3F8) else Color(0xFF101D27)
        } else preset.onPrimaryContainer,
        tertiary = if (accentOverride != null && palette == "amber") accent else preset.tertiary,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = carTypography(scale.coerceIn(0.68f, 1f)),
        shapes = CarShapes,
        content = content,
    )
}

/** Phone typography and shapes are deliberately distinct from the in-car display theme. */
private val PhoneType = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 29.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 25.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

private val PhoneShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Mereview phone UI: editorial dashboard typography and softer, layered surfaces. */
@Composable
fun PhoneTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) NightColors else DayColors,
        typography = PhoneType,
        shapes = PhoneShapes,
        content = content,
    )
}
