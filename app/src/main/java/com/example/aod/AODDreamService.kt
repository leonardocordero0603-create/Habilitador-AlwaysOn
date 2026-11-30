package com.example.aod

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.service.dreams.DreamService
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.AodPreferencesRepository
import com.example.model.AodPreferences
import com.example.ui.theme.AlwaysOnTheme

class AODDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = false

        val repo = AodPreferencesRepository(applicationContext)
        val telemetry = SmartPowerGovernor.readTelemetry(applicationContext)

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@AODDreamService)
            setViewTreeSavedStateRegistryOwner(this@AODDreamService)
            setContent {
                val prefs by repo.preferencesFlow.collectAsStateWithLifecycle(
                    initialValue = AodPreferences()
                )
                val policy = SmartPowerGovernor.evaluatePolicy(
                    smartGuardEnabled = prefs.smartPowerGuardEnabled,
                    targetBrightness = prefs.brightnessLevel,
                    batteryPercent = telemetry.batteryPercent,
                    isCharging = telemetry.isCharging,
                    batteryTempC = telemetry.batteryTempC,
                    thermalStatus = telemetry.thermalStatus,
                    isPowerSaveMode = telemetry.isPowerSaveMode,
                    ambientLux = null
                )
                val effectivePrefs = SmartPowerGovernor.applyToPreferences(prefs, policy)
                val notifications by AodLiveStateHolder.notifications.collectAsStateWithLifecycle()
                val samsungMusic by AodLiveStateHolder.samsungMusic.collectAsStateWithLifecycle()
                AlwaysOnTheme(darkTheme = true) {
                    AodTransitionContainer(
                        visible = true,
                        transitionStyle = effectivePrefs.transitionStyle,
                        accentColor = effectivePrefs.accentColor.color,
                        animateOnInitialShow = true
                    ) {
                        AodClockCanvas(
                            preferences = effectivePrefs,
                            batteryPercent = telemetry.batteryPercent,
                            isCharging = telemetry.isCharging,
                            isPreview = false,
                            allowContinuousAnimations = policy.allowContinuousAnimations,
                            compactNowBarIntervalMs = policy.compactNowBarIntervalMs,
                            notifications = notifications,
                            samsungMusic = samsungMusic,
                            onMusicPrevious = AodLiveStateHolder::skipToPrevious,
                            onMusicPlayPause = AodLiveStateHolder::togglePlayPause,
                            onMusicNext = AodLiveStateHolder::skipToNext
                        )
                    }
                }
            }
        }
        setContentView(composeView)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStopped() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDetachedFromWindow()
    }
}
