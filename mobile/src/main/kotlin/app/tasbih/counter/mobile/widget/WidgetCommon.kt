package app.tasbih.counter.mobile.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.material3.ColorProviders
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tasbih.counter.mobile.MainActivity
import app.tasbih.counter.mobile.R
import app.tasbih.counter.mobile.Tab
import app.tasbih.counter.mobile.dynamicColorAvailable
import app.tasbih.counter.mobile.widgetAppScheme
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.TasbihApplication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import app.tasbih.counter.shared.R as SharedR

/** The app's own colours for widgets, used when Material You is off or the phone lacks it. */
private val AppWidgetColors = ColorProviders(light = widgetAppScheme(dark = false), dark = widgetAppScheme(dark = true))

/**
 * The backgrounds and lines the Figma designs use, which Glance's colour roles don't cover.
 * In Material You, cards sit on the surface container colour, a soft tint of the wallpaper's
 * colour, rather than the near-white surface; the countdown sits on the stronger surface
 * container high; and dividers use outline variant. The colours live in widget_colors.xml.
 */
class WidgetSurfaces(
    /** Behind most widgets. */
    val card: ColorProvider,
    /** Behind the countdown widgets, a step stronger than [card]. */
    val cardHigh: ColorProvider,
    /** Behind the pill-shaped widgets. */
    val pill: ColorProvider,
    /** Dividers, ring tracks and empty dots. */
    val line: ColorProvider,
)

private val YouSurfaces = WidgetSurfaces(
    card = ColorProvider(R.color.widget_you_card),
    cardHigh = ColorProvider(R.color.widget_you_card_high),
    pill = ColorProvider(R.color.widget_you_pill),
    line = ColorProvider(R.color.widget_you_line),
)

/** The app's own colours: paper cards and sand pills, as before, with lines in the empty-bead sand. */
private val AppSurfaces = WidgetSurfaces(
    card = ColorProvider(R.color.widget_app_card),
    cardHigh = ColorProvider(R.color.widget_app_card_high),
    pill = ColorProvider(R.color.widget_app_pill),
    line = ColorProvider(R.color.widget_app_line),
)

private val LocalWidgetSurfaces = staticCompositionLocalOf { AppSurfaces }

/** The surfaces for the colours chosen in settings. Read it inside [WidgetTheme]. */
val widgetSurfaces: WidgetSurfaces
    @Composable get() = LocalWidgetSurfaces.current

/** The corners of card-shaped widgets, as in the designs. Pill-shaped widgets use [PillRadius]. */
val CardRadius: Dp = 28.dp

/** The corners of the one-row widgets, which are fully round at their usual height. */
val PillRadius: Dp = 36.dp

/**
 * Draws a widget in the colours chosen in settings: the wallpaper's (Material You) where
 * the phone has them, and the app's own otherwise. Changing the setting redraws widgets.
 */
@Composable
fun WidgetTheme(content: @Composable () -> Unit) {
    val app = LocalContext.current.applicationContext as TasbihApplication
    val settings by app.settings.values.collectAsState()
    val dynamic = settings.colorStyle.usesDynamicColor(dynamicColorAvailable)
    CompositionLocalProvider(LocalWidgetSurfaces provides if (dynamic) YouSurfaces else AppSurfaces) {
        GlanceTheme(colors = if (dynamic) GlanceTheme.colors else AppWidgetColors, content = content)
    }
}

/**
 * A big number, such as a countdown, set as in the designs: DM Sans at its display optical
 * size, bold and tightly spaced. Widgets can only set text in the phone's own fonts, so the
 * number is drawn as a picture, white for the widget to tint, and read out as [text].
 */
