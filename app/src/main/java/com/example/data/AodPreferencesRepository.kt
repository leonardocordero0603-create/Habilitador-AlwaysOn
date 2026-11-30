package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AodAccentColor
import com.example.model.AodBackgroundStyle
import com.example.model.AodClockFont
import com.example.model.AodClockStyle
import com.example.model.AodDateStyle
import com.example.model.AodMonoArtwork
import com.example.model.AodPreferences
import com.example.model.AodThemePreset
import com.example.model.AodTransitionStyle
import com.example.model.AodVerticalPosition
import com.example.model.AodWallpaperCrop
import com.example.model.AodWallpaperFinish
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.aodDataStore: DataStore<Preferences> by preferencesDataStore(name = "aod_preferences")

class AodPreferencesRepository(private val context: Context) {

    private object Keys {
        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val CLOCK_FONT = stringPreferencesKey("clock_font")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val BACKGROUND_STYLE = stringPreferencesKey("background_style")
        val DATE_STYLE = stringPreferencesKey("date_style")
        val VERTICAL_POSITION = stringPreferencesKey("vertical_position")
        val NEON_GLOW_ENABLED = booleanPreferencesKey("neon_glow_enabled")
        val CLOCK_SCALE = floatPreferencesKey("clock_scale")
        val ALIGN_LEFT = booleanPreferencesKey("align_left")
        val BRIGHTNESS_LEVEL = floatPreferencesKey("brightness_level")
        val BURN_IN_PROTECTION = booleanPreferencesKey("burn_in_protection")
        val USE_24_HOUR_FORMAT = booleanPreferencesKey("use_24_hour_format")
        val SHOW_BATTERY = booleanPreferencesKey("show_battery")
        val SHOW_DATE = booleanPreferencesKey("show_date")
        val SHOW_SECONDS = booleanPreferencesKey("show_seconds")
        val CUSTOM_LABEL = stringPreferencesKey("custom_label")
        val AUTO_AOD_ON_SCREEN_OFF = booleanPreferencesKey("auto_aod_on_screen_off")
        val AUTO_AOD_ONLY_CHARGING = booleanPreferencesKey("auto_aod_only_charging")
        val POCKET_MODE_ENABLED = booleanPreferencesKey("pocket_mode_enabled")
        val SHOW_NOTIFICATIONS = booleanPreferencesKey("show_notifications")
        val SHOW_MUSIC_CONTROLS = booleanPreferencesKey("show_music_controls")
        val TRANSITION_STYLE = stringPreferencesKey("transition_style")
        val WALLPAPER_IMAGE_PATH = stringPreferencesKey("wallpaper_image_path")
        val WALLPAPER_INTENSITY = floatPreferencesKey("wallpaper_intensity")
        val WALLPAPER_FINISH = stringPreferencesKey("wallpaper_finish")
        val WALLPAPER_ARTWORK = stringPreferencesKey("wallpaper_artwork")
        val WALLPAPER_CROP = stringPreferencesKey("wallpaper_crop")
        val WALLPAPER_VIGNETTE = booleanPreferencesKey("wallpaper_vignette")
        val WALLPAPER_BLUR = booleanPreferencesKey("wallpaper_blur")
        val SMART_POWER_GUARD = booleanPreferencesKey("smart_power_guard")
        val IS_PRO_UNLOCKED = booleanPreferencesKey("is_pro_unlocked")
    }

    private val quickCache by lazy {
        runCatching {
            context.applicationContext.getSharedPreferences("aod_quick_cache", Context.MODE_PRIVATE)
        }.getOrNull()
    }

