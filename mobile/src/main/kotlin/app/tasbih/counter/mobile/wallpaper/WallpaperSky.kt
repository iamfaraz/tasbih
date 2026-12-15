package app.tasbih.counter.mobile.wallpaper

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/*
 * The sums behind the live wallpaper, kept free of Android so they can be tested on the JVM.
 *
 * The scene is laid out in a 390 x 844 design space, the size of the canvas it was designed
 * on. The view looks towards the side of the sky the sun crosses at noon (south in the
 * northern hemisphere), and the wall top in the photo is the horizon.
 */

const val SCENE_WIDTH = 390f
const val SCENE_HEIGHT = 844f

/** Where the wall top, the Madinah scene's horizon, sits in design space. */
const val SCENE_HORIZON = 752.0

/** Design-space pixels per degree of azimuth and of altitude. */
private const val PX_PER_AZIMUTH = 1.55
private const val PX_PER_ALTITUDE = 8.0

private const val RAD = PI / 180
private const val SYNODIC_MONTH = 29.530589

/** Shows Madinah's sky and times until the phone knows where it is. */
const val MADINAH_LATITUDE = 24.4686
const val MADINAH_LONGITUDE = 39.6142

/** A point in the sky, in degrees. Azimuth runs clockwise from north. */
data class SkyPoint(val altitude: Double, val azimuth: Double)

/** The moon at a moment: where it is, its age in days and how much of its face is lit, 0 to 1. */
data class MoonState(val position: SkyPoint, val ageDays: Double, val litFraction: Double)

/** Julian day number for a moment given in milliseconds since 1970. */
fun julianDay(epochMillis: Long): Double = epochMillis / 86_400_000.0 + 2_440_587.5

private fun Double.mod360(): Double = ((this % 360) + 360) % 360

/** Wraps an angle to -180 up to 180 degrees. */
fun wrap180(degrees: Double): Double = ((degrees + 540) % 360 + 360) % 360 - 180

/** The sun's declination and right ascension, in degrees, from the low-precision almanac formulas. */
internal data class SolarCoordinates(val declination: Double, val rightAscension: Double)

internal fun solarCoordinates(epochMillis: Long): SolarCoordinates {
    val n = julianDay(epochMillis) - 2_451_545.0
    val meanLongitude = (280.46 + 0.9856474 * n).mod360()
    val meanAnomaly = (357.528 + 0.9856003 * n).mod360() * RAD
    val eclipticLongitude = (meanLongitude + 1.915 * sin(meanAnomaly) + 0.02 * sin(2 * meanAnomaly)) * RAD
    val obliquity = (23.439 - 0.0000004 * n) * RAD
    val declination = asin(sin(obliquity) * sin(eclipticLongitude)) / RAD
    val rightAscension = (atan2(cos(obliquity) * sin(eclipticLongitude), cos(eclipticLongitude)) / RAD).mod360()
    return SolarCoordinates(declination, rightAscension)
}

/** Greenwich mean sidereal time in degrees. */
internal fun siderealDegrees(epochMillis: Long): Double =
    (280.46061837 + 360.98564736629 * (julianDay(epochMillis) - 2_451_545.0)).mod360()

/** Altitude and azimuth of a body at [hourAngle] and [declination], both in degrees. */
internal fun horizontal(latitude: Double, hourAngle: Double, declination: Double): SkyPoint {
    val phi = latitude * RAD
    val h = hourAngle * RAD
    val d = declination * RAD
    val altitude = asin((sin(phi) * sin(d) + cos(phi) * cos(d) * cos(h)).coerceIn(-1.0, 1.0)) / RAD
    val azimuth = (atan2(sin(h), cos(h) * sin(phi) - tan(d) * cos(phi)) / RAD + 180).mod360()
    return SkyPoint(altitude, azimuth)
}

/** The sun's hour angle, in degrees, at a place and moment. Zero at solar noon. */
internal fun sunHourAngle(epochMillis: Long, longitude: Double): Double =
    wrap180(siderealDegrees(epochMillis) + longitude - solarCoordinates(epochMillis).rightAscension)

/** Where the sun stands, seen from [latitude], [longitude], at [epochMillis]. */
fun sunPosition(epochMillis: Long, latitude: Double, longitude: Double): SkyPoint =
    horizontal(latitude, sunHourAngle(epochMillis, longitude), solarCoordinates(epochMillis).declination)

