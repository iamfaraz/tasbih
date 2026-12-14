package app.tasbih.counter.mobile

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tasbih.counter.shared.CALENDAR_FIRST_DAY
import app.tasbih.counter.shared.CALENDAR_LAST_DAY
import app.tasbih.counter.shared.DEFAULT_GROUPING_MINUTES
import app.tasbih.counter.shared.DailyTime
import app.tasbih.counter.shared.GROUPING_MINUTES
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.PrayerConfig
import app.tasbih.counter.shared.PrayerDay
import app.tasbih.counter.shared.TimeBand
import app.tasbih.counter.shared.TimeRange
import app.tasbih.counter.shared.clockMinutes
import app.tasbih.counter.shared.groupSimilarDays
import app.tasbih.counter.shared.inCalendar
import app.tasbih.counter.shared.monthDays
import app.tasbih.counter.shared.today
import app.tasbih.counter.shared.ui.HijriDay
import app.tasbih.counter.shared.ui.effectiveHijriAdjustment
import app.tasbih.counter.shared.ui.hijriDayOf
import app.tasbih.counter.shared.ui.hijriRange
import app.tasbih.counter.shared.ui.hijriSpan
import app.tasbih.counter.shared.voluntaryWindows
import app.tasbih.counter.shared.yearDays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale
import app.tasbih.counter.shared.R as SharedR

/** The three ways the calendar shows prayer times. */
private enum class CalendarView(val labelRes: Int) {
    DAY(SharedR.string.calendar_day),
    MONTH(SharedR.string.calendar_month),
    YEAR(SharedR.string.calendar_year),
}

/**
 * Prayer times for any date from [CALENDAR_FIRST_DAY] to [CALENDAR_LAST_DAY], as one day,
 * a month table or a year grouped into stretches of similar times. Every date carries its
 * expected Hijri date, using the person's Hijri adjustment.
 */
@Composable
fun PrayerCalendarScreen(config: PrayerConfig, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var view by rememberSaveable { mutableStateOf(CalendarView.DAY) }
    var epochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var picking by remember { mutableStateOf(false) }
    val selected = LocalDate.ofEpochDay(epochDay)
    val select: (LocalDate) -> Unit = { epochDay = it.inCalendar().toEpochDay() }
    val requests = LocalOpenRequests.current
    // A widget's Hijri date or calendar day opens that day.
    LaunchedEffect(requests.calendarDay) {
        requests.calendarDay?.let {
            select(it)
            view = CalendarView.DAY
        }
        requests.calendarDay = null
    }
    val adjustment = config.effectiveHijriAdjustment
    val header: @Composable (title: String, subtitle: String?, previous: LocalDate, next: LocalDate) -> Unit =
        { title, subtitle, previous, next ->
            CalendarHeader(
                title = title,
                subtitle = subtitle,
                onPrevious = { select(previous) }.takeIf { previous >= CALENDAR_FIRST_DAY },
                onNext = { select(next) }.takeIf { next <= CALENDAR_LAST_DAY },
                onToday = { select(LocalDate.now()) },
                onPick = { picking = true },
            )
        }

    Column(Modifier.fillMaxSize().background(colors.paper)) {
        TopBar(stringResource(SharedR.string.calendar)) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .clickable(onClick = onClose),
            ) {
                Icon(
                    painterResource(SharedR.drawable.ic_close),
                    contentDescription = stringResource(SharedR.string.calendar_close),
                    tint = colors.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
        ) {
            CalendarView.entries.forEach { option ->
                Pill(stringResource(option.labelRes), selected = option == view) { view = option }
            }
        }

        if (!config.hasLocation) {
            Text(stringResource(SharedR.string.calendar_no_location), color = colors.muted, modifier = Modifier.padding(20.dp))
        } else {
            when (view) {
                CalendarView.DAY -> DayView(config, selected, adjustment, header)
                CalendarView.MONTH -> MonthView(config, selected, adjustment, header) { select(it); view = CalendarView.DAY }
                CalendarView.YEAR -> YearView(config, selected, adjustment, header) { select(it); view = CalendarView.MONTH }
            }
        }
    }

    if (picking) {
        PickDateDialog(
            initial = selected,
            onPick = {
                select(it)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/** The title with arrows either side, then buttons to go back to today or pick a date. */
@Composable
private fun CalendarHeader(
    title: String,
    subtitle: String?,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onToday: () -> Unit,
    onPick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            ArrowButton("‹", stringResource(SharedR.string.calendar_previous), onPrevious)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (subtitle != null) {
                    Text(subtitle, color = colors.gold, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
            }
            ArrowButton("›", stringResource(SharedR.string.calendar_next), onNext)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(SharedR.string.calendar_today), onClick = onToday)
            Pill(stringResource(SharedR.string.calendar_pick_date), onClick = onPick)
        }
    }
}

@Composable
private fun ArrowButton(symbol: String, description: String, onClick: (() -> Unit)?) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(colors.card)
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .semantics { contentDescription = description }
            .alpha(if (onClick != null) 1f else 0.3f),
    ) {
        Text(symbol, fontSize = 26.sp, color = colors.ink)
    }
}

