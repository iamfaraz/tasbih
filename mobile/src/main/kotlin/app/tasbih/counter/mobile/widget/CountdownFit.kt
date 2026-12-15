package app.tasbih.counter.mobile.widget

/**
 * How the two countdown cards (M4 and the time left to pray) fit their cell. At the design's
 * size they keep its spacing. In a shorter cell the gaps close up first, then the parts at the
 * bottom go, so the countdown itself is never cut off.
 */
internal class CountdownFit(
    /** The design's spacing, rather than the closer one. */
    val roomy: Boolean,
    /** The lower part: the Hijri date on M4, the bar on the time-left card. */
    val showLower: Boolean,
    /** The Arabic Hijri date under the English one, on M4. */
    val showArabic: Boolean,
) {
    val padV get() = if (roomy) 14 else 12
    val gapAfterChip get() = if (roomy) 10 else 6
    val gapAfterNumber get() = if (roomy) 8 else 4
    val gapBeforeLower get() = if (roomy) 10 else 6

    companion object {
        /** M4: the countdown above the Hijri date. Each limit is the height, in dp, its layout needs. */
        fun countdown(heightDp: Float) = when {
            heightDp >= 196f -> CountdownFit(roomy = true, showLower = true, showArabic = true)
            heightDp >= 176f -> CountdownFit(roomy = false, showLower = true, showArabic = true)
            heightDp >= 150f -> CountdownFit(roomy = false, showLower = true, showArabic = false)
            else -> CountdownFit(roomy = false, showLower = false, showArabic = false)
        }

        /** The time left to pray: the countdown above a bar. */
        fun timeLeft(heightDp: Float) = when {
            heightDp >= 140f -> CountdownFit(roomy = true, showLower = true, showArabic = false)
            heightDp >= 122f -> CountdownFit(roomy = false, showLower = true, showArabic = false)
            else -> CountdownFit(roomy = false, showLower = false, showArabic = false)
        }
    }
}
