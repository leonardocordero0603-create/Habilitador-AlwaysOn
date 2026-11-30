package com.example.aod

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AodBackgroundStyle
import com.example.model.AodClockStyle
import com.example.model.AodMonoArtwork
import com.example.model.AodPreferences
import com.example.model.AodThemePreset
import com.example.model.AodVerticalPosition
import com.example.model.AodWallpaperCrop
import com.example.model.AodWallpaperFinish

private data class StarPoint(val xFrac: Float, val yFrac: Float, val radiusScale: Float, val isAccent: Boolean)

private val AMBIENT_STARS = listOf(
    StarPoint(0.14f, 0.12f, 1.0f, true),
    StarPoint(0.28f, 0.08f, 0.75f, false),
    StarPoint(0.76f, 0.11f, 0.9f, false),
    StarPoint(0.88f, 0.19f, 1.1f, true),
    StarPoint(0.10f, 0.34f, 0.7f, false),
    StarPoint(0.91f, 0.37f, 0.8f, false),
    StarPoint(0.22f, 0.56f, 0.85f, true),
    StarPoint(0.82f, 0.61f, 0.75f, false),
    StarPoint(0.15f, 0.76f, 0.95f, false),
    StarPoint(0.69f, 0.74f, 0.8f, true),
    StarPoint(0.46f, 0.06f, 0.7f, false),
    StarPoint(0.55f, 0.83f, 0.85f, false)
)

