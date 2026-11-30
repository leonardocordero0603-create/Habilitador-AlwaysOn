package com.example.aod

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.example.data.AodPreferencesRepository
import com.example.model.AodBackgroundStyle
import com.example.model.AodPreferences
import java.util.Locale

enum class ThermalTier {
    NORMAL,
    WARM_RELIEF,
    HOT_COOLING,
    CRITICAL_PAUSE
}

enum class PowerMode {
    NORMAL,
    ECO_BATTERY,
    THERMAL_RELIEF,
    THERMAL_COOL_BLACK,
    PAUSED_PROTECTION
}

data class DevicePowerTelemetry(
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val batteryTempC: Float? = null,
    val thermalStatus: Int = 0,
    val isPowerSaveMode: Boolean = false
)

data class SmartPowerPolicy(
    val guardEnabled: Boolean,
    val powerMode: PowerMode,
    val thermalTier: ThermalTier,
    val pauseAod: Boolean,
    val maxBrightness: Float,
    val effectiveBrightness: Float,
    val suppressWallpaperAndGlow: Boolean,
    val wallpaperIntensityScale: Float,
    val allowSecondsTick: Boolean,
    val allowContinuousAnimations: Boolean,
    val compactNowBarIntervalMs: Long,
    val keyguardPollIntervalMs: Long,
    val preferredLowRefreshHz: Boolean,
    val statusLabel: String,
    val statusDetail: String
)

/**
 * Intelligent thermal, OLED current, ambient-light, and battery governor.
 * Progressively trims invisible or high-draw work (120Hz lock, 1Hz ticks, ambient shaders,
 * excessive night brightness) without degrading clock readability or AOD responsiveness.
 */
object SmartPowerGovernor {

    const val TEMP_WARM_C = 38.0f
    const val TEMP_HOT_C = 42.0f
    const val TEMP_CRITICAL_C = 45.0f
    const val BATTERY_ECO_THRESHOLD = 20
    const val BATTERY_CRITICAL_PAUSE_THRESHOLD = 10

    // Android PowerManager.THERMAL_STATUS_* integer constants (API 29+)
    private const val THERMAL_MODERATE = 2
    private const val THERMAL_SEVERE = 3
    private const val THERMAL_CRITICAL = 4