/** "15 Rajab 1448", then "16 Rajab" from Maghrib, naming the year again only if it changes. */
@Composable
private fun hijriDayAndEvening(date: LocalDate, adjustment: Int): String? {
    val day = hijriDayOf(date, adjustment) ?: return null
    val evening = hijriDayOf(date, adjustment + 1) ?: return day.toString()
    val eveningText = if (evening.year == day.year) "${evening.day} ${evening.monthName}" else evening.toString()
    return stringResource(SharedR.string.calendar_hijri_then, day.toString(), eveningText)
}

/** Times like 5:42 or 17:42, without AM or PM, for tables where space is short. */
@Composable
private fun rememberCompactTimeFormat(): java.text.DateFormat {
    val context = LocalContext.current
    return remember { SimpleDateFormat(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", Locale.getDefault()) }
}

private fun java.text.DateFormat.range(range: TimeRange, template: (String, String) -> String): String =
    if (range.isSingle) format(range.earliest) else template(format(range.earliest), format(range.latest))

// ---- Day ----

@Composable
private fun DayView(
    config: PrayerConfig,
    date: LocalDate,
    adjustment: Int,
    header: @Composable (String, String?, LocalDate, LocalDate) -> Unit,
) {
    val context = LocalContext.current
    val timeFormat = remember { DateFormat.getTimeFormat(context) }
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.getDefault()) }
    val day = remember(config, date) { config.today(date) }
    val nextDay = remember(config, date) { config.today(date.plusDays(1)) }
    val isToday = date == LocalDate.now()
    fun range(start: Date, end: Date) = context.getString(SharedR.string.calendar_range, timeFormat.format(start), timeFormat.format(end))

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
    ) {
        header(dateFormat.format(date), hijriDayAndEvening(date, adjustment), date.minusDays(1), date.plusDays(1))
        if (day != null && nextDay != null) {
            SoftCard(Modifier.fillMaxWidth()) {
                Prayer.entries.forEach { prayer ->
                    if (prayer == Prayer.MAGHRIB) {
                        CalendarTimeRow(stringResource(SharedR.string.prayer_forbidden), range(day.forbiddenBeforeMaghrib.start, day.forbiddenBeforeMaghrib.end), quiet = true)
                    }
                    val isJummah = prayer.nameResOn(date) == SharedR.string.prayer_jummah
                    CalendarTimeRow(
                        stringResource(prayer.nameResOn(date)),
                        range(prayer.start(day), prayer.end(day, nextDay)),
                        accent = isJummah,
                    )
                    if (prayer == Prayer.FAJR) {
                        CalendarTimeRow(stringResource(SharedR.string.prayer_sunrise), timeFormat.format(day.sunrise), quiet = true)
                        CalendarTimeRow(stringResource(SharedR.string.prayer_forbidden), range(day.forbiddenAfterSunrise.start, day.forbiddenAfterSunrise.end), quiet = true)
                    }
                }
                CalendarTimeRow(stringResource(SharedR.string.prayer_tahajjud), timeFormat.format(day.tahajjud), quiet = true)
            }

            if (config.showVoluntary) {
                val windows = day.voluntaryWindows()
                if (windows.isNotEmpty()) {
                    SoftCard(Modifier.fillMaxWidth()) {
                        Text(stringResource(SharedR.string.voluntary_prayers), color = colors.muted)
                        Spacer(Modifier.height(8.dp))
                        windows.forEach { CalendarTimeRow(stringResource(it.prayer.nameRes), range(it.start, it.end)) }
                    }
                }
            }
        }
        if (!isToday) Text(stringResource(SharedR.string.calendar_hijri_note), color = colors.muted, fontSize = 13.sp)
        Text(stringResource(SharedR.string.prayer_disclaimer), color = colors.muted, fontSize = 13.sp)
    }
}

