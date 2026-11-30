package com.example

import androidx.compose.ui.graphics.Color
import com.example.aod.PowerMode
import com.example.aod.SmartPowerGovernor
import com.example.aod.ThermalTier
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

    @Test
    fun `smart power governor adapts brightness animations and thermal protection cleanly`() {
        val defaults = AodPreferences()
        assertTrue(defaults.smartPowerGuardEnabled)

        // Normal room conditions keep full user brightness & animations with 60Hz cap
        val normal = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.24f,
            batteryPercent = 76,
            isCharging = false,
            batteryTempC = 31.5f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = 120f
        )
        assertEquals(PowerMode.NORMAL, normal.powerMode)
        assertEquals(ThermalTier.NORMAL, normal.thermalTier)
        assertFalse(normal.pauseAod)
        assertEquals(0.24f, normal.effectiveBrightness, 0.001f)
        assertTrue(normal.allowSecondsTick)
        assertTrue(normal.allowContinuousAnimations)
        assertTrue(normal.preferredLowRefreshHz)
        assertEquals(5000L, normal.compactNowBarIntervalMs)
        assertEquals(850L, normal.keyguardPollIntervalMs)

        // Dark room dims brightness gently without hurting clock readability
        val darkRoom = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.24f,
            batteryPercent = 76,
            isCharging = false,
            batteryTempC = 31.5f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = 2.0f
        )
        assertTrue(darkRoom.effectiveBrightness < 0.24f)
        assertTrue(darkRoom.effectiveBrightness >= 0.04f)

        // Eco battery mode (<=20% unplugged or system power saver) trims draw smoothly
        val eco = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.30f,
            batteryPercent = 18,
            isCharging = false,
            batteryTempC = 33.0f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = null
        )
        assertEquals(PowerMode.ECO_BATTERY, eco.powerMode)
        assertFalse(eco.pauseAod)
        assertTrue(eco.effectiveBrightness <= 0.11f)
        assertFalse(eco.allowSecondsTick)
        assertFalse(eco.allowContinuousAnimations)
        assertEquals(0.50f, eco.wallpaperIntensityScale, 0.001f)

        // Critical low battery (<=10% unplugged) pauses AOD; charging lifts pause
        val criticalLow = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.14f,
            batteryPercent = 9,
            isCharging = false,
            batteryTempC = 30.0f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = null
        )
        assertEquals(PowerMode.PAUSED_PROTECTION, criticalLow.powerMode)
        assertTrue(criticalLow.pauseAod)

        val lowOnCharger = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.14f,
            batteryPercent = 9,
            isCharging = true,
            batteryTempC = 32.0f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = null
        )
        assertFalse(lowOnCharger.pauseAod)

        // Warm thermal relief >= 38C
        val warm = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.30f,
            batteryPercent = 65,
            isCharging = false,
            batteryTempC = 39.4f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = null
        )
        assertEquals(PowerMode.THERMAL_RELIEF, warm.powerMode)
        assertEquals(ThermalTier.WARM_RELIEF, warm.thermalTier)
        assertFalse(warm.pauseAod)
        assertTrue(warm.effectiveBrightness <= 0.14f)
        assertFalse(warm.allowContinuousAnimations)

        // Hot OLED cooling >= 42C forces temporary pure black without neon glow
        val hot = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.30f,
            batteryPercent = 65,
            isCharging = false,
            batteryTempC = 42.6f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = null
        )
        assertEquals(PowerMode.THERMAL_COOL_BLACK, hot.powerMode)
        assertEquals(ThermalTier.HOT_COOLING, hot.thermalTier)
        assertFalse(hot.pauseAod)
        assertTrue(hot.suppressWallpaperAndGlow)
        assertTrue(hot.effectiveBrightness <= 0.08f)

        val styledPrefs = AodPreferences(
            backgroundStyle = AodBackgroundStyle.WALLPAPER_MONO,
            neonGlowEnabled = true,
            showSeconds = true,
            brightnessLevel = 0.30f
        )
        val cooledPrefs = SmartPowerGovernor.applyToPreferences(styledPrefs, hot)
        assertEquals(AodBackgroundStyle.PURE_BLACK, cooledPrefs.backgroundStyle)
        assertFalse(cooledPrefs.neonGlowEnabled)
        assertFalse(cooledPrefs.showSeconds)
        assertTrue(cooledPrefs.brightnessLevel <= 0.08f)

        // Critical thermal >= 45C pauses AOD cleanly
        val criticalHeat = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.14f,
            batteryPercent = 70,
            isCharging = true,
            batteryTempC = 45.2f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = null
        )
        assertEquals(PowerMode.PAUSED_PROTECTION, criticalHeat.powerMode)
        assertEquals(ThermalTier.CRITICAL_PAUSE, criticalHeat.thermalTier)
        assertTrue(criticalHeat.pauseAod)

        // Unknown / 0C sensor or disabled guard must never falsely throttle
        val unknownTemp = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = 0.25f,
            batteryPercent = 80,
            isCharging = false,
            batteryTempC = 0.0f,
            thermalStatus = 0,
            isPowerSaveMode = false,
            ambientLux = null
        )
        assertEquals(ThermalTier.NORMAL, unknownTemp.thermalTier)
        assertFalse(unknownTemp.pauseAod)

        val disabled = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = false,
            targetBrightness = 0.35f,
            batteryPercent = 5,
            isCharging = false,
            batteryTempC = 46.0f,
            thermalStatus = 4,
            isPowerSaveMode = true,
            ambientLux = 1.0f
        )
        assertFalse(disabled.pauseAod)
        assertEquals(0.35f, disabled.effectiveBrightness, 0.001f)
        assertTrue(disabled.allowSecondsTick)
        assertTrue(disabled.allowContinuousAnimations)
    }
}
