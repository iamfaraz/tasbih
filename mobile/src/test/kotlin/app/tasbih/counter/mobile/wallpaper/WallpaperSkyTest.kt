package app.tasbih.counter.mobile.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WallpaperSkyTest {
    private val madinahZone = ZoneOffset.ofHours(3)

    private fun millis(date: String, hour: Int, minute: Int, zone: ZoneOffset = madinahZone): Long =
        LocalDate.parse(date).atTime(hour, minute).toInstant(zone).toEpochMilli()

    /** The highest the sun gets on [date], and its azimuth then, scanning a minute at a time. */
    private fun noonSun(date: String, latitude: Double, longitude: Double, zone: ZoneOffset): SkyPoint {
        val start = millis(date, 0, 0, zone)
        return (0 until 1440).map { sunPosition(start + it * 60_000L, latitude, longitude) }.maxBy { it.altitude }
    }

    private val madinahDecember = DayMinutes(fajr = 5 * 60 + 33, sunrise = 6 * 60 + 58, dhuhr = 12 * 60 + 17,
        asr = 15 * 60 + 15, maghrib = 17 * 60 + 41, isha = 19 * 60 + 11)

    @Test
    fun noonSunInMadinahIsLowInDecemberAndOverheadInJune() {
        val december = noonSun("2026-12-15", MADINAH_LATITUDE, MADINAH_LONGITUDE, madinahZone)
        assertEquals(90 - 24.47 - 23.25, december.altitude, 0.6)
        assertEquals(180.0, december.azimuth, 2.0)

        val june = noonSun("2026-06-21", MADINAH_LATITUDE, MADINAH_LONGITUDE, madinahZone)
        assertEquals(90 - 24.47 + 23.44, june.altitude, 0.6)
    }

    @Test
    fun sunIsBelowTheHorizonAtMidnightAndRisesInTheEast() {
        val midnight = sunPosition(millis("2026-12-15", 0, 0), MADINAH_LATITUDE, MADINAH_LONGITUDE)
        assertTrue(midnight.altitude < -40)

        // Sunrise in Madinah on 15 December is about 06:58 (solar noon 12:17 less a 5 h 19 min half-day arc), south of east.
        val sunrise = sunPosition(millis("2026-12-15", 6, 58), MADINAH_LATITUDE, MADINAH_LONGITUDE)
        assertEquals(0.0, sunrise.altitude, 1.5)
        assertEquals(115.0, sunrise.azimuth, 3.0)
    }

    @Test
    fun viewFacesNorthInTheSouthernHemisphere() {
        val sydney = ZoneOffset.ofHours(11)
        val noon = noonSun("2026-12-15", -33.87, 151.21, sydney)
        assertEquals(0.0, viewCentreAzimuth(-33.87, millis("2026-12-15", 12, 0, sydney)), 0.0)
        // In December the Sydney noon sun is nearly overhead, slightly north.
        assertTrue(noon.altitude > 75)
        assertEquals(180.0, viewCentreAzimuth(MADINAH_LATITUDE, millis("2026-12-15", 12, 0)), 0.0)
    }

    @Test
    fun morningSunIsOnTheLeftAndEveningSunOnTheRight() {
        val centre = 180.0
        val morning = sunPosition(millis("2026-12-15", 8, 0), MADINAH_LATITUDE, MADINAH_LONGITUDE)
        val evening = sunPosition(millis("2026-12-15", 16, 30), MADINAH_LATITUDE, MADINAH_LONGITUDE)
        assertTrue(sceneX(morning.azimuth, centre) < SCENE_WIDTH / 2)
        assertTrue(sceneX(evening.azimuth, centre) > SCENE_WIDTH / 2)
        assertEquals(SCENE_HORIZON, sceneY(0.0), 0.0)
    }

    @Test
    fun moonPhaseFollowsTheHijriDay() {
        // A thin crescent just after Maghrib on the 1st, half lit on the 7th or 8th, full on the 14th.
        assertTrue(moonLitFraction(moonAge(1, 1080, 0)) < 0.05)
        assertEquals(0.5, moonLitFraction(moonAge(8, 0, 0)), 0.08)
        assertTrue(moonLitFraction(moonAge(14, 1440, 0)) > 0.97)
        assertTrue(moonLitFraction(moonAge(29, 720, 0)) < 0.05)
    }

    @Test
    fun moonAgeRunsOnSmoothlyFromOneDayToTheNext() {
        assertEquals(moonAge(10, 1440, 0), moonAge(11, 0, 0), 1e-9)
    }

    @Test
    fun youngCrescentSetsSoonAfterTheSunAndFullMoonRisesAsItSets() {
        val evening = millis("2026-12-15", 18, 0)
        val sun = sunPosition(evening, MADINAH_LATITUDE, MADINAH_LONGITUDE)
        val crescent = moonState(evening, MADINAH_LATITUDE, MADINAH_LONGITUDE, moonAge(2, 18 * 60, evening))
        val full = moonState(evening, MADINAH_LATITUDE, MADINAH_LONGITUDE, moonAge(15, 18 * 60, evening))
        assertTrue(sun.altitude < 0)
        assertTrue("crescent low in the west", crescent.position.altitude in 0.0..30.0 && crescent.position.azimuth > 180)
        assertTrue("full moon low in the east", full.position.altitude in -10.0..20.0 && full.position.azimuth < 180)
    }

    @Test
    fun moonWithNoHijriDateUsesAKnownNewMoon() {
        // There was a new moon early on 9 December 2026 (UTC).
        val newMoon = LocalDate.parse("2026-12-09").atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertTrue(moonLitFraction(moonAge(null, 720, newMoon)) < 0.03)
    }

    @Test
    fun looksFollowThePrayerTimes() {
        val times = madinahDecember
        assertEquals(LookBlend(Look.NIGHT, Look.NIGHT, 0f), lookAt(0.0, times))
        assertEquals(LookBlend(Look.FAJR, Look.SUNRISE, 0f), lookAt(times.fajr.toDouble(), times))
        val afterNoon = lookAt(times.dhuhr + 30.0, times)
        assertEquals(Look.DAY, afterNoon.from)
        assertEquals(Look.ASR, afterNoon.to)
        assertTrue(afterNoon.t in 0.1f..0.2f)
        assertEquals(LookBlend(Look.MAGHRIB, Look.ISHA, 0f), lookAt(times.maghrib.toDouble(), times))
        assertEquals(Look.NIGHT, lookAt(1439.0, times).to)
    }

    @Test
    fun keyframesStayInOrderWhenIshaRunsLate() {
        val summerNorth = DayMinutes(fajr = 120, sunrise = 260, dhuhr = 780, asr = 1010, maghrib = 1290, isha = 1430)
        val keys = lookKeyframes(summerNorth)
        assertTrue(keys.zipWithNext().all { (a, b) -> a.first <= b.first })
        assertTrue(keys.all { it.first in 0..1440 })
        assertEquals(Look.ISHA, lookAt(1435.0, summerNorth).from)
    }

    @Test
    fun shadesSwapSidesAsTheSunCrosses() {
        val morning = sceneFrame(millis("2026-12-15", 8, 30), 510.0, MADINAH_LATITUDE, MADINAH_LONGITUDE,
            madinahDecember, 24, SceneWeather.CLEAR)
        val afternoon = sceneFrame(millis("2026-12-15", 15, 0), 900.0, MADINAH_LATITUDE, MADINAH_LONGITUDE,
            madinahDecember, 24, SceneWeather.CLEAR)
        assertTrue(morning.shadeLeft > 0.3f && morning.shadeRight == 0f)
        assertTrue(afternoon.shadeRight > 0.3f && afternoon.shadeLeft == 0f)

        val night = sceneFrame(millis("2026-12-15", 23, 0), 1380.0, MADINAH_LATITUDE, MADINAH_LONGITUDE,
            madinahDecember, 24, SceneWeather.CLEAR)
        assertEquals(0f, night.shadeLeft + night.shadeRight, 0f)
        assertEquals(0f, night.sunDisc, 0f)
    }

    @Test
    fun weatherHidesTheSunAndSoftensShadows() {
        fun frame(weather: SceneWeather) = sceneFrame(millis("2026-12-15", 9, 0), 540.0, MADINAH_LATITUDE,
            MADINAH_LONGITUDE, madinahDecember, 24, weather)
        val clear = frame(SceneWeather.CLEAR)
        val cloudy = frame(SceneWeather.CLOUDY)
        val rain = frame(SceneWeather.RAIN)
        assertTrue(cloudy.sunDisc < clear.sunDisc && cloudy.shadeLeft < clear.shadeLeft)
        assertEquals(0f, rain.sunDisc, 0f)
        assertTrue(rain.shadeLeft < 0.1f * clear.shadeLeft)
        assertTrue(rain.weather.rain > 0f)
    }

    @Test
    fun customHorizonMovesTheSunAndMoon() {
        val now = millis("2026-12-15", 10, 0)
        val low = sceneFrame(now, 600.0, MADINAH_LATITUDE, MADINAH_LONGITUDE, madinahDecember, 24, SceneWeather.CLEAR)
        val high = sceneFrame(now, 600.0, MADINAH_LATITUDE, MADINAH_LONGITUDE, madinahDecember, 24, SceneWeather.CLEAR,
            horizon = 600.0)
        assertEquals((SCENE_HORIZON - 600.0).toFloat(), low.sunY - high.sunY, 0.01f)
    }

    @Test
    fun openMeteoReportsMapToScenes() {
        assertEquals(SceneWeather.CLEAR, weatherFromReport(0, null))
        assertEquals(SceneWeather.CLEAR, weatherFromReport(null, null))
        assertEquals(SceneWeather.CLOUDY, weatherFromReport(3, 20.0))
        assertEquals(SceneWeather.CLOUDY, weatherFromReport(45, null))
        assertEquals(SceneWeather.RAIN, weatherFromReport(61, null))
        assertEquals(SceneWeather.RAIN, weatherFromReport(95, 400.0))
        assertEquals(SceneWeather.DUST, weatherFromReport(1, 300.0))
        assertEquals(SceneWeather.CLEAR, weatherFromReport(1, 40.0))
    }

    @Test
    fun smallHelpers() {
        assertEquals(60_000L, millisToNextMinute(120_000L))
        assertEquals(15_000L, millisToNextMinute(45_000L))
        assertEquals(31.5, coarse(31.5204), 1e-9)
        assertEquals(-33.9, coarse(-33.87), 1e-9)
        assertEquals(-170.0, wrap180(190.0), 1e-9)
        assertEquals(1f, terminatorScale(0f), 0f)
        assertEquals(0f, terminatorScale(0.5f), 0f)
    }
}
