package com.example.aod

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.model.AodWallpaperFinish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

sealed interface WallpaperImportResult {
    data class Imported(val filePath: String) : WallpaperImportResult
    data object RequiresPickerFallback : WallpaperImportResult
    data class Failed(val reason: String) : WallpaperImportResult
}

object WallpaperMonoProcessor {

    private const val FILE_PREFIX = "aod_wallpaper_mono_"
    private const val FILE_EXTENSION = ".jpg"
    private const val MAX_STORED_DIMENSION = 1080
    private const val PROCESSING_WORKING_DIMENSION = 720
    private const val BLUR_WORKING_DIMENSION = 180
    private const val MAX_CACHE_ENTRIES = 6

    private val cacheLock = Any()
    private val processedCache = object : LinkedHashMap<String, ImageBitmap>(MAX_CACHE_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > MAX_CACHE_ENTRIES
        }
    }

    private fun cacheKey(path: String, finish: AodWallpaperFinish, blurred: Boolean): String =
        "$path|${finish.id}|$blurred"

    /**
     * Pure photographic tone curve mapping perceptual luminance [0..255] -> [0..255]
     * with deep OLED black crush and smooth highlight roll-off.
     */
    fun computeToneCurveValue(luminance: Int, finish: AodWallpaperFinish): Int {
        val l = luminance.coerceIn(0, 255)
        return when (finish) {
            AodWallpaperFinish.SOFT_DIM -> {
                if (l <= 14) 0
                else {
                    val norm = (l - 14) / 241.0
                    (norm.pow(1.32) * 232.0).roundToInt().coerceIn(0, 255)
                }
            }
            AodWallpaperFinish.HIGH_CONTRAST,
            AodWallpaperFinish.DUOTONE_ACCENT -> {
                if (l <= 32) 0
                else {
                    val t = (l - 32) / 223.0
                    val sCurve = t * t * (3.0 - 2.0 * t)
                    val blended = 0.78 * sCurve + 0.22 * t
                    (blended * 248.0).roundToInt().coerceIn(0, 255)
                }
            }
            AodWallpaperFinish.SILHOUETTE_DARK -> {
                if (l <= 56) 0
                else {
                    val norm = (l - 56) / 199.0
                    (norm.pow(2.35) * 110.0).roundToInt().coerceIn(0, 255)
                }
            }
        }
    }

    fun computeMonochromeMatrixValues(finish: AodWallpaperFinish): FloatArray {
        val (contrast, blackBias) = when (finish) {
            AodWallpaperFinish.SOFT_DIM -> 1.08f to -14f
            AodWallpaperFinish.HIGH_CONTRAST,
            AodWallpaperFinish.DUOTONE_ACCENT -> 1.55f to -28f
            AodWallpaperFinish.SILHOUETTE_DARK -> 2.20f to -55f
        }
        val rWeight = 0.2126f * contrast
        val gWeight = 0.7152f * contrast
        val bWeight = 0.0722f * contrast
        val translate = 128f * (1f - contrast) + blackBias

        return floatArrayOf(
            rWeight, gWeight, bWeight, 0f, translate,
            rWeight, gWeight, bWeight, 0f, translate,
            rWeight, gWeight, bWeight, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    }

    fun buildDisplayTintColorMatrix(
        finish: AodWallpaperFinish,
        accentColor: Color = Color.White
    ): ColorMatrix {
        if (finish != AodWallpaperFinish.DUOTONE_ACCENT) {
            return ColorMatrix()
        }
        val rScale = 0.36f + 0.64f * accentColor.red
        val gScale = 0.36f + 0.64f * accentColor.green
        val bScale = 0.36f + 0.64f * accentColor.blue
        return ColorMatrix(
            floatArrayOf(
                rScale, 0f, 0f, 0f, 0f,
                0f, gScale, 0f, 0f, 0f,
                0f, 0f, bScale, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    }

    fun buildMonochromeColorMatrix(finish: AodWallpaperFinish): ColorMatrix =
        ColorMatrix(computeMonochromeMatrixValues(finish))

    fun loadCachedWallpaperBitmap(
        path: String,
        finish: AodWallpaperFinish = AodWallpaperFinish.HIGH_CONTRAST,
        blurred: Boolean = false
    ): ImageBitmap? {
        if (path.isBlank()) return null
        val key = cacheKey(path, finish, blurred)
        synchronized(cacheLock) {
            return processedCache[key]
        }
    }

    suspend fun getOrLoadWallpaperBitmap(
        path: String,
        finish: AodWallpaperFinish = AodWallpaperFinish.HIGH_CONTRAST,
        blurred: Boolean = false
    ): ImageBitmap? {
        if (path.isBlank()) return null
        loadCachedWallpaperBitmap(path, finish, blurred)?.let { return it }

        return withContext(Dispatchers.Default) {
            loadCachedWallpaperBitmap(path, finish, blurred)?.let { return@withContext it }
            val file = File(path)
            if (!file.exists() || !file.isFile || file.length() <= 0L) {
                return@withContext null
            }

            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = runCatching {
                BitmapFactory.decodeFile(file.absolutePath, opts)
            }.getOrNull() ?: return@withContext null

            val processed = buildProcessedMonochromeBitmap(decoded, finish, blurred)
            if (processed !== decoded) {
                decoded.recycle()
            }

            val imageBitmap = processed.asImageBitmap()
            val key = cacheKey(path, finish, blurred)
            synchronized(cacheLock) {
                processedCache[key] = imageBitmap
            }
            imageBitmap
        }
    }

    internal fun buildProcessedMonochromeBitmap(
        source: Bitmap,
        finish: AodWallpaperFinish,
        blurred: Boolean
    ): Bitmap {
        val targetMaxDim = if (blurred) BLUR_WORKING_DIMENSION else PROCESSING_WORKING_DIMENSION
        val working = scaleBitmapDown(source, targetMaxDim)
        val w = working.width.coerceAtLeast(1)
        val h = working.height.coerceAtLeast(1)
        val pixels = IntArray(w * h)
        working.getPixels(pixels, 0, w, 0, 0, w, h)
        if (working !== source) {
            working.recycle()
        }

        // Convert to perceptual Rec.709 luminance [0..255]
        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            luma[i] = ((54 * r + 183 * g + 19 * b) ushr 8).coerceIn(0, 255)
        }

        val lut = IntArray(256) { v -> computeToneCurveValue(v, finish) }

        if (finish == AodWallpaperFinish.SILHOUETTE_DARK && w >= 3 && h >= 3) {
            // Blend deep black-crushed base with Sobel 3x3 contour edges for crisp OLED silhouettes
            for (y in 0 until h) {
                val yPrev = (y - 1).coerceAtLeast(0) * w
                val yCurr = y * w
                val yNext = (y + 1).coerceAtMost(h - 1) * w
                for (x in 0 until w) {
                    val xPrev = (x - 1).coerceAtLeast(0)
                    val xNext = (x + 1).coerceAtMost(w - 1)

                    val tl = luma[yPrev + xPrev]
                    val tc = luma[yPrev + x]
                    val tr = luma[yPrev + xNext]
                    val ml = luma[yCurr + xPrev]
                    val mr = luma[yCurr + xNext]
                    val bl = luma[yNext + xPrev]
                    val bc = luma[yNext + x]
                    val br = luma[yNext + xNext]

                    val gx = -tl + tr - 2 * ml + 2 * mr - bl + br
                    val gy = -tl - 2 * tc - tr + bl + 2 * bc + br
                    val edgeRaw = abs(gx) + abs(gy)
                    val edge = if (edgeRaw <= 40) 0 else ((edgeRaw - 40) * 0.42f).roundToInt().coerceIn(0, 235)
                    val base = lut[luma[yCurr + x]]
                    val out = max(base, edge).coerceIn(0, 255)
                    pixels[yCurr + x] = (0xFF shl 24) or (out shl 16) or (out shl 8) or out
                }
            }
        } else {
            for (i in pixels.indices) {
                val out = lut[luma[i]]
                pixels[i] = (0xFF shl 24) or (out shl 16) or (out shl 8) or out
            }
        }

        if (blurred) {
            val temp = IntArray(w * h)
            boxBlurPass(pixels, temp, w, h, radius = 4)
            boxBlurPass(temp, pixels, w, h, radius = 4)
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    suspend fun importFromUri(context: Context, uri: Uri): WallpaperImportResult =
        withContext(Dispatchers.IO) {
            try {
                val bitmap = decodeScaledBitmapFromUri(context, uri)
                    ?: return@withContext WallpaperImportResult.Failed("No se pudo leer la imagen seleccionada.")
                val savedPath = persistProcessedBitmap(context, bitmap)
                bitmap.recycle()
                if (savedPath != null) {
                    WallpaperImportResult.Imported(savedPath)
                } else {
                    WallpaperImportResult.Failed("No se pudo guardar el fondo en el almacenamiento interno.")
                }
            } catch (_: SecurityException) {
                WallpaperImportResult.Failed("Sin permiso de lectura para esa imagen.")
            } catch (_: Throwable) {
                WallpaperImportResult.Failed("Error al procesar la imagen seleccionada.")
            }
        }

    suspend fun tryImportSystemWallpaper(context: Context): WallpaperImportResult =
        withContext(Dispatchers.IO) {
            try {
                val wm = WallpaperManager.getInstance(context.applicationContext)
                val lockOrSystemBitmap = tryReadWallpaperViaPfd(wm)
                if (lockOrSystemBitmap != null) {
                    val scaled = scaleBitmapDown(lockOrSystemBitmap, MAX_STORED_DIMENSION)
                    if (scaled !== lockOrSystemBitmap) lockOrSystemBitmap.recycle()
                    val savedPath = persistProcessedBitmap(context, scaled)
                    scaled.recycle()
                    return@withContext if (savedPath != null) {
                        WallpaperImportResult.Imported(savedPath)
                    } else {
                        WallpaperImportResult.RequiresPickerFallback
                    }
                }

                val drawable = wm.drawable ?: wm.peekFastDrawable()
                    ?: return@withContext WallpaperImportResult.RequiresPickerFallback

                val bitmap = drawableToScaledBitmap(drawable, MAX_STORED_DIMENSION)
                    ?: return@withContext WallpaperImportResult.RequiresPickerFallback
                val savedPath = persistProcessedBitmap(context, bitmap)
                bitmap.recycle()
                if (savedPath != null) {
                    WallpaperImportResult.Imported(savedPath)
                } else {
                    WallpaperImportResult.RequiresPickerFallback
                }
            } catch (_: SecurityException) {
                WallpaperImportResult.RequiresPickerFallback
            } catch (_: Throwable) {
                WallpaperImportResult.RequiresPickerFallback
            }
        }

    suspend fun deleteWallpaperFiles(context: Context) = withContext(Dispatchers.IO) {
        synchronized(cacheLock) {
            processedCache.clear()
        }
        runCatching {
            context.filesDir.listFiles()?.forEach { file ->
                if (file.name.startsWith(FILE_PREFIX) && file.name.endsWith(FILE_EXTENSION)) {
                    file.delete()
                }
            }
        }
        Unit
    }

    private fun tryReadWallpaperViaPfd(wm: WallpaperManager): Bitmap? {
        val flagsToTry = listOf(WallpaperManager.FLAG_LOCK, WallpaperManager.FLAG_SYSTEM)
        for (flag in flagsToTry) {
            try {
                wm.getWallpaperFile(flag)?.use { pfd ->
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, opts)
                    val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, MAX_STORED_DIMENSION)
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bmp = BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, decodeOpts)
                    if (bmp != null) return bmp
                }
            } catch (_: SecurityException) {
                return null
            } catch (_: Throwable) {
                // Try next flag or drawable
            }
        }
        return null
    }

    private fun decodeScaledBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val width = info.size.width
                    val height = info.size.height
                    val longest = max(width, height)
                    if (longest > MAX_STORED_DIMENSION && longest > 0) {
                        val scale = MAX_STORED_DIMENSION.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (width * scale).roundToInt().coerceAtLeast(1),
                            (height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } catch (_: Throwable) {
                // Fallback to BitmapFactory stream below
            }
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val sampleSize = calculateInSampleSize(
            boundsOpts.outWidth,
            boundsOpts.outHeight,
            MAX_STORED_DIMENSION
        )
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val scaled = scaleBitmapDown(decoded, MAX_STORED_DIMENSION)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun drawableToScaledBitmap(drawable: android.graphics.drawable.Drawable, maxDim: Int): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return scaleBitmapDown(drawable.bitmap, maxDim)
        }
        val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: 1080
        val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: 1920
        val longest = max(intrinsicW, intrinsicH)
        val ratio = if (longest > maxDim) maxDim.toFloat() / longest.toFloat() else 1f
        val targetW = (intrinsicW * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (intrinsicH * ratio).roundToInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, targetW, targetH)
        drawable.draw(canvas)
        return bmp
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim || longest <= 0) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqMaxDim: Int): Int {
        var inSampleSize = 1
        val longest = max(width, height)
        if (longest > reqMaxDim) {
            var half = longest / 2
            while (half / inSampleSize >= reqMaxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun persistProcessedBitmap(context: Context, bitmap: Bitmap): String? {
        val dir = context.filesDir
        val oldFiles = dir.listFiles()?.filter {
            it.name.startsWith(FILE_PREFIX) && it.name.endsWith(FILE_EXTENSION)
        }.orEmpty()

        val target = File(dir, "$FILE_PREFIX${System.currentTimeMillis()}$FILE_EXTENSION")
        val ok = runCatching {
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
        }.getOrDefault(false)

        if (!ok) {
            target.delete()
            return null
        }

        oldFiles.forEach { old ->
            if (old.absolutePath != target.absolutePath) {
                old.delete()
            }
        }

        synchronized(cacheLock) {
            processedCache.clear()
            // Pre-warm default HIGH_CONTRAST cache for zero-jank preview & AOD reveal
            val warmed = buildProcessedMonochromeBitmap(bitmap, AodWallpaperFinish.HIGH_CONTRAST, blurred = false)
            processedCache[cacheKey(target.absolutePath, AodWallpaperFinish.HIGH_CONTRAST, false)] =
                warmed.asImageBitmap()
        }
        return target.absolutePath
    }

    private fun boxBlurPass(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
        val horiz = IntArray(src.size)
        val window = radius * 2 + 1
        for (y in 0 until height) {
            val rowOffset = y * width
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (dx in -radius..radius) {
                val x = dx.coerceIn(0, width - 1)
                val p = src[rowOffset + x]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (x in 0 until width) {
                horiz[rowOffset + x] = (0xFF shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)
                val removeX = (x - radius).coerceIn(0, width - 1)
                val addX = (x + radius + 1).coerceIn(0, width - 1)
                val pOut = src[rowOffset + removeX]
                val pIn = src[rowOffset + addX]
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
        for (x in 0 until width) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (dy in -radius..radius) {
                val y = dy.coerceIn(0, height - 1)
                val p = horiz[y * width + x]
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
            }
            for (y in 0 until height) {
                dst[y * width + x] = (0xFF shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)
                val removeY = (y - radius).coerceIn(0, height - 1)
                val addY = (y + radius + 1).coerceIn(0, height - 1)
                val pOut = horiz[removeY * width + x]
                val pIn = horiz[addY * width + x]
                rSum += ((pIn ushr 16) and 0xFF) - ((pOut ushr 16) and 0xFF)
                gSum += ((pIn ushr 8) and 0xFF) - ((pOut ushr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }
    }
}