    fun evaluatePolicy(
        smartGuardEnabled: Boolean,
        targetBrightness: Float,
        batteryPercent: Int?,
        isCharging: Boolean,
        batteryTempC: Float?,
        thermalStatus: Int,
        isPowerSaveMode: Boolean,
        ambientLux: Float?
    ): SmartPowerPolicy {
        val baseBrightness = targetBrightness.coerceIn(0.03f, 0.45f)
        val validTemp = batteryTempC?.takeIf { it > 0f && it < 95f }

        if (!smartGuardEnabled) {
            return SmartPowerPolicy(
                guardEnabled = false,
                powerMode = PowerMode.NORMAL,
                thermalTier = ThermalTier.NORMAL,
                pauseAod = false,
                maxBrightness = 0.45f,
                effectiveBrightness = baseBrightness,
                suppressWallpaperAndGlow = false,
                wallpaperIntensityScale = 1.0f,
                allowSecondsTick = true,
                allowContinuousAnimations = true,
                compactNowBarIntervalMs = 5000L,
                keyguardPollIntervalMs = 850L,
                preferredLowRefreshHz = false,
                statusLabel = "Modo manual",
                statusDetail = "Protección automática desactivada; se aplican tus ajustes fijos."
            )
        }

        val thermalTier = when {
            (validTemp != null && validTemp >= TEMP_CRITICAL_C) || thermalStatus >= THERMAL_CRITICAL ->
                ThermalTier.CRITICAL_PAUSE
            (validTemp != null && validTemp >= TEMP_HOT_C) || thermalStatus >= THERMAL_SEVERE ->
                ThermalTier.HOT_COOLING
            (validTemp != null && validTemp >= TEMP_WARM_C) || thermalStatus >= THERMAL_MODERATE ->
                ThermalTier.WARM_RELIEF
            else -> ThermalTier.NORMAL
        }

        val criticalLowBattery = !isCharging &&
            batteryPercent != null &&
            batteryPercent <= BATTERY_CRITICAL_PAUSE_THRESHOLD

        val ecoBattery = !isCharging && (
            (batteryPercent != null && batteryPercent <= BATTERY_ECO_THRESHOLD) ||
                isPowerSaveMode
            )

        val ambientAdjustedBrightness = applyAmbientDimming(
            baseBrightness = baseBrightness,
            ambientLux = ambientLux
        )

        val tempText = validTemp?.let {
            String.format(Locale.US, "%.1f °C", it)
        }

        if (thermalTier == ThermalTier.CRITICAL_PAUSE || criticalLowBattery) {
            val reason = if (thermalTier == ThermalTier.CRITICAL_PAUSE) {
                "Temperatura alta${tempText?.let { " ($it)" } ?: ""}: Always On pausado temporalmente para enfriar el teléfono."
            } else {
                "Batería crítica (${batteryPercent}%): Always On pausado para proteger tu carga restante."
            }
            return SmartPowerPolicy(
                guardEnabled = true,
                powerMode = PowerMode.PAUSED_PROTECTION,
                thermalTier = thermalTier,
                pauseAod = true,
                maxBrightness = 0.06f,
                effectiveBrightness = 0.04f,
                suppressWallpaperAndGlow = true,
                wallpaperIntensityScale = 0f,
                allowSecondsTick = false,
                allowContinuousAnimations = false,
                compactNowBarIntervalMs = 10_000L,
                keyguardPollIntervalMs = 1500L,
                preferredLowRefreshHz = true,
                statusLabel = if (thermalTier == ThermalTier.CRITICAL_PAUSE) "Pausa térmica" else "Pausa batería baja",
                statusDetail = reason
            )
        }

        if (thermalTier == ThermalTier.HOT_COOLING) {
            return SmartPowerPolicy(
                guardEnabled = true,
                powerMode = PowerMode.THERMAL_COOL_BLACK,
                thermalTier = thermalTier,
                pauseAod = false,
                maxBrightness = 0.08f,
                effectiveBrightness = ambientAdjustedBrightness.coerceIn(0.03f, 0.08f),
                suppressWallpaperAndGlow = true,
                wallpaperIntensityScale = 0f,
                allowSecondsTick = false,
                allowContinuousAnimations = false,
                compactNowBarIntervalMs = 8000L,
                keyguardPollIntervalMs = 1500L,
                preferredLowRefreshHz = true,
                statusLabel = "Enfriamiento OLED${tempText?.let { " · $it" } ?: ""}",
                statusDetail = "Se activa Negro Puro 0% píxeles, 60 Hz y reloj limpio sin animaciones para bajar temperatura."
            )
        }

        if (thermalTier == ThermalTier.WARM_RELIEF) {
            return SmartPowerPolicy(
                guardEnabled = true,
                powerMode = PowerMode.THERMAL_RELIEF,
                thermalTier = thermalTier,
                pauseAod = false,
                maxBrightness = 0.14f,
                effectiveBrightness = ambientAdjustedBrightness.coerceIn(0.03f, 0.14f),
                suppressWallpaperAndGlow = false,
                wallpaperIntensityScale = 0.55f,
                allowSecondsTick = false,
                allowContinuousAnimations = false,
                compactNowBarIntervalMs = 8000L,
                keyguardPollIntervalMs = 1200L,
                preferredLowRefreshHz = true,
                statusLabel = "Alivio térmico${tempText?.let { " · $it" } ?: ""}",
                statusDetail = "Brillo regulado, 60 Hz y pausado de segundero/animaciones para mantener el teléfono fresco."
            )
        }

        if (ecoBattery) {
            val detail = if (isPowerSaveMode) {
                "Ahorro de batería del sistema activo: brillo OLED suave, 60 Hz y menor frecuencia de refresco."
            } else {
                "Batería al ${batteryPercent}%: modo Eco OLED activo para alargar al máximo la autonomía."
            }
            return SmartPowerPolicy(
                guardEnabled = true,
                powerMode = PowerMode.ECO_BATTERY,
                thermalTier = thermalTier,
                pauseAod = false,
                maxBrightness = 0.11f,
                effectiveBrightness = ambientAdjustedBrightness.coerceIn(0.03f, 0.11f),
                suppressWallpaperAndGlow = false,
                wallpaperIntensityScale = 0.50f,
                allowSecondsTick = false,
                allowContinuousAnimations = false,
                compactNowBarIntervalMs = 8000L,
                keyguardPollIntervalMs = 1200L,
                preferredLowRefreshHz = true,
                statusLabel = "Eco OLED${batteryPercent?.let { " · $it%" } ?: ""}",
                statusDetail = detail
            )
        }

        val ambientNote = when {
            ambientLux != null && ambientLux < 6f -> "Atenuación nocturna automática y 60 Hz OLED."
            else -> "60 Hz OLED, sensor de bolsillo optimizado y temperatura normal${tempText?.let { " ($it)" } ?: ""}."
        }
        return SmartPowerPolicy(
            guardEnabled = true,
            powerMode = PowerMode.NORMAL,
            thermalTier = ThermalTier.NORMAL,
            pauseAod = false,
            maxBrightness = 0.45f,
            effectiveBrightness = ambientAdjustedBrightness,
            suppressWallpaperAndGlow = false,
            wallpaperIntensityScale = 1.0f,
            allowSecondsTick = true,
            allowContinuousAnimations = true,
            compactNowBarIntervalMs = 5000L,
            keyguardPollIntervalMs = 850L,
            preferredLowRefreshHz = true,
            statusLabel = "Óptimo${tempText?.let { " · $it" } ?: ""}",
            statusDetail = ambientNote
        )
    }