/**
 * The moon's age in days. The Hijri month starts with the first evening crescent, so on Hijri
 * day [hijriDay] the moon is about half a day short of [hijriDay] days old at noon. [minuteOfDay]
 * is the local time. With no Hijri date, the age comes from a known new moon.
 */
fun moonAge(hijriDay: Int?, minuteOfDay: Int, epochMillis: Long): Double {
    if (hijriDay == null) {
        // New moon of 6 January 2000, 18:14 UTC.
        val age = (julianDay(epochMillis) - 2_451_550.26) % SYNODIC_MONTH
        return if (age < 0) age + SYNODIC_MONTH else age
    }
    return hijriDay - 0.5 + (minuteOfDay - 720) / 1440.0
}

/** The lit share of the moon's face at [ageDays]: 0 at new moon, 1 at full. */
fun moonLitFraction(ageDays: Double): Double = (1 - cos(2 * PI * ageDays / SYNODIC_MONTH)) / 2

/**
 * The moon, placed by trailing the sun by its age: about 12 degrees a day, so a young crescent
 * sets soon after the sun and the full moon rises as it sets. Its path swings north and south
 * of the sun's through the month. Close enough for a picture, not for sighting.
 */
fun moonState(epochMillis: Long, latitude: Double, longitude: Double, ageDays: Double): MoonState {
    val sun = solarCoordinates(epochMillis)
    val lag = ageDays / SYNODIC_MONTH * 360
    val hourAngle = wrap180(sunHourAngle(epochMillis, longitude) - lag)
    val declination = sun.declination * cos(2 * PI * ageDays / SYNODIC_MONTH)
    return MoonState(horizontal(latitude, hourAngle, declination), ageDays, moonLitFraction(ageDays))
}

/**
 * The azimuth at the middle of the view: south when the noon sun is to the south, north when
 * it is to the north (the southern hemisphere, and the tropics in their summer).
 */
fun viewCentreAzimuth(latitude: Double, epochMillis: Long): Double =
    if (latitude >= solarCoordinates(epochMillis).declination) 180.0 else 0.0

/** Design-space x for an azimuth, with [centre] in the middle of the screen. */
fun sceneX(azimuth: Double, centre: Double): Double = SCENE_WIDTH / 2 + wrap180(azimuth - centre) * PX_PER_AZIMUTH

/** Design-space y for an altitude, with the horizon at [horizon]. */
fun sceneY(altitude: Double, horizon: Double = SCENE_HORIZON): Double = horizon - altitude * PX_PER_ALTITUDE

/** The relit versions of the photo. Each has a full frame and a front layer with the sky cut out. */
enum class Look(val key: String) {
    NIGHT("night"),
    FAJR("fajr"),
    SUNRISE("sunrise"),
    DAY("day"),
    ASR("asr"),
    GOLDEN("golden"),
    MAGHRIB("maghrib"),
    ISHA("isha"),
}

/** The day's times, in minutes after local midnight. */
data class DayMinutes(
    val fajr: Int,
    val sunrise: Int,
    val dhuhr: Int,
    val asr: Int,
    val maghrib: Int,
    val isha: Int,
)

/** Part way, [t] from 0 to 1, between two looks. */
data class LookBlend(val from: Look, val to: Look, val t: Float)

/**
 * The looks pinned to the day's prayer times, so the light follows the season and the place.
 * Times are kept in order and inside the day, which matters far from the equator where Isha
 * can run past midnight or Fajr can come very early.
 */
fun lookKeyframes(times: DayMinutes): List<Pair<Int, Look>> {
    val raw = listOf(
        0 to Look.NIGHT,
        times.fajr - 45 to Look.NIGHT,
        times.fajr to Look.FAJR,
        times.sunrise to Look.SUNRISE,
        times.sunrise + 80 to Look.DAY,
        times.dhuhr to Look.DAY,
        times.asr to Look.ASR,
        times.maghrib - 50 to Look.GOLDEN,
        times.maghrib to Look.MAGHRIB,
        times.isha to Look.ISHA,
        times.isha + 150 to Look.NIGHT,
        1440 to Look.NIGHT,
    )
    var previous = 0
    return raw.map { (minute, look) ->
        val kept = minute.coerceIn(previous, 1440)
        previous = kept
        kept to look
    }
}

