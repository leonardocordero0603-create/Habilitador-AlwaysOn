package com.example

import com.example.aod.WallpaperMonoProcessor
import com.example.model.AodAccentColor
import com.example.model.AodBackgroundStyle
import com.example.model.AodClockStyle
import com.example.model.AodPreferences
import com.example.model.AodThemePreset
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
    fun `monochrome background style and finishes resolve cleanly`() {
        assertEquals(7, AodBackgroundStyle.entries.size)
        assertEquals(AodBackgroundStyle.WALLPAPER_MONO, AodBackgroundStyle.fromId("wallpaper_mono"))
        assertEquals(3, AodWallpaperFinish.entries.size)
        assertEquals(AodWallpaperFinish.SOFT_DIM, AodWallpaperFinish.fromId("soft_dim"))
        assertEquals(AodWallpaperFinish.HIGH_CONTRAST, AodWallpaperFinish.fromId("high_contrast"))
        assertEquals(AodWallpaperFinish.SILHOUETTE_DARK, AodWallpaperFinish.fromId("silhouette_dark"))
        assertEquals(AodWallpaperFinish.HIGH_CONTRAST, AodWallpaperFinish.fromId("unknown"))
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
    fun `monochrome color matrix produces pure grayscale and deeper oled blacks per finish`() {
        AodWallpaperFinish.entries.forEach { finish ->
            val matrix = WallpaperMonoProcessor.computeMonochromeMatrixValues(finish)
            assertEquals(20, matrix.size)

            // Vivid red, blue, and mid-tone color must always map to identical R=G=B channels
            val (rr, rg, rb) = applyColorMatrixToRgb(matrix, 220f, 35f, 40f)
            assertEquals(rr, rg, 0.01f)
            assertEquals(rg, rb, 0.01f)

            // Pure black input stays pure 0 on OLED
            val (br, bg, bb) = applyColorMatrixToRgb(matrix, 0f, 0f, 0f)
            assertEquals(0f, br, 0.01f)
            assertEquals(0f, bg, 0.01f)
            assertEquals(0f, bb, 0.01f)
        }

        // Silhouette dark must crush shadows deeper than Soft Dim for OLED battery savings
        val soft = WallpaperMonoProcessor.computeMonochromeMatrixValues(AodWallpaperFinish.SOFT_DIM)
        val high = WallpaperMonoProcessor.computeMonochromeMatrixValues(AodWallpaperFinish.HIGH_CONTRAST)
        val silhouette = WallpaperMonoProcessor.computeMonochromeMatrixValues(AodWallpaperFinish.SILHOUETTE_DARK)

        val darkMidSoft = applyColorMatrixToRgb(soft, 80f, 80f, 80f).first
        val darkMidHigh = applyColorMatrixToRgb(high, 80f, 80f, 80f).first
        val darkMidSilhouette = applyColorMatrixToRgb(silhouette, 80f, 80f, 80f).first

        assertTrue(darkMidSoft > darkMidHigh)
        assertTrue(darkMidHigh >= darkMidSilhouette)
        assertEquals(0f, darkMidSilhouette, 0.01f)
    }

    @Test
    fun `default preferences initialize monochrome wallpaper safely`() {
        val defaults = AodPreferences()
        assertEquals("", defaults.wallpaperImagePath)
        assertEquals(0.34f, defaults.wallpaperIntensity, 0.001f)
        assertEquals(AodWallpaperFinish.HIGH_CONTRAST, defaults.wallpaperFinish)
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
