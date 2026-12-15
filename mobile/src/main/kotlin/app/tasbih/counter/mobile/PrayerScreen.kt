package app.tasbih.counter.mobile

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tasbih.counter.shared.ForbiddenSlot
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.PrayerDay
import app.tasbih.counter.shared.PrayerPeriod
import app.tasbih.counter.shared.PrayerStore
import app.tasbih.counter.shared.StepCountdown
import app.tasbih.counter.shared.currentPrayerPeriod
import app.tasbih.counter.shared.daysAround
import app.tasbih.counter.shared.prayerEndTimes
import app.tasbih.counter.shared.stepCountdown
import app.tasbih.counter.shared.today
import app.tasbih.counter.shared.voluntaryWindows
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import app.tasbih.counter.shared.R as SharedR

private const val UPCOMING_ALPHA = 0.45f

@Composable
fun PrayerScreen(store: PrayerStore, location: LocationUpdater) {
    val config by store.config.collectAsStateWithLifecycle()
    val prayed by store.prayed.collectAsStateWithLifecycle()
    val now by produceState(Date()) {
        while (true) {
            delay(1_000)
            value = Date()
        }
    }
    var showingLocation by remember { mutableStateOf(false) }
    var showingCalendar by rememberSaveable { mutableStateOf(false) }
    val requests = LocalOpenRequests.current
    // A widget can ask for the calendar or for a prayer's end time, which is on this page.
    LaunchedEffect(requests.calendarDay, requests.showEnd) {
        if (requests.calendarDay != null) {
            showingCalendar = true
        } else if (requests.showEnd != null) {
            showingCalendar = false
        }
    }
    if (showingCalendar) {
        PrayerCalendarScreen(config, onClose = { showingCalendar = false })
        return
    }
    val day = config.today()
    // Only Isha's end needs the next day, so this is worked out once a day, not every second.
    val nextDay = remember(config, day?.date) { day?.let { config.today(it.date.plusDays(1)) } }
    val period = currentPrayerPeriod(config, now, LocalDate.now())
    // Yesterday, today and tomorrow, for the countdown to the next step. Worked out once a day.
    val days = remember(config, day?.date) { day?.let { config.daysAround(it.date) } }
    val countdown = days?.let { stepCountdown(it, now, config.showVoluntary) }

    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(SharedR.string.prayer_times)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .clickable { showingCalendar = true },
            ) {
                Icon(
                    painterResource(SharedR.drawable.ic_calendar),
                    contentDescription = stringResource(SharedR.string.calendar),
                    tint = colors.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.size(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(PillShape)
                    .background(colors.card)
                    .clickable { showingLocation = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(
                    painterResource(SharedR.drawable.ic_pin),
                    contentDescription = stringResource(SharedR.string.location),
                    tint = colors.ink,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(6.dp))
                Text(config.placeName ?: stringResource(SharedR.string.location_current), fontWeight = FontWeight.Medium)
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        ) {
            if (day == null || nextDay == null || period == null || countdown == null) {
                SoftCard(Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(
                            if (location.failed) SharedR.string.location_failed else SharedR.string.location_waiting
                        )
                    )
                    Spacer(Modifier.height(12.dp))
                    Pill(stringResource(SharedR.string.location)) { showingLocation = true }
                }
            } else {
                NextStepCard(period, countdown, day, now)
                PrayerList(store, prayed, day, nextDay, period, now)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SmallTimeCard(SharedR.drawable.ic_sun, SharedR.string.prayer_sunrise, day.sunrise, Modifier.weight(1f))
                    SmallTimeCard(SharedR.drawable.ic_crescent, SharedR.string.prayer_tahajjud, day.tahajjud, Modifier.weight(1f))
                }
                if (config.showVoluntary) VoluntaryList(day, now)
                if (location.failed) Text(stringResource(SharedR.string.location_stale), color = colors.muted)
                Text(stringResource(SharedR.string.prayer_disclaimer), color = colors.muted, fontSize = 13.sp)
            }
        }
    }

    if (showingLocation) LocationDialog(store, location, onDismiss = { showingLocation = false })
}

/**
 * The current prayer, with a countdown to the next step in the day: a forbidden time, a
 * voluntary prayer, Tahajjud or the next prayer, as [stepCountdown] picks it.
 */
