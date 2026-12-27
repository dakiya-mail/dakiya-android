package email.dakiya.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Dakiya's own colours, the same tokens as packages/theme/tokens.css: graphite when dark, paper when light. */
@Immutable
data class DakiyaColors(
    val bg: Color,
    val panel: Color,
    val panel2: Color,
    val hover: Color,
    val selected: Color,
    val line: Color,
    val lineStrong: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val primaryBg: Color,
    val primaryFg: Color,
    val accent: Color,
    val accentText: Color,
    val flag: Color,
    val important: Color,
    /** Behind pictures with see-through parts: light behind dark artwork, dark behind light. Soft, not glaring. */
    val pictureLight: Color,
    val pictureDark: Color,
)

val Graphite = DakiyaColors(
    bg = Color(0xFF0B0B0C),
    panel = Color(0xFF131314),
    panel2 = Color(0xFF18181A),
    hover = Color(0xFF1A1A1C),
    selected = Color(0xFF212124),
    line = Color(0xFF212123),
    lineStrong = Color(0xFF2E2E32),
    text = Color(0xFFEDEDEE),
    text2 = Color(0xFFB6B6BA),
    text3 = Color(0xFF8B8B91),
    primaryBg = Color(0xFFEDEDEE),
    primaryFg = Color(0xFF0B0B0C),
    accent = Color(0xFF8F8DF5),
    accentText = Color(0xFF8F8DF5),
    flag = Color(0xFFF0A35E),
    important = Color(0xFFF0716A),
    pictureLight = Color(0xFFE4E4E1),
    pictureDark = Color(0xFF2C2C30),
)

val Paper = DakiyaColors(
    bg = Color(0xFFF2F2F0),
    panel = Color(0xFFFFFFFF),
    panel2 = Color(0xFFFFFFFF),
    hover = Color(0xFFF1F1EF),
    selected = Color(0xFFEAEAE8),
    line = Color(0xFFE8E8E5),
    lineStrong = Color(0xFFD5D5D1),
    text = Color(0xFF161617),
    text2 = Color(0xFF48484D),
    text3 = Color(0xFF6C6C73),
    primaryBg = Color(0xFF161617),
    primaryFg = Color(0xFFFFFFFF),
    accent = Color(0xFF8F8DF5),
    // color-mix(in srgb, accent 62%, #000)
    accentText = Color(0xFF5957A0),
    flag = Color(0xFFC2660F),
    important = Color(0xFFC9372C),
    pictureLight = Color(0xFFFFFFFF),
    pictureDark = Color(0xFF2C2C30),
)

val LocalDakiya = staticCompositionLocalOf { Graphite }

object Dk {
    val colors: DakiyaColors @Composable get() = LocalDakiya.current
}

@Composable
fun DakiyaTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Graphite else Paper
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.primaryBg, onPrimary = c.primaryFg, secondary = c.accent, onSecondary = c.primaryFg,
            background = c.bg, onBackground = c.text, surface = c.bg, onSurface = c.text,
            surfaceVariant = c.panel2, onSurfaceVariant = c.text2, surfaceContainer = c.panel, surfaceContainerHigh = c.panel2,
            surfaceContainerLow = c.panel, surfaceContainerHighest = c.selected, surfaceContainerLowest = c.bg,
            outline = c.lineStrong, outlineVariant = c.line, error = c.important, onError = c.primaryFg,
            secondaryContainer = c.selected, onSecondaryContainer = c.text, primaryContainer = c.selected, onPrimaryContainer = c.text,
        )
    } else {
        lightColorScheme(
            primary = c.primaryBg, onPrimary = c.primaryFg, secondary = c.accentText, onSecondary = c.primaryFg,
            background = c.bg, onBackground = c.text, surface = c.bg, onSurface = c.text,
            surfaceVariant = c.panel2, onSurfaceVariant = c.text2, surfaceContainer = c.panel, surfaceContainerHigh = c.panel2,
            surfaceContainerLow = c.panel, surfaceContainerHighest = c.selected, surfaceContainerLowest = c.panel,
            outline = c.lineStrong, outlineVariant = c.line, error = c.important, onError = c.primaryFg,
            secondaryContainer = c.selected, onSecondaryContainer = c.text, primaryContainer = c.selected, onPrimaryContainer = c.text,
        )
    }
    val base = Typography()
    val type = base.copy(
        titleLarge = base.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.copy(fontSize = 15.sp),
        bodyMedium = base.bodyMedium.copy(fontSize = 14.sp),
        labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    )
    CompositionLocalProvider(LocalDakiya provides c) {
        MaterialTheme(colorScheme = scheme, typography = type) {
            // Plain text's line height follows its size, so smaller words (hints, notes) are not spaced as if they were
            // 15 sp. Only here, not in the typography: text fields blend between its styles, and em cannot mix with sp.
            CompositionLocalProvider(LocalTextStyle provides type.bodyLarge.copy(lineHeight = 1.4.em), content = content)
        }
    }
}

/** A switch as the web's checkboxes are when on: the accent behind a white knob; off, a quiet track. */
@Composable
fun dkSwitchColors(): androidx.compose.material3.SwitchColors {
    val c = Dk.colors
    return androidx.compose.material3.SwitchDefaults.colors(
        checkedThumbColor = Color.White, checkedTrackColor = c.accent, checkedBorderColor = c.accent,
        uncheckedThumbColor = c.text3, uncheckedTrackColor = c.panel2, uncheckedBorderColor = c.lineStrong,
    )
}
