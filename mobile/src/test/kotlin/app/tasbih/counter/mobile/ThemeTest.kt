package app.tasbih.counter.mobile

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeTest {
    private val warning = Color(0xFFC28F3E)

    @Test
    fun takesTheAppsRolesFromTheScheme() {
        val scheme = lightColorScheme(
            primary = Color(0xFF3355AA),
            onPrimary = Color(0xFFFFFFFF),
            tertiary = Color(0xFF884466),
            surface = Color(0xFFFAF8FF),
            onSurface = Color(0xFF1A1B20),
        )
        val colors = tasbihColorsFrom(scheme, warning)
        assertEquals(scheme.primary, colors.accent)
        assertEquals(scheme.onPrimary, colors.onAccent)
        assertEquals(scheme.tertiary, colors.gold)
        assertEquals(scheme.surface, colors.paper)
        assertEquals(scheme.onSurface, colors.ink)
        assertEquals(scheme.onSurfaceVariant, colors.muted)
        assertEquals(scheme.surfaceContainer, colors.card)
        assertEquals(scheme.secondaryContainer, colors.sand)
        assertEquals(scheme.outlineVariant, colors.line)
        assertEquals(scheme.surfaceContainerHighest, colors.beadEmpty)
    }

    @Test
    fun theWarningKeepsTheAppsGold() {
        assertEquals(warning, tasbihColorsFrom(lightColorScheme(), warning).warning)
        assertEquals(warning, tasbihColorsFrom(darkColorScheme(tertiary = Color.Red), warning).warning)
    }
}
