package com.glassos.launcher.system

import androidx.compose.ui.graphics.toArgb
import android.graphics.Matrix
import android.media.ExifInterface
import android.graphics.ImageDecoder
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
import android.os.Build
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
import kotlin.math.roundToInt

private const val CUSTOM_WALLPAPER_FILENAME = "glassos_custom_wallpaper.jpg"

/**
 * The wallpaper prefiltered at two blur levels for the glass shaders:
 * - clear: about half screen resolution with a very light blur, for crisp refraction at the bezel.
 * - frost: a wide, smooth blur for the body of the glass.
 *
 * [sourceWidth] x [sourceHeight] is the image the launcher shows, so the crop can be reproduced exactly.
 */
@Immutable
data class BackdropShaderPack(
    val sourceWidth: Float,
    val sourceHeight: Float,
    val clearShader: BitmapShader,
    val clearWidth: Float,
    val clearHeight: Float,
    val frostBitmap: Bitmap,
    val frostShader: BitmapShader,
    val frostWidth: Float,
    val frostHeight: Float
) {
    /**
     * Writes (scaleX, scaleY, offsetX, offsetY) so that `uv = root * scale + offset` is the normalized
     * wallpaper coordinate shown at a root pixel. Inverts what LauncherScreen does to the Image:
     * ContentScale.Crop centred in the root, scaled around the centre, then shifted by the parallax.
     */
    fun mapFromRoot(rootWidth: Float, rootHeight: Float, wallScale: Float, shiftX: Float, out: FloatArray) {
        val crop = maxOf(rootWidth / sourceWidth, rootHeight / sourceHeight)
        val shownW = sourceWidth * crop * wallScale
        val shownH = sourceHeight * crop * wallScale
        out[0] = 1f / shownW
        out[1] = 1f / shownH
        out[2] = 0.5f - (rootWidth * 0.5f + shiftX) / shownW
        out[3] = 0.5f - (rootHeight * 0.5f) / shownH
    }
}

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
    val shaderPack: BackdropShaderPack? = null
)

/** The liveliest colour of the wallpaper, bright enough to tint an icon or deep enough to carry white text. */
fun WallpaperEnvironment.accent(bright: Boolean): Color {
    val hsl = FloatArray(3)
    val liveliest = listOf(primary, secondary, tertiary).maxBy {
        androidx.core.graphics.ColorUtils.colorToHSL(it.toArgb(), hsl)
        hsl[1] * (1f - kotlin.math.abs(hsl[2] - 0.5f))
    }
    androidx.core.graphics.ColorUtils.colorToHSL(liveliest.toArgb(), hsl)
    // A grey photo stays grey
    if (hsl[1] > 0.08f) hsl[1] = hsl[1].coerceAtLeast(0.5f)
    hsl[2] = if (bright) 0.72f else 0.40f
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

val LocalWallpaperEnv = compositionLocalOf { WallpaperEnvironment() }

object CustomWallpaperStorage {
    fun file(context: Context): File = File(context.filesDir, CUSTOM_WALLPAPER_FILENAME)

    /** The photo of a saved screen. */
    fun sceneFile(context: Context, sceneId: String): File = File(context.filesDir, "scene_$sceneId.jpg")

    /** Decodes at a sane size with the camera rotation applied, so portrait photos do not come in sideways. */
    internal fun decodeUpright(context: Context, uri: Uri): Bitmap? {
        fun sampleFor(longSide: Int): Int {
            var sample = 1
            while (longSide / sample > 2600) sample *= 2
            return sample
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSampleSize(sampleFor(maxOf(info.size.width, info.size.height)))
            }
        }
        val resolver = context.contentResolver
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        opts.inSampleSize = sampleFor(maxOf(opts.outWidth, opts.outHeight))
        opts.inJustDecodeBounds = false
        val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val degrees = resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        if (degrees == 0f) return raw
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(degrees) }, true)
    }

    suspend fun saveFromUri(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decodeUpright(context, uri) ?: return@runCatching false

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

private fun scaledToCover(source: Bitmap, coverWidth: Int, coverHeight: Int): Bitmap {
    // Sized by the visible crop, so landscape photos keep the same detail as portrait ones
    val scale = maxOf(coverWidth / source.width.toFloat(), coverHeight / source.height.toFloat())
        .coerceAtMost(1f)
    val w = (source.width * scale).roundToInt().coerceIn(1, 4096)
    val h = (source.height * scale).roundToInt().coerceIn(1, 4096)
    return Bitmap.createScaledBitmap(source, w, h, true)
}

private fun linearShader(bitmap: Bitmap): BitmapShader =
    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        // Explicit: inside a RuntimeShader the default follows the paint and can sample as blocks
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
    }

private fun buildBackdropShaderPack(source: Bitmap): BackdropShaderPack {
    val clearBase = scaledToCover(source, 540, 1200)
    val clear = vibrantBlur(clearBase, radius = 1, saturation = 1.15f)
    val frostBase = scaledToCover(clearBase, 216, 480)
    val frost = vibrantBlur(frostBase, radius = 3, saturation = 1.45f)
    if (frostBase !== clearBase) frostBase.recycle()
    if (clearBase !== source) clearBase.recycle()

    return BackdropShaderPack(
        sourceWidth = source.width.toFloat(),
        sourceHeight = source.height.toFloat(),
        clearShader = linearShader(clear),
        clearWidth = clear.width.toFloat(),
        clearHeight = clear.height.toFloat(),
        frostBitmap = frost,
        frostShader = linearShader(frost),
        frostWidth = frost.width.toFloat(),
        frostHeight = frost.height.toFloat()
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
    var builtInPack by remember { mutableStateOf<BackdropShaderPack?>(null) }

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

    // Only wallpapers the launcher draws itself can be sampled. The system one cannot: since Android 13
    // WallpaperManager returns the factory image or throws, so sampling it would refract the wrong picture.
    LaunchedEffect(useBuiltInIosWallpaper, useCustomWallpaper) {
        builtInPack = if (useBuiltInIosWallpaper && !useCustomWallpaper) {
            withContext(Dispatchers.Default) {
                buildIosWallpaperShaderPack(context.resources, R.drawable.ios26_wallpaper)
            }
        } else null
    }

    return remember(useBuiltInIosWallpaper, useCustomWallpaper, customLoaded, systemPalette, builtInPack) {
        val loadedCustom = customLoaded
        when {
            useCustomWallpaper && loadedCustom != null -> loadedCustom.third.copy(
                customWallpaperBitmap = loadedCustom.first,
                shaderPack = loadedCustom.second
            )
            useBuiltInIosWallpaper -> WallpaperEnvironment(
                primary = Color(0xFF2A62B0),
                secondary = Color(0xFF5FC3F0),
                tertiary = Color(0xFF173566),
                isLightWallpaper = false,
                shaderPack = builtInPack
            )
            else -> systemPalette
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
    val supportsDarkText = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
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

private fun vibrantBlur(src: Bitmap, radius: Int, saturation: Float): Bitmap {
    val w = src.width
    val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)
    val temp = IntArray(w * h)

    repeat(3) {
        boxBlurHorizontal(pixels, temp, w, h, radius)
        boxBlurVertical(temp, pixels, w, h, radius)
    }

    val blurred = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    blurred.setPixels(pixels, 0, w, 0, 0, w, h)

    // Slight vibrancy so the blur does not look washed out next to the sharp wallpaper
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