@Composable
fun AodAmbientBackgroundLayer(
    backgroundStyle: AodBackgroundStyle,
    accent: Color,
    neonGlow: Boolean,
    verticalPosition: AodVerticalPosition,
    isPreview: Boolean,
    contentAlpha: Float,
    modifier: Modifier = Modifier,
    wallpaperImagePath: String = "",
    wallpaperIntensity: Float = 0.42f,
    wallpaperFinish: AodWallpaperFinish = AodWallpaperFinish.HIGH_CONTRAST,
    wallpaperArtwork: AodMonoArtwork = AodMonoArtwork.LUNAR_PEAKS,
    wallpaperCrop: AodWallpaperCrop = AodWallpaperCrop.CENTER,
    wallpaperVignette: Boolean = true,
    wallpaperBlur: Boolean = false,
    burnInOffsetX: Dp = 0.dp,
    burnInOffsetY: Dp = 0.dp
) {
    val isMonoWallpaper = backgroundStyle == AodBackgroundStyle.WALLPAPER_MONO
    val cachedBitmap = remember(isMonoWallpaper, wallpaperImagePath, wallpaperFinish, wallpaperBlur) {
        if (isMonoWallpaper && wallpaperImagePath.isNotBlank()) {
            WallpaperMonoProcessor.loadCachedWallpaperBitmap(
                path = wallpaperImagePath,
                finish = wallpaperFinish,
                blurred = wallpaperBlur
            )
        } else {
            null
        }
    }
    val wallpaperBitmap: ImageBitmap? by produceState(
        initialValue = cachedBitmap,
        key1 = isMonoWallpaper,
        key2 = wallpaperImagePath,
        key3 = Pair(wallpaperFinish, wallpaperBlur)
    ) {
        value = if (isMonoWallpaper && wallpaperImagePath.isNotBlank()) {
            WallpaperMonoProcessor.getOrLoadWallpaperBitmap(
                path = wallpaperImagePath,
                finish = wallpaperFinish,
                blurred = wallpaperBlur
            )
        } else {
            null
        }
    }

    val monochromeFilter = remember(wallpaperFinish, accent) {
        ColorFilter.colorMatrix(WallpaperMonoProcessor.buildDisplayTintColorMatrix(wallpaperFinish, accent))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (isMonoWallpaper && wallpaperBitmap != null) {
            val photoAlpha = (wallpaperIntensity.coerceIn(0.15f, 0.85f) * contentAlpha.coerceIn(0.45f, 1f))
                .coerceIn(0.08f, 0.88f)
            Image(
                bitmap = wallpaperBitmap!!,
                contentDescription = if (isPreview) {
                    stringResource(R.string.cd_wallpaper_mono_preview)
                } else {
                    null
                },
                alignment = BiasAlignment(0f, wallpaperCrop.verticalBias),
                contentScale = ContentScale.Crop,
                colorFilter = monochromeFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!isPreview) {
                            scaleX = 1.04f
                            scaleY = 1.04f
                            translationX = burnInOffsetX.toPx() * 0.45f
                            translationY = burnInOffsetY.toPx() * 0.45f
                        }
                    }
                    .alpha(photoAlpha)
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (size.minDimension <= 1f) return@Canvas
            val intensity = contentAlpha.coerceIn(0.45f, 1f)
            val clockYFrac = when (verticalPosition) {
                AodVerticalPosition.TOP -> if (isPreview) 0.31f else 0.27f
                AodVerticalPosition.CENTER -> 0.46f
                AodVerticalPosition.LOWER -> if (isPreview) 0.62f else 0.60f
            }

            when (backgroundStyle) {
                AodBackgroundStyle.PURE_BLACK -> Unit

                AodBackgroundStyle.TOP_AURORA -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to accent.copy(alpha = 0.24f * intensity),
                            0.28f to accent.copy(alpha = 0.09f * intensity),
                            0.62f to Color.Transparent
                        )
                    )
                }

                AodBackgroundStyle.RADIAL_HALO -> {
                    val haloCenter = Offset(size.width * 0.5f, size.height * clockYFrac)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.24f * intensity),
                                accent.copy(alpha = 0.07f * intensity),
                                Color.Transparent
                            ),
                            center = haloCenter,
                            radius = size.minDimension * 0.62f
                        ),
                        radius = size.minDimension * 0.62f,
                        center = haloCenter
                    )
                }

                AodBackgroundStyle.EDGE_GLOW -> {
                    val edgeWidth = if (isPreview) 16.dp.toPx() else 28.dp.toPx()
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.24f * intensity),
                                Color.Transparent
                            ),
                            startX = 0f,
                            endX = edgeWidth
                        )
                    )
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                accent.copy(alpha = 0.24f * intensity)
                            ),
                            startX = size.width - edgeWidth,
                            endX = size.width
                        )
                    )
                    val lineStroke = if (isPreview) 1.4.dp.toPx() else 2.2.dp.toPx()
                    drawLine(
                        brush = Brush.verticalGradient(
                            0.08f to Color.Transparent,
                            0.45f to accent.copy(alpha = 0.72f * intensity),
                            0.92f to Color.Transparent
                        ),
                        start = Offset(lineStroke * 0.6f, 0f),
                        end = Offset(lineStroke * 0.6f, size.height),
                        strokeWidth = lineStroke
                    )
                    drawLine(
                        brush = Brush.verticalGradient(
                            0.08f to Color.Transparent,
                            0.45f to accent.copy(alpha = 0.72f * intensity),
                            0.92f to Color.Transparent
                        ),
                        start = Offset(size.width - lineStroke * 0.6f, 0f),
                        end = Offset(size.width - lineStroke * 0.6f, size.height),
                        strokeWidth = lineStroke
                    )
                }

                AodBackgroundStyle.STARFIELD_MIST -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.08f * intensity),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.22f),
                            radius = size.minDimension * 0.7f
                        )
                    )
                    val baseDot = if (isPreview) 1.2.dp.toPx() else 1.8.dp.toPx()
                    AMBIENT_STARS.forEach { star ->
                        val center = Offset(size.width * star.xFrac, size.height * star.yFrac)
                        val color = if (star.isAccent) {
                            accent.copy(alpha = 0.62f * intensity)
                        } else {
                            Color.White.copy(alpha = 0.42f * intensity)
                        }
                        drawCircle(
                            color = color,
                            radius = baseDot * star.radiusScale,
                            center = center
                        )
                    }
                }

                AodBackgroundStyle.HORIZON_WAVE -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            0.82f to accent.copy(alpha = 0.12f * intensity),
                            1.0f to accent.copy(alpha = 0.26f * intensity)
                        )
                    )
                    val horizonY = size.height * 0.80f
                    drawLine(
                        brush = Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.5f to accent.copy(alpha = 0.55f * intensity),
                            1.0f to Color.Transparent
                        ),
                        start = Offset(0f, horizonY),
                        end = Offset(size.width, horizonY),
                        strokeWidth = if (isPreview) 1.dp.toPx() else 1.6.dp.toPx()
                    )
                }

                AodBackgroundStyle.WALLPAPER_MONO -> {
                    if (wallpaperBitmap == null) {
                        drawMonochromeFallbackArtwork(
                            artwork = wallpaperArtwork,
                            intensity = wallpaperIntensity,
                            finish = wallpaperFinish,
                            accent = accent,
                            blurred = wallpaperBlur,
                            contentAlpha = intensity,
                            isPreview = isPreview
                        )
                    }
                    if (wallpaperVignette) {
                        drawMonochromeProtectiveVignette(clockYFrac = clockYFrac)
                    }
                }
            }

            if (neonGlow) {
                val glowCenter = Offset(size.width * 0.5f, size.height * clockYFrac)
                val glowRadius = size.minDimension * 0.44f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.20f * intensity),
                            accent.copy(alpha = 0.05f * intensity),
                            Color.Transparent
                        ),
                        center = glowCenter,
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = glowCenter
                )
            }
        }
    }
}