    val preferencesFlow: Flow<AodPreferences> = context.aodDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                emit(emptyPreferences())
            }
        }
        .map { prefs ->
            val autoEnabled = prefs[Keys.AUTO_AOD_ON_SCREEN_OFF] ?: false
            val onlyCharging = prefs[Keys.AUTO_AOD_ONLY_CHARGING] ?: false
            val brightness = (prefs[Keys.BRIGHTNESS_LEVEL] ?: 0.14f).coerceIn(0.03f, 0.45f)
            val accentId = AodAccentColor.fromId(prefs[Keys.ACCENT_COLOR]).id
            val backgroundStyle = AodBackgroundStyle.fromId(prefs[Keys.BACKGROUND_STYLE])
            val transitionId = AodTransitionStyle.fromId(prefs[Keys.TRANSITION_STYLE]).id
            val wallpaperPath = prefs[Keys.WALLPAPER_IMAGE_PATH] ?: ""
            val wallpaperIntensity = (prefs[Keys.WALLPAPER_INTENSITY] ?: 0.42f).coerceIn(0.15f, 0.85f)
            val wallpaperFinish = AodWallpaperFinish.fromId(prefs[Keys.WALLPAPER_FINISH])
            val wallpaperArtwork = AodMonoArtwork.fromId(prefs[Keys.WALLPAPER_ARTWORK])
            val wallpaperCrop = AodWallpaperCrop.fromId(prefs[Keys.WALLPAPER_CROP])
            val wallpaperVignette = prefs[Keys.WALLPAPER_VIGNETTE] ?: true
            val wallpaperBlur = prefs[Keys.WALLPAPER_BLUR] ?: false
            val smartPowerGuard = prefs[Keys.SMART_POWER_GUARD] ?: true
            try {
                val cache = quickCache
                if (cache != null && (
                        cache.getBoolean("auto_aod_on_screen_off", false) != autoEnabled ||
                            cache.getBoolean("auto_aod_only_charging", false) != onlyCharging ||
                            cache.getFloat("brightness_level", 0.14f) != brightness ||
                            cache.getString("accent_color", null) != accentId ||
                            cache.getString("background_style", null) != backgroundStyle.id ||
                            cache.getString("transition_style", null) != transitionId ||
                            cache.getString("wallpaper_image_path", null) != wallpaperPath ||
                            cache.getFloat("wallpaper_intensity", 0.42f) != wallpaperIntensity ||
                            cache.getString("wallpaper_finish", null) != wallpaperFinish.id ||
                            cache.getString("wallpaper_artwork", null) != wallpaperArtwork.id ||
                            cache.getString("wallpaper_crop", null) != wallpaperCrop.id ||
                            cache.getBoolean("wallpaper_vignette", true) != wallpaperVignette ||
                            cache.getBoolean("wallpaper_blur", false) != wallpaperBlur ||
                            cache.getBoolean("smart_power_guard", true) != smartPowerGuard
                        )
                ) {
                    cache.edit()
                        .putBoolean("auto_aod_on_screen_off", autoEnabled)
                        .putBoolean("auto_aod_only_charging", onlyCharging)
                        .putFloat("brightness_level", brightness)
                        .putString("accent_color", accentId)
                        .putString("background_style", backgroundStyle.id)
                        .putString("transition_style", transitionId)
                        .putString("wallpaper_image_path", wallpaperPath)
                        .putFloat("wallpaper_intensity", wallpaperIntensity)
                        .putString("wallpaper_finish", wallpaperFinish.id)
                        .putString("wallpaper_artwork", wallpaperArtwork.id)
                        .putString("wallpaper_crop", wallpaperCrop.id)
                        .putBoolean("wallpaper_vignette", wallpaperVignette)
                        .putBoolean("wallpaper_blur", wallpaperBlur)
                        .putBoolean("smart_power_guard", smartPowerGuard)
                        .apply()
                }
            } catch (_: Throwable) {
                // Ignore cache update issues
            }
        AodPreferences(
            clockStyle = AodClockStyle.fromId(prefs[Keys.CLOCK_STYLE]),
            clockFont = AodClockFont.fromId(prefs[Keys.CLOCK_FONT]),
            accentColor = AodAccentColor.fromId(prefs[Keys.ACCENT_COLOR]),
            backgroundStyle = backgroundStyle,
            dateStyle = AodDateStyle.fromId(prefs[Keys.DATE_STYLE]),
            verticalPosition = AodVerticalPosition.fromId(prefs[Keys.VERTICAL_POSITION]),
            neonGlowEnabled = prefs[Keys.NEON_GLOW_ENABLED] ?: false,
            clockScale = (prefs[Keys.CLOCK_SCALE] ?: 1.0f).coerceIn(0.80f, 1.22f),
            alignLeft = prefs[Keys.ALIGN_LEFT] ?: false,
            brightnessLevel = brightness,
            burnInProtection = prefs[Keys.BURN_IN_PROTECTION] ?: true,
            use24HourFormat = prefs[Keys.USE_24_HOUR_FORMAT] ?: true,
            showBattery = prefs[Keys.SHOW_BATTERY] ?: true,
            showDate = prefs[Keys.SHOW_DATE] ?: true,
            showSeconds = prefs[Keys.SHOW_SECONDS] ?: false,
            customLabel = prefs[Keys.CUSTOM_LABEL] ?: "",
            autoAodOnScreenOff = autoEnabled,
            autoAodOnlyCharging = onlyCharging,
            pocketModeEnabled = prefs[Keys.POCKET_MODE_ENABLED] ?: true,
            smartPowerGuardEnabled = smartPowerGuard,
            showNotifications = prefs[Keys.SHOW_NOTIFICATIONS] ?: true,
            showMusicControls = prefs[Keys.SHOW_MUSIC_CONTROLS] ?: true,
            transitionStyle = AodTransitionStyle.fromId(prefs[Keys.TRANSITION_STYLE]),
            wallpaperImagePath = wallpaperPath,
            wallpaperIntensity = wallpaperIntensity,
            wallpaperFinish = wallpaperFinish,
            wallpaperArtwork = wallpaperArtwork,
            wallpaperCrop = wallpaperCrop,
            wallpaperVignette = wallpaperVignette,
            wallpaperBlur = wallpaperBlur,
            isProUnlocked = prefs[Keys.IS_PRO_UNLOCKED] ?: false
        )
    }.flowOn(Dispatchers.IO)

    fun getCachedBrightness(): Float = runCatching {
        quickCache?.getFloat("brightness_level", 0.14f)
    }.getOrNull()?.coerceIn(0.03f, 0.45f) ?: 0.14f

    fun getCachedAutoAodEnabled(): Boolean = runCatching {
        quickCache?.getBoolean("auto_aod_on_screen_off", false)
    }.getOrNull() ?: false

    fun getCachedAutoAodOnlyCharging(): Boolean = runCatching {
        quickCache?.getBoolean("auto_aod_only_charging", false)
    }.getOrNull() ?: false

    fun getCachedAccentColor(): AodAccentColor = runCatching {
        AodAccentColor.fromId(quickCache?.getString("accent_color", null))
    }.getOrDefault(AodAccentColor.CYAN_ICE)

    fun getCachedBackgroundStyle(): AodBackgroundStyle = runCatching {
        AodBackgroundStyle.fromId(quickCache?.getString("background_style", null))
    }.getOrDefault(AodBackgroundStyle.PURE_BLACK)

    fun getCachedTransitionStyle(): AodTransitionStyle = runCatching {
        AodTransitionStyle.fromId(quickCache?.getString("transition_style", null))
    }.getOrDefault(AodTransitionStyle.ONE_UI_ZOOM)

    fun getCachedWallpaperPath(): String = runCatching {
        quickCache?.getString("wallpaper_image_path", "")
    }.getOrNull().orEmpty()

    fun getCachedWallpaperIntensity(): Float = runCatching {
        quickCache?.getFloat("wallpaper_intensity", 0.42f)
    }.getOrNull()?.coerceIn(0.15f, 0.85f) ?: 0.42f

    fun getCachedWallpaperFinish(): AodWallpaperFinish = runCatching {
        AodWallpaperFinish.fromId(quickCache?.getString("wallpaper_finish", null))
    }.getOrDefault(AodWallpaperFinish.HIGH_CONTRAST)

    fun getCachedWallpaperArtwork(): AodMonoArtwork = runCatching {
        AodMonoArtwork.fromId(quickCache?.getString("wallpaper_artwork", null))
    }.getOrDefault(AodMonoArtwork.LUNAR_PEAKS)

    fun getCachedWallpaperCrop(): AodWallpaperCrop = runCatching {
        AodWallpaperCrop.fromId(quickCache?.getString("wallpaper_crop", null))
    }.getOrDefault(AodWallpaperCrop.CENTER)

    fun getCachedWallpaperVignette(): Boolean = runCatching {
        quickCache?.getBoolean("wallpaper_vignette", true)
    }.getOrNull() ?: true

    fun getCachedWallpaperBlur(): Boolean = runCatching {
        quickCache?.getBoolean("wallpaper_blur", false)
    }.getOrNull() ?: false

    fun getCachedSmartPowerGuardEnabled(): Boolean = runCatching {
        quickCache?.getBoolean("smart_power_guard", true)
    }.getOrNull() ?: true

    suspend fun updateClockStyle(style: AodClockStyle) {
        context.aodDataStore.edit { it[Keys.CLOCK_STYLE] = style.id }
    }

    suspend fun updateClockFont(font: AodClockFont) {
        context.aodDataStore.edit { it[Keys.CLOCK_FONT] = font.id }
    }

    suspend fun updateAccentColor(accentColor: AodAccentColor) {
        runCatching { quickCache?.edit()?.putString("accent_color", accentColor.id)?.apply() }
        context.aodDataStore.edit { it[Keys.ACCENT_COLOR] = accentColor.id }
    }

    suspend fun updateBackgroundStyle(style: AodBackgroundStyle) {
        runCatching { quickCache?.edit()?.putString("background_style", style.id)?.apply() }
        context.aodDataStore.edit { it[Keys.BACKGROUND_STYLE] = style.id }
    }

    suspend fun updateDateStyle(style: AodDateStyle) {
        context.aodDataStore.edit { it[Keys.DATE_STYLE] = style.id }
    }

    suspend fun updateVerticalPosition(position: AodVerticalPosition) {
        context.aodDataStore.edit { it[Keys.VERTICAL_POSITION] = position.id }
    }

    suspend fun updateNeonGlowEnabled(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.NEON_GLOW_ENABLED] = enabled }
    }

    suspend fun applyThemePreset(preset: AodThemePreset) {
        runCatching {
            quickCache?.edit()
                ?.putString("accent_color", preset.accent.id)
                ?.putString("background_style", preset.background.id)
                ?.apply()
        }
        context.aodDataStore.edit {
            it[Keys.CLOCK_STYLE] = preset.style.id
            it[Keys.CLOCK_FONT] = preset.font.id
            it[Keys.ACCENT_COLOR] = preset.accent.id
            it[Keys.BACKGROUND_STYLE] = preset.background.id
            it[Keys.DATE_STYLE] = preset.dateStyle.id
            it[Keys.VERTICAL_POSITION] = preset.verticalPosition.id
            it[Keys.NEON_GLOW_ENABLED] = preset.neonGlow
            if (preset.style.supportsAlignment) {
                it[Keys.ALIGN_LEFT] = preset.alignLeft
            }
            it[Keys.SHOW_SECONDS] = preset.showSeconds
        }
    }

    suspend fun updateClockScale(scale: Float) {
        context.aodDataStore.edit { it[Keys.CLOCK_SCALE] = scale.coerceIn(0.80f, 1.22f) }
    }

    suspend fun updateAlignLeft(alignLeft: Boolean) {
        context.aodDataStore.edit { it[Keys.ALIGN_LEFT] = alignLeft }
    }

    suspend fun updateBrightness(level: Float) {
        val clamped = level.coerceIn(0.03f, 0.45f)
        runCatching { quickCache?.edit()?.putFloat("brightness_level", clamped)?.apply() }
        context.aodDataStore.edit { it[Keys.BRIGHTNESS_LEVEL] = clamped }
    }

    suspend fun updateBurnInProtection(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.BURN_IN_PROTECTION] = enabled }
    }

    suspend fun updateUse24HourFormat(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.USE_24_HOUR_FORMAT] = enabled }
    }

    suspend fun updateShowBattery(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.SHOW_BATTERY] = enabled }
    }

    suspend fun updateShowDate(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.SHOW_DATE] = enabled }
    }

    suspend fun updateShowSeconds(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.SHOW_SECONDS] = enabled }
    }

    suspend fun updateCustomLabel(label: String) {
        context.aodDataStore.edit { it[Keys.CUSTOM_LABEL] = label.take(32) }
    }

    suspend fun updateAutoAodOnScreenOff(enabled: Boolean) {
        runCatching { quickCache?.edit()?.putBoolean("auto_aod_on_screen_off", enabled)?.apply() }
        context.aodDataStore.edit { it[Keys.AUTO_AOD_ON_SCREEN_OFF] = enabled }
    }

    suspend fun updateAutoAodOnlyCharging(enabled: Boolean) {
        runCatching { quickCache?.edit()?.putBoolean("auto_aod_only_charging", enabled)?.apply() }
        context.aodDataStore.edit { it[Keys.AUTO_AOD_ONLY_CHARGING] = enabled }
    }

    suspend fun updatePocketModeEnabled(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.POCKET_MODE_ENABLED] = enabled }
    }

    suspend fun updateShowNotifications(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.SHOW_NOTIFICATIONS] = enabled }
    }

    suspend fun updateShowMusicControls(enabled: Boolean) {
        context.aodDataStore.edit { it[Keys.SHOW_MUSIC_CONTROLS] = enabled }
    }

    suspend fun updateTransitionStyle(style: AodTransitionStyle) {
        runCatching { quickCache?.edit()?.putString("transition_style", style.id)?.apply() }
        context.aodDataStore.edit { it[Keys.TRANSITION_STYLE] = style.id }
    }

    suspend fun updateWallpaperImagePath(path: String) {
        runCatching { quickCache?.edit()?.putString("wallpaper_image_path", path)?.apply() }
        context.aodDataStore.edit { it[Keys.WALLPAPER_IMAGE_PATH] = path }
    }

    suspend fun updateWallpaperIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0.15f, 0.85f)
        runCatching { quickCache?.edit()?.putFloat("wallpaper_intensity", clamped)?.apply() }
        context.aodDataStore.edit { it[Keys.WALLPAPER_INTENSITY] = clamped }
    }

    suspend fun updateWallpaperFinish(finish: AodWallpaperFinish) {
        runCatching { quickCache?.edit()?.putString("wallpaper_finish", finish.id)?.apply() }
        context.aodDataStore.edit { it[Keys.WALLPAPER_FINISH] = finish.id }
    }

    suspend fun updateWallpaperArtwork(artwork: AodMonoArtwork) {
        runCatching { quickCache?.edit()?.putString("wallpaper_artwork", artwork.id)?.apply() }
        context.aodDataStore.edit { it[Keys.WALLPAPER_ARTWORK] = artwork.id }
    }

    suspend fun updateWallpaperCrop(crop: AodWallpaperCrop) {
        runCatching { quickCache?.edit()?.putString("wallpaper_crop", crop.id)?.apply() }
        context.aodDataStore.edit { it[Keys.WALLPAPER_CROP] = crop.id }
    }

    suspend fun updateWallpaperVignette(enabled: Boolean) {
        runCatching { quickCache?.edit()?.putBoolean("wallpaper_vignette", enabled)?.apply() }
        context.aodDataStore.edit { it[Keys.WALLPAPER_VIGNETTE] = enabled }
    }

    suspend fun updateWallpaperBlur(enabled: Boolean) {
        runCatching { quickCache?.edit()?.putBoolean("wallpaper_blur", enabled)?.apply() }
        context.aodDataStore.edit { it[Keys.WALLPAPER_BLUR] = enabled }
    }

    suspend fun updateSmartPowerGuardEnabled(enabled: Boolean) {
        runCatching { quickCache?.edit()?.putBoolean("smart_power_guard", enabled)?.apply() }
        context.aodDataStore.edit { it[Keys.SMART_POWER_GUARD] = enabled }
    }

    suspend fun updateProUnlocked(unlocked: Boolean) {
        context.aodDataStore.edit { it[Keys.IS_PRO_UNLOCKED] = unlocked }
    }
}
