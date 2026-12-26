package com.glassos.launcher.data

import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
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
 */
class IconCache(private val context: Context) {

    private val iconPx: Int = (68 * context.resources.displayMetrics.density).toInt().coerceIn(128, 224)

    // Keep up to 240 pre-rendered app icons in memory (~20MB max on high-DPI Pixel)
    private val cache = object : LruCache<String, ImageBitmap>(240) {}

    fun getCached(key: String): ImageBitmap? = cache.get(key)

    suspend fun loadIcon(app: AppInfo): ImageBitmap? {
        cache.get(app.key)?.let { return it }
        return withContext(Dispatchers.Default) {
            cache.get(app.key)?.let { return@withContext it }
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

    suspend fun preloadBatch(apps: List<AppInfo>, maxCount: Int = 48) {
        withContext(Dispatchers.Default) {
            apps.take(maxCount).forEach { app ->
                if (cache.get(app.key) == null) {
                    loadIcon(app)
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
     * Renders Android adaptive icons full-bleed into a square canvas so our iOS 26
     * continuous squircle clip produces crisp edge-to-edge tiles without circular borders.
     */
    private fun renderFullBleedSquare(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (drawable is AdaptiveIconDrawable) {
            // Adaptive icons have 108dp full canvas with 72dp inner viewport; inset by 1/6 on each side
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
