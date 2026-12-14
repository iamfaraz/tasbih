package app.tasbih.counter.shared.ui

import app.tasbih.counter.shared.PrayerConfig
import app.tasbih.counter.shared.today
import java.time.DateTimeException
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.Date

/** The furthest the date can be moved either way in settings. */
const val MAX_HIJRI_ADJUSTMENT = 2

private val MONTHS = listOf(
    "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
    "Rajab", "Shaban", "Ramadan", "Shawwal", "Dhu al-Qadah", "Dhu al-Hijjah",
)

private val ARABIC_MONTHS = listOf(
    "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
    "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
)

/** These countries follow local moon sighting, which usually runs a day behind Umm al-Qura. */
private val ONE_DAY_BEHIND = setOf("PK", "IN", "BD", "LK", "NP")

/** The adjustment to use when the person hasn't chosen one. */
fun regionalHijriAdjustment(countryCode: String?): Int = if (countryCode in ONE_DAY_BEHIND) -1 else 0

/** A Hijri date. [month] runs from 1 (Muharram) to 12 (Dhu al-Hijjah). */
data class HijriDay(val day: Int, val month: Int, val year: Int) {
    val monthName: String
        get() = MONTHS[month - 1]

    override fun toString() = "$day $monthName $year"

    /** The date in Arabic, with Arabic-Indic digits, such as "٤ رجب ١٤٤٨ هـ". */
    val arabic: String
        get() = "${arabicDigits(day)} ${ARABIC_MONTHS[month - 1]} ${arabicDigits(year)} هـ"
}

/** [number] written in Arabic-Indic digits. */
fun arabicDigits(number: Int): String = number.toString().map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")

/**
 * The Hijri date at [now] on [today]. The Islamic day starts at [maghrib], so after it the
 * date has moved on. With no Maghrib, before a location is known, it's the daytime date.
 */
fun hijriDayAt(today: LocalDate, now: Date, maghrib: Date?, adjustment: Int): HijriDay? =
    hijriDayOf(today, adjustment + if (maghrib != null && now.after(maghrib)) 1 else 0)

/**
 * The expected Hijri date during the daytime of [date], from the Umm al-Qura calendar moved
 * by [adjustment] days. Null outside the years that calendar covers (about 1882 to 2174).
 */
fun hijriDayOf(date: LocalDate, adjustment: Int): HijriDay? = try {
    val hijri = HijrahDate.from(date).plus(adjustment.toLong(), ChronoUnit.DAYS)
    HijriDay(hijri.get(ChronoField.DAY_OF_MONTH), hijri.get(ChronoField.MONTH_OF_YEAR), hijri.get(ChronoField.YEAR))
} catch (_: DateTimeException) {
    null
}

/**
 * The Hijri date on [today], from the Umm al-Qura calendar moved by [adjustment] days.
 * The Islamic day starts at Maghrib, so [afterMaghrib] moves on to the next date.
 */
fun hijriDate(today: LocalDate, afterMaghrib: Boolean, adjustment: Int): String =
    hijriDayOf(today, adjustment + if (afterMaghrib) 1 else 0)?.toString().orEmpty()

/**
 * The Hijri months that the days from [start] to [end] fall in, such as "Rajab 1448",
 * "Rajab – Shaban 1448" or "Dhu al-Hijjah 1447 – Muharram 1448". Null outside the calendar.
 */
fun hijriSpan(start: LocalDate, end: LocalDate, adjustment: Int): String? {
    val first = hijriDayOf(start, adjustment) ?: return null
    val last = hijriDayOf(end, adjustment) ?: return null
    return when {
        first.year != last.year -> "${first.monthName} ${first.year} – ${last.monthName} ${last.year}"
        first.month != last.month -> "${first.monthName} – ${last.monthName} ${last.year}"
        else -> "${first.monthName} ${first.year}"
    }
}

/**
 * The Hijri dates from [start] to [end], such as "3 – 14 Rajab 1448" or
 * "25 Rajab – 9 Shaban 1448". Null outside the calendar.
 */
fun hijriRange(start: LocalDate, end: LocalDate, adjustment: Int): String? {
    val first = hijriDayOf(start, adjustment) ?: return null
    val last = hijriDayOf(end, adjustment) ?: return null
    return when {
        first == last -> first.toString()
        first.year != last.year -> "$first – $last"
        first.month != last.month -> "${first.day} ${first.monthName} – $last"
        else -> "${first.day} – $last"
    }
}

val PrayerConfig.effectiveHijriAdjustment: Int
    get() = hijriAdjustment ?: regionalHijriAdjustment(countryCode)

/** Today's Hijri date for this location and adjustment. */
fun PrayerConfig.hijriDateNow(): String {
    val maghrib = today()?.maghrib
    return hijriDate(LocalDate.now(), maghrib != null && Date().after(maghrib), effectiveHijriAdjustment)
}
