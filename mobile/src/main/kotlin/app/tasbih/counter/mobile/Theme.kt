package app.tasbih.counter.mobile

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import app.tasbih.counter.shared.ColorStyle
import app.tasbih.counter.shared.ui.SansFamily

data class TasbihColors(
    val paper: Color,
    val card: Color,
    val sand: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val gold: Color,
    val line: Color,
    val beadEmpty: Color,
    /**
     * Marks a forbidden prayer time while it's running. It stays the app's own gold even
     * with Material You, so a warning never takes on a wallpaper colour that reads as calm.
     */
    val warning: Color,
)

private val Light = TasbihColors(
    paper = Color(0xFFFFFDF8),
    card = Color(0xFFFBF2E3),
    sand = Color(0xFFF0DCAE),
    ink = Color(0xFF12302E),
    muted = Color(0xFF5E716D),
    accent = Color(0xFF17625E),
    onAccent = Color(0xFFFFFDF8),
    gold = Color(0xFFC28F3E),
    line = Color(0xFFF3EADB),
    beadEmpty = Color(0xFFEBDDBF),
    warning = Color(0xFFC28F3E),
)

private val Dark = TasbihColors(
    paper = Color(0xFF0F1C1B),
    card = Color(0xFF182A28),
    sand = Color(0xFF2B4340),
    ink = Color(0xFFF6EEDF),
    muted = Color(0xFFA7B5B0),
    accent = Color(0xFF7CC4BC),
    onAccent = Color(0xFF0F1C1B),
    gold = Color(0xFFE3B765),
    line = Color(0xFF20312F),
    beadEmpty = Color(0xFF2B403C),
    warning = Color(0xFFE3B765),
)

val LocalColors = staticCompositionLocalOf { Light }

val colors: TasbihColors
    @Composable get() = LocalColors.current

private val typography = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontFamily = SansFamily),
        titleMedium = titleMedium.copy(fontFamily = SansFamily),
        bodyLarge = bodyLarge.copy(fontFamily = SansFamily),
        bodyMedium = bodyMedium.copy(fontFamily = SansFamily),
        labelLarge = labelLarge.copy(fontFamily = SansFamily),
    )
}

/** Whether this phone can take its colours from the wallpaper. Android 12 added that. */
val dynamicColorAvailable: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * The app's roles taken from a Material You scheme. Gold, the highlight for the current
 * bead and the Hijri dates, becomes the scheme's tertiary colour. [warning] is passed in,
 * because it keeps the app's own gold.
 */
fun tasbihColorsFrom(scheme: ColorScheme, warning: Color) = TasbihColors(
    paper = scheme.surface,
    card = scheme.surfaceContainer,
    sand = scheme.secondaryContainer,
    ink = scheme.onSurface,
    muted = scheme.onSurfaceVariant,
    accent = scheme.primary,
    onAccent = scheme.onPrimary,
    gold = scheme.tertiary,
    line = scheme.outlineVariant,
    beadEmpty = scheme.surfaceContainerHighest,
    warning = warning,
)

/** The Material scheme for the app's own palette, so stock components match it. */
private fun appScheme(palette: TasbihColors, dark: Boolean) =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        background = palette.paper,
        surface = palette.paper,
        onSurface = palette.ink,
        onSurfaceVariant = palette.muted,
        surfaceContainerHigh = palette.card,
        surfaceContainerHighest = palette.sand,
        outline = palette.muted,
    )

/**
 * The app's own palette as a Material scheme for the home screen widgets, which also use
 * the container colours: sand behind the counter ring, and card for chips and pills.
 */
fun widgetAppScheme(dark: Boolean): ColorScheme {
    val palette = if (dark) Dark else Light
    return appScheme(palette, dark).copy(
        primaryContainer = palette.sand,
        onPrimaryContainer = palette.ink,
        secondaryContainer = palette.card,
        onSecondaryContainer = palette.ink,
        tertiary = palette.gold,
        // Gold chips for the voluntary prayers, in place of Material's stock pink.
        tertiaryContainer = if (dark) Color(0xFF4A3A1C) else Color(0xFFF6E3BE),
        onTertiaryContainer = if (dark) Color(0xFFF6E3BE) else Color(0xFF3A2A0A),
        surfaceVariant = palette.card,
        outlineVariant = palette.line,
    )
}

/**
 * Draws the app in Material You colours when [style] asks for them and the phone has them,
 * and in the app's own colours otherwise. The sky behind the prayer countdown keeps its own
 * colours either way, because they show the time of day.
 */
@Composable
fun TasbihTheme(style: ColorStyle = ColorStyle.MATERIAL_YOU, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val own = if (dark) Dark else Light
    val context = LocalContext.current
    val dynamic = style.usesDynamicColor(dynamicColorAvailable)
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> appScheme(own, dark)
    }
    val palette = if (dynamic) tasbihColorsFrom(scheme, warning = own.warning) else own
    CompositionLocalProvider(LocalColors provides palette) {
        MaterialTheme(colorScheme = scheme, typography = typography) {
            ProvideTextStyle(TextStyle(fontFamily = SansFamily, color = palette.ink), content)
        }
    }
}