@Composable
private fun NextStepCard(period: PrayerPeriod, step: StepCountdown, day: PrayerDay, now: Date) {
    val context = LocalContext.current
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    val forbidden = day.forbiddenSlotAt(now)
    val text = skyTextColor(period.current)
    val seconds = step.millisLeft(now) / 1_000
    val countdown = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    val nextName = stringResource(step.next.nameRes)

    Box(Modifier.fillMaxWidth().height(214.dp).clip(CardShape)) {
        SkyScene(period.current, Modifier.fillMaxSize())
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(period.current.nameResAt(period.start)), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = text)
            Spacer(Modifier.height(18.dp))
            Text(stringResource(SharedR.string.next_prayer_in, nextName), color = text)
            Text(
                countdown,
                fontSize = 38.sp,
                fontWeight = FontWeight.SemiBold,
                color = text,
                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth(0.5f)
                    .height(6.dp)
                    .clip(PillShape)
                    .background(text.copy(alpha = 0.2f)),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(step.progress(now))
                        .clip(PillShape)
                        .background(text),
                )
            }
            if (forbidden != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(SharedR.string.prayer_forbidden_now, timeFormat.format(forbidden.end)),
                    color = text,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * Today's five prayers. Tapping a prayer shows when its time ends, and tapping it again
 * hides that. Only the check mark marks a prayer as prayed.
 */
@Composable
private fun PrayerList(
    store: PrayerStore,
    prayed: Set<String>,
    day: PrayerDay,
    nextDay: PrayerDay,
    period: PrayerPeriod,
    now: Date,
) {
    val context = LocalContext.current
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    val today = LocalDate.now()
    val ends = remember(day, nextDay) { prayerEndTimes(day, nextDay) }
    var showingEnd by remember { mutableStateOf<Prayer?>(null) }
    val requests = LocalOpenRequests.current
    LaunchedEffect(requests.showEnd) {
        requests.showEnd?.let { showingEnd = it }
        requests.showEnd = null
    }

    SoftCard(Modifier.fillMaxWidth()) {
        Prayer.entries.forEach { prayer ->
            // The forbidden times sit where they fall: before Maghrib, and after Fajr below.
            if (prayer == Prayer.MAGHRIB) ForbiddenRow(day.forbiddenBeforeMaghrib, now, timeFormat)
            val done = prayed.isNotEmpty() && store.hasPrayed(today, prayer)
            val active = prayer == period.current
            // A prayer can't be marked before its time. An early mark can still be taken back.
            val canToggle = done || !prayer.start(day).after(now)
            val dim = if (canToggle) 1f else UPCOMING_ALPHA
            val name = stringResource(prayer.nameResOn(today))
            val markLabel = stringResource(SharedR.string.mark_prayed)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) colors.sand.copy(alpha = 0.6f) else colors.card)
                    .clickable(onClickLabel = stringResource(SharedR.string.show_end_time)) {
                        showingEnd = if (showingEnd == prayer) null else prayer
                    }
                    .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            ) {
                // A 40dp target around the 24dp mark, so it's easy to hit without touching the name.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .toggleable(
                            value = done,
                            enabled = canToggle,
                            role = Role.Checkbox,
                            onValueChange = { store.setPrayed(today, prayer, it) },
                        )
                        .semantics { contentDescription = "$markLabel: $name" }
                        .alpha(dim),
                ) {
                    PrayedMark(done)
                }
                Spacer(Modifier.size(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        name,
                        fontSize = 18.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.alpha(dim),
                    )
                    AnimatedVisibility(visible = showingEnd == prayer) {
                        Text(
                            stringResource(SharedR.string.prayer_ends, timeFormat.format(ends.getValue(prayer))),
                            color = colors.muted,
                            fontSize = 14.sp,
                        )
                    }
                }
                Text(
                    timeFormat.format(prayer.start(day)),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.alpha(dim),
                )
            }
            if (prayer == Prayer.FAJR) ForbiddenRow(day.forbiddenAfterSunrise, now, timeFormat)
        }
    }
}

/** A time when prayer is forbidden. It can't be marked, and stands out only while it's running. */
@Composable
private fun ForbiddenRow(slot: ForbiddenSlot, now: Date, timeFormat: java.text.DateFormat) {
    val running = now in slot
    val tint = if (running) colors.warning else colors.muted
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (running) colors.warning.copy(alpha = 0.18f) else colors.card)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
        }
        Spacer(Modifier.size(14.dp))
        Text(
            stringResource(SharedR.string.prayer_forbidden),
            color = if (running) colors.ink else colors.muted,
            fontSize = 15.sp,
            fontWeight = if (running) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(
                SharedR.string.prayer_forbidden_range,
                timeFormat.format(slot.start),
                timeFormat.format(slot.end),
            ),
            color = if (running) colors.ink else colors.muted,
            fontSize = 15.sp,
        )
    }
}

/** Ishraq, Duha and Awwabin, each with when it starts and ends. The one running stands out. */
@Composable
private fun VoluntaryList(day: PrayerDay, now: Date) {
    val context = LocalContext.current
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    val windows = day.voluntaryWindows()
    if (windows.isEmpty()) return

    SoftCard(Modifier.fillMaxWidth()) {
        Text(stringResource(SharedR.string.voluntary_prayers), color = colors.muted)
        Spacer(Modifier.height(8.dp))
        windows.forEach { window ->
            val running = now in window
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (running) colors.sand.copy(alpha = 0.6f) else colors.card)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Text(
                    stringResource(window.prayer.nameRes),
                    fontSize = 18.sp,
                    fontWeight = if (running) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    stringResource(
                        SharedR.string.voluntary_range,
                        timeFormat.format(window.start),
                        timeFormat.format(window.end),
                    ),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun PrayedMark(done: Boolean) {
    val check = colors.onAccent
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (done) colors.accent else colors.paper)
            .border(1.5.dp, colors.accent, CircleShape),
    ) {
        if (done) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 2.dp.toPx()
                val elbow = Offset(size.width * 0.44f, size.height * 0.68f)
                drawLine(check, Offset(size.width * 0.28f, size.height * 0.52f), elbow, stroke, StrokeCap.Round)
                drawLine(check, elbow, Offset(size.width * 0.74f, size.height * 0.34f), stroke, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun SmallTimeCard(iconRes: Int, labelRes: Int, time: Date, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    SoftCard(modifier) {
        Icon(painterResource(iconRes), contentDescription = null, tint = colors.ink, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(labelRes), color = colors.muted)
        Text(timeFormat.format(time), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}