private fun DrawScope.drawMonochromeFallbackArtwork(
    artwork: AodMonoArtwork,
    intensity: Float,
    finish: AodWallpaperFinish,
    accent: Color,
    blurred: Boolean,
    contentAlpha: Float,
    isPreview: Boolean
) {
    val visibility = (intensity.coerceIn(0.15f, 0.85f) * contentAlpha).coerceIn(0.10f, 0.90f)
    val monoTint = if (finish == AodWallpaperFinish.DUOTONE_ACCENT) {
        lerp(Color.White, accent, 0.58f)
    } else {
        Color.White
    }
    val highlightAlpha = when (finish) {
        AodWallpaperFinish.SOFT_DIM -> 0.48f * visibility
        AodWallpaperFinish.HIGH_CONTRAST -> 0.68f * visibility
        AodWallpaperFinish.SILHOUETTE_DARK -> 0.30f * visibility
        AodWallpaperFinish.DUOTONE_ACCENT -> 0.62f * visibility
    }
    val contourAlpha = when (finish) {
        AodWallpaperFinish.SILHOUETTE_DARK -> 0.62f * visibility
        AodWallpaperFinish.HIGH_CONTRAST,
        AodWallpaperFinish.DUOTONE_ACCENT -> 0.36f * visibility
        AodWallpaperFinish.SOFT_DIM -> 0.22f * visibility
    }
    val blurGlowScale = if (blurred) 1.32f else 1f
    val strokeW = (if (isPreview) 1.1.dp.toPx() else 1.8.dp.toPx()) * (if (blurred) 2.2f else 1f)

    when (artwork) {
        AodMonoArtwork.LUNAR_PEAKS -> {
            // Soft lunar corona behind mountain silhouette
            val moonCenter = Offset(size.width * 0.72f, size.height * 0.44f)
            val moonRadius = size.minDimension * 0.52f * blurGlowScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        monoTint.copy(alpha = highlightAlpha * 0.55f),
                        monoTint.copy(alpha = highlightAlpha * 0.16f),
                        Color.Transparent
                    ),
                    center = moonCenter,
                    radius = moonRadius
                ),
                radius = moonRadius,
                center = moonCenter
            )
            if (!blurred) {
                drawCircle(
                    color = monoTint.copy(alpha = highlightAlpha * 0.42f),
                    radius = size.minDimension * 0.085f,
                    center = moonCenter
                )
            }

            // Back ridge
            val backRidge = Path().apply {
                moveTo(0f, size.height * 0.64f)
                cubicTo(
                    size.width * 0.22f, size.height * 0.51f,
                    size.width * 0.45f, size.height * 0.60f,
                    size.width * 0.68f, size.height * 0.48f
                )
                cubicTo(
                    size.width * 0.84f, size.height * 0.41f,
                    size.width * 0.94f, size.height * 0.53f,
                    size.width, size.height * 0.56f
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            if (finish != AodWallpaperFinish.SILHOUETTE_DARK || blurred) {
                drawPath(
                    path = backRidge,
                    brush = Brush.verticalGradient(
                        0.42f to monoTint.copy(alpha = highlightAlpha * 0.78f),
                        0.76f to monoTint.copy(alpha = highlightAlpha * 0.20f),
                        1.0f to Color.Black
                    )
                )
            }
            val backContour = Path().apply {
                moveTo(0f, size.height * 0.64f)
                cubicTo(
                    size.width * 0.22f, size.height * 0.51f,
                    size.width * 0.45f, size.height * 0.60f,
                    size.width * 0.68f, size.height * 0.48f
                )
                cubicTo(
                    size.width * 0.84f, size.height * 0.41f,
                    size.width * 0.94f, size.height * 0.53f,
                    size.width, size.height * 0.56f
                )
            }
            drawPath(
                path = backContour,
                color = monoTint.copy(alpha = contourAlpha),
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )

            // Front ridge
            val frontRidge = Path().apply {
                moveTo(0f, size.height * 0.73f)
                cubicTo(
                    size.width * 0.20f, size.height * 0.63f,
                    size.width * 0.39f, size.height * 0.76f,
                    size.width * 0.59f, size.height * 0.67f
                )
                cubicTo(
                    size.width * 0.79f, size.height * 0.59f,
                    size.width * 0.91f, size.height * 0.69f,
                    size.width, size.height * 0.70f
                )
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            if (finish != AodWallpaperFinish.SILHOUETTE_DARK || blurred) {
                drawPath(
                    path = frontRidge,
                    brush = Brush.verticalGradient(
                        0.58f to monoTint.copy(alpha = highlightAlpha * 0.46f),
                        0.85f to monoTint.copy(alpha = highlightAlpha * 0.14f),
                        1.0f to Color.Black
                    )
                )
            }
            val frontContour = Path().apply {
                moveTo(0f, size.height * 0.73f)
                cubicTo(
                    size.width * 0.20f, size.height * 0.63f,
                    size.width * 0.39f, size.height * 0.76f,
                    size.width * 0.59f, size.height * 0.67f
                )
                cubicTo(
                    size.width * 0.79f, size.height * 0.59f,
                    size.width * 0.91f, size.height * 0.69f,
                    size.width, size.height * 0.70f
                )
            }
            drawPath(
                path = frontContour,
                color = monoTint.copy(alpha = contourAlpha * 0.88f),
                style = Stroke(width = strokeW * 0.9f, cap = StrokeCap.Round)
            )
        }

        AodMonoArtwork.NOIR_ECLIPSE -> {
            val center = Offset(size.width * 0.5f, size.height * 0.52f)
            val maxR = size.minDimension * 0.42f * blurGlowScale
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        monoTint.copy(alpha = highlightAlpha * 0.52f),
                        monoTint.copy(alpha = highlightAlpha * 0.15f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * 1.45f
                ),
                radius = maxR * 1.45f,
                center = center
            )
            // Pure black eclipse core to save AMOLED pixels
            drawCircle(
                color = Color.Black,
                radius = maxR * 0.58f,
                center = center
            )
            listOf(0.60f, 0.76f, 0.94f).forEachIndexed { idx, factor ->
                drawCircle(
                    color = monoTint.copy(alpha = (contourAlpha * (1.0f - idx * 0.24f)).coerceIn(0.05f, 0.9f)),
                    radius = maxR * factor,
                    center = center,
                    style = Stroke(width = strokeW * (1.15f - idx * 0.20f))
                )
            }
        }

        AodMonoArtwork.SILK_WAVES -> {
            val waveCount = 4
            for (i in 0 until waveCount) {
                val baseY = size.height * (0.50f + i * 0.105f)
                val amp = size.height * (0.06f - i * 0.008f)
                val wave = Path().apply {
                    moveTo(0f, baseY + amp * 0.4f)
                    cubicTo(
                        size.width * 0.28f, baseY - amp,
                        size.width * 0.64f, baseY + amp * 1.15f,
                        size.width, baseY - amp * 0.45f
                    )
                }
                val ribbonFill = Path().apply {
                    addPath(wave)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                if (finish != AodWallpaperFinish.SILHOUETTE_DARK || blurred) {
                    drawPath(
                        path = ribbonFill,
                        brush = Brush.verticalGradient(
                            0.0f to monoTint.copy(alpha = highlightAlpha * (0.28f - i * 0.04f)),
                            0.5f to Color.Transparent
                        )
                    )
                }
                drawPath(
                    path = wave,
                    color = monoTint.copy(alpha = (contourAlpha * (1.05f - i * 0.18f)).coerceIn(0.08f, 0.9f)),
                    style = Stroke(width = strokeW * (1.1f - i * 0.12f), cap = StrokeCap.Round)
                )
            }
        }
    }
}

