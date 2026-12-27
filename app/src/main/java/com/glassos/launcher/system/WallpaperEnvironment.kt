package com.glassos.launcher.system

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import com.glassos.launcher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val CUSTOM_WALLPAPER_FILENAME = "glassos_custom_wallpaper.jpg"

/**
 * Live ambient optical environment extracted from the user's Pixel wallpaper or gallery photo.
 * Powers real cropped backdrop blur, luminous iOS 26 Liquid Glass color vibrancy, and adaptive contrast.
 */
@Immutable
data class WallpaperEnvironment(
    val primary: Color = Color(0xFF3E78C9),
    val secondary: Color = Color(0xFF72B7F2),
    val tertiary: Color = Color(0xFF214070),
    val isLightWallpaper: Boolean = false,
    val customWallpaperBitmap: ImageBitmap? = null,
    val blurredBackdrop: ImageBitmap? = null
)

val LocalWallpaperEnv = compositionLocalOf { WallpaperEnvironment() }

object CustomWallpaperStorage {
    fun file(context: Context): File = File(context.filesDir, CUSTOM_WALLPAPER_FILENAME)

    suspend fun saveFromUri(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            // First decode bounds so huge 50MP Pixel photos downscale cleanly to crisp screen resolution
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
            var sample = 1
            while (maxDim / sample > 2600) sample *= 2

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return@runCatching false

            val outFile = file(context)
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                fos.fd.sync()
            }
            bmp.recycle()
            true
        }.getOrDefault(false)
    }
}

@Composable
fun rememberWallpaperEnvironment(
    useBuiltInIosWallpaper: Boolean,
    useCustomWallpaper: Boolean,
    customWallpaperVersion: Int
): WallpaperEnvironment {
    val context = LocalContext.current
    val wallpaperManager = remember(context) {
        runCatching { WallpaperManager.getInstance(context) }.getOrNull()
    }

    var systemPalette by remember {
        mutableStateOf(
            extractFromWallpaperColors(
                runCatching { wallpaperManager?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull()
            )
        )
    }
    var customPair by remember { mutableStateOf<Triple<ImageBitmap?, ImageBitmap?, WallpaperEnvironment>?>(null) }
    var nonCustomBlur by remember { mutableStateOf<ImageBitmap?>(null) }

    // Event-driven listener: fires ONLY when user changes their Pixel system wallpaper (0% idle battery!)
    DisposableEffect(wallpaperManager) {
        if (wallpaperManager == null) return@DisposableEffect onDispose {}
        val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
            if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                systemPalette = extractFromWallpaperColors(colors)
            }
        }
        val mainHandler = Handler(Looper.getMainLooper())
        runCatching { wallpaperManager.addOnColorsChangedListener(listener, mainHandler) }
        onDispose {
            runCatching { wallpaperManager.removeOnColorsChangedListener(listener) }
        }
    }

    // Load user's chosen Gallery Photo + its vibrant blurred backdrop + palette
    LaunchedEffect(useCustomWallpaper, customWallpaperVersion) {
        if (!useCustomWallpaper) {
            customPair = null
            return@LaunchedEffect
        }
        customPair = withContext(Dispatchers.Default) {
            val f = CustomWallpaperStorage.file(context)
            if (!f.exists()) return@withContext null
            runCatching {
                val full = BitmapFactory.decodeFile(f.absolutePath) ?: return@runCatching null
                val palette = samplePaletteFromBitmap(full)
                val targetW = 190
                val targetH = ((full.height.toFloat() / full.width.coerceAtLeast(1)) * targetW)
                    .toInt()
                    .coerceIn(240, 440)
                val tiny = Bitmap.createScaledBitmap(full, targetW, targetH, true)
                val blurred = fastVibrantBlur(tiny, radius = 14)
                if (blurred !== tiny) tiny.recycle()
                Triple(full.asImageBitmap(), blurred.asImageBitmap(), palette)
            }.getOrNull()
        }
    }

    // Load bundled iOS 26 blur or best-effort system wallpaper blur
    LaunchedEffect(useBuiltInIosWallpaper, useCustomWallpaper, systemPalette.primary) {
        if (useCustomWallpaper) {
            nonCustomBlur = null
            return@LaunchedEffect
        }
        nonCustomBlur = withContext(Dispatchers.Default) {
            if (useBuiltInIosWallpaper) {
                buildBlurredIosWallpaper(context.resources, R.drawable.ios26_wallpaper)
            } else {
                runCatching {
                    val drawable = wallpaperManager?.peekDrawable() ?: return@runCatching null
                    val w = 180
                    val h = 380
                    val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val c = Canvas(raw)
                    drawable.setBounds(0, 0, w, h)
                    drawable.draw(c)
                    val blurred = fastVibrantBlur(raw, radius = 13)
                    if (blurred !== raw) raw.recycle()
                    blurred.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    return remember(useBuiltInIosWallpaper, useCustomWallpaper, customPair, systemPalette, nonCustomBlur) {
        val loadedCustom = customPair
        when {
            useCustomWallpaper && loadedCustom != null -> loadedCustom.third.copy(
                customWallpaperBitmap = loadedCustom.first,
                blurredBackdrop = loadedCustom.second
            )
            useBuiltInIosWallpaper -> WallpaperEnvironment(
                primary = Color(0xFF2A62B0),
                secondary = Color(0xFF5FC3F0),
                tertiary = Color(0xFF173566),
                isLightWallpaper = false,
                blurredBackdrop = nonCustomBlur
            )
            else -> systemPalette.copy(blurredBackdrop = nonCustomBlur)
        }
    }
}

private fun samplePaletteFromBitmap(bmp: Bitmap): WallpaperEnvironment {
    val w = bmp.width.coerceAtLeast(1)
    val h = bmp.height.coerceAtLeast(1)
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L
    for (iy in 1..6) {
        for (ix in 1..6) {
            val c = bmp.getPixel((w * ix) / 7, (h * iy) / 7)
            rSum += (c shr 16) and 0xFF
            gSum += (c shr 8) and 0xFF
            bSum += c and 0xFF
            count++
        }
    }
    val r = (rSum / count.coerceAtLeast(1)).toInt().coerceIn(0, 255)
    val g = (gSum / count.coerceAtLeast(1)).toInt().coerceIn(0, 255)
    val b = (bSum / count.coerceAtLeast(1)).toInt().coerceIn(0, 255)
    val primary = Color(r, g, b)
    val top = Color(bmp.getPixel(w / 2, h / 5))
    val bot = Color(bmp.getPixel(w / 2, (h * 4) / 5))
    val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    return WallpaperEnvironment(
        primary = primary,
        secondary = top,
        tertiary = bot,
        isLightWallpaper = lum > 0.70f
    )
}

private fun extractFromWallpaperColors(colors: WallpaperColors?): WallpaperEnvironment {
    if (colors == null) return WallpaperEnvironment()
    val p = Color(colors.primaryColor.toArgb())
    val s = colors.secondaryColor?.let { Color(it.toArgb()) } ?: p
    val t = colors.tertiaryColor?.let { Color(it.toArgb()) } ?: s
    val supportsDarkText = (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
    val luminance = 0.299f * p.red + 0.587f * p.green + 0.114f * p.blue
    return WallpaperEnvironment(
        primary = p,
        secondary = s,
        tertiary = t,
        isLightWallpaper = supportsDarkText || luminance > 0.70f
    )
}

private fun buildBlurredIosWallpaper(resources: android.content.res.Resources, resId: Int): ImageBitmap? {
    return runCatching {
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 4
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(resources, resId, opts) ?: return@runCatching null
        val targetW = 190
        val targetH = ((decoded.height.toFloat() / decoded.width.coerceAtLeast(1)) * targetW)
            .toInt()
            .coerceIn(240, 440)
        val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
        if (scaled !== decoded) decoded.recycle()
        val blurred = fastVibrantBlur(scaled, radius = 15)
        if (blurred !== scaled) scaled.recycle()
        blurred.asImageBitmap()
    }.getOrNull()
}

private fun fastVibrantBlur(src: Bitmap, radius: Int): Bitmap {
    val w = src.width
    val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val temp = IntArray(w * h)

    repeat(2) {
        boxBlurHorizontal(pixels, temp, w, h, radius)
        boxBlurVertical(temp, pixels, w, h, radius)
    }

    val blurred = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    blurred.setPixels(pixels, 0, w, 0, 0, w, h)

    // Apple vibrancy boost (1.32x saturation) so glass glows luminously like real iOS 26
    val vibrant = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(vibrant)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.32f) })
    }
    canvas.drawBitmap(blurred, 0f, 0f, paint)
    blurred.recycle()
    return vibrant
}