@Composable
private fun CalendarTimeRow(name: String, value: String, quiet: Boolean = false, accent: Boolean = false) {
    val tint = when {
        accent -> colors.accent
        quiet -> colors.muted
        else -> colors.ink
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = if (quiet) 7.dp else 11.dp),
    ) {
        Text(
            name,
            color = tint,
            fontSize = if (quiet) 15.sp else 18.sp,
            fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        Text(value, color = tint, fontSize = if (quiet) 15.sp else 17.sp, fontWeight = if (quiet) FontWeight.Normal else FontWeight.SemiBold)
    }
}

// ---- Month ----

/** A row of the month table: a day, or a line marking where a Hijri month starts. */
private sealed interface MonthLine {
    data class HijriMonth(val first: HijriDay) : MonthLine
    data class Day(val day: PrayerDay, val hijri: HijriDay?) : MonthLine
}

private fun monthLines(days: List<PrayerDay>, adjustment: Int): List<MonthLine> = buildList {
    days.forEachIndexed { index, day ->
        val hijri = hijriDayOf(day.date, adjustment)
        if (hijri != null && (index == 0 || hijri.day == 1)) add(MonthLine.HijriMonth(hijri))
        add(MonthLine.Day(day, hijri))
    }
}

@Composable
private fun MonthView(
    config: PrayerConfig,
    date: LocalDate,
    adjustment: Int,
    header: @Composable (String, String?, LocalDate, LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
) {
    val month = YearMonth.from(date)
    val days by produceState<List<PrayerDay>?>(null, config, month) {
        value = null
        value = withContext(Dispatchers.Default) { config.monthDays(month) }
    }
    val lines = remember(days, adjustment) { days?.let { monthLines(it, adjustment) } }
    val time = rememberCompactTimeFormat()
    val monthFormat = remember { DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()) }
    val today = LocalDate.now()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp)) {
        item {
            header(
                monthFormat.format(month),
                hijriSpan(month.atDay(1), month.atEndOfMonth(), adjustment),
                date.minusMonths(1),
                date.plusMonths(1),
            )
            Spacer(Modifier.height(16.dp))
            MonthTableHeader()
        }
        if (lines == null) {
            item { Text(stringResource(SharedR.string.calendar_loading), color = colors.muted, modifier = Modifier.padding(vertical = 12.dp)) }
        } else {
            items(
                lines,
                key = { line ->
                    when (line) {
                        is MonthLine.HijriMonth -> "hijri-${line.first.year}-${line.first.month}"
                        is MonthLine.Day -> "day-${line.day.date}"
                    }
                },
            ) { line ->
                when (line) {
                    is MonthLine.HijriMonth -> Text(
                        "${line.first.monthName} ${line.first.year}",
                        color = colors.gold,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 8.dp),
                    )
                    is MonthLine.Day -> MonthRow(line.day, line.hijri, line.day.date == today, time) { onOpenDay(line.day.date) }
                }
            }
            item {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(SharedR.string.calendar_friday_note), color = colors.muted, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(SharedR.string.calendar_hijri_note), color = colors.muted, fontSize = 13.sp)
            }
        }
    }
}

private const val DATE_COLUMN_WEIGHT = 1.35f

