package com.example

import androidx.compose.ui.graphics.Color
import com.example.aod.WallpaperMonoProcessor
import com.example.model.AodAccentColor
import com.example.model.AodBackgroundStyle
import com.example.model.AodClockStyle
import com.example.model.AodMonoArtwork
import com.example.model.AodPreferences
import com.example.model.AodThemePreset
import com.example.model.AodWallpaperCrop
import com.example.model.AodWallpaperFinish
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    private fun applyColorMatrixToRgb(matrix: FloatArray, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val outR = (matrix[0] * r + matrix[1] * g + matrix[2] * b + matrix[4]).coerceIn(0f, 255f)
        val outG = (matrix[5] * r + matrix[6] * g + matrix[7] * b + matrix[9]).coerceIn(0f, 255f)
        val outB = (matrix[10] * r + matrix[11] * g + matrix[12] * b + matrix[14]).coerceIn(0f, 255f)
        return Triple(outR, outG, outB)
    }

    @Test
    fun `monochrome background style finishes artworks and crops resolve cleanly`() {
        assertEquals(7, AodBackgroundStyle.entries.size)
        assertEquals(AodBackgroundStyle.WALLPAPER_MONO, AodBackgroundStyle.fromId("wallpaper_mono"))
        assertEquals(AodBackgroundStyle.WALLPAPER_MONO, AodBackgroundStyle.entries[1])

        assertEquals(4, AodWallpaperFinish.entries.size)
        assertEquals(AodWallpaperFinish.SOFT_DIM, AodWallpaperFinish.fromId("soft_dim"))
        assertEquals(AodWallpaperFinish.HIGH_CONTRAST, AodWallpaperFinish.fromId("high_contrast"))
        assertEquals(AodWallpaperFinish.SILHOUETTE_DARK, AodWallpaperFinish.fromId("silhouette_dark"))
        assertEquals(AodWallpaperFinish.DUOTONE_ACCENT, AodWallpaperFinish.fromId("duotone_accent"))
        assertEquals(AodWallpaperFinish.HIGH_CONTRAST, AodWallpaperFinish.fromId("unknown"))

        assertEquals(3, AodMonoArtwork.entries.size)
        assertEquals(AodMonoArtwork.NOIR_ECLIPSE, AodMonoArtwork.fromId("noir_eclipse"))
        assertEquals(AodMonoArtwork.SILK_WAVES, AodMonoArtwork.fromId("silk_waves"))
        assertEquals(AodMonoArtwork.LUNAR_PEAKS, AodMonoArtwork.fromId("unknown"))

        assertEquals(3, AodWallpaperCrop.entries.size)
        assertEquals(-0.55f, AodWallpaperCrop.TOP.verticalBias, 0.001f)
        assertEquals(0f, AodWallpaperCrop.CENTER.verticalBias, 0.001f)
        assertEquals(0.55f, AodWallpaperCrop.BOTTOM.verticalBias, 0.001f)
    }

    @Test
    fun `noir wallpaper preset configures monochrome background cleanly`() {
        assertEquals(13, AodThemePreset.entries.size)
        val noir = AodThemePreset.NOIR_WALLPAPER
        assertEquals(AodBackgroundStyle.WALLPAPER_MONO, noir.background)
        assertEquals(AodClockStyle.TYPOGRAPHIC_BOLD, noir.style)
        assertEquals(AodAccentColor.PURE_WHITE, noir.accent)

        val matchingPrefs = AodPreferences(
            clockStyle = noir.style,
            clockFont = noir.font,
            accentColor = noir.accent,
            backgroundStyle = noir.background,
            dateStyle = noir.dateStyle,
            verticalPosition = noir.verticalPosition,
            neonGlowEnabled = noir.neonGlow,
            alignLeft = noir.alignLeft,
            wallpaperImagePath = "/data/user/0/app/files/aod_wallpaper_mono_1.jpg"
        )
        assertEquals(noir, AodThemePreset.findMatching(matchingPrefs))
    }

    @Test
    fun `monochrome tone curves crush oled shadows and duotone matrix tints highlights`() {
        AodWallpaperFinish.entries.forEach { finish ->
            // Deep shadows map strictly to 0 for true AMOLED black pixels
            assertEquals(0, WallpaperMonoProcessor.computeToneCurveValue(0, finish))
            assertEquals(0, WallpaperMonoProcessor.computeToneCurveValue(12, finish))

            var prev = 0
            for (l in 0..255 step 15) {
                val mapped = WallpaperMonoProcessor.computeToneCurveValue(l, finish)
                assertTrue(mapped in 0..255)
                assertTrue(mapped >= prev)
                prev = mapped
            }

            val matrix = WallpaperMonoProcessor.computeMonochromeMatrixValues(finish)
            assertEquals(20, matrix.size)
            val (rr, rg, rb) = applyColorMatrixToRgb(matrix, 220f, 35f, 40f)
            assertEquals(rr, rg, 0.01f)
            assertEquals(rg, rb, 0.01f)
        }

        // Silhouette dark must crush shadows deeper than Soft Dim for OLED battery savings
        val midSoft = WallpaperMonoProcessor.computeToneCurveValue(80, AodWallpaperFinish.SOFT_DIM)
        val midHigh = WallpaperMonoProcessor.computeToneCurveValue(80, AodWallpaperFinish.HIGH_CONTRAST)
        val midSilhouette = WallpaperMonoProcessor.computeToneCurveValue(80, AodWallpaperFinish.SILHOUETTE_DARK)
        assertTrue(midSoft > midSilhouette)
        assertTrue(midHigh >= midSilhouette)

        // Duotone tint matrix preserves pure black and scales white toward accent color
        val cyanMatrix = WallpaperMonoProcessor.buildDisplayTintColorMatrix(
            AodWallpaperFinish.DUOTONE_ACCENT,
            Color(0xFF38BDF8)
        ).values
        val (tr, tg, tb) = applyColorMatrixToRgb(cyanMatrix, 200f, 200f, 200f)
        assertTrue(tb > tr)
        assertTrue(tg > tr)
        val (br, bg, bb) = applyColorMatrixToRgb(cyanMatrix, 0f, 0f, 0f)
        assertEquals(0f, br, 0.01f)
        assertEquals(0f, bg, 0.01f)
        assertEquals(0f, bb, 0.01f)
    }

    @Test
    fun `default preferences initialize monochrome wallpaper safely`() {
        val defaults = AodPreferences()
        assertEquals("", defaults.wallpaperImagePath)
        assertEquals(0.42f, defaults.wallpaperIntensity, 0.001f)
        assertEquals(AodWallpaperFinish.HIGH_CONTRAST, defaults.wallpaperFinish)
        assertEquals(AodMonoArtwork.LUNAR_PEAKS, defaults.wallpaperArtwork)
        assertEquals(AodWallpaperCrop.CENTER, defaults.wallpaperCrop)
        assertTrue(defaults.wallpaperVignette)
        assertFalse(defaults.wallpaperBlur)
    }

    @Test
    fun `optimization summary tracks all six permissions and completion percentage`() {
        val steps = com.example.aod.OptimizationStep.entries
        assertEquals(6, steps.size)
        steps.forEach { step ->
            assertTrue(step.shortTitle.isNotBlank())
            assertTrue(step.title.isNotBlank())
            assertTrue(step.description.isNotBlank())
            assertTrue(step.howToEnable.isNotBlank())
        }

        val partial = com.example.aod.OptimizationSummary(
            completedSteps = 3,
            totalSteps = 6,
            nextPendingStep = com.example.aod.OptimizationStep.FULL_SCREEN_INTENT
        )
        assertFalse(partial.isFullyOptimized)
        assertEquals(3, partial.pendingStepsCount)
        assertEquals(50, partial.completionPercent)

        val full = com.example.aod.OptimizationSummary(
            completedSteps = 6,
            totalSteps = 6,
            nextPendingStep = null
        )
        assertTrue(full.isFullyOptimized)
        assertEquals(0, full.pendingStepsCount)
        assertEquals(100, full.completionPercent)
    }
}