private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = r * 2 + 1
    for (y in 0 until h) {
        val row = y * w
        var rSum = 0
        var gSum = 0
        var bSum = 0
        for (i in -r..r) {
            val c = src[row + i.coerceIn(0, w - 1)]
            rSum += (c shr 16) and 0xFF
            gSum += (c shr 8) and 0xFF
            bSum += c and 0xFF
        }
        for (x in 0 until w) {
            dst[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
            val removeIdx = (x - r).coerceIn(0, w - 1)
            val addIdx = (x + r + 1).coerceIn(0, w - 1)
            val cRem = src[row + removeIdx]
            val cAdd = src[row + addIdx]
            rSum += ((cAdd shr 16) and 0xFF) - ((cRem shr 16) and 0xFF)
            gSum += ((cAdd shr 8) and 0xFF) - ((cRem shr 8) and 0xFF)
            bSum += (cAdd and 0xFF) - (cRem and 0xFF)
        }
    }
}

private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
    val div = r * 2 + 1
    for (x in 0 until w) {
        var rSum = 0
        var gSum = 0
        var bSum = 0
        for (i in -r..r) {
            val c = src[i.coerceIn(0, h - 1) * w + x]
            rSum += (c shr 16) and 0xFF
            gSum += (c shr 8) and 0xFF
            bSum += c and 0xFF
        }
        for (y in 0 until h) {
            dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
            val removeIdx = (y - r).coerceIn(0, h - 1)
            val addIdx = (y + r + 1).coerceIn(0, h - 1)
            val cRem = src[removeIdx * w + x]
            val cAdd = src[addIdx * w + x]
            rSum += ((cAdd shr 16) and 0xFF) - ((cRem shr 16) and 0xFF)
            gSum += ((cAdd shr 8) and 0xFF) - ((cRem shr 8) and 0xFF)
            bSum += (cAdd and 0xFF) - (cRem and 0xFF)
        }
    }
}