@Composable
private fun MonthTableHeader() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(stringResource(SharedR.string.calendar_date), color = colors.muted, fontSize = 11.sp, modifier = Modifier.weight(DATE_COLUMN_WEIGHT))
        DailyTime.entries.forEach { time ->
            Text(
                stringResource(time.nameRes),
                color = colors.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MonthRow(day: PrayerDay, hijri: HijriDay?, isToday: Boolean, time: java.text.DateFormat, onClick: () -> Unit) {
    val friday = day.date.dayOfWeek == DayOfWeek.FRIDAY
    val weekday = remember(day.date) { day.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isToday) colors.sand.copy(alpha = 0.6f) else colors.paper)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Column(Modifier.weight(DATE_COLUMN_WEIGHT)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${day.date.dayOfMonth}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(4.dp))
                Text(weekday, fontSize = 11.sp, color = if (friday) colors.accent else colors.muted, fontWeight = if (friday) FontWeight.SemiBold else FontWeight.Normal)
            }
            if (hijri != null) Text("${hijri.day}", fontSize = 11.sp, color = colors.gold)
        }
        DailyTime.entries.forEach { daily ->
            val jummah = friday && daily == DailyTime.DHUHR
            Text(
                time.format(daily.of(day)),
                fontSize = 13.sp,
                maxLines = 1,
                textAlign = TextAlign.Center,
                color = if (jummah) colors.accent else colors.ink,
                fontWeight = if (jummah) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ---- Year ----

/** Items in the year list before the first stretch: the header, the grouping choice and the ribbon. */
private const val ITEMS_BEFORE_BANDS = 3

@Composable
private fun YearView(
    config: PrayerConfig,
    date: LocalDate,
    adjustment: Int,
    header: @Composable (String, String?, LocalDate, LocalDate) -> Unit,
    onOpenMonth: (LocalDate) -> Unit,
) {
    val year = date.year
    val zone = remember { ZoneId.systemDefault() }
    var tolerance by rememberSaveable { mutableIntStateOf(DEFAULT_GROUPING_MINUTES) }
    val days by produceState<List<PrayerDay>?>(null, config, year) {
        value = null
        value = withContext(Dispatchers.Default) { config.yearDays(year) }
    }
    val bands = remember(days, tolerance) { days?.let { groupSimilarDays(it, tolerance, zone) } }
    var selectedBand by remember(bands, date) { mutableIntStateOf(bands?.indexOfFirst { date in it } ?: -1) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val time = rememberCompactTimeFormat()

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(20.dp)) {
        item {
            header(
                year.toString(),
                hijriSpan(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), adjustment),
                date.minusYears(1),
                date.plusYears(1),
            )
        }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 18.dp, bottom = 12.dp),
            ) {
                Text(stringResource(SharedR.string.calendar_group_within), color = colors.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                GROUPING_MINUTES.forEach { minutes ->
                    Pill(stringResource(SharedR.string.calendar_minutes, minutes), selected = minutes == tolerance) { tolerance = minutes }
                }
            }
        }
        val allDays = days
        if (allDays == null || bands == null) {
            item { Text(stringResource(SharedR.string.calendar_loading), color = colors.muted) }
        } else {
            item {
                YearRibbon(allDays, bands, selectedBand, zone) { index ->
                    selectedBand = index
                    scope.launch { listState.animateScrollToItem(ITEMS_BEFORE_BANDS + index) }
                }
                MonthInitials(year)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(SharedR.string.calendar_year_hint), color = colors.muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    pluralStringResource(SharedR.plurals.calendar_stretches, bands.size, bands.size, tolerance),
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
            }
            itemsIndexed(bands, key = { _, band -> band.first.toEpochDay() }) { index, band ->
                BandCard(band, index == selectedBand, adjustment, time) { onOpenMonth(band.first) }
            }
            item {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(SharedR.string.calendar_hijri_note), color = colors.muted, fontSize = 13.sp)
            }
        }
    }
}

/**
 * The whole year at a glance. Each day is a thin vertical line, placed by the clock: the
 * paler part runs from Fajr to Isha and the gold part from sunrise to Maghrib, so the year's
 * long and short days show as the gold widening and narrowing. Alternate stretches of similar
 * days are shaded, the chosen one is highlighted, and today is marked.
 */
