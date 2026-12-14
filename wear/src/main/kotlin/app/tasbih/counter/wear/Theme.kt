package app.tasbih.counter.wear

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Typography
import androidx.wear.compose.material3.dynamicColorScheme
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.ui.SansFamily

private val Sand = Color(0xFFF0DCAE)
private val Teal = Color(0xFF7CC4BC)
private val BeadEmpty = Color(0xFF2B403C)
private val Ink = Color(0xFF12302E)
private val Cream = Color(0xFFF6EEDF)
private val CardDark = Color(0xFF182A28)

/**
 * Marks a forbidden prayer time while it's running. It stays the app's own gold even with
 * Material You, so a warning never takes on a calm wallpaper colour.
 */
val Gold = Color(0xFFE3B765)

/**
 * The app's own colours. The roles the screens use are primary (the dhikr name), primary
 * container (filled beads), tertiary (the current bead) and surface container high (empty
 * beads), so a Material You scheme can stand in for this one.
 */
private val AppScheme = ColorScheme(
    primary = Sand,
    onPrimary = Ink,
    primaryContainer = Teal,
    onPrimaryContainer = Ink,
    tertiary = Gold,
    surfaceContainerLow = CardDark,
    surfaceContainer = CardDark,
    surfaceContainerHigh = BeadEmpty,
    onSurface = Cream,
    onSurfaceVariant = Color(0xFFA7B5B0),
    background = Color.Black,
    onBackground = Cream,
)

/**
 * The phone's palette on the watch's true black, which is kindest to its OLED screen. With
 * Material You chosen on the phone, a watch that offers dynamic colours (Wear OS 6 and
 * later, taken from the watch face) uses those instead. Older watches keep the app's own.
 */
@Composable
fun TasbihWearTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as TasbihApplication
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val dynamic = remember(context) { dynamicColorScheme(context) }
    val scheme = dynamic?.takeIf { settings.colorStyle.usesDynamicColor(available = true) } ?: AppScheme
    MaterialTheme(colorScheme = scheme, typography = Typography(SansFamily), content = content)
}