    private fun applyAmbientDimming(
        baseBrightness: Float,
        ambientLux: Float?
    ): Float {
        if (ambientLux == null || ambientLux.isNaN()) return baseBrightness
        return when {
            ambientLux < 6f -> {
                val dimmed = (baseBrightness * 0.65f).coerceAtLeast(0.04f)
                minOf(baseBrightness, dimmed)
            }
            ambientLux <= 35f -> {
                val dimmed = (baseBrightness * 0.85f).coerceAtLeast(0.05f)
                minOf(baseBrightness, dimmed)
            }
            else -> baseBrightness
        }
    }

    fun applyToPreferences(
        prefs: AodPreferences,
        policy: SmartPowerPolicy
    ): AodPreferences {
        if (!policy.guardEnabled) return prefs
        return prefs.copy(
            brightnessLevel = policy.effectiveBrightness,
            showSeconds = prefs.showSeconds && policy.allowSecondsTick,
            neonGlowEnabled = if (policy.suppressWallpaperAndGlow) false else prefs.neonGlowEnabled,
            backgroundStyle = if (policy.suppressWallpaperAndGlow) {
                AodBackgroundStyle.PURE_BLACK
            } else {
                prefs.backgroundStyle
            },
            wallpaperIntensity = (prefs.wallpaperIntensity * policy.wallpaperIntensityScale)
                .coerceIn(0.15f, 0.85f)
        )
    }

    fun readTelemetry(context: Context): DevicePowerTelemetry {
        val batteryIntent = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Throwable) {
            null
        }

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val rawTempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0

        val percent: Int? = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            val bm = try {
                context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            } catch (_: Throwable) {
                null
            }
            val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (prop in 1..100) prop else null
        }

        val charging = plugged > 0 ||
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val tempC: Float? = if (rawTempTenths > 0) rawTempTenths / 10f else null

        val pm = try {
            context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        } catch (_: Throwable) {
            null
        }
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                pm?.currentThermalStatus ?: 0
            } catch (_: Throwable) {
                0
            }
        } else {
            0
        }
        val powerSave = try {
            pm?.isPowerSaveMode == true
        } catch (_: Throwable) {
            false
        }

        return DevicePowerTelemetry(
            batteryPercent = percent,
            isCharging = charging,
            batteryTempC = tempC,
            thermalStatus = thermalStatus,
            isPowerSaveMode = powerSave
        )
    }

    fun shouldAllowAutoAod(context: Context): Boolean {
        val repo = AodPreferencesRepository(context.applicationContext)
        if (!repo.getCachedSmartPowerGuardEnabled()) return true
        val telemetry = readTelemetry(context.applicationContext)
        val policy = evaluatePolicy(
            smartGuardEnabled = true,
            targetBrightness = repo.getCachedBrightness(),
            batteryPercent = telemetry.batteryPercent,
            isCharging = telemetry.isCharging,
            batteryTempC = telemetry.batteryTempC,
            thermalStatus = telemetry.thermalStatus,
            isPowerSaveMode = telemetry.isPowerSaveMode,
            ambientLux = null
        )
        return !policy.pauseAod
    }
}
