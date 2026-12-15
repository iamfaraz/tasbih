package app.tasbih.counter.mobile.widget

import android.content.Context
import android.text.format.DateFormat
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
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import androidx.glance.unit.ColorProvider
import app.tasbih.counter.mobile.R
import app.tasbih.counter.mobile.Tab
import app.tasbih.counter.shared.DayLine
import app.tasbih.counter.shared.ForbiddenTime
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.dayLines
import app.tasbih.counter.shared.formatTimeLeft
import app.tasbih.counter.shared.fractionLeft
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.minutesLeft
import app.tasbih.counter.shared.today
import app.tasbih.counter.shared.ui.effectiveHijriAdjustment
import app.tasbih.counter.shared.ui.hijriDayAt
import java.time.LocalDate
import java.util.Date
import app.tasbih.counter.shared.R as SharedR

/**
 * M6, everything the Prayer tab shows for today: the five prayers with Jummah in place of
 * Dhuhr on Fridays, sunrise, the forbidden times, the voluntary prayers when they're turned
 * on, and the checks. A prayer's row opens the Prayer tab with its end time showing, and its
 * circle marks it as prayed. The other rows open the Prayer tab.
 */
class WholeDayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { WholeDayContent(app) }
        }
    }
}

@Composable
private fun WholeDayContent(app: TasbihApplication) {
    val context = LocalContext.current
    val config by app.prayerStore.config.collectAsState()
    val prayed by app.prayerStore.prayed.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val date = now.localDate()
    val days = remember(config, date) { config.today(date)?.let { it to config.today(date.plusDays(1)) } }
    val card = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(CardRadius)
        .background(widgetSurfaces.card)
    val day = days?.first
    val nextDay = days?.second
    if (day == null || nextDay == null) {
        Box(card) { NoLocation() }
        return
    }
    val lines = dayLines(day, nextDay, now, config.showVoluntary) { prayer ->
        prayed.isNotEmpty() && app.prayerStore.hasPrayed(date, prayer)
    }
    val hijri = hijriDayAt(date, now, day.maghrib, config.effectiveHijriAdjustment)

    Column(modifier = card.padding(horizontal = 12.dp, vertical = 10.dp)) {
        DayHeader(date, hijri, config.placeName ?: context.getString(SharedR.string.location_current))
        Spacer(GlanceModifier.height(6.dp))
        LazyColumn(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
            items(lines, itemId = { it.start.time * 4 + it.order }) { line ->
                when (line) {
                    is DayLine.Obligatory -> ObligatoryRow(line, date)
                    is DayLine.Sunrise -> SunriseRow(line)
                    is DayLine.Forbidden -> ForbiddenRow(line)
                    is DayLine.Voluntary -> VoluntaryRow(line)
                }
            }
        }
    }
}

/** Keeps item ids apart for lines that start at the same minute. */
private val DayLine.order: Long
    get() = when (this) {
        is DayLine.Obligatory -> 0
        is DayLine.Sunrise -> 1
        is DayLine.Forbidden -> 2
        is DayLine.Voluntary -> 3
    }

/** One row of the whole day: a name with an optional tag or note, then the time and what's at the end. */
@Composable
private fun DayRow(
    name: String,
    time: String,
    open: android.content.Intent,
    ink: ColorProvider,
    background: ColorProvider?,
    icon: Int? = null,
    tag: String? = null,
    tagBackground: ColorProvider? = null,
    tagInk: ColorProvider? = null,
    note: String? = null,
    bold: Boolean = false,
    end: @Composable () -> Unit = {},
) {
    // Filled rows are fully round, as in the design.
    val row = GlanceModifier.fillMaxWidth().cornerRadius(16.dp)
    Box(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = (if (background != null) row.background(background) else row)
                .height(32.dp)
                .padding(horizontal = 10.dp)
                .clickable(actionStartActivity(open)),
        ) {
            if (icon != null) {
                Image(
                    provider = ImageProvider(icon),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(ink),
                    modifier = GlanceModifier.size(14.dp),
                )
                Spacer(GlanceModifier.width(6.dp))
            }
            Text(
                name,
                style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
                maxLines = 1,
            )
            if (tag != null) {
                Spacer(GlanceModifier.width(6.dp))
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(tagBackground ?: GlanceTheme.colors.secondaryContainer)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(tag, style = TextStyle(color = tagInk ?: GlanceTheme.colors.onSecondaryContainer, fontSize = 10.sp), maxLines = 1)
                }
            }
            if (note != null) {
                Spacer(GlanceModifier.width(6.dp))
                Text(note, style = TextStyle(color = ink, fontSize = 11.sp), maxLines = 1)
            }
            Spacer(GlanceModifier.defaultWeight())
            Text(
                time,
                style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
                maxLines = 1,
            )
            end()
        }
    }
}

