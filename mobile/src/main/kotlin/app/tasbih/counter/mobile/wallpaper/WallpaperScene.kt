package app.tasbih.counter.mobile.wallpaper

import app.tasbih.counter.mobile.R

/** A frame of a look: the full picture, and the same picture with the sky cut out. */
class LookImages(val full: Int, val front: Int)

/**
 * A place the live wallpaper can show. Each has eight relit versions of one picture, and two
 * shade layers that darken the sides turned away from the sun. [horizon] is where the sun and
 * moon touch the ground, in the 390 x 844 design space.
 */
enum class WallpaperScene(
    val horizon: Double,
    val looks: Map<Look, LookImages>,
    val shadeLeft: Int,
    val shadeRight: Int,
) {
    /** The Green Dome and minaret, from Faraz's own photo. The horizon is the wall top. */
    MADINAH(
        horizon = SCENE_HORIZON,
        looks = mapOf(
            Look.NIGHT to LookImages(R.drawable.wallpaper_madinah_night, R.drawable.wallpaper_madinah_night_front),
            Look.FAJR to LookImages(R.drawable.wallpaper_madinah_fajr, R.drawable.wallpaper_madinah_fajr_front),
            Look.SUNRISE to LookImages(R.drawable.wallpaper_madinah_sunrise, R.drawable.wallpaper_madinah_sunrise_front),
            Look.DAY to LookImages(R.drawable.wallpaper_madinah_day, R.drawable.wallpaper_madinah_day_front),
            Look.ASR to LookImages(R.drawable.wallpaper_madinah_asr, R.drawable.wallpaper_madinah_asr_front),
            Look.GOLDEN to LookImages(R.drawable.wallpaper_madinah_golden, R.drawable.wallpaper_madinah_golden_front),
            Look.MAGHRIB to LookImages(R.drawable.wallpaper_madinah_maghrib, R.drawable.wallpaper_madinah_maghrib_front),
            Look.ISHA to LookImages(R.drawable.wallpaper_madinah_isha, R.drawable.wallpaper_madinah_isha_front),
        ),
        shadeLeft = R.drawable.wallpaper_madinah_shade_left,
        shadeRight = R.drawable.wallpaper_madinah_shade_right,
    ),

    /**
     * Fairy Meadows below Nanga Parbat. The picture is a drawn stand-in, made for this app, until a
     * photo replaces it: swap the wallpaper_meadow_* files and, if needed, move [horizon] to where
     * the treeline meets the sky.
     */
    MEADOW(
        horizon = 560.0,
        looks = mapOf(
            Look.NIGHT to LookImages(R.drawable.wallpaper_meadow_night, R.drawable.wallpaper_meadow_night_front),
            Look.FAJR to LookImages(R.drawable.wallpaper_meadow_fajr, R.drawable.wallpaper_meadow_fajr_front),
            Look.SUNRISE to LookImages(R.drawable.wallpaper_meadow_sunrise, R.drawable.wallpaper_meadow_sunrise_front),
            Look.DAY to LookImages(R.drawable.wallpaper_meadow_day, R.drawable.wallpaper_meadow_day_front),
            Look.ASR to LookImages(R.drawable.wallpaper_meadow_asr, R.drawable.wallpaper_meadow_asr_front),
            Look.GOLDEN to LookImages(R.drawable.wallpaper_meadow_golden, R.drawable.wallpaper_meadow_golden_front),
            Look.MAGHRIB to LookImages(R.drawable.wallpaper_meadow_maghrib, R.drawable.wallpaper_meadow_maghrib_front),
            Look.ISHA to LookImages(R.drawable.wallpaper_meadow_isha, R.drawable.wallpaper_meadow_isha_front),
        ),
        shadeLeft = R.drawable.wallpaper_meadow_shade_left,
        shadeRight = R.drawable.wallpaper_meadow_shade_right,
    ),
}