@Composable
private fun YearRibbon(days: List<PrayerDay>, bands: List<TimeBand>, selected: Int, zone: ZoneId, onSelect: (Int) -> Unit) {
    val twilight = colors.accent.copy(alpha = 0.35f)
    val daylight = colors.gold
    val noon = colors.ink.copy(alpha = 0.55f)
    val stripe = colors.sand.copy(alpha = 0.45f)
    val highlight = colors.accent.copy(alpha = 0.22f)
    val todayMark = colors.ink
    val select by rememberUpdatedState(onSelect)
    // Fajr, sunrise, Dhuhr, Maghrib and Isha for each day, in minutes from that day's midnight.
    val minutes = remember(days) {
        days.map { day ->
            floatArrayOf(
                clockMinutes(day.fajr, day.date, zone).toFloat(),
                clockMinutes(day.sunrise, day.date, zone).toFloat(),
                clockMinutes(day.dhuhr, day.date, zone).toFloat(),
                clockMinutes(day.maghrib, day.date, zone).toFloat(),
                clockMinutes(day.isha, day.date, zone).toFloat(),
            )
        }
    }
    val top = remember(minutes) { minutes.minOf { it[0] } - 30f }
    val bottom = remember(minutes) { minutes.maxOf { it[4] } + 30f }
    val bandOfDay = remember(bands) { bands.flatMapIndexed { index, band -> List(band.size) { index } } }
    val todayIndex = days.indexOfFirst { it.date == LocalDate.now() }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(150.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.card)
            .pointerInput(bands) {
                detectTapGestures { offset ->
                    val index = (offset.x / size.width * days.size).toInt().coerceIn(0, days.lastIndex)
                    select(bandOfDay[index])
                }
            },
    ) {
        val dayWidth = size.width / days.size
        val bar = maxOf(dayWidth, 1f)
        fun y(minute: Float) = (minute - top) / (bottom - top) * size.height

        var x = 0f
        bands.forEachIndexed { index, band ->
            val width = band.size * dayWidth
            when {
                index == selected -> drawRect(highlight, Offset(x, 0f), Size(width, size.height))
                index % 2 == 1 -> drawRect(stripe, Offset(x, 0f), Size(width, size.height))
            }
            x += width
        }
        minutes.forEachIndexed { index, m ->
            val left = index * dayWidth
            drawRect(twilight, Offset(left, y(m[0])), Size(bar, y(m[4]) - y(m[0])))
            drawRect(daylight, Offset(left, y(m[1])), Size(bar, y(m[3]) - y(m[1])))
            drawRect(noon, Offset(left, y(m[2])), Size(bar, 1.5.dp.toPx()))
        }
        if (todayIndex >= 0) {
            val center = todayIndex * dayWidth + dayWidth / 2
            drawLine(todayMark, Offset(center, 0f), Offset(center, size.height), 2.dp.toPx())
        }
    }
}

/** The months' first letters under the ribbon, each as wide as the month is long. */
@Composable
private fun MonthInitials(year: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Month.entries.forEach { month ->
            Text(
                month.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                color = colors.muted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(YearMonth.of(year, month).lengthOfMonth().toFloat()),
            )
        }
    }
}

/** One stretch of similar days: its dates, Gregorian and Hijri, and each time's range across it. */
@Composable
private fun BandCard(band: TimeBand, selected: Boolean, adjustment: Int, time: java.text.DateFormat, onOpen: () -> Unit) {
    val context = LocalContext.current
    val dayFormat = remember { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()) }
    val dates = if (band.size == 1) {
        dayFormat.format(band.first)
    } else {
        stringResource(SharedR.string.calendar_range, dayFormat.format(band.first), dayFormat.format(band.last))
    }
    Column(Modifier.padding(vertical = 6.dp)) {
        SoftCard(
            Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .then(if (selected) Modifier.border(2.dp, colors.accent, CardShape) else Modifier)
                .clickable(onClickLabel = stringResource(SharedR.string.calendar_open_month), onClick = onOpen),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dates, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(pluralStringResource(SharedR.plurals.calendar_days, band.size, band.size), color = colors.muted, fontSize = 14.sp)
            }
            hijriRange(band.first, band.last, adjustment)?.let {
                Text(it, color = colors.gold, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(12.dp))
            DailyTime.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    row.forEach { daily ->
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(daily.nameRes), color = colors.muted, fontSize = 12.sp)
                            Text(
                                time.range(band.range(daily)) { a, b -> context.getString(SharedR.string.calendar_range, a, b) },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- Picking a date ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickDateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The date picker works in UTC milliseconds at midnight.
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange = CALENDAR_FIRST_DAY.year..CALENDAR_LAST_DAY.year,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis == null) onDismiss() else onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                },
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(SharedR.string.cancel)) }
        },
    ) {
        DatePicker(state)
    }
}
