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
import android.graphics.BitmapShader
import android.graphics.Shader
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
 * Cached GPU-ready BitmapShaders for real-time Android 13+ AGSL Snell's-law refraction:
 * - [refractShader]: lightly softened (radius ~2) vibrant wallpaper so curved bevels physically bend
 *   recognizable shapes & highlights and split RGB channels like real iOS 26 Liquid Glass.
 * - [frostedShader]: deeply diffused vibrant wallpaper for thick sheets, menus, and high-blur cards.
 */
@Immutable
data class BackdropShaderPack(
    val blurredImage: ImageBitmap,
    val refractShader: BitmapShader,
    val refractWidth: Float,
    val refractHeight: Float,
    val frostedShader: BitmapShader,
    val frostedWidth: Float,
    val frostedHeight: Float
)

/**
 * Live ambient optical environment extracted from the user's Pixel wallpaper or gallery photo.
 * Powers real GPU Snell's-law refraction, luminous iOS 26 Liquid Glass vibrancy, and adaptive contrast.
 */
@Immutable
data class WallpaperEnvironment(
    val primary: Color = Color(0xFF3E78C9),
    val secondary: Color = Color(0xFF72B7F2),
    val tertiary: Color = Color(0xFF214070),
    val isLightWallpaper: Boolean = false,
    val customWallpaperBitmap: ImageBitmap? = null,
    val blurredBackdrop: ImageBitmap? = null,
    val shaderPack: BackdropShaderPack? = null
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

private fun buildBackdropShaderPack(source: Bitmap): BackdropShaderPack {
    val aspect = source.height.toFloat() / source.width.coerceAtLeast(1)

    // Lightly softened vibrant layer for Snell's-law optical bevel bending & RGB chromatic split
    val refW = 260
    val refH = (refW * aspect).toInt().coerceIn(320, 580)
    val refBase = Bitmap.createScaledBitmap(source, refW, refH, true)
    val refBmp = fastVibrantBlur(refBase, radius = 3, saturation = 1.46f)
    if (refBmp !== refBase) refBase.recycle()

    // Deeply frosted vibrant layer for sheets, folders, and thick glass surfaces
    val frostW = 190
    val frostH = (frostW * aspect).toInt().coerceIn(240, 440)
    val frostBase = Bitmap.createScaledBitmap(source, frostW, frostH, true)
    val frostBmp = fastVibrantBlur(frostBase, radius = 14, saturation = 1.38f)
    if (frostBmp !== frostBase) frostBase.recycle()

    return BackdropShaderPack(
        blurredImage = frostBmp.asImageBitmap(),
        refractShader = BitmapShader(refBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP),
        refractWidth = refBmp.width.toFloat(),
        refractHeight = refBmp.height.toFloat(),
        frostedShader = BitmapShader(frostBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP),
        frostedWidth = frostBmp.width.toFloat(),
        frostedHeight = frostBmp.height.toFloat()
    )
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
    var customLoaded by remember { mutableStateOf<Triple<ImageBitmap, BackdropShaderPack, WallpaperEnvironment>?>(null) }
    var nonCustomPack by remember { mutableStateOf<BackdropShaderPack?>(null) }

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

    // Load user's chosen Gallery Photo + GPU refraction/frosted shader pack + live palette
    LaunchedEffect(useCustomWallpaper, customWallpaperVersion) {
        if (!useCustomWallpaper) {
            customLoaded = null
            return@LaunchedEffect
        }
        customLoaded = withContext(Dispatchers.Default) {
            val f = CustomWallpaperStorage.file(context)
            if (!f.exists()) return@withContext null
            runCatching {
                val full = BitmapFactory.decodeFile(f.absolutePath) ?: return@runCatching null
                val palette = samplePaletteFromBitmap(full)
                val pack = buildBackdropShaderPack(full)
                Triple(full.asImageBitmap(), pack, palette)
            }.getOrNull()
        }
    }

    // Load bundled iOS 26 GPU refraction pack or best-effort system wallpaper pack
    LaunchedEffect(useBuiltInIosWallpaper, useCustomWallpaper, systemPalette.primary) {
        if (useCustomWallpaper) {
            nonCustomPack = null
            return@LaunchedEffect
        }
        nonCustomPack = withContext(Dispatchers.Default) {
            if (useBuiltInIosWallpaper) {
                buildIosWallpaperShaderPack(context.resources, R.drawable.ios26_wallpaper)
            } else {
                runCatching {
                    val drawable = wallpaperManager?.peekDrawable() ?: return@runCatching null
                    val w = 260
                    val h = 540
                    val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val c = Canvas(raw)
                    drawable.setBounds(0, 0, w, h)
                    drawable.draw(c)
                    val pack = buildBackdropShaderPack(raw)
                    raw.recycle()
                    pack
                }.getOrNull()
            }
        }
    }

    return remember(useBuiltInIosWallpaper, useCustomWallpaper, customLoaded, systemPalette, nonCustomPack) {
        val loadedCustom = customLoaded
        when {
            useCustomWallpaper && loadedCustom != null -> loadedCustom.third.copy(
                customWallpaperBitmap = loadedCustom.first,
                blurredBackdrop = loadedCustom.second.blurredImage,
                shaderPack = loadedCustom.second
            )
            useBuiltInIosWallpaper -> WallpaperEnvironment(
                primary = Color(0xFF2A62B0),
                secondary = Color(0xFF5FC3F0),
                tertiary = Color(0xFF173566),
                isLightWallpaper = false,
                blurredBackdrop = nonCustomPack?.blurredImage,
                shaderPack = nonCustomPack
            )
            else -> systemPalette.copy(
                blurredBackdrop = nonCustomPack?.blurredImage,
                shaderPack = nonCustomPack
            )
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

private fun buildIosWallpaperShaderPack(
    resources: android.content.res.Resources,
    resId: Int
): BackdropShaderPack? {
    return runCatching {
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 2
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(resources, resId, opts) ?: return@runCatching null
        val pack = buildBackdropShaderPack(decoded)
        decoded.recycle()
        pack
    }.getOrNull()
}

private fun fastVibrantBlur(src: Bitmap, radius: Int, saturation: Float = 1.38f): Bitmap {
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

    // Apple vibrancy boost (1.38-1.46x saturation) matching Liquid Glass optical saturation
    val vibrant = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(vibrant)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(saturation) })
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
