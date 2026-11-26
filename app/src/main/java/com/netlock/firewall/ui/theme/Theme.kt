package com.netlock.firewall.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.netlock.firewall.data.ThemeMode

/*
 * Same design language as Otter (Tamim Ahmed Rijan's apps): calm and professional.
 * - deep teal primary, slate-blue secondary, warm sand tertiary for small accents
 * - neutral, slightly cool surfaces (no tinted pastel backgrounds)
 * - Material 3 Expressive shape and motion: rounder shapes, spring-based MotionScheme.expressive()
 * NETLOCK adds one semantic colour: warm coral, used only for blocked / warning states.
 */

private val Light = lightColorScheme(
    primary = Color(0xFF006A65), onPrimary = Color.White,
    primaryContainer = Color(0xFFC6EEE9), onPrimaryContainer = Color(0xFF00201E),
    secondary = Color(0xFF4A6271), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E5F2), onSecondaryContainer = Color(0xFF051E2B),
    tertiary = Color(0xFF7D5700), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE2BC), onTertiaryContainer = Color(0xFF281800),
    error = Color(0xFFBA1A1A), onError = Color.White,
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7FAF9), onBackground = Color(0xFF181C1C),
    surface = Color(0xFFF7FAF9), onSurface = Color(0xFF181C1C),
    surfaceVariant = Color(0xFFDAE5E3), onSurfaceVariant = Color(0xFF3F4948),
    outline = Color(0xFF6F7978), outlineVariant = Color(0xFFBEC9C7),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F4F3),
    surfaceContainer = Color(0xFFEBEFEE), surfaceContainerHigh = Color(0xFFE5E9E8),
    surfaceContainerHighest = Color(0xFFDFE3E2),
    inverseSurface = Color(0xFF2D3131), inverseOnSurface = Color(0xFFEEF2F1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF82D5CE), onPrimary = Color(0xFF003734),
    primaryContainer = Color(0xFF00504C), onPrimaryContainer = Color(0xFFC6EEE9),
    secondary = Color(0xFFB1CADB), onSecondary = Color(0xFF1B3441),
    secondaryContainer = Color(0xFF324B59), onSecondaryContainer = Color(0xFFD3E5F2),
    tertiary = Color(0xFFEFC07F), onTertiary = Color(0xFF432C00),
    tertiaryContainer = Color(0xFF5F4100), onTertiaryContainer = Color(0xFFFFE2BC),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1514), onBackground = Color(0xFFDEE4E2),
    surface = Color(0xFF0F1514), onSurface = Color(0xFFDEE4E2),
    surfaceVariant = Color(0xFF3F4948), onSurfaceVariant = Color(0xFFBEC9C7),
    outline = Color(0xFF889392), outlineVariant = Color(0xFF3F4948),
    surfaceContainerLowest = Color(0xFF0A0F0F), surfaceContainerLow = Color(0xFF171D1C),
    surfaceContainer = Color(0xFF1B2120), surfaceContainerHigh = Color(0xFF252B2A),
    surfaceContainerHighest = Color(0xFF303635),
    inverseSurface = Color(0xFFDEE4E2), inverseOnSurface = Color(0xFF2D3131),
)

/** Semantic colours for allowed / blocked states that stay consistent even with wallpaper colours. */
@Immutable
data class StatusColors(
    val protected: Color,
    val onProtected: Color,
    val protectedContainer: Color,
    val onProtectedContainer: Color,
    val blocked: Color,
    val onBlocked: Color,
    val blockedContainer: Color,
    val onBlockedContainer: Color,
)

private val LightStatus = StatusColors(
    protected = Color(0xFF006A65), onProtected = Color.White,
    protectedContainer = Color(0xFFC6EEE9), onProtectedContainer = Color(0xFF00201E),
    blocked = Color(0xFFC2453A), onBlocked = Color.White,
    blockedContainer = Color(0xFFFFDAD4), onBlockedContainer = Color(0xFF410001),
)

private val DarkStatus = StatusColors(
    protected = Color(0xFF82D5CE), onProtected = Color(0xFF003734),
    protectedContainer = Color(0xFF00504C), onProtectedContainer = Color(0xFFC6EEE9),
    blocked = Color(0xFFFF8E80), onBlocked = Color(0xFF5C0F0A),
    blockedContainer = Color(0xFF5A2320), onBlockedContainer = Color(0xFFFFDAD4),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

object NetlockColors {
    val status: StatusColors
        @Composable get() = LocalStatusColors.current
}

private val base = Typography()
private val AppTypography = base.copy(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-1.5).sp),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp),
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

/** Big stat numbers: tabular so they don't jiggle as they change. */
val BigNumberStyle = TextStyle(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.5).sp, fontFeatureSettings = "tnum")

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
    largeIncreased = RoundedCornerShape(32.dp),
    extraLargeIncreased = RoundedCornerShape(40.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

@Composable
fun NetlockTheme(mode: ThemeMode, dynamicColor: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> Dark
        else -> Light
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            shapes = AppShapes,
            typography = AppTypography,
        ) {
            CompositionLocalProvider(LocalContentColor provides scheme.onBackground, content = content)
        }
    }
}
