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
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tasbih.counter.mobile.PrayerCountdown
import app.tasbih.counter.mobile.PrayerNotifications
import app.tasbih.counter.mobile.PrayerScheduler
import app.tasbih.counter.mobile.R
import app.tasbih.counter.mobile.Tab
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.PrayerSlot
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.prayerSlots
import app.tasbih.counter.shared.today
import app.tasbih.counter.shared.toEnumOr
import app.tasbih.counter.shared.ui.HijriDay
import app.tasbih.counter.shared.ui.effectiveHijriAdjustment
import app.tasbih.counter.shared.ui.hijriDayAt
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.TextStyle as DayStyle
import java.util.Date
import java.util.Locale
import app.tasbih.counter.shared.R as SharedR

/**
 * M5, today's prayers in a row. Each circle marks that prayer as prayed, like the check in
 * the app, and each name opens the Prayer tab with its end time showing. The next prayer
 * sits in a highlighted pill.
 */
class TodayPrayersWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { TodayPrayersContent(app) }
        }
    }
}

@Composable
private fun TodayPrayersContent(app: TasbihApplication) {
    val context = LocalContext.current
    val config by app.prayerStore.config.collectAsState()
    val prayed by app.prayerStore.prayed.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val date = now.localDate()
    // Working out the times takes a moment, so it's done once a day, not every minute.
    val days = remember(config, date) { config.today(date)?.let { it to config.today(date.plusDays(1)) } }
    val card = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(24.dp)
        .background(GlanceTheme.colors.surface)
    val day = days?.first
    val nextDay = days?.second
    if (day == null || nextDay == null) {
        Box(card) { NoLocation() }
        return
    }
    // Reading [prayed] here redraws the marks when one changes, here or in the app.
    val slots = prayerSlots(day, nextDay, now) { prayer -> prayed.isNotEmpty() && app.prayerStore.hasPrayed(date, prayer) }
    val hijri = hijriDayAt(date, now, day.maghrib, config.effectiveHijriAdjustment)

    Column(modifier = card.padding(horizontal = 12.dp, vertical = 10.dp)) {
        DayHeader(date, hijri, config.placeName ?: context.getString(SharedR.string.location_current))
        Spacer(GlanceModifier.size(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            slots.forEach { slot -> PrayerColumn(slot, date, GlanceModifier.defaultWeight()) }
        }
    }
}


/** The day, its Hijri date and the place, along the top of the prayer widgets. It opens the Prayer tab. */
@Composable
internal fun DayHeader(date: LocalDate, hijri: HijriDay?, place: String) {
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.PRAYER))),
    ) {
        Text(
            date.dayOfWeek.getDisplayName(DayStyle.FULL, Locale.getDefault()),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        if (hijri != null) {
            Spacer(GlanceModifier.width(8.dp))
            Text(
                hijri.toString(),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
        } else {
            Spacer(GlanceModifier.defaultWeight())
        }
        PlacePill(place)
    }
}

@Composable
private fun PlacePill(place: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .cornerRadius(12.dp)
            .background(GlanceTheme.colors.secondaryContainer)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Image(
            provider = ImageProvider(SharedR.drawable.ic_pin),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer),
            modifier = GlanceModifier.size(12.dp),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(
            place,
            style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 12.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun PrayerColumn(slot: PrayerSlot, date: LocalDate, modifier: GlanceModifier) {
    val context = LocalContext.current
    val name = context.getString(slot.prayer.nameResOn(date))
    val time = shortTime(context, slot.start)
    val ink = if (slot.highlighted) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface
    val pill = if (slot.highlighted) {
        GlanceModifier.cornerRadius(16.dp).background(GlanceTheme.colors.primaryContainer)
    } else {
        GlanceModifier
    }
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = pill.padding(horizontal = 4.dp, vertical = 6.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = GlanceModifier
                    .clickable(actionStartActivity(WidgetLinks.endTime(context, slot.prayer)))
                    .semantics { contentDescription = "$name, ${context.getString(SharedR.string.show_end_time)}" },
            ) {
                Text(name, style = TextStyle(color = ink, fontSize = 12.sp), maxLines = 1)
                Text(
                    time,
                    style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.size(4.dp))
            PrayedCircle(slot, date, name)
        }
    }
}

/** A time without AM or PM, such as 5:52, which is all five narrow columns have room for. */
fun shortTime(context: Context, time: Date): String =
    SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Locale.getDefault()).format(time)

/** The check circle. Filled once prayed; faint, and not tappable, before the prayer's time. */
@Composable
internal fun PrayedCircle(slot: PrayerSlot, date: LocalDate, name: String) {
    val context = LocalContext.current
    val mark = if (slot.canMark) {
        GlanceModifier
            .clickable(
                actionRunCallback<MarkPrayedAction>(
                    actionParametersOf(
                        MarkPrayedAction.PRAYER to slot.prayer.name,
                        MarkPrayedAction.DAY to date.toString(),
                        MarkPrayedAction.PRAYED to !slot.prayed,
                    )
                )
            )
            .semantics { contentDescription = "${context.getString(SharedR.string.mark_prayed)}: $name" }
    } else {
        GlanceModifier
    }
    val ring = when {
        slot.prayed -> GlanceTheme.colors.primary
        slot.highlighted -> GlanceTheme.colors.onPrimaryContainer
        slot.canMark -> GlanceTheme.colors.primary
        else -> GlanceTheme.colors.outline
    }
    Box(contentAlignment = Alignment.Center, modifier = mark.size(32.dp)) {
        Image(
            provider = ImageProvider(if (slot.prayed) R.drawable.widget_circle_filled else R.drawable.widget_circle_outline),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ring),
            modifier = GlanceModifier.size(24.dp),
        )
        if (slot.prayed) {
            Image(
                provider = ImageProvider(R.drawable.widget_check),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                modifier = GlanceModifier.size(24.dp),
            )
        }
    }
}

/**
 * Marks a prayer as prayed, or takes the mark back, as the check in the app does. It also
 * clears that prayer's alerts and moves its reminder, as marking it from an alert does.
 */
class MarkPrayedAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as TasbihApplication
        val prayer = parameters[PRAYER].toEnumOr(Prayer.FAJR)
        val day = parameters[DAY]?.let(LocalDate::parse) ?: return
        val prayed = parameters[PRAYED] ?: return
        app.prayerStore.setPrayed(day, prayer, prayed)
        if (prayed) PrayerNotifications.clearFor(context, prayer)
        PrayerScheduler.schedule(context)
        PrayerCountdown.update(context)
    }

    companion object {
        val PRAYER = ActionParameters.Key<String>("prayer")
        val DAY = ActionParameters.Key<String>("day")
        val PRAYED = ActionParameters.Key<Boolean>("prayed")
    }
}