/** Which looks to show at [minute] of the day, and how far between them. */
fun lookAt(minute: Double, times: DayMinutes): LookBlend {
    val keys = lookKeyframes(times)
    val m = minute.coerceIn(0.0, 1440.0)
    var i = 0
    while (i < keys.size - 2 && keys[i + 1].first <= m) i++
    val (startMinute, from) = keys[i]
    val (endMinute, to) = keys[i + 1]
    val span = (endMinute - startMinute).coerceAtLeast(1)
    val t = ((m - startMinute) / span).coerceIn(0.0, 1.0).toFloat()
    return LookBlend(from, to, t)
}

/** What the weather looks like on the wallpaper. */
enum class SceneWeather { CLEAR, CLOUDY, RAIN, DUST }

/**
 * How [weather] changes the scene. [sun], [moon] and [shadow] scale how strongly each shows.
 * The wash tints the sky behind the buildings and the veil tints the whole view. Colours are ARGB.
 */
data class WeatherLook(
    val wash: Int,
    val washAlpha: Float,
    val sun: Float,
    val moon: Float,
    val shadow: Float,
    val veil: Int,
    val veilAlpha: Float,
    val rain: Float,
)

fun weatherLook(weather: SceneWeather): WeatherLook = when (weather) {
    SceneWeather.CLEAR -> WeatherLook(0xFF000000.toInt(), 0f, 1f, 1f, 1f, 0xFF000000.toInt(), 0f, 0f)
    SceneWeather.CLOUDY -> WeatherLook(0xFFA2ABB5.toInt(), 0.42f, 0.25f, 0.3f, 0.25f, 0xFF5D6670.toInt(), 0.12f, 0f)
    SceneWeather.RAIN -> WeatherLook(0xFF6C7782.toInt(), 0.62f, 0f, 0f, 0.05f, 0xFF26303A.toInt(), 0.28f, 0.75f)
    SceneWeather.DUST -> WeatherLook(0xFFC79F68.toInt(), 0.5f, 0.5f, 0.4f, 0.45f, 0xFFB8915C.toInt(), 0.18f, 0f)
}

/**
 * The scene's moving parts at one moment. Positions are in design space. Opacities run 0 to 1.
 * The shade layers darken the sides of the dome and minaret turned away from the sun: [shadeLeft]
 * is the layer for sunlight from the left, [shadeRight] for sunlight from the right.
 */
data class SceneFrame(
    val looks: LookBlend,
    val sunX: Float,
    val sunY: Float,
    val sunColor: Int,
    val sunGlow: Float,
    val sunDisc: Float,
    val moonX: Float,
    val moonY: Float,
    val moonAngle: Float,
    val moonLit: Float,
    val moonAlpha: Float,
    val moonGlow: Float,
    val moonShadow: Float,
    val shadeLeft: Float,
    val shadeRight: Float,
    val weather: WeatherLook,
)

/**
 * Works out the scene at [epochMillis] for a place. [minuteOfDay] is the local time, [times]
 * the day's prayer times in local minutes and [hijriDay] the day of the Hijri month, if known.
 * [horizon] is where the scene's horizon sits in design space.
 */
