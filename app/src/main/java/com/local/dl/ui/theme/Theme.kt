package com.local.dl.ui.theme

import android.content.Context
import androidx.core.content.edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Identidad de FreeTube DL: Material 3 con color de marca "amarillo miel".
 * Antes la app tomaba el color del fondo de pantalla (sin identidad propia).
 *
 * - Claro: papel cálido, nada de blanco quemante; la miel vive en los
 *   contenedores y el oro oscuro en el texto/acento (contraste AA).
 * - Oscuro: casi-negro cálido con la miel brillante como acento.
 */

// ---- Claro (papel cálido) ----
private val LightColors = lightColorScheme(
    primary = Color(0xFF7C5800),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDEA6),
    onPrimaryContainer = Color(0xFF271900),
    inversePrimary = Color(0xFFF4BE48),
    secondary = Color(0xFF6D5C3F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF7E0BC),
    onSecondaryContainer = Color(0xFF251A04),
    tertiary = Color(0xFF4C6700),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCDEE85),
    onTertiaryContainer = Color(0xFF141F00),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFF8EF),
    onBackground = Color(0xFF201B10),
    surface = Color(0xFFFFF8EF),
    onSurface = Color(0xFF201B10),
    surfaceVariant = Color(0xFFEEE1CC),
    onSurfaceVariant = Color(0xFF4D4639),
    outline = Color(0xFF7F7667),
    outlineVariant = Color(0xFFD0C5B4),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF363027),
    inverseOnSurface = Color(0xFFFBEFDF),
    surfaceTint = Color(0xFF7C5800),
    surfaceDim = Color(0xFFE4D8C7),
    surfaceBright = Color(0xFFFFF8EF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFEF1E1),
    surfaceContainer = Color(0xFFF9ECDB),
    surfaceContainerHigh = Color(0xFFF3E6D6),
    surfaceContainerHighest = Color(0xFFEEE0D0),
)

// ---- Oscuro (cálido, no invertido) ----
private val DarkColors = darkColorScheme(
    primary = Color(0xFFF4BE48),
    onPrimary = Color(0xFF412D00),
    primaryContainer = Color(0xFF5E4400),
    onPrimaryContainer = Color(0xFFFFDEA6),
    inversePrimary = Color(0xFF7C5800),
    secondary = Color(0xFFDAC4A0),
    onSecondary = Color(0xFF3B2F15),
    secondaryContainer = Color(0xFF53452A),
    onSecondaryContainer = Color(0xFFF7E0BC),
    tertiary = Color(0xFFB1D16C),
    onTertiary = Color(0xFF243600),
    tertiaryContainer = Color(0xFF394E00),
    onTertiaryContainer = Color(0xFFCDEE85),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF18140C),
    onBackground = Color(0xFFECE1D0),
    surface = Color(0xFF18140C),
    onSurface = Color(0xFFECE1D0),
    surfaceVariant = Color(0xFF4D4639),
    onSurfaceVariant = Color(0xFFD0C5B4),
    outline = Color(0xFF999080),
    outlineVariant = Color(0xFF4D4639),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFECE1D0),
    inverseOnSurface = Color(0xFF363027),
    surfaceTint = Color(0xFFF4BE48),
    surfaceDim = Color(0xFF18140C),
    surfaceBright = Color(0xFF3F3A30),
    surfaceContainerLowest = Color(0xFF120F08),
    surfaceContainerLow = Color(0xFF201B10),
    surfaceContainer = Color(0xFF241F15),
    surfaceContainerHigh = Color(0xFF2F291F),
    surfaceContainerHighest = Color(0xFF3A3329),
)

/** Preferencia de tema del usuario. SYSTEM = sigue a Android. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

object ThemePrefs {
    private const val FILE = "freetube_prefs"
    private const val KEY = "theme_mode"

    fun load(ctx: Context): ThemeMode = runCatching {
        ThemeMode.valueOf(
            ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .getString(KEY, null) ?: ThemeMode.SYSTEM.name
        )
    }.getOrDefault(ThemeMode.SYSTEM)

    fun save(ctx: Context, mode: ThemeMode) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY, mode.name) }
    }
}

@Composable
fun FreeTubeTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}
