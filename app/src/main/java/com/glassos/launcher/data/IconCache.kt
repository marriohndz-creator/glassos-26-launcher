package com.glassos.launcher.data

import com.glassos.launcher.ui.theme.DefaultSquircleShape
import androidx.compose.ui.graphics.asAndroidPath
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.BitmapShader
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Memory-bounded icon bitmap cache so icons render at 120Hz with zero allocations.
 * - Supports bundled Apache-2.0 iOS 26 Icon Pack.
 * - Renders AdaptiveIconDrawables at exact 72/108 full-bleed squircle scale.
 * - Auto-trims transparent borders on legacy icons so every icon fills the squircle cleanly.
 */
class IconCache(private val context: Context) {

    val iconPackManager = IconPackManager(context)
    private val iconPx: Int = (68 * context.resources.displayMetrics.density).toInt().coerceIn(132, 224)
    private val cache = object : LruCache<String, ImageBitmap>(300) {}

    private fun cacheKey(app: AppInfo, useIosPack: Boolean, iconPackPackage: String?): String {
        if (app.icon != null) return "own:${app.icon}"
        if (!iconPackPackage.isNullOrBlank()) {
            return "pack:$iconPackPackage:${app.key}"
        }
        if (useIosPack) {
            val resId = Ios26IconPack.drawableResFor(app)
            if (resId != null) return "ios26:$resId"
        }
        return app.key
    }

    fun getCached(
        app: AppInfo,
        useIosPack: Boolean = false,
        iconPackPackage: String? = null
    ): ImageBitmap? {
        return cache.get(cacheKey(app, useIosPack, iconPackPackage))
    }

