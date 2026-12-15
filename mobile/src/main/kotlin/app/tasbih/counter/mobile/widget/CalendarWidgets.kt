package app.tasbih.counter.mobile.widget

import android.content.Context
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
import androidx.glance.LocalGlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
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
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.tasbih.counter.mobile.R
import app.tasbih.counter.shared.CALENDAR_FIRST_DAY
import app.tasbih.counter.shared.CALENDAR_LAST_DAY
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.PrayerStore
import app.tasbih.counter.shared.StreakDay
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.monthGrid
import app.tasbih.counter.shared.today
import app.tasbih.counter.shared.ui.effectiveHijriAdjustment
import app.tasbih.counter.shared.ui.hijriDayAt
import app.tasbih.counter.shared.ui.hijriSpan
import app.tasbih.counter.shared.weekStreak
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayStyle
import java.time.temporal.WeekFields
import java.util.Date
import java.util.Locale
import app.tasbih.counter.shared.R as SharedR

/** How many of [date]'s five prayers are marked. Marks are kept for the last week only. */
private fun PrayerStore.prayedCount(date: LocalDate): Int = Prayer.entries.count { hasPrayed(date, it) }

/**
 * M8, the prayer calendar as a widget: the Gregorian month with the Hijri months it spans,
 * and five dots under each day, one for each prayer marked. The arrows change the month and
 * a day opens the calendar's day view on it.
 */
class MonthWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { MonthContent(app) }
        }
    }
}

@Composable
private fun MonthContent(app: TasbihApplication) {
    val context = LocalContext.current
    val id = LocalGlanceId.current
    val config by app.prayerStore.config.collectAsState()
    val prayed by app.prayerStore.prayed.collectAsState()
    val months by WidgetUiState.months.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val today = Date(nowMillis).localDate()
    val month = months[id] ?: YearMonth.from(today)
    val locale = Locale.getDefault()
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val weeks = monthGrid(month, firstDay)
    val span = hijriSpan(month.atDay(1), month.atEndOfMonth(), config.effectiveHijriAdjustment)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(CardRadius)
            .background(widgetSurfaces.card)
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            MonthArrow(R.drawable.widget_chevron_left, -1, context.getString(SharedR.string.calendar_previous))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = GlanceModifier.defaultWeight()) {
                Text(
                    month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                if (span != null) {
                    Text(
                        span,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                        maxLines = 1,
                    )
                }
            }
            MonthArrow(R.drawable.widget_chevron_right, 1, context.getString(SharedR.string.calendar_next))
        }
        Spacer(GlanceModifier.height(4.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            (0L until 7L).forEach { offset ->
                Text(
                    firstDay.plus(offset).getDisplayName(DayStyle.NARROW, locale),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight(),
                )
            }
        }
        weeks.forEach { week ->
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight()) {
                week.forEach { date ->
                    val marked = if (date == null || prayed.isEmpty()) 0 else app.prayerStore.prayedCount(date)
                    DayCell(date, date == today, date != null && date.isAfter(today), marked, GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

@Composable
private fun MonthArrow(icon: Int, by: Long, label: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = GlanceModifier
            .size(32.dp)
            .cornerRadius(16.dp)
            .background(GlanceTheme.colors.secondaryContainer)
            .clickable(actionRunCallback<ChangeMonthAction>(actionParametersOf(ChangeMonthAction.BY to by)))
            .semantics { contentDescription = label },
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer),
            modifier = GlanceModifier.size(18.dp),
        )
    }
}

@Composable
private fun DayCell(date: LocalDate?, isToday: Boolean, isFuture: Boolean, marked: Int, modifier: GlanceModifier) {
    if (date == null) {
        Spacer(modifier)
        return
    }
    val context = LocalContext.current
    val dateLabel = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()))
    // As in the design: today is one filled rounded box around its number and dots,
    // and days still to come are greyed out.
    val numberInk = when {
        isToday -> GlanceTheme.colors.onPrimary
        isFuture -> GlanceTheme.colors.outline
        else -> GlanceTheme.colors.onSurface
    }
    val dotTrack = if (isToday) GlanceTheme.colors.primaryContainer else widgetSurfaces.track
    val dotFill = if (isToday) GlanceTheme.colors.onPrimary else GlanceTheme.colors.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .clickable(actionStartActivity(WidgetLinks.calendar(context, date)))
            .semantics { contentDescription = context.getString(R.string.widget_prayed_count, dateLabel, marked) },
    ) {
        val cell = if (isToday) {
            GlanceModifier.padding(horizontal = 4.dp, vertical = 3.dp).cornerRadius(10.dp).background(GlanceTheme.colors.primary)
        } else {
            GlanceModifier.padding(horizontal = 4.dp, vertical = 3.dp)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = cell) {
            Text(
                date.dayOfMonth.toString(),
                style = TextStyle(
                    color = numberInk,
                    fontSize = 14.sp,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(2.dp))
            Box {
                Image(
                    provider = ImageProvider(R.drawable.widget_dots_5),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(dotTrack),
                    modifier = GlanceModifier.width(DOTS_W.dp).height(DOTS_H.dp),
                )
                if (marked > 0) {
                    Image(
                        provider = ImageProvider(DOTS[marked.coerceIn(1, DOTS.size) - 1]),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(dotFill),
                        modifier = GlanceModifier.width(DOTS_W.dp).height(DOTS_H.dp),
                    )
                }
            }
        }
    }
}