private fun DrawScope.drawMonochromeProtectiveVignette(clockYFrac: Float) {
    // Seamless AMOLED edge-fade along top and bottom hardware borders
    drawRect(
        brush = Brush.verticalGradient(
            0.0f to Color.Black.copy(alpha = 0.88f),
            0.16f to Color.Black.copy(alpha = 0.28f),
            0.48f to Color.Transparent,
            0.80f to Color.Black.copy(alpha = 0.36f),
            1.0f to Color.Black.copy(alpha = 0.92f)
        )
    )
    // Clock-aware dark scrim behind the digits, date, and notification icons
    val clockCenter = Offset(size.width * 0.5f, size.height * clockYFrac)
    val scrimRadius = size.minDimension * 0.58f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.Black.copy(alpha = 0.54f),
                Color.Black.copy(alpha = 0.24f),
                Color.Transparent
            ),
            center = clockCenter,
            radius = scrimRadius
        ),
        radius = scrimRadius,
        center = clockCenter
    )
    // Subtle bottom Now Bar & battery contrast scrim
    val footerCenter = Offset(size.width * 0.5f, size.height * 0.88f)
    val footerRadius = size.minDimension * 0.44f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.Black.copy(alpha = 0.42f),
                Color.Transparent
            ),
            center = footerCenter,
            radius = footerRadius
        ),
        radius = footerRadius,
        center = footerCenter
    )
}