fun sceneFrame(
    epochMillis: Long,
    minuteOfDay: Double,
    latitude: Double,
    longitude: Double,
    times: DayMinutes,
    hijriDay: Int?,
    weather: SceneWeather,
    horizon: Double = SCENE_HORIZON,
): SceneFrame {
    val effects = weatherLook(weather)
    val centre = viewCentreAzimuth(latitude, epochMillis)

    val sun = sunPosition(epochMillis, latitude, longitude)
    val sunUp = ((sun.altitude + 1) / 4).coerceIn(0.0, 1.0)
    val warm = (1 - sun.altitude / 25).coerceIn(0.0, 1.0)
    val sunColor = when {
        warm > 0.6 -> 0xFFFFB070.toInt()
        warm > 0.25 -> 0xFFFFD9A0.toInt()
        else -> 0xFFFFF4DC.toInt()
    }

    // Light from the left shades the right-hand sides, and the other way round.
    val side = sin(wrap180(sun.azimuth - centre) * RAD)
    val lowSun = 1 - (sun.altitude / 70).coerceIn(0.0, 1.0)
    val shade = sunUp * effects.shadow * (abs(side) * 0.75 + lowSun * 0.35).coerceIn(0.0, 1.0)

    val moon = moonState(epochMillis, latitude, longitude, moonAge(hijriDay, minuteOfDay.toInt(), epochMillis))
    val moonX = sceneX(moon.position.azimuth, centre)
    val moonY = sceneY(moon.position.altitude, horizon)
    // The lit side faces the sun, as it appears on screen.
    val towardsSunX = wrap180(sun.azimuth - moon.position.azimuth) * PX_PER_AZIMUTH
    val towardsSunY = -(sun.altitude - moon.position.altitude) * PX_PER_ALTITUDE
    val moonAngle = atan2(towardsSunY, towardsSunX) / RAD
    val dark = 1 - sunUp

    return SceneFrame(
        looks = lookAt(minuteOfDay, times),
        sunX = sceneX(sun.azimuth, centre).toFloat(),
        sunY = sceneY(sun.altitude, horizon).toFloat(),
        sunColor = sunColor,
        sunGlow = (sunUp * effects.sun * (0.55 + 0.45 * warm)).toFloat(),
        sunDisc = (sunUp * effects.sun * 0.92).toFloat(),
        moonX = moonX.toFloat(),
        moonY = moonY.toFloat(),
        moonAngle = moonAngle.toFloat(),
        moonLit = moon.litFraction.toFloat(),
        moonAlpha = (((moon.position.altitude + 1) / 4).coerceIn(0.0, 1.0) * effects.moon * (0.35 + 0.65 * dark)).toFloat(),
        moonGlow = dark.toFloat(),
        moonShadow = (0.35 * dark).toFloat(),
        shadeLeft = if (side < 0) shade.toFloat() else 0f,
        shadeRight = if (side >= 0) shade.toFloat() else 0f,
        weather = effects,
    )
}

/** Time of day in minutes, with seconds as a fraction, from hours, minutes and seconds. */
fun minuteOfDay(hour: Int, minute: Int, second: Int): Double = hour * 60 + minute + second / 60.0

/** Milliseconds until the next whole minute, so redraws land as the clock turns over. */
fun millisToNextMinute(epochMillis: Long): Long = 60_000 - floor(epochMillis % 60_000.0).toLong()

/**
 * The WMO weather code Open-Meteo reports, and the dust in the air in micrograms per cubic
 * metre if known, as a scene. Dust shows when it is thick enough to haze the sky, and rain or
 * snow wins over it.
 */
fun weatherFromReport(weatherCode: Int?, dustMicrograms: Double?): SceneWeather {
    val fromCode = when (weatherCode) {
        null, 0, 1 -> SceneWeather.CLEAR
        2, 3, 45, 48 -> SceneWeather.CLOUDY
        in 51..67, in 80..82, in 95..99 -> SceneWeather.RAIN
        in 71..77, 85, 86 -> SceneWeather.CLOUDY
        else -> SceneWeather.CLEAR
    }
    if (fromCode == SceneWeather.RAIN) return SceneWeather.RAIN
    return if (dustMicrograms != null && dustMicrograms >= DUST_HAZE_MICROGRAMS) SceneWeather.DUST else fromCode
}

/** Dust above this, in micrograms per cubic metre, hazes the sky noticeably. */
const val DUST_HAZE_MICROGRAMS = 150.0

/** How long a weather reading is used before it's fetched again, and when it's too old to show. */
const val WEATHER_REFRESH_MILLIS = 60 * 60_000L
const val WEATHER_STALE_MILLIS = 3 * 60 * 60_000L

/** A coordinate rounded to one decimal place, about 11 km, which is all weather needs. */
fun coarse(coordinate: Double): Double = kotlin.math.round(coordinate * 10) / 10

/**
 * How wide the terminator's half-ellipse is, as a share of the moon's radius: 1 at new and
 * full moon, 0 at the quarters, where the terminator is a straight line.
 */
fun terminatorScale(litFraction: Float): Float = abs(1 - 2 * litFraction.coerceIn(0f, 1f))
