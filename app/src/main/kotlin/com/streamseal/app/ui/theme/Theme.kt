package com.streamseal.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.streamseal.core.model.ThemeMode

private val StreamSealLightColors = lightColorScheme(
    primary = Color(0xFF0E6BA8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD0E7FF),
    onPrimaryContainer = Color(0xFF001D35),
    secondary = Color(0xFF3E6373),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E6EE),
    onSecondaryContainer = Color(0xFF071F28),
    tertiary = Color(0xFF006D77),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7FAFC),
    onBackground = Color(0xFF171C20),
    surface = Color(0xFFF7FAFC),
    onSurface = Color(0xFF171C20),
    surfaceVariant = Color(0xFFE1E8EE),
    onSurfaceVariant = Color(0xFF424B52),
    outline = Color(0xFF727C84),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val StreamSealDarkColors = darkColorScheme(
    primary = Color(0xFF8CC8FF),
    onPrimary = Color(0xFF003258),
    primaryContainer = Color(0xFF00497C),
    onPrimaryContainer = Color(0xFFD0E7FF),
    secondary = Color(0xFFA7CBD9),
    onSecondary = Color(0xFF0E3443),
    secondaryContainer = Color(0xFF264B5B),
    onSecondaryContainer = Color(0xFFD4E6EE),
    tertiary = Color(0xFF7AD7E1),
    onTertiary = Color(0xFF00363C),
    background = Color(0xFF0F1418),
    onBackground = Color(0xFFDFE3E8),
    surface = Color(0xFF0F1418),
    onSurface = Color(0xFFDFE3E8),
    surfaceVariant = Color(0xFF3E4850),
    onSurfaceVariant = Color(0xFFC0C8CE),
    outline = Color(0xFF8A9299),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

@Composable
fun StreamSealTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> StreamSealDarkColors
        else -> StreamSealLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