    suspend fun loadIcon(
        app: AppInfo,
        useIosPack: Boolean = false,
        iconPackPackage: String? = null
    ): ImageBitmap? {
        val key = cacheKey(app, useIosPack, iconPackPackage)
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.Default) {
            cache.get(key)?.let { return@withContext it }

            // 0. The one chosen for this app. If it is gone (pack uninstalled), the app's own
            app.icon?.let { spec -> loadOwn(spec)?.let { return@withContext it } }

            // 1. External Play Store Icon Pack (if user selected one)
            if (!iconPackPackage.isNullOrBlank()) {
                val packDrawable = iconPackManager.loadIconForApp(iconPackPackage, app)
                if (packDrawable != null) {
                    val bmp = finishIcon(renderFullBleedSquare(packDrawable, iconPx)).asImageBitmap()
                    cache.put(key, bmp)
                    return@withContext bmp
                }
            }

            // 2. Bundled iOS 26 Icon Pack
            if (useIosPack) {
                val resId = Ios26IconPack.drawableResFor(app)
                if (resId != null) {
                    val decoded = runCatching {
                        val raw = BitmapFactory.decodeResource(context.resources, resId) ?: return@runCatching null
                        val scaled = if (raw.width > iconPx || raw.height > iconPx) {
                            val s = Bitmap.createScaledBitmap(raw, iconPx, iconPx, true)
                            if (s !== raw) raw.recycle()
                            s
                        } else raw
                        finishIcon(scaled).asImageBitmap()
                    }.getOrNull()
                    if (decoded != null) {
                        cache.put(key, decoded)
                        return@withContext decoded
                    }
                }
            }

            // 3. System Adaptive/Legacy Icon rendered full-bleed for continuous squircle
            val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return@withContext null
            val activities = launcherApps.getActivityList(app.packageName, Process.myUserHandle())
            val activityInfo = activities.firstOrNull { it.componentName.className == app.activityName }
                ?: activities.firstOrNull()
                ?: return@withContext null

            val drawable = runCatching {
                activityInfo.getBadgedIcon(context.resources.displayMetrics.densityDpi)
            }.getOrNull() ?: return@withContext null

            val bitmap = finishIcon(renderFullBleedSquare(drawable, iconPx)).asImageBitmap()
            cache.put(key, bitmap)
            bitmap
        }
    }

    fun iconFile(name: String) = java.io.File(java.io.File(context.filesDir, "icons").apply { mkdirs() }, name)

    fun ownIfReady(spec: String): ImageBitmap? = cache.get("own:$spec")

    /** Draws an [IconSpec]. */
    suspend fun loadOwn(spec: String): ImageBitmap? = ownIfReady(spec) ?: withContext(Dispatchers.Default) {
        runCatching {
            val photo = IconSpec.photoFile(spec)
            val fromPack = IconSpec.packIcon(spec)
            val raw = when {
                photo != null -> BitmapFactory.decodeFile(iconFile(photo).path)
                fromPack != null -> iconPackManager.loadByName(fromPack.first, fromPack.second)?.let { renderFullBleedSquare(it, iconPx) }
                else -> made(IconSpec.colorOf(spec) ?: return@runCatching null, IconSpec.signOf(spec).orEmpty())
            } ?: return@runCatching null
            finishIcon(raw).asImageBitmap().also { cache.put("own:$spec", it) }
        }.getOrNull()
    }

    private fun made(color: Long, sign: String): Bitmap {
        val out = Bitmap.createBitmap(iconPx, iconPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val base = color.toInt()
        val size = iconPx.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f, 0f, 0f, size, androidx.core.graphics.ColorUtils.blendARGB(base, android.graphics.Color.WHITE, 0.30f),
                androidx.core.graphics.ColorUtils.blendARGB(base, android.graphics.Color.BLACK, 0.10f), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size, size, paint)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size * 0.54f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(sign, size / 2f, size / 2f - (text.ascent() + text.descent()) / 2f, text)
        return out
    }

    /** Keeps the middle square of a photo at icon size. Returns the file name. */
    suspend fun savePhoto(uri: android.net.Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val full = com.glassos.launcher.system.CustomWallpaperStorage.decodeUpright(context, uri) ?: return@runCatching null
            val side = minOf(full.width, full.height)
            val square = Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
            val small = Bitmap.createScaledBitmap(square, iconPx, iconPx, true)
            val name = java.util.UUID.randomUUID().toString() + ".jpg"
            iconFile(name).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 93, it) }
            name
        }.getOrNull()
    }

    suspend fun preloadBatch(
        apps: List<AppInfo>,
        useIosPack: Boolean = true,
        iconPackPackage: String? = null,
        maxCount: Int = 48
    ) {
        withContext(Dispatchers.Default) {
            apps.take(maxCount).forEach { app ->
                val key = cacheKey(app, useIosPack, iconPackPackage)
                if (cache.get(key) == null) {
                    loadIcon(app, useIosPack, iconPackPackage)
                }
            }
        }
    }

    fun invalidate(packageName: String) {
        val snapshot = cache.snapshot().keys
        snapshot.filter { it.startsWith("$packageName/") }.forEach { cache.remove(it) }
    }

    fun clear() {
        cache.evictAll()
    }

    /**
     * Cuts the squircle into the bitmap once, off the main thread. Clipping to a curved path on every
     * frame, for every icon and folder miniature, was the most expensive part of a page swipe.
     * Mipmaps keep the small folder and App Library miniatures sharp.
     */
    private fun finishIcon(src: Bitmap): Bitmap {
        val w = src.width.toFloat()
        val h = src.height.toFloat()
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        Canvas(out).drawPath(DefaultSquircleShape.path(w, h).asAndroidPath(), paint)
        out.setHasMipMap(true)
        out.prepareToDraw()
        return out
    }

    private fun renderFullBleedSquare(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (drawable is AdaptiveIconDrawable) {
            // Exact Android AdaptiveIcon safe viewport fill: 108dp canvas / 72dp visible = 0.25f margin per side
            val extra = (sizePx * 0.25f).toInt()
            drawable.background?.let { bg ->
                bg.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                bg.draw(canvas)
            }
            drawable.foreground?.let { fg ->
                fg.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                fg.draw(canvas)
            }
            return bitmap
        }

        // Legacy non-adaptive drawable: render and trim transparent margins so it fills our squircle cleanly
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return trimTransparentMargin(bitmap, sizePx)
    }

    private fun trimTransparentMargin(src: Bitmap, targetSize: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        // Sample every 2nd pixel for speed (~0.2ms on Pixel)
        var y = 0
        while (y < h) {
            val rowOff = y * w
            var x = 0
            while (x < w) {
                if ((pixels[rowOff + x] ushr 24) > 20) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += 2
            }
            y += 2
        }

        if (maxX <= minX || maxY <= minY) return src
        val contentW = maxX - minX + 1
        val contentH = maxY - minY + 1
        // Only rescale if there was noticeable transparent border (>8%)
        if (contentW > w * 0.92f && contentH > h * 0.92f) return src

        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val pad = (targetSize * 0.04f).toInt()
        c.drawBitmap(
            src,
            Rect(minX, minY, (maxX + 1).coerceAtMost(w), (maxY + 1).coerceAtMost(h)),
            Rect(pad, pad, targetSize - pad, targetSize - pad),
            null
        )
        src.recycle()
        return out
    }
}