/** The size of the row of dots under each day, as in the design. */
private const val DOTS_W = 28
private const val DOTS_H = 4

/** One to five filled dots, for that many prayers marked. */
private val DOTS = listOf(
    R.drawable.widget_dots_1,
    R.drawable.widget_dots_2,
    R.drawable.widget_dots_3,
    R.drawable.widget_dots_4,
    R.drawable.widget_dots_5,
)

/** Moves the month widget a month back or on, within the months the app's calendar offers. */
class ChangeMonthAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val by = parameters[BY] ?: return
        val shown = WidgetUiState.months.value[glanceId] ?: YearMonth.now()
        val target = shown.plusMonths(by)
        if (target < YearMonth.from(CALENDAR_FIRST_DAY) || target > YearMonth.from(CALENDAR_LAST_DAY)) return
        WidgetUiState.moveMonth(glanceId, by)
        MonthWidget().update(context, glanceId)
    }

    companion object {
        val BY = ActionParameters.Key<Long>("by")
    }
}

/**
 * M9, the week streak: the last seven days, each ring filling as that day's prayers are
 * marked, with today highlighted. A day opens the calendar's day view on it.
 */
class WeekStreakWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { WeekStreakContent(app) }
        }
    }
}

@Composable
private fun WeekStreakContent(app: TasbihApplication) {
    val prayed by app.prayerStore.prayed.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val today = Date(nowMillis).localDate()
    val week = weekStreak(today) { date -> if (prayed.isEmpty()) 0 else app.prayerStore.prayedCount(date) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(PillRadius)
            .background(widgetSurfaces.pill)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        week.forEach { day -> StreakColumn(day, GlanceModifier.defaultWeight()) }
    }
}

@Composable
private fun StreakColumn(day: StreakDay, modifier: GlanceModifier) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val ringPx = (28 * context.resources.displayMetrics.density).toInt()
    val dateLabel = day.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))
    val highlight = if (day.isToday) {
        GlanceModifier.cornerRadius(16.dp).background(GlanceTheme.colors.primaryContainer)
    } else {
        GlanceModifier
    }
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = highlight
                .padding(horizontal = 4.dp, vertical = 4.dp)
                .clickable(actionStartActivity(WidgetLinks.calendar(context, day.date)))
                .semantics { contentDescription = context.getString(R.string.widget_prayed_count, dateLabel, day.prayed) },
        ) {
            Text(
                day.date.dayOfWeek.getDisplayName(DayStyle.NARROW, locale),
                style = TextStyle(
                    color = if (day.isToday) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 12.sp,
                ),
                maxLines = 1,
            )
            Spacer(GlanceModifier.height(4.dp))
            Box(contentAlignment = Alignment.Center, modifier = GlanceModifier.size(28.dp)) {
                Image(
                    provider = ImageProvider(R.drawable.widget_ring_track),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(widgetSurfaces.track),
                    modifier = GlanceModifier.size(28.dp),
                )
                if (day.prayed > 0) {
                    Image(
                        provider = ImageProvider(ringArc(day.progress, ringPx)),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                        modifier = GlanceModifier.size(28.dp),
                    )
                }
                Text(
                    day.date.dayOfMonth.toString(),
                    style = TextStyle(
                        color = if (day.isToday) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
                        fontSize = 12.sp,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * M10, just today's Hijri date, which moves on at Maghrib as in the app. Tapping it opens
 * the calendar on today.
 */
class HijriDateWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { HijriDateContent(app) }
        }
    }
}

@Composable
private fun HijriDateContent(app: TasbihApplication) {
    val context = LocalContext.current
    val config by app.prayerStore.config.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val date = now.localDate()
    val hijri = hijriDayAt(date, now, config.today(date)?.maghrib, config.effectiveHijriAdjustment)
    val weekday = date.dayOfWeek.getDisplayName(DayStyle.SHORT, Locale.getDefault())

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(PillRadius)
            .background(widgetSurfaces.pill)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clickable(actionStartActivity(WidgetLinks.calendar(context, date))),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = GlanceModifier.size(40.dp).cornerRadius(20.dp).background(GlanceTheme.colors.primary),
        ) {
            Image(
                provider = ImageProvider(SharedR.drawable.ic_crescent),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                modifier = GlanceModifier.size(22.dp),
            )
        }
        Spacer(GlanceModifier.width(10.dp))
        if (hijri == null) {
            Text(
                weekday,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 16.sp),
                maxLines = 1,
            )
            return@Row
        }
        Column {
            Text(
                "${hijri.day} ${hijri.monthName}",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 17.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                context.getString(R.string.widget_hijri_year, hijri.year, weekday),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                maxLines = 1,
            )
        }
    }
}
