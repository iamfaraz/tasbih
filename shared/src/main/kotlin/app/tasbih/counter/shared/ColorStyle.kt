package app.tasbih.counter.shared

/**
 * Which colours the phone and watch apps are drawn in. It's one setting for both, synced
 * with the rest of [Settings], so choosing it on the phone changes the watch too.
 */
enum class ColorStyle {
    /** Material You: colours taken from the wallpaper, where the device offers them. */
    MATERIAL_YOU,

    /** The app's own teal, sand and gold. */
    APP;

    /**
     * Whether to draw with the system's dynamic colours. A device without them, such as a
     * phone before Android 12 or a watch before Wear OS 6, keeps the app's own colours.
     */
    fun usesDynamicColor(available: Boolean): Boolean = this == MATERIAL_YOU && available

    companion object {
        /** Reads a saved style. Anything unknown, or nothing saved yet, means Material You. */
        fun parse(saved: String?): ColorStyle = saved.toEnumOr(MATERIAL_YOU)
    }
}
