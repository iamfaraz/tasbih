package app.tasbih.counter.mobile.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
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
import app.tasbih.counter.mobile.Tab
import app.tasbih.counter.shared.DayTimeline
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.StepKind
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.TimelineKind
import app.tasbih.counter.shared.dayTimeline
import app.tasbih.counter.shared.daysAround
import app.tasbih.counter.shared.formatTimeLeft
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.stepCountdown
import app.tasbih.counter.shared.today
import java.util.Date
import app.tasbih.counter.shared.R as SharedR

/**
 * M15, the day as a line: from half an hour before Fajr to half an hour after Isha, with a
 * tick for each prayer, the forbidden times in red, Ishraq and Duha when voluntary prayers are
 * shown, and a marker at the time now. Above it is the next step, as on the Prayer tab.
 * Tapping it opens the Prayer tab.
 */
class TimelineWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { TimelineContent(app) }
        }
    }
}

@Composable
private fun TimelineContent(app: TasbihApplication) {
    val context = LocalContext.current
    val config by app.prayerStore.config.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val date = now.localDate()
    val pill = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(36.dp)
        .background(GlanceTheme.colors.surfaceVariant)
        .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.PRAYER)))
    val day = config.today(date)
    val days = config.daysAround(date)
    if (day == null || days == null) {
        Box(pill) { NoLocation() }
        return
    }
    val step = stepCountdown(days, now, config.showVoluntary)
    val timeline = dayTimeline(day, now, config.showVoluntary)

    val density = context.resources.displayMetrics.density
    val widthPx = ((LocalSize.current.width.value - 2 * PAD_DP) * density).toInt()
    val heightPx = (BAR_DP * density).toInt()
    val labels = Prayer.entries.map { context.getString(it.nameResOn(date)).take(1) }
    val layers = timelineLayers(timeline, labels, widthPx, heightPx, density)

    Column(modifier = pill.padding(horizontal = PAD_DP.dp, vertical = 10.dp)) {
        if (step != null) {
            val danger = step.next.kind == StepKind.FORBIDDEN_STARTS
            Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                Image(
                    provider = ImageProvider(step.next.prayer?.icon() ?: when {
                        danger -> R.drawable.widget_warning
                        step.next.kind == StepKind.TAHAJJUD -> SharedR.drawable.ic_crescent
                        else -> SharedR.drawable.ic_sun
                    }),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(if (danger) GlanceTheme.colors.error else GlanceTheme.colors.primary),
                    modifier = GlanceModifier.size(16.dp),
                )
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    context.getString(step.next.nameRes),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
                Text(
                    context.getString(R.string.widget_in, formatTimeLeft(step.millisLeft(now))),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.defaultWeight())
        }
        if (layers != null) {
            Box(modifier = GlanceModifier.fillMaxWidth().height(BAR_DP.dp)) {
                Layer(layers.track, ColorFilter.tint(GlanceTheme.colors.surface))
                Layer(layers.voluntary, ColorFilter.tint(GlanceTheme.colors.tertiary))
                Layer(layers.forbidden, ColorFilter.tint(GlanceTheme.colors.error))
                Layer(layers.marks, ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant))
                layers.now?.let { Layer(it, ColorFilter.tint(GlanceTheme.colors.primary)) }
            }
        }
    }
}

@Composable
private fun Layer(bitmap: Bitmap, tint: ColorFilter) {
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = null,
        colorFilter = tint,
        contentScale = ContentScale.FillBounds,
        modifier = GlanceModifier.fillMaxSize(),
    )
}

private const val PAD_DP = 16
private const val BAR_DP = 30

/** The timeline drawn in white, one bitmap for each colour the widget tints it with. */
class TimelineLayers(val track: Bitmap, val voluntary: Bitmap, val forbidden: Bitmap, val marks: Bitmap, val now: Bitmap?)

/**
 * Draws [timeline] at [width] by [height] pixels: a rounded track in the top half, spans on
 * it, a tick under it for each prayer with [labels] (one letter for each of the five) below,
 * and a dot and line at the time now. Null when the widget is too narrow to draw it.
 */
fun timelineLayers(timeline: DayTimeline, labels: List<String>, width: Int, height: Int, density: Float): TimelineLayers? {
    if (width < 40 || height < 10) return null
    val w = width.coerceAtMost(MAX_WIDTH_PX)
    val scale = w.toFloat() / width
    val h = (height * scale).toInt().coerceAtLeast(10)
    val d = density * scale
    fun blank() = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    val inset = 6 * d
    val trackTop = 2 * d
    val trackBottom = trackTop + 8 * d
    val radius = (trackBottom - trackTop) / 2
    fun x(along: Float) = inset + along * (w - 2 * inset)

    val track = blank().also { Canvas(it).drawRoundRect(RectF(inset, trackTop, w - inset, trackBottom), radius, radius, white) }
    val voluntary = blank()
    val forbidden = blank()
    timeline.spans.forEach { span ->
        val target = if (span.kind == TimelineKind.FORBIDDEN) forbidden else voluntary
        val left = x(span.from)
        val right = x(span.to).coerceAtLeast(left + 2 * d)
        Canvas(target).drawRoundRect(RectF(left, trackTop, right, trackBottom), radius / 2, radius / 2, white)
    }
    val marks = blank()
    Canvas(marks).apply {
        val text = Paint(white).apply {
            textSize = 10 * d
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        timeline.ticks.forEach { tick ->
            val tx = x(tick.at)
            drawRect(tx - 0.75f * d, trackBottom + 1 * d, tx + 0.75f * d, trackBottom + 4 * d, white)
            labels.getOrNull(tick.prayer.ordinal)?.let { drawText(it, tx, (h - 2 * d).coerceAtLeast(trackBottom + 12 * d), text) }
        }
    }
    val now = timeline.now?.let { along ->
        blank().also {
            val nx = x(along)
            Canvas(it).apply {
                drawRect(nx - 1 * d, 0f, nx + 1 * d, trackBottom + 3 * d, white)
                drawCircle(nx, (trackTop + trackBottom) / 2, 5 * d, white)
            }
        }
    }
    return TimelineLayers(track, voluntary, forbidden, marks, now)
}

private const val MAX_WIDTH_PX = 1000
