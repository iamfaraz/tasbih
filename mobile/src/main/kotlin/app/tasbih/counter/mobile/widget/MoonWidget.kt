package app.tasbih.counter.mobile.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tasbih.counter.mobile.R
import app.tasbih.counter.shared.MoonMonth
import app.tasbih.counter.shared.MoonPhase
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.hijriMonthLength
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.today
import app.tasbih.counter.shared.ui.effectiveHijriAdjustment
import app.tasbih.counter.shared.ui.hijriDayAt
import java.util.Date

/**
 * M14, the moon and the Hijri month: the moon as it looks on today's Hijri date, its phase,
 * the date in English and Arabic, and the white days (the 13th to the 15th), with a bar for
 * how far through the month it is. Like the app, the date moves on at Maghrib. Tapping it
 * opens the calendar on today.
 */
class MoonWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { MoonContent(app) }
        }
    }
}

@Composable
private fun MoonContent(app: TasbihApplication) {
    val context = LocalContext.current
    val config by app.prayerStore.config.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val date = now.localDate()
    val adjustment = config.effectiveHijriAdjustment
    val maghrib = remember(config, date) { config.today(date)?.maghrib }
    val afterMaghrib = maghrib != null && now.after(maghrib)
    val hijri = hijriDayAt(date, now, maghrib, adjustment)
    val card = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(24.dp)
        .background(GlanceTheme.colors.surface)
        .clickable(actionStartActivity(WidgetLinks.calendar(context, date)))
    if (hijri == null) {
        // Outside the years the Hijri calendar covers there's nothing to show but the way in.
        Box(card) {}
        return
    }
    val month = MoonMonth(hijri, hijriMonthLength(date, adjustment + if (afterMaghrib) 1 else 0))
    val moonPx = (MOON_DP * context.resources.displayMetrics.density).toInt()

    Column(modifier = card.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Box(contentAlignment = Alignment.Center, modifier = GlanceModifier.size(MOON_DP.dp)) {
                Image(
                    provider = ImageProvider(R.drawable.widget_circle_filled),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.surfaceVariant),
                    modifier = GlanceModifier.size(MOON_DP.dp),
                )
                Image(
                    provider = ImageProvider(moonBitmap(month.lit.toFloat(), month.waxing, moonPx)),
                    contentDescription = context.getString(month.phase.nameRes),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.tertiary),
                    modifier = GlanceModifier.size(MOON_DP.dp),
                )
            }
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    hijri.day.toString(),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 28.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Text(
                    hijri.monthName,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                    maxLines = 1,
                )
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(
            context.getString(month.phase.nameRes),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Text(
            hijri.arabic,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(6.dp))
        val whiteDays = month.daysToWhiteDays
        val note = when (whiteDays) {
            0 -> context.getString(R.string.widget_white_days_today)
            1 -> context.getString(R.string.widget_white_days_tomorrow)
            null -> month.length?.let { context.getString(R.string.widget_day_of_month, hijri.day, it) }
                ?: context.getString(R.string.widget_day_of_month_unknown, hijri.day)
            else -> context.getString(R.string.widget_white_days_in, whiteDays)
        }
        Box(
            modifier = GlanceModifier
                .cornerRadius(10.dp)
                .background(if (whiteDays == 0) GlanceTheme.colors.primaryContainer else GlanceTheme.colors.secondaryContainer)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(
                note,
                style = TextStyle(
                    color = if (whiteDays == 0) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSecondaryContainer,
                    fontSize = 11.sp,
                ),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        LinearProgressIndicator(
            progress = month.progress,
            color = GlanceTheme.colors.tertiary,
            backgroundColor = GlanceTheme.colors.surfaceVariant,
            modifier = GlanceModifier.fillMaxWidth().height(4.dp).cornerRadius(2.dp),
        )
    }
}

private const val MOON_DP = 44

private val MoonPhase.nameRes: Int
    get() = when (this) {
        MoonPhase.WAXING_CRESCENT -> R.string.moon_waxing_crescent
        MoonPhase.FIRST_QUARTER -> R.string.moon_first_quarter
        MoonPhase.WAXING_GIBBOUS -> R.string.moon_waxing_gibbous
        MoonPhase.FULL -> R.string.moon_full
        MoonPhase.WANING_GIBBOUS -> R.string.moon_waning_gibbous
        MoonPhase.LAST_QUARTER -> R.string.moon_last_quarter
        MoonPhase.WANING_CRESCENT -> R.string.moon_waning_crescent
    }

/**
 * The lit part of the moon, drawn white so the widget can tint it, over the disc of
 * [R.drawable.widget_circle_filled]: a circle of radius 11 out of 24. [lit] runs from 0 at
 * new moon to 1 at full. The lit side is on the right while it grows, as seen from the
 * northern hemisphere, and on the left as it shrinks.
 */
fun moonBitmap(lit: Float, waxing: Boolean, sizePx: Int): Bitmap {
    val size = sizePx.coerceIn(48, MAX_MOON_PX)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val k = lit.coerceIn(0f, 1f)
    if (k <= 0.005f) return bitmap
    val centre = size / 2f
    val radius = size * 11f / 24f
    val disc = RectF(centre - radius, centre - radius, centre + radius, centre + radius)
    val half = Path().apply {
        // From the top, round the lit side to the bottom.
        arcTo(disc, -90f, if (waxing) 180f else -180f)
        close()
    }
    val width = radius * kotlin.math.abs(1 - 2 * k)
    val terminator = Path().apply {
        addOval(RectF(centre - width, centre - radius, centre + width, centre + radius), Path.Direction.CW)
    }
    half.op(terminator, if (k >= 0.5f) Path.Op.UNION else Path.Op.DIFFERENCE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    Canvas(bitmap).drawPath(half, paint)
    return bitmap
}

private const val MAX_MOON_PX = 240
