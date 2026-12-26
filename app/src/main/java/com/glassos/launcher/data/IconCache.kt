package com.glassos.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Memory-bounded icon bitmap cache so icons render at 120Hz with zero allocations
 * during scrolling, folder opening, or Spotlight filtering.
 * Supports seamless switching between Android native icons and the iOS 26 Icon Pack.
 */
class IconCache(private val context: Context) {

    private val iconPx: Int = (68 * context.resources.displayMetrics.density).toInt().coerceIn(128, 224)
    private val cache = object : LruCache<String, ImageBitmap>(260) {}

    private fun cacheKey(app: AppInfo, useIosPack: Boolean): String {
        if (useIosPack) {
            val resId = Ios26IconPack.drawableResFor(app)
            if (resId != null) return "ios26:$resId"
        }
        return app.key
    }

    fun getCached(app: AppInfo, useIosPack: Boolean = false): ImageBitmap? {
        return cache.get(cacheKey(app, useIosPack))
    }

    suspend fun loadIcon(app: AppInfo, useIosPack: Boolean = false): ImageBitmap? {
        val key = cacheKey(app, useIosPack)
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.Default) {
            cache.get(key)?.let { return@withContext it }

            if (useIosPack) {
                val resId = Ios26IconPack.drawableResFor(app)
                if (resId != null) {
                    val decoded = runCatching {
                        BitmapFactory.decodeResource(context.resources, resId)?.asImageBitmap()
                    }.getOrNull()
                    if (decoded != null) {
                        cache.put(key, decoded)
                        return@withContext decoded
                    }
                }
            }

            val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return@withContext null
            val activities = launcherApps.getActivityList(app.packageName, Process.myUserHandle())
            val activityInfo = activities.firstOrNull { it.componentName.className == app.activityName }
                ?: activities.firstOrNull()
                ?: return@withContext null

            val drawable = runCatching {
                activityInfo.getBadgedIcon(context.resources.displayMetrics.densityDpi)
            }.getOrNull() ?: return@withContext null

            val bitmap = renderFullBleedSquare(drawable, iconPx).asImageBitmap()
            cache.put(app.key, bitmap)
            bitmap
        }
    }

    suspend fun preloadBatch(apps: List<AppInfo>, useIosPack: Boolean = true, maxCount: Int = 48) {
        withContext(Dispatchers.Default) {
            apps.take(maxCount).forEach { app ->
                val key = cacheKey(app, useIosPack)
                if (cache.get(key) == null) {
                    loadIcon(app, useIosPack)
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

    private fun renderFullBleedSquare(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (drawable is AdaptiveIconDrawable) {
            val extra = (sizePx * 0.22f).toInt()
            drawable.background?.let { bg ->
                bg.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                bg.draw(canvas)
            }
            drawable.foreground?.let { fg ->
                fg.setBounds(-extra, -extra, sizePx + extra, sizePx + extra)
                fg.draw(canvas)
            }
        } else if (drawable is BitmapDrawable && drawable.bitmap != null) {
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
        } else {
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
        }
        return bitmap
    }
}