@Composable
private fun ObligatoryRow(line: DayLine.Obligatory, date: LocalDate) {
    val context = LocalContext.current
    val slot = line.slot
    val name = context.getString(slot.prayer.nameResOn(date))
    val isJummah = slot.prayer == Prayer.DHUHR && slot.prayer.nameResOn(date) == SharedR.string.prayer_jummah
    val next = line.nextStartsIn != null
    DayRow(
        name = name,
        time = shortTime(context, slot.start),
        open = WidgetLinks.endTime(context, slot.prayer),
        ink = if (next) GlanceTheme.colors.primary else GlanceTheme.colors.onSurface,
        background = if (next) GlanceTheme.colors.primaryContainer else null,
        tag = if (isJummah) context.getString(R.string.widget_friday) else null,
        note = line.nextStartsIn?.let { context.getString(R.string.widget_in, formatTimeLeft(it)) },
        bold = next,
    ) {
        Spacer(GlanceModifier.width(4.dp))
        PrayedCircle(slot, date, name)
    }
}

@Composable
private fun SunriseRow(line: DayLine.Sunrise) {
    val context = LocalContext.current
    DayRow(
        name = context.getString(SharedR.string.prayer_sunrise),
        time = shortTime(context, line.start),
        open = WidgetLinks.tab(context, Tab.PRAYER),
        ink = GlanceTheme.colors.onSurfaceVariant,
        background = null,
        icon = SharedR.drawable.ic_sun,
    ) { Spacer(GlanceModifier.width(36.dp)) }
}

@Composable
private fun ForbiddenRow(line: DayLine.Forbidden) {
    val context = LocalContext.current
    DayRow(
        name = context.getString(SharedR.string.prayer_forbidden),
        time = context.getString(
            SharedR.string.prayer_forbidden_range,
            shortTime(context, line.slot.start),
            shortTime(context, line.slot.end),
        ),
        open = WidgetLinks.tab(context, Tab.PRAYER),
        // The design fills every forbidden time, and the one running now is bold.
        ink = GlanceTheme.colors.onErrorContainer,
        background = GlanceTheme.colors.errorContainer,
        icon = R.drawable.widget_warning,
        bold = line.now,
    ) { Spacer(GlanceModifier.width(36.dp)) }
}

@Composable
private fun VoluntaryRow(line: DayLine.Voluntary) {
    val context = LocalContext.current
    DayRow(
        name = context.getString(line.window.prayer.nameRes),
        time = context.getString(
            SharedR.string.voluntary_range,
            shortTime(context, line.window.start),
            shortTime(context, line.window.end),
        ),
        open = WidgetLinks.tab(context, Tab.PRAYER),
        ink = GlanceTheme.colors.onSurfaceVariant,
        background = if (line.now) GlanceTheme.colors.surfaceVariant else null,
        tag = context.getString(R.string.widget_voluntary),
        tagBackground = GlanceTheme.colors.tertiaryContainer,
        tagInk = GlanceTheme.colors.onTertiaryContainer,
    ) { Spacer(GlanceModifier.width(36.dp)) }
}

/**
 * M7, the forbidden-time alert. During the forbidden time after sunrise and before Maghrib
 * it shows what kind it is, when it ends, and a ring counting down what's left. The rest of
 * the day it shows the next prayer, like the next prayer chip. Tapping opens the Prayer tab.
 */
class ForbiddenTimeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { ForbiddenTimeContent(app) }
        }
    }
}

@Composable
private fun ForbiddenTimeContent(app: TasbihApplication) {
    val context = LocalContext.current
    val config by app.prayerStore.config.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val date = now.localDate()
    val day = remember(config, date) { config.today(date) }
    val slot = day?.forbiddenSlotAt(now)
    if (slot == null) {
        NextPrayerContent(app)
        return
    }
    val until = DateFormat.getTimeFormat(context).format(slot.end)
    val kind = context.getString(
        if (slot.kind == ForbiddenTime.AFTER_SUNRISE) R.string.widget_after_sunrise else R.string.widget_before_maghrib,
        until,
    )
    val ringPx = (44 * context.resources.displayMetrics.density).toInt()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(PillRadius)
            .background(GlanceTheme.colors.errorContainer)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.PRAYER))),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = GlanceModifier.size(48.dp).cornerRadius(24.dp).background(GlanceTheme.colors.error),
        ) {
            Image(
                provider = ImageProvider(R.drawable.widget_warning),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onError),
                modifier = GlanceModifier.size(24.dp),
            )
        }
        Spacer(GlanceModifier.width(12.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                context.getString(SharedR.string.prayer_forbidden),
                style = TextStyle(color = GlanceTheme.colors.onErrorContainer, fontSize = 17.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Text(kind, style = TextStyle(color = GlanceTheme.colors.onErrorContainer, fontSize = 13.sp), maxLines = 1)
        }
        Box(contentAlignment = Alignment.Center, modifier = GlanceModifier.size(44.dp)) {
            Image(
                provider = ImageProvider(R.drawable.widget_ring_track),
                contentDescription = null,
                colorFilter = ColorFilter.tint(widgetSurfaces.card),
                modifier = GlanceModifier.size(44.dp),
            )
            Image(
                provider = ImageProvider(ringArc(slot.fractionLeft(now), ringPx)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.error),
                modifier = GlanceModifier.size(44.dp),
            )
            Text(
                context.getString(R.string.widget_minutes_short, slot.minutesLeft(now).toInt()),
                style = TextStyle(color = GlanceTheme.colors.onErrorContainer, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
    }
}
