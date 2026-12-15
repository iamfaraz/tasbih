package app.tasbih.counter.mobile.wallpaper

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * The weather the live wallpapers show. It's off unless turned on in settings. When on, it
 * asks Open-Meteo, a free service that needs no key or account, for the current conditions and
 * the dust in the air, at most once an hour, sending only the place rounded to about 11 km.
 * With it off, before the first answer, offline, or once a reading is three hours old, the
 * sky is clear.
 */
class LiveWeather private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("wallpaper", Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    @Volatile
    private var fetching = false

    fun setEnabled(on: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, on).apply {
            // A reading from before it was turned off may be for another place, so start afresh.
            if (!on) remove(KEY_WEATHER).remove(KEY_FETCHED_AT).remove(KEY_TRIED_AT)
        }.apply()
        _enabled.value = on
    }

    /** The weather to show now. */
    fun current(now: Long = System.currentTimeMillis()): SceneWeather {
        if (!_enabled.value) return SceneWeather.CLEAR
        val fetchedAt = prefs.getLong(KEY_FETCHED_AT, 0)
        if (now - fetchedAt > WEATHER_STALE_MILLIS) return SceneWeather.CLEAR
        return prefs.getString(KEY_WEATHER, null)
            ?.let { name -> SceneWeather.entries.firstOrNull { it.name == name } }
            ?: SceneWeather.CLEAR
    }

    /**
     * Fetches the weather for a place in the background if it's on and the last reading is an
     * hour old. A failed try waits 15 minutes before the next. [onChange] runs when it changes.
     */
    fun refreshIfDue(latitude: Double, longitude: Double, scope: CoroutineScope, onChange: () -> Unit) {
        if (!_enabled.value || fetching) return
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_FETCHED_AT, 0) < WEATHER_REFRESH_MILLIS) return
        if (now - prefs.getLong(KEY_TRIED_AT, 0) < RETRY_MILLIS) return
        fetching = true
        prefs.edit().putLong(KEY_TRIED_AT, now).apply()
        scope.launch(Dispatchers.IO) {
            try {
                val lat = String.format(Locale.US, "%.1f", coarse(latitude))
                val lon = String.format(Locale.US, "%.1f", coarse(longitude))
                val code = getJson("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=weather_code")
                    ?.optJSONObject("current")
                    ?.takeIf { it.has("weather_code") && !it.isNull("weather_code") }
                    ?.getInt("weather_code")
                    ?: return@launch
                // Dust is a nice extra, so the weather still updates without it.
                val dust = getJson("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=$lat&longitude=$lon&current=dust")
                    ?.optJSONObject("current")
                    ?.takeIf { it.has("dust") && !it.isNull("dust") }
                    ?.getDouble("dust")
                val weather = weatherFromReport(code, dust)
                val before = current()
                if (!_enabled.value) return@launch
                prefs.edit()
                    .putString(KEY_WEATHER, weather.name)
                    .putLong(KEY_FETCHED_AT, System.currentTimeMillis())
                    .apply()
                if (weather != before) onChange()
            } finally {
                fetching = false
            }
        }
    }

    private fun getJson(address: String): JSONObject? = try {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MILLIS
        connection.readTimeout = TIMEOUT_MILLIS
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) null
            else JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val KEY_ENABLED = "weather_enabled"
        private const val KEY_WEATHER = "weather"
        private const val KEY_FETCHED_AT = "weather_fetched_at"
        private const val KEY_TRIED_AT = "weather_tried_at"
        private const val RETRY_MILLIS = 15 * 60_000L
        private const val TIMEOUT_MILLIS = 10_000

        @Volatile
        private var instance: LiveWeather? = null

        fun get(context: Context): LiveWeather =
            instance ?: synchronized(this) { instance ?: LiveWeather(context).also { instance = it } }
    }
}