@Composable
fun BigNumber(text: String, sizeSp: Float, color: ColorProvider, modifier: GlanceModifier = GlanceModifier) {
    val context = LocalContext.current
    val metrics = context.resources.displayMetrics
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(SharedR.font.dm_sans)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
        setFontVariationSettings("'wght' $BIG_NUMBER_WEIGHT, 'opsz' 40")
        letterSpacing = BIG_NUMBER_SPACING
        this.color = android.graphics.Color.WHITE
    }
    // Every digit is as tall as the others, so the picture's height doesn't jump as the number changes.
    val digits = Rect().also { paint.getTextBounds("0123456789", 0, 10, it) }
    val margin = (paint.textSize * 0.06f).toInt() + 1
    val widthPx = (paint.measureText(text) + 2 * margin).toInt().coerceIn(1, MAX_NUMBER_PX)
    val heightPx = (digits.height() + 2 * margin).coerceIn(1, MAX_NUMBER_PX)
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).drawText(text, margin.toFloat(), (margin - digits.top).toFloat(), paint)
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = text,
        colorFilter = ColorFilter.tint(color),
        modifier = modifier.size((widthPx / metrics.density).dp, (heightPx / metrics.density).dp),
    )
}

/** DM Sans Bold, as the designs set their countdowns, with the letters drawn 4% closer. */
private const val BIG_NUMBER_WEIGHT = 700
private const val BIG_NUMBER_SPACING = -0.04f
private const val MAX_NUMBER_PX = 900

/**
 * The time widgets draw for. Widgets read it as state, so moving it on redraws any widget
 * that's on screen, and [WidgetRefresh] moves it on at each prayer, and each minute while
 * a countdown is showing.
 */
object WidgetClock {
    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    fun tick() {
        _now.value = System.currentTimeMillis()
    }
}

/**
 * Opens the app from a widget. An app that's already open gets the request through
 * [MainActivity.onNewIntent] instead of starting again. Each request has its own data,
 * so Android keeps the intents for different taps apart.
 */
object WidgetLinks {
    fun tab(context: Context, tab: Tab): Intent =
        Intent(context, MainActivity::class.java)
            .setData(Uri.parse("tasbih-widget://open/${tab.name}"))
            .putExtra(MainActivity.EXTRA_TAB, tab.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** The Prayer tab, with [prayer]'s end time showing, as when its name is tapped in the app. */
    fun endTime(context: Context, prayer: Prayer): Intent =
        tab(context, Tab.PRAYER)
            .setData(Uri.parse("tasbih-widget://end/${prayer.name}"))
            .putExtra(MainActivity.EXTRA_SHOW_END, prayer.name)

    /** The prayer calendar, open on [day] in the day view. */
    fun calendar(context: Context, day: LocalDate): Intent =
        tab(context, Tab.PRAYER)
            .setData(Uri.parse("tasbih-widget://calendar/$day"))
            .putExtra(MainActivity.EXTRA_CALENDAR_DAY, day.toEpochDay())
}

/**
 * The arc of the counter ring, drawn white so the widget can tint it. It matches
 * [R.drawable.widget_ring_track]: a circle of radius 45 with a stroke of 10, out of 100.
 * The size is capped, because widget pictures travel between processes.
 */
fun ringArc(progress: Float, sizePx: Int): Bitmap {
    val size = sizePx.coerceIn(48, MAX_RING_PX)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    if (progress <= 0f) return bitmap
    val stroke = size * 0.1f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = android.graphics.Color.WHITE
    }
    val inset = size * 0.05f
    val bounds = RectF(inset, inset, size - inset, size - inset)
    Canvas(bitmap).drawArc(bounds, -90f, 360f * progress.coerceAtMost(1f), false, paint)
    return bitmap
}

private const val MAX_RING_PX = 360

/** What a prayer widget shows until the app knows where the phone is. Tapping opens the Prayer tab. */
@Composable
fun NoLocation(modifier: GlanceModifier = GlanceModifier) {
    val context = LocalContext.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
            .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.PRAYER))),
    ) {
        Text(
            context.getString(R.string.widget_no_location),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, textAlign = TextAlign.Center),
        )
    }
}
