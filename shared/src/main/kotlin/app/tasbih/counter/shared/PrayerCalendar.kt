package app.tasbih.counter.shared

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date

/**
 * The first and last days the calendar offers. The Hijri calendar that ships with Java
 * covers about 1882 to 2174, so this stays well inside it.
 */
val CALENDAR_FIRST_DAY: LocalDate = LocalDate.of(1900, 1, 1)
val CALENDAR_LAST_DAY: LocalDate = LocalDate.of(2150, 12, 31)

/** This date, moved inside the days the calendar offers. */
fun LocalDate.inCalendar(): LocalDate = coerceIn(CALENDAR_FIRST_DAY, CALENDAR_LAST_DAY)

/** The times for each day from [start] to [endInclusive], in order, worked out by [timesOn]. */
fun prayerDays(start: LocalDate, endInclusive: LocalDate, timesOn: (LocalDate) -> PrayerDay): List<PrayerDay> =
    generateSequence(start) { it.plusDays(1) }
        .takeWhile { !it.isAfter(endInclusive) }
        .map(timesOn)
        .toList()

/** The times for each day from [start] to [endInclusive], or null until a location is known. */
fun PrayerConfig.prayerDays(start: LocalDate, endInclusive: LocalDate): List<PrayerDay>? {
    val latitude = latitude ?: return null
    val longitude = longitude ?: return null
    return prayerDays(start, endInclusive) { calculatePrayerDay(latitude, longitude, method, school, it) }
}

/** Every day of [month], or null until a location is known. */
fun PrayerConfig.monthDays(month: YearMonth): List<PrayerDay>? = prayerDays(month.atDay(1), month.atEndOfMonth())

/** Every day of [year], or null until a location is known. */
fun PrayerConfig.yearDays(year: Int): List<PrayerDay>? =
    prayerDays(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))

/**
 * The times compared when grouping days with similar times. Tahajjud follows from
 * Maghrib and the next Fajr, so it adds nothing and is left out.
 */
enum class DailyTime(val nameRes: Int, val of: (PrayerDay) -> Date) {
    FAJR(R.string.prayer_fajr, PrayerDay::fajr),
    SUNRISE(R.string.prayer_sunrise, PrayerDay::sunrise),
    DHUHR(R.string.prayer_dhuhr, PrayerDay::dhuhr),
    ASR(R.string.prayer_asr, PrayerDay::asr),
    MAGHRIB(R.string.prayer_maghrib, PrayerDay::maghrib),
    ISHA(R.string.prayer_isha, PrayerDay::isha),
}

/**
 * Minutes from the start of [day] to [time] as a clock in [zone] reads it. A time after
 * midnight, such as a late Isha in summer far from the equator, counts on past 24:00.
 * Using the clock means a daylight saving change shows up as the jump people see.
 */
fun clockMinutes(time: Date, day: LocalDate, zone: ZoneId): Long =
    ChronoUnit.MINUTES.between(day.atStartOfDay(), time.toInstant().atZone(zone).toLocalDateTime())

/** The earliest and latest a time falls across a [TimeBand]. */
data class TimeRange(val earliest: Date, val latest: Date, val spreadMinutes: Long) {
    /** True when every day in the band has the same time, to the minute. */
    val isSingle: Boolean
        get() = spreadMinutes == 0L
}

/**
 * A run of consecutive days in which each of the [DailyTime]s stays within a few minutes,
 * so one line can stand for all of them.
 */
data class TimeBand(val days: List<PrayerDay>, val zone: ZoneId) {
    init {
        require(days.isNotEmpty())
    }

    val first: LocalDate
        get() = days.first().date

    val last: LocalDate
        get() = days.last().date

    val size: Int
        get() = days.size

    /** Whether [date] is one of this band's days. */
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(first) && !date.isAfter(last)

    /** When [time] is earliest and latest in the band, by the clock. */
    fun range(time: DailyTime): TimeRange {
        val byClock = days.map { day -> time.of(day) to clockMinutes(time.of(day), day.date, zone) }
        val earliest = byClock.minBy { it.second }
        val latest = byClock.maxBy { it.second }
        return TimeRange(earliest.first, latest.first, latest.second - earliest.second)
    }
}

/** The tolerances, in minutes, offered for grouping days in the year view. */
val GROUPING_MINUTES = listOf(2, 5, 10)

/** The tolerance the year view starts with. */
const val DEFAULT_GROUPING_MINUTES = 5

/**
 * Splits [days], which must be consecutive and in order, into runs where every [DailyTime]
 * stays within [toleranceMinutes] of itself from the run's earliest to its latest. Each run
 * is made as long as it can be before the next one starts, so a year falls into a few dozen
 * stretches rather than 365 rows. A daylight saving change always starts a new run, since the
 * clock jumps by an hour.
 */
fun groupSimilarDays(
    days: List<PrayerDay>,
    toleranceMinutes: Int,
    zone: ZoneId = ZoneId.systemDefault(),
): List<TimeBand> {
    require(toleranceMinutes >= 0)
    val times = DailyTime.entries
    val bands = mutableListOf<TimeBand>()
    var run = mutableListOf<PrayerDay>()
    val lows = LongArray(times.size)
    val highs = LongArray(times.size)

    for (day in days) {
        val minutes = LongArray(times.size) { clockMinutes(times[it].of(day), day.date, zone) }
        val fits = run.isNotEmpty() && times.indices.all { i ->
            maxOf(highs[i], minutes[i]) - minOf(lows[i], minutes[i]) <= toleranceMinutes
        }
        if (fits) {
            for (i in times.indices) {
                lows[i] = minOf(lows[i], minutes[i])
                highs[i] = maxOf(highs[i], minutes[i])
            }
        } else {
            if (run.isNotEmpty()) bands += TimeBand(run, zone)
            run = mutableListOf()
            minutes.copyInto(lows)
            minutes.copyInto(highs)
        }
        run += day
    }
    if (run.isNotEmpty()) bands += TimeBand(run, zone)
    return bands
}
