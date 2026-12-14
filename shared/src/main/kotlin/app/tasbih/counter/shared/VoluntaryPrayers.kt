package app.tasbih.counter.shared

import java.util.Date

/**
 * How long before Dhuhr, in minutes, Duha's time ends. The sun's zenith (zawal) is a
 * forbidden time, and Dhuhr as calculated is when it has just passed. Scholars advise
 * stopping voluntary prayers some minutes before, so 10 minutes leaves a safe margin.
 */
const val DUHA_ENDS_BEFORE_DHUHR_MINUTES = 10

/**
 * The voluntary prayers shown when [PrayerConfig.showVoluntary] is on. Tahajjud is always
 * shown on its own, so it isn't one of these.
 *
 * - [ISHRAQ] starts when the forbidden time after sunrise ends
 *   ([FORBIDDEN_AFTER_SUNRISE_MINUTES] after sunrise), and runs until Duha's time begins.
 * - [DUHA] (Chasht) starts once a quarter of the daytime, from sunrise to Maghrib, has
 *   passed, which is when it's said to be best. It runs until
 *   [DUHA_ENDS_BEFORE_DHUHR_MINUTES] before Dhuhr, to stay clear of zawal.
 * - [AWWABIN] is prayed after Maghrib, so it runs from Maghrib until Isha begins.
 */
enum class VoluntaryPrayer(val nameRes: Int) {
    ISHRAQ(R.string.prayer_ishraq),
    DUHA(R.string.prayer_duha),
    AWWABIN(R.string.prayer_awwabin),
}

/** When [prayer] can be prayed, from [start] up to but not including [end]. */
data class VoluntaryWindow(val prayer: VoluntaryPrayer, val start: Date, val end: Date) {
    operator fun contains(time: Date): Boolean = !time.before(start) && time.before(end)
}

/**
 * This day's voluntary prayer times, in the order of the day. A prayer whose window
 * would be empty, as can happen far from the equator, is left out.
 */
fun PrayerDay.voluntaryWindows(): List<VoluntaryWindow> {
    val ishraqStart = forbiddenAfterSunrise.end
    val duhaEnd = Date(dhuhr.time - DUHA_ENDS_BEFORE_DHUHR_MINUTES * 60_000L)
    val quarterOfDay = Date((sunrise.time + (maghrib.time - sunrise.time) / 4) / 60_000 * 60_000)
    // Duha never starts before Ishraq, even on short winter days.
    val duhaStart = maxOf(quarterOfDay, ishraqStart)
    return listOf(
        VoluntaryWindow(VoluntaryPrayer.ISHRAQ, ishraqStart, minOf(duhaStart, duhaEnd)),
        VoluntaryWindow(VoluntaryPrayer.DUHA, duhaStart, duhaEnd),
        VoluntaryWindow(VoluntaryPrayer.AWWABIN, maghrib, isha),
    ).filter { it.start.before(it.end) }
}

/**
 * The day's times, as in [PrayerDay.entries], with the voluntary prayers' start times
 * slotted in by time when [showVoluntary] is on. A voluntary prayer starting at the same
 * time as an obligatory one, as Awwabin does with Maghrib, comes after it.
 */
fun PrayerDay.shownEntries(showVoluntary: Boolean): List<Pair<Int, Date>> {
    if (!showVoluntary) return entries
    val voluntary = voluntaryWindows().map { it.prayer.nameRes to it.start }
    // sortedBy is stable, so the obligatory prayers keep their place on a tie.
    return (entries + voluntary).sortedBy { it.second }
}
