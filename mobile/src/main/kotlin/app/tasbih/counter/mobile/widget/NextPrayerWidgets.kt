package app.tasbih.counter.mobile.widget

import android.content.Context
import android.text.format.DateFormat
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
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
import app.tasbih.counter.mobile.Tab
import app.tasbih.counter.shared.DayStep
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.PrayerPeriod
import app.tasbih.counter.shared.StepCountdown
import app.tasbih.counter.shared.StepKind
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.currentPrayerPeriod
import app.tasbih.counter.shared.daysAround
import app.tasbih.counter.shared.formatCountdown
import app.tasbih.counter.shared.formatTimeLeft
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.stepCountdown
import app.tasbih.counter.shared.today
import app.tasbih.counter.shared.ui.effectiveHijriAdjustment
import app.tasbih.counter.shared.ui.hijriDayAt
import java.util.Date
import app.tasbih.counter.shared.R as SharedR

/** The sun for the daytime prayers and the crescent for Maghrib and Isha. */
internal fun Prayer.icon(): Int =
    if (this == Prayer.MAGHRIB || this == Prayer.ISHA) SharedR.drawable.ic_crescent else SharedR.drawable.ic_sun

/** The next prayer, or null until a location is known. It reads [WidgetClock] so it moves on by itself. */
@Composable
private fun nextPrayer(app: TasbihApplication): Pair<PrayerPeriod, Date>? {
    val config by app.prayerStore.config.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val period = currentPrayerPeriod(config, now, now.localDate()) ?: return null
    return period to now
}

/** The countdown to the next step in the day, as on the Prayer tab, or null until a location is known. */
@Composable
private fun nextStep(app: TasbihApplication): Pair<StepCountdown, Date>? {
    val config by app.prayerStore.config.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val days = config.daysAround(now.localDate()) ?: return null
    val step = stepCountdown(days, now, config.showVoluntary) ?: return null
    return step to now
}

/** The sun for daytime steps and the crescent for Maghrib, Isha and Tahajjud. */
private fun DayStep.icon(): Int =
    prayer?.icon() ?: if (kind == StepKind.TAHAJJUD) SharedR.drawable.ic_crescent else SharedR.drawable.ic_sun

/**
 * M4, a big countdown to the next step in the day, as on the Prayer tab (a forbidden time,
 * a voluntary prayer, Tahajjud or the next prayer), above today's Hijri date in English and Arabic.
 * The Hijri date moves on at Maghrib, as in the app. The countdown opens the Prayer tab and
 * the date opens the calendar on today.
 */
class CountdownWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { CountdownContent(app) }
        }
    }
}

@Composable
private fun CountdownContent(app: TasbihApplication) {
    val context = LocalContext.current
    val card = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(24.dp)
        .background(GlanceTheme.colors.surface)
    val next = nextStep(app)
    if (next == null) {
        Box(card) { NoLocation() }
        return
    }
    val (step, now) = next
    val config by app.prayerStore.config.collectAsState()
    val date = now.localDate()
    val hijri = hijriDayAt(date, now, config.today(date)?.maghrib, config.effectiveHijriAdjustment)
    val name = context.getString(step.next.nameRes)
    val time = DateFormat.getTimeFormat(context).format(step.next.at)

    Column(modifier = card.padding(14.dp)) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.PRAYER))),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = GlanceModifier
                    .cornerRadius(10.dp)
                    .background(GlanceTheme.colors.secondaryContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Image(
                    provider = ImageProvider(step.next.icon()),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer),
                    modifier = GlanceModifier.size(12.dp),
                )
                Spacer(GlanceModifier.width(4.dp))
                Text(
                    context.getString(R.string.widget_next_prayer, name),
                    style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 12.sp),
                    maxLines = 1,
                )
            }
            Text(
                formatCountdown(step.millisLeft(now)),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 40.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
            Text(
                context.getString(R.string.widget_until, time),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                maxLines = 1,
            )
        }
        if (hijri != null) {
            Spacer(
                GlanceModifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GlanceTheme.colors.outline),
            )
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clickable(actionStartActivity(WidgetLinks.calendar(context, date))),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        provider = ImageProvider(SharedR.drawable.ic_crescent),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                        modifier = GlanceModifier.size(14.dp),
                    )
                    Spacer(GlanceModifier.width(6.dp))
                    Text(
                        hijri.toString(),
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        maxLines = 1,
                    )
                }
                Text(
                    hijri.arabic,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * M3, the smallest prayer widget: the next prayer, its time and how long until it starts.
 * It shows Jummah instead of Dhuhr on Fridays. Tapping it opens the Prayer tab.
 */
class NextPrayerWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { NextPrayerContent(app) }
        }
    }
}

@Composable
internal fun NextPrayerContent(app: TasbihApplication) {
    val context = LocalContext.current
    val chip = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(36.dp)
        .background(GlanceTheme.colors.surfaceVariant)
    val next = nextPrayer(app)
    if (next == null) {
        Box(chip) { NoLocation() }
        return
    }
    val (period, now) = next
    val name = context.getString(period.next.nameResAt(period.nextStart))
    val time = DateFormat.getTimeFormat(context).format(period.nextStart)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = chip
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.PRAYER))),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = GlanceModifier.size(40.dp).cornerRadius(20.dp).background(GlanceTheme.colors.primary),
        ) {
            Image(
                provider = ImageProvider(period.next.icon()),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                modifier = GlanceModifier.size(22.dp),
            )
        }
        Spacer(GlanceModifier.width(10.dp))
        Column {
            Text(
                "$name $time",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Text(
                context.getString(R.string.widget_in, formatTimeLeft(period.nextStart.time - now.time)),
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp),
                maxLines = 1,
            )
        }
    }
}
