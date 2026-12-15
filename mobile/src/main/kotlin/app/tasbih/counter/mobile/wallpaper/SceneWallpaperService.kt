package app.tasbih.counter.mobile.wallpaper

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import app.tasbih.counter.mobile.MobileApplication
import app.tasbih.counter.shared.PrayerConfig
import app.tasbih.counter.shared.PrayerDay
import app.tasbih.counter.shared.calculatePrayerDay
import app.tasbih.counter.shared.ui.effectiveHijriAdjustment
import app.tasbih.counter.shared.ui.hijriDayOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/**
 * A live wallpaper that lights a [WallpaperScene] by the day's prayer times. The sun follows its
 * real path over the phone's location, the moon's phase follows the Hijri date, shadows swap
 * sides as the sun crosses, and, if turned on, the weather clouds or rains over it. Until a
 * location is set it shows Madinah, at Madinah's time.
 *
 * It redraws once a minute, and while it rains, often enough for the rain to fall. Nothing runs
 * while the wallpaper is hidden.
 */
abstract class SceneWallpaperService(private val scene: WallpaperScene) : WallpaperService() {
    override fun onCreateEngine(): Engine = SceneEngine()

    private inner class SceneEngine : Engine() {
        private val thread = HandlerThread("wallpaper").apply { start() }
        private val handler = Handler(thread.looper)
        private val app = application as MobileApplication
        private val weather = LiveWeather.get(this@SceneWallpaperService)
        private var renderer: SceneRenderer? = null
        private var images: SceneImages? = null
        @Volatile
        private var visible = false
        private var cachedDay: Pair<DayKey, DayMinutes>? = null

        private val drawRunnable = Runnable { drawAndSchedule() }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            handler.post {
                images?.clear()
                images = SceneImages(resources, height).also { renderer = SceneRenderer(scene, it) }
                redrawNow()
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            handler.post { if (visible) redrawNow() else handler.removeCallbacks(drawRunnable) }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(drawRunnable)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            handler.removeCallbacksAndMessages(null)
            handler.post { images?.clear() }
            thread.quitSafely()
            super.onDestroy()
        }

        private fun redrawNow() {
            handler.removeCallbacks(drawRunnable)
            drawAndSchedule()
        }

        private fun drawAndSchedule() {
            if (!visible) return
            val frame = currentFrame()
            draw(frame)
            val next = if (frame.weather.rain > 0f) RAIN_FRAME_MILLIS else millisToNextMinute(System.currentTimeMillis())
            handler.postDelayed(drawRunnable, next)
        }

        private fun draw(frame: SceneFrame) {
            val renderer = renderer ?: return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = try {
                    holder.lockHardwareCanvas()
                } catch (_: Exception) {
                    holder.lockCanvas()
                }
                if (canvas != null) renderer.draw(canvas, frame, rainOffset())
            } catch (_: IllegalStateException) {
                // The surface went away while drawing; the next visibility change redraws.
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (_: IllegalStateException) {
                    }
                }
            }
        }

        private fun currentFrame(): SceneFrame {
            val config = app.prayerStore.config.value
            val place = Place.of(config)
            val now = System.currentTimeMillis()
            val local = Instant.ofEpochMilli(now).atZone(place.zone)
            val date = local.toLocalDate()

            weather.refreshIfDue(place.latitude, place.longitude, app.scope) {
                handler.post { if (visible) redrawNow() }
            }

            return sceneFrame(
                epochMillis = now,
                minuteOfDay = minuteOfDay(local.hour, local.minute, local.second),
                latitude = place.latitude,
                longitude = place.longitude,
                times = dayMinutes(config, place, date),
                hijriDay = hijriDayOf(date, if (place.isMadinah) 0 else config.effectiveHijriAdjustment)?.day,
                weather = weather.current(now),
                horizon = scene.horizon,
            )
        }

        /** The day's prayer times in local minutes, worked out once a day per place and setting. */
        private fun dayMinutes(config: PrayerConfig, place: Place, date: LocalDate): DayMinutes {
            val key = DayKey(date, place, config.method.name, config.school.name)
            cachedDay?.let { (cachedKey, minutes) -> if (cachedKey == key) return minutes }
            val minutes = runCatching {
                calculatePrayerDay(place.latitude, place.longitude, config.method, config.school, date)
                    .toMinutes(date, place.zone)
            }.getOrNull()?.takeIf { it.isUsable() } ?: FALLBACK_TIMES
            cachedDay = key to minutes
            return minutes
        }
    }

    private data class DayKey(val date: LocalDate, val place: Place, val method: String, val school: String)

    /** Where the sky is worked out for: the phone's place, or Madinah until one is set. */
    private data class Place(val latitude: Double, val longitude: Double, val zone: ZoneId, val isMadinah: Boolean) {
        companion object {
            fun of(config: PrayerConfig): Place {
                val lat = config.latitude
                val lon = config.longitude
                return if (lat != null && lon != null) Place(lat, lon, ZoneId.systemDefault(), false)
                else Place(MADINAH_LATITUDE, MADINAH_LONGITUDE, ZoneId.of("Asia/Riyadh"), true)
            }
        }
    }

    companion object {
        private const val RAIN_FRAME_MILLIS = 50L

        /** Design-space pixels the rain falls each millisecond. */
        private const val RAIN_SPEED = 0.6f

        /**
         * How far the rain has fallen. It repeats every 80 seconds, when it has fallen 48,000
         * pixels, a whole number of the 800-pixel rain pattern, so the repeat doesn't show.
         */
        private fun rainOffset(): Float = (SystemClock.uptimeMillis() % 80_000L) * RAIN_SPEED

        /** Used if the times can't be worked out, as can happen near the poles. */
        private val FALLBACK_TIMES = DayMinutes(fajr = 300, sunrise = 380, dhuhr = 730, asr = 930, maghrib = 1080, isha = 1170)

        private fun PrayerDay.toMinutes(date: LocalDate, zone: ZoneId): DayMinutes {
            val midnight = date.atStartOfDay(zone).toInstant().toEpochMilli()
            fun Date.minutes() = ((time - midnight) / 60_000).toInt()
            return DayMinutes(fajr.minutes(), sunrise.minutes(), dhuhr.minutes(), asr.minutes(), maghrib.minutes(), isha.minutes())
        }

        private fun DayMinutes.isUsable() =
            listOf(fajr, sunrise, dhuhr, asr, maghrib, isha).zipWithNext().all { (a, b) -> a < b }

        /** Opens the system preview of a wallpaper, where it can be set, or the wallpaper list if that isn't offered. */
        fun openPreview(context: Context, service: Class<out SceneWallpaperService>) {
            val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, service))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(preview)
            } catch (_: ActivityNotFoundException) {
                try {
                    context.startActivity(
                        Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (_: ActivityNotFoundException) {
                }
            }
        }
    }
}

/** The Green Dome and minaret of Masjid an-Nabawi. */
class MadinahWallpaperService : SceneWallpaperService(WallpaperScene.MADINAH)

/** Fairy Meadows below Nanga Parbat. */
class MeadowWallpaperService : SceneWallpaperService(WallpaperScene.MEADOW)
