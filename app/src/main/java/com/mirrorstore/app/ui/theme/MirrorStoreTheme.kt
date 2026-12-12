package com.mirrorstore.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mirrorstore.app.domain.model.AccentPreset
import com.mirrorstore.app.domain.model.ThemeMode

/**
 * Hand-crafted Material 3 Play-style color schemes for Android 8–11 (API 26–30) or when the user
 * disables Material You Dynamic Color and chooses an accent preset.
 */
object MirrorStorePalettes {

    fun lightSchemeFor(preset: AccentPreset): ColorScheme = when (preset) {
        AccentPreset.PLAY_BLUE -> lightColorScheme(
            primary = Color(0xFF0B57D0),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD3E3FD),
            onPrimaryContainer = Color(0xFF041E49),
            secondary = Color(0xFF00639B),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFC2E7FF),
            onSecondaryContainer = Color(0xFF001D35),
            tertiary = Color(0xFF146C2E),
            tertiaryContainer = Color(0xFFC4EED0),
            background = Color(0xFFF8FAFD),
            onBackground = Color(0xFF1F1F1F),
            surface = Color(0xFFF8FAFD),
            onSurface = Color(0xFF1F1F1F),
            surfaceVariant = Color(0xFFE1E6EF),
            onSurfaceVariant = Color(0xFF444746)
        )
        AccentPreset.EMERALD -> lightColorScheme(
            primary = Color(0xFF01875F),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFC4EED0),
            onPrimaryContainer = Color(0xFF002114),
            secondary = Color(0xFF3E6657),
            secondaryContainer = Color(0xFFC0ECD9),
            background = Color(0xFFF6FBF8),
            surface = Color(0xFFF6FBF8),
            surfaceVariant = Color(0xFFDCE5DF)
        )
        AccentPreset.VIOLET -> lightColorScheme(
            primary = Color(0xFF6750A4),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFEADDFF),
            onPrimaryContainer = Color(0xFF21005D),
            secondary = Color(0xFF625B71),
            secondaryContainer = Color(0xFFE8DEF8),
            background = Color(0xFFFEF7FF),
            surface = Color(0xFFFEF7FF),
            surfaceVariant = Color(0xFFE7E0EC)
        )
        AccentPreset.CORAL -> lightColorScheme(
            primary = Color(0xFF9C4146),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDAD9),
            onPrimaryContainer = Color(0xFF40000A),
            secondary = Color(0xFF775656),
            secondaryContainer = Color(0xFFFFDAD9),
            background = Color(0xFFFFF8F7),
            surface = Color(0xFFFFF8F7),
            surfaceVariant = Color(0xFFF4DDDC)
        )
        AccentPreset.AMBER -> lightColorScheme(
            primary = Color(0xFF7A5900),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDEA1),
            onPrimaryContainer = Color(0xFF261900),
            secondary = Color(0xFF6B5C3F),
            secondaryContainer = Color(0xFFF5E0BB),
            background = Color(0xFFFFF8F2),
            surface = Color(0xFFFFF8F2),
            surfaceVariant = Color(0xFFEEE1CF)
        )
    }

    fun darkSchemeFor(preset: AccentPreset): ColorScheme = when (preset) {
        AccentPreset.PLAY_BLUE -> darkColorScheme(
            primary = Color(0xFFA8C7FA),
            onPrimary = Color(0xFF062E6F),
            primaryContainer = Color(0xFF0842A0),
            onPrimaryContainer = Color(0xFFD3E3FD),
            secondary = Color(0xFF7FCFFF),
            onSecondary = Color(0xFF003355),
            secondaryContainer = Color(0xFF004A77),
            onSecondaryContainer = Color(0xFFC2E7FF),
            tertiary = Color(0xFF6DD58C),
            tertiaryContainer = Color(0xFF0F5223),
            background = Color(0xFF131314),
            onBackground = Color(0xFFE3E3E3),
            surface = Color(0xFF131314),
            onSurface = Color(0xFFE3E3E3),
            surfaceVariant = Color(0xFF2B2D30),
            onSurfaceVariant = Color(0xFFC4C7C5)
        )
        AccentPreset.EMERALD -> darkColorScheme(
            primary = Color(0xFF6DD58C),
            onPrimary = Color(0xFF003923),
            primaryContainer = Color(0xFF005236),
            onPrimaryContainer = Color(0xFFC4EED0),
            secondary = Color(0xFFA5D0BE),
            secondaryContainer = Color(0xFF264E40),
            background = Color(0xFF111412),
            surface = Color(0xFF111412),
            surfaceVariant = Color(0xFF2A312D)
        )
        AccentPreset.VIOLET -> darkColorScheme(
            primary = Color(0xFFD0BCFF),
            onPrimary = Color(0xFF381E72),
            primaryContainer = Color(0xFF4F378B),
            onPrimaryContainer = Color(0xFFEADDFF),
            secondary = Color(0xFFCCC2DC),
            secondaryContainer = Color(0xFF4A4458),
            background = Color(0xFF141218),
            surface = Color(0xFF141218),
            surfaceVariant = Color(0xFF322F37)
        )
        AccentPreset.CORAL -> darkColorScheme(
            primary = Color(0xFFFFB3B4),
            onPrimary = Color(0xFF5F131C),
            primaryContainer = Color(0xFF7E2A30),
            onPrimaryContainer = Color(0xFFFFDAD9),
            secondary = Color(0xFFE6BDBD),
            secondaryContainer = Color(0xFF5D3F40),
            background = Color(0xFF1A1111),
            surface = Color(0xFF1A1111),
            surfaceVariant = Color(0xFF3B2C2C)
        )
        AccentPreset.AMBER -> darkColorScheme(
            primary = Color(0xFFF6BE48),
            onPrimary = Color(0xFF402D00),
            primaryContainer = Color(0xFF5C4200),
            onPrimaryContainer = Color(0xFFFFDEA1),
            secondary = Color(0xFFD8C4A0),
            secondaryContainer = Color(0xFF52452A),
            background = Color(0xFF17130B),
            surface = Color(0xFF17130B),
            surfaceVariant = Color(0xFF363024)
        )
    }
}

val MirrorStoreTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )
)

@Composable
fun MirrorStoreTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    accentPreset: AccentPreset = AccentPreset.PLAY_BLUE,
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val baseScheme = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (useDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (useDarkTheme) {
            MirrorStorePalettes.darkSchemeFor(accentPreset)
        } else {
            MirrorStorePalettes.lightSchemeFor(accentPreset)
        }
    }

    val finalScheme = if (useDarkTheme && amoledBlack) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0A),
            surfaceContainer = Color(0xFF121212)
        )
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = finalScheme,
        typography = MirrorStoreTypography,
        content = content
    )
}