@Composable
fun AodBackgroundThumbnail(
    backgroundStyle: AodBackgroundStyle,
    accent: Color,
    modifier: Modifier = Modifier,
    wallpaperImagePath: String = "",
    wallpaperIntensity: Float = 0.42f,
    wallpaperFinish: AodWallpaperFinish = AodWallpaperFinish.HIGH_CONTRAST,
    wallpaperArtwork: AodMonoArtwork = AodMonoArtwork.LUNAR_PEAKS,
    wallpaperCrop: AodWallpaperCrop = AodWallpaperCrop.CENTER,
    wallpaperVignette: Boolean = true,
    wallpaperBlur: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AodAmbientBackgroundLayer(
            backgroundStyle = backgroundStyle,
            accent = accent,
            neonGlow = false,
            verticalPosition = AodVerticalPosition.CENTER,
            isPreview = true,
            contentAlpha = 1f,
            wallpaperImagePath = wallpaperImagePath,
            wallpaperIntensity = wallpaperIntensity.coerceAtLeast(0.45f),
            wallpaperFinish = wallpaperFinish,
            wallpaperArtwork = wallpaperArtwork,
            wallpaperCrop = wallpaperCrop,
            wallpaperVignette = wallpaperVignette,
            wallpaperBlur = wallpaperBlur,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun AodThemePresetThumbnail(
    preset: AodThemePreset,
    modifier: Modifier = Modifier,
    wallpaperImagePath: String = "",
    wallpaperFinish: AodWallpaperFinish = AodWallpaperFinish.HIGH_CONTRAST,
    wallpaperArtwork: AodMonoArtwork = AodMonoArtwork.LUNAR_PEAKS,
    wallpaperCrop: AodWallpaperCrop = AodWallpaperCrop.CENTER
) {
    AodLiveThemeThumbnail(
        clockStyle = preset.style,
        backgroundStyle = preset.background,
        accentColor = preset.accent.color,
        fontFamily = preset.font.fontFamily,
        neonGlow = preset.neonGlow,
        wallpaperImagePath = wallpaperImagePath,
        wallpaperFinish = wallpaperFinish,
        wallpaperArtwork = wallpaperArtwork,
        wallpaperCrop = wallpaperCrop,
        modifier = modifier
    )
}

@Composable
fun AodLiveThemeMiniPreview(
    preferences: AodPreferences,
    modifier: Modifier = Modifier
) {
    AodLiveThemeThumbnail(
        clockStyle = preferences.clockStyle,
        backgroundStyle = preferences.backgroundStyle,
        accentColor = preferences.accentColor.color,
        fontFamily = preferences.clockFont.fontFamily,
        neonGlow = preferences.neonGlowEnabled,
        wallpaperImagePath = preferences.wallpaperImagePath,
        wallpaperIntensity = preferences.wallpaperIntensity,
        wallpaperFinish = preferences.wallpaperFinish,
        wallpaperArtwork = preferences.wallpaperArtwork,
        wallpaperCrop = preferences.wallpaperCrop,
        wallpaperVignette = preferences.wallpaperVignette,
        wallpaperBlur = preferences.wallpaperBlur,
        modifier = modifier
    )
}

@Composable
private fun AodLiveThemeThumbnail(
    clockStyle: AodClockStyle,
    backgroundStyle: AodBackgroundStyle,
    accentColor: Color,
    fontFamily: FontFamily,
    neonGlow: Boolean,
    modifier: Modifier = Modifier,
    wallpaperImagePath: String = "",
    wallpaperIntensity: Float = 0.42f,
    wallpaperFinish: AodWallpaperFinish = AodWallpaperFinish.HIGH_CONTRAST,
    wallpaperArtwork: AodMonoArtwork = AodMonoArtwork.LUNAR_PEAKS,
    wallpaperCrop: AodWallpaperCrop = AodWallpaperCrop.CENTER,
    wallpaperVignette: Boolean = true,
    wallpaperBlur: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        AodAmbientBackgroundLayer(
            backgroundStyle = backgroundStyle,
            accent = accentColor,
            neonGlow = neonGlow,
            verticalPosition = AodVerticalPosition.CENTER,
            isPreview = true,
            contentAlpha = 1f,
            wallpaperImagePath = wallpaperImagePath,
            wallpaperIntensity = wallpaperIntensity,
            wallpaperFinish = wallpaperFinish,
            wallpaperArtwork = wallpaperArtwork,
            wallpaperCrop = wallpaperCrop,
            wallpaperVignette = wallpaperVignette,
            wallpaperBlur = wallpaperBlur,
            modifier = Modifier.fillMaxSize()
        )
        AodStyleThumbnail(
            style = clockStyle,
            accentColor = accentColor,
            fontFamily = fontFamily,
            backgroundColor = Color.Transparent,
            modifier = Modifier.fillMaxSize()
        )
    }
}
