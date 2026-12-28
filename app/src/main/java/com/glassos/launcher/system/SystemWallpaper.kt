package com.glassos.launcher.system

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Point
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.Toast
import com.glassos.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * While an app is being swiped away the system shows its own wallpaper behind it, not the launcher's.
 * Copying the launcher's one there makes the whole movement happen over a single, continuous background.
 * Only ever done when the user asks: it replaces the phone's home screen wallpaper.
 */
object SystemWallpaper {
    suspend fun matchLauncher(context: Context, useCustomPhoto: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val source = if (useCustomPhoto) {
                BitmapFactory.decodeFile(CustomWallpaperStorage.file(context).absolutePath)
            } else {
                BitmapFactory.decodeResource(
                    context.resources,
                    R.drawable.ios26_wallpaper,
                    BitmapFactory.Options().apply { inScaled = false }
                )
            } ?: return@runCatching false

            val screen = Point().also {
                @Suppress("DEPRECATION")
                (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealSize(it)
            }
            val width = minOf(screen.x, screen.y)
            val height = maxOf(screen.x, screen.y)

            // Same crop, scale and shift the launcher uses on its first page while an app is in front
            val scale = maxOf(width / source.width.toFloat(), height / source.height.toFloat()) * SCALE_BEHIND_APP
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(
                    (width - source.width * scale) / 2f + width * PAGE_SHIFT,
                    (height - source.height * scale) / 2f
                )
            }
            val shown = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            Canvas(shown).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            source.recycle()
            WallpaperManager.getInstance(context)
                .setBitmap(shown, null, false, WallpaperManager.FLAG_SYSTEM)
            shown.recycle()
            true
        }.getOrDefault(false).also { ok ->
            // The phone may rebuild the screen when its wallpaper changes, so the result is not left to the panel
            Handler(Looper.getMainLooper()).post {
                val text = if (ok) "Fondo aplicado al teléfono" else "Tu teléfono no permitió cambiar el fondo"
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    const val SCALE_IN_FRONT = 1.20f
    const val SCALE_BEHIND_APP = 1.15f

    /** How far the wallpaper slides either way across the pages, as a fraction of the screen width. */
    const val PAGE_SHIFT = 0.075f
}
