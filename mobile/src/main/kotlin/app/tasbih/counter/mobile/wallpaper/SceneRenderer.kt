package app.tasbih.counter.mobile.wallpaper

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.roundToInt

/** The full-size pictures are 2337 pixels tall. Smaller screens get them at half size. */
private const val IMAGE_HEIGHT = 2337

/**
 * Decodes the scene's pictures as they're needed and keeps the few in use. A frame needs at most
 * two looks, each a full picture and a front layer, plus one shade layer.
 */
class SceneImages(private val resources: Resources, screenHeight: Int) {
    private val sampleSize = if (screenHeight in 1..IMAGE_HEIGHT * 5 / 8) 2 else 1
    private val cache = object : LinkedHashMap<Int, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>) = size > MAX_KEPT
    }

    /** The picture [resId]. [opaque] pictures are decoded with fewer bytes a pixel. */
    fun get(resId: Int, opaque: Boolean): Bitmap? = cache[resId] ?: try {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = if (opaque) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeResource(resources, resId, options)?.also { cache[resId] = it }
    } catch (_: OutOfMemoryError) {
        cache.clear()
        null
    }

    fun clear() = cache.clear()

    private companion object {
        const val MAX_KEPT = 6
    }
}

/** Draws a [SceneFrame] of a [WallpaperScene], filling the screen the way a photo would. */
class SceneRenderer(private val scene: WallpaperScene, private val images: SceneImages) {
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFDFE7EF.toInt()
        strokeWidth = 1f
        strokeCap = Paint.Cap.ROUND
    }
    private val sceneRect = RectF(0f, 0f, SCENE_WIDTH, SCENE_HEIGHT)
    private val moonPath = Path()
    private val moonDisc = RectF()
    private val moonEllipse = RectF()

    /** [rainOffset] moves the rain down, in design-space pixels, so it can fall between frames. */
    fun draw(canvas: Canvas, frame: SceneFrame, rainOffset: Float) {
        canvas.drawColor(0xFF05070C.toInt())
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        val k = maxOf(width / SCENE_WIDTH, height / SCENE_HEIGHT)
        canvas.save()
        canvas.translate((width - SCENE_WIDTH * k) / 2, (height - SCENE_HEIGHT * k) / 2)
        canvas.scale(k, k)

        val from = scene.looks.getValue(frame.looks.from)
        val to = scene.looks.getValue(frame.looks.to)
        val blend = if (frame.looks.from == frame.looks.to) 0f else frame.looks.t

        drawPicture(canvas, from.full, opaque = true, alpha = 1f)
        drawPicture(canvas, to.full, opaque = true, alpha = blend)
        drawSun(canvas, frame)
        drawMoon(canvas, frame)
        drawTint(canvas, frame.weather.wash, frame.weather.washAlpha)
        drawRain(canvas, frame.weather.rain, rainOffset)
        // The front layers have the sky cut out, so the sun and moon pass behind the buildings.
        drawPicture(canvas, from.front, opaque = false, alpha = 1f)
        drawPicture(canvas, to.front, opaque = false, alpha = blend)
        drawPicture(canvas, scene.shadeLeft, opaque = false, alpha = frame.shadeLeft)
        drawPicture(canvas, scene.shadeRight, opaque = false, alpha = frame.shadeRight)
        drawTint(canvas, frame.weather.veil, frame.weather.veilAlpha)
        canvas.restore()
    }

    private fun drawPicture(canvas: Canvas, resId: Int, opaque: Boolean, alpha: Float) {
        if (alpha <= 0.004f) return
        val bitmap = images.get(resId, opaque) ?: return
        bitmapPaint.alpha = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        canvas.drawBitmap(bitmap, null, sceneRect, bitmapPaint)
    }

    private fun drawSun(canvas: Canvas, frame: SceneFrame) {
        if (frame.sunGlow > 0.01f) {
            val c = frame.sunColor
            fill.shader = RadialGradient(
                frame.sunX, frame.sunY, SUN_GLOW_RADIUS,
                intArrayOf(withAlpha(c, 0.85f), withAlpha(c, 0.35f), withAlpha(c, 0f)),
                floatArrayOf(0f, 0.25f, 1f),
                Shader.TileMode.CLAMP,
            )
            fill.alpha = (frame.sunGlow.coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawCircle(frame.sunX, frame.sunY, SUN_GLOW_RADIUS, fill)
            fill.shader = null
        }
        if (frame.sunDisc > 0.01f) {
            fill.color = withAlpha(0xFFFFFAF0.toInt(), frame.sunDisc)
            canvas.drawCircle(frame.sunX, frame.sunY, SUN_RADIUS, fill)
        }
    }

    private fun drawMoon(canvas: Canvas, frame: SceneFrame) {
        val alpha = frame.moonAlpha
        if (alpha <= 0.01f) return
        canvas.save()
        canvas.translate(frame.moonX, frame.moonY)
        canvas.rotate(frame.moonAngle)

        val glow = frame.moonGlow * alpha
        if (glow > 0.01f) {
            fill.shader = RadialGradient(
                0f, 0f, MOON_GLOW_RADIUS,
                intArrayOf(withAlpha(0xFFDFE8FF.toInt(), 0.35f), withAlpha(0xFFDFE8FF.toInt(), 0f)),
                null,
                Shader.TileMode.CLAMP,
            )
            fill.alpha = (glow.coerceIn(0f, 1f) * 255).roundToInt()
            canvas.drawCircle(0f, 0f, MOON_GLOW_RADIUS, fill)
            fill.shader = null
        }
        // The unlit part of the disc, faintly visible against a dark sky.
        fill.color = withAlpha(0xFF2A3A55.toInt(), frame.moonShadow * alpha)
        canvas.drawCircle(0f, 0f, MOON_RADIUS, fill)

        val lit = frame.moonLit.coerceIn(0f, 1f)
        if (lit >= 0.02f) {
            // The lit limb is the right half of the disc, which the rotation turns towards the sun.
            // The terminator is half an ellipse: bulging towards the limb for a crescent, away
            // from it for a gibbous moon.
            val r = MOON_RADIUS
            val rx = terminatorScale(lit) * r
            moonDisc.set(-r, -r, r, r)
            moonEllipse.set(-rx, -r, rx, r)
            moonPath.reset()
            moonPath.moveTo(0f, -r)
            moonPath.arcTo(moonDisc, -90f, 180f)
            if (rx < 0.01f) moonPath.lineTo(0f, -r)
            else moonPath.arcTo(moonEllipse, 90f, if (lit < 0.5f) -180f else 180f)
            moonPath.close()
            fill.color = withAlpha(0xFFF4F0E3.toInt(), alpha)
            canvas.drawPath(moonPath, fill)
        }
        canvas.restore()
    }

    private fun drawTint(canvas: Canvas, color: Int, alpha: Float) {
        if (alpha <= 0.004f) return
        fill.color = withAlpha(color, alpha)
        canvas.drawRect(sceneRect, fill)
    }

    private fun drawRain(canvas: Canvas, amount: Float, offset: Float) {
        if (amount <= 0.01f) return
        rainPaint.alpha = (amount.coerceIn(0f, 1f) * 255).roundToInt()
        for (n in 0 until RAIN_DROPS) {
            val x = 10f + ((n * 53 + (n % 7) * 23) % 370)
            val y = ((n * 97 + offset) % 800f) - 30f
            canvas.drawLine(x, y, x - 5f, y + 22f, rainPaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((Color.alpha(color) * alpha.coerceIn(0f, 1f)).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))

    private companion object {
        const val SUN_GLOW_RADIUS = 130f
        const val SUN_RADIUS = 13f
        const val MOON_GLOW_RADIUS = 48f
        const val MOON_RADIUS = 11f
        const val RAIN_DROPS = 60
    }
}
