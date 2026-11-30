package com.example.aod

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.data.AodPreferencesRepository
import com.example.model.AodPreferences
import com.example.ui.theme.AlwaysOnTheme
import com.example.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.delay
import kotlin.math.abs

class AODDisplayActivity : ComponentActivity() {

    companion object {
        const val EXTRA_STARTED_AUTO_CHARGING = "com.example.aod.EXTRA_STARTED_AUTO_CHARGING"
        const val EXTRA_REQUIRE_KEYGUARD_LOCKED = "com.example.aod.EXTRA_REQUIRE_KEYGUARD_LOCKED"

        @Volatile
        var isCurrentlyVisible: Boolean = false
            private set

        @Volatile
        var lastPausedAtMs: Long = 0L
            private set

        internal fun resetTestState() {
            isCurrentlyVisible = false
            lastPausedAtMs = 0L
        }
    }

    private enum class AodExitPhase { NONE, DOUBLE_TAP, UNLOCK, DISCONNECT, POWER_PRESS }

    private lateinit var preferencesRepository: AodPreferencesRepository
    private val mainHandler = Handler(Looper.getMainLooper())
    private var createdAtMs: Long = 0L
    private var proximityWakeLock: PowerManager.WakeLock? = null
    private var isResumedState: Boolean = false
    private var wantProximityScreenOff: Boolean = true
    private var observedKeyguardLocked: Boolean = false
    private var isFinishingSmartly: Boolean = false
    private var startedInAutoChargingMode by mutableStateOf(false)
    private var exitPhase by mutableStateOf(AodExitPhase.NONE)
    private var transitionGeneration by mutableIntStateOf(0)
    private var hasWindowFocusState by mutableStateOf(false)
    private var wasScreenOffAtLaunch by mutableStateOf(true)
    private val forceFinishRunnable = Runnable { completeAnimatedExit() }

    override fun onCreate(savedInstanceState: Bundle?) {
        disableSystemTransition()
        super.onCreate(savedInstanceState)
        try {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
            )
        } catch (_: Throwable) {
            // Safe fallback
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                splashScreen.setOnExitAnimationListener { splashScreenView ->
                    splashScreenView.remove()
                }
            }
        } catch (_: Throwable) {
            // Safe fallback
        }
        createdAtMs = System.currentTimeMillis()
        isFinishingSmartly = false
        val requireKeyguardLocked = intent?.getBooleanExtra(EXTRA_REQUIRE_KEYGUARD_LOCKED, false) == true
        if (requireKeyguardLocked && isKeyguardSecure() && !isKeyguardCurrentlyLocked()) {
            isFinishingSmartly = true
            finishAndRemoveTask()
            disableSystemTransition()
            return
        }
        startedInAutoChargingMode = intent?.getBooleanExtra(EXTRA_STARTED_AUTO_CHARGING, false) == true
        exitPhase = AodExitPhase.NONE
        hasWindowFocusState = false
        wasScreenOffAtLaunch = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive != true
        observedKeyguardLocked = isKeyguardCurrentlyLocked()
        preferencesRepository = AodPreferencesRepository(applicationContext)

        try {
            // Configure pure black OLED window, cutout coverage, keep-screen-on, and 1% pre-reveal brightness BEFORE any draw
            window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
            window.decorView.setBackgroundColor(AndroidColor.BLACK)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            val lp = window.attributes
            lp.screenBrightness = 0.01f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                preferencesRepository.getCachedSmartPowerGuardEnabled()
            ) {
                val lowHzModeId = selectLowRefreshDisplayModeId()
                if (lowHzModeId != 0) {
                    lp.preferredDisplayModeId = lowHzModeId
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            window.attributes = lp

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            }
        } catch (_: Throwable) {
            // Safe fallback
        }

        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(AODAutoService.TRIGGER_NOTIFICATION_ID)
        } catch (_: Throwable) {
            // Safe fallback
        }

        // Synchronously attach a pure-black native root container before Compose runs
        val rootContainer = FrameLayout(this).apply {
            setBackgroundColor(AndroidColor.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val composeView = ComposeView(this).apply {
            setBackgroundColor(AndroidColor.BLACK)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(this@AODDisplayActivity))
            setViewTreeLifecycleOwner(this@AODDisplayActivity)
            setViewTreeSavedStateRegistryOwner(this@AODDisplayActivity)
            setContent {
                val loadedPrefs by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
                    initialValue = null
                )
                val prefs = loadedPrefs ?: remember {
                    AodPreferences(
                        brightnessLevel = preferencesRepository.getCachedBrightness(),
                        accentColor = preferencesRepository.getCachedAccentColor(),
                        backgroundStyle = preferencesRepository.getCachedBackgroundStyle(),
                        transitionStyle = preferencesRepository.getCachedTransitionStyle(),
                        wallpaperImagePath = preferencesRepository.getCachedWallpaperPath(),
                        wallpaperIntensity = preferencesRepository.getCachedWallpaperIntensity(),
                        wallpaperFinish = preferencesRepository.getCachedWallpaperFinish(),
                        wallpaperArtwork = preferencesRepository.getCachedWallpaperArtwork(),
                        wallpaperCrop = preferencesRepository.getCachedWallpaperCrop(),
                        wallpaperVignette = preferencesRepository.getCachedWallpaperVignette(),
                        wallpaperBlur = preferencesRepository.getCachedWallpaperBlur(),
                        smartPowerGuardEnabled = preferencesRepository.getCachedSmartPowerGuardEnabled()
                    )
                }
                var entryReady by remember(transitionGeneration) { mutableStateOf(false) }
                val brightnessRampAnim = remember(transitionGeneration) { Animatable(0f) }
                val brightnessRampFraction = brightnessRampAnim.value.coerceIn(0f, 1f)

                LaunchedEffect(transitionGeneration, loadedPrefs != null) {
                    val activePrefs = loadedPrefs
                    if (activePrefs == null) {
                        entryReady = false
                        brightnessRampAnim.snapTo(0f)
                        return@LaunchedEffect
                    }
                    entryReady = false
                    brightnessRampAnim.snapTo(0f)

                    if (activePrefs.backgroundStyle == com.example.model.AodBackgroundStyle.WALLPAPER_MONO &&
                        activePrefs.wallpaperImagePath.isNotBlank()
                    ) {
                        WallpaperMonoProcessor.getOrLoadWallpaperBitmap(
                            path = activePrefs.wallpaperImagePath,
                            finish = activePrefs.wallpaperFinish,
                            blurred = activePrefs.wallpaperBlur
                        )
                    }

                    val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                    var waitedMs = 0L
                    val maxHardwareWaitMs = if (wasScreenOffAtLaunch) 320L else 120L

                    // Keep the surface pure black at minimum brightness until the physical display
                    // has powered on and the AOD window has focus, preventing abrupt panel pops.
                    while (waitedMs < maxHardwareWaitMs) {
                        val screenInteractive = pm?.isInteractive ?: true
                        if (screenInteractive && hasWindowFocusState) {
                            break
                        }
                        delay(16L)
                        waitedMs += 16L
                    }

                    val postWakeSettleMs = if (wasScreenOffAtLaunch) 110L else 40L
                    delay(postWakeSettleMs)

                    entryReady = true

                    brightnessRampAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 560,
                            easing = CubicBezierEasing(0.42f, 0.0f, 0.20f, 1.0f)
                        )
                    )
                }

                LaunchedEffect(exitPhase, entryReady) {
                    if (exitPhase != AodExitPhase.NONE && !entryReady) {
                        completeAnimatedExit()
                    }
                }

                SideEffect {
                    hideSystemBars()
                }

                LaunchedEffect(brightnessRampFraction, prefs.brightnessLevel, prefs.pocketModeEnabled) {
                    wantProximityScreenOff = prefs.pocketModeEnabled
                    syncProximityWakeLock()
                }

                AlwaysOnTheme(darkTheme = true) {
                    AodFullscreenScreen(
                        preferences = prefs,
                        prefsLoaded = loadedPrefs != null,
                        entryReady = entryReady,
                        brightnessRampFraction = brightnessRampFraction,
                        startedInAutoChargingMode = startedInAutoChargingMode,
                        isResumed = isResumedState,
                        isExiting = exitPhase != AodExitPhase.NONE,
                        exitDurationMs = when (exitPhase) {
                            AodExitPhase.UNLOCK -> 200
                            AodExitPhase.DISCONNECT -> 260
                            AodExitPhase.POWER_PRESS -> 320
                            else -> 320
                        },
                        transitionGeneration = transitionGeneration,
                        onProximityPowerStateChanged = { covered, effectiveBrightness, preferLowHz ->
                            applyWindowPowerState(
                                covered = covered,
                                brightnessRampFraction = brightnessRampFraction,
                                targetBrightness = effectiveBrightness,
                                preferLowRefreshHz = preferLowHz
                            )
                        },
                        onCheckSmartUnlock = { checkSmartKeyguardUnlock() },
                        onUnlockDismiss = { beginAnimatedExit(AodExitPhase.UNLOCK) },
                        onPowerDisconnectedDismiss = { beginAnimatedExit(AodExitPhase.DISCONNECT) },
                        onPowerProtectionDismiss = { beginAnimatedExit(AodExitPhase.DISCONNECT) },
                        onPowerPressedWhileAod = { pocketCovered ->
                            handlePowerPressedWhileAod(pocketCovered)
                        },
                        onExit = { beginAnimatedExit(AodExitPhase.DOUBLE_TAP) },
                        onExitAnimationFinished = { completeAnimatedExit() }
                    )
                }
            }
        }

        rootContainer.addView(composeView)
        setContentView(rootContainer)
        hideSystemBars()

        // Enable turnScreenOn AFTER the pure-black root surface and black splash theme are configured
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
            }
        } catch (_: Throwable) {
            // Safe fallback
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        hideSystemBars()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val requireKeyguardLocked = intent.getBooleanExtra(EXTRA_REQUIRE_KEYGUARD_LOCKED, false)
        if (requireKeyguardLocked && isKeyguardSecure() && !isKeyguardCurrentlyLocked()) {
            finishCleanly()
            return
        }
        createdAtMs = System.currentTimeMillis()
        isFinishingSmartly = false
        startedInAutoChargingMode = intent.getBooleanExtra(EXTRA_STARTED_AUTO_CHARGING, false)
        exitPhase = AodExitPhase.NONE
        wasScreenOffAtLaunch = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive != true
        hasWindowFocusState = hasWindowFocus()
        transitionGeneration += 1
        mainHandler.removeCallbacks(forceFinishRunnable)
        observedKeyguardLocked = observedKeyguardLocked || isKeyguardCurrentlyLocked()
        try {
            val lp = window.attributes
            lp.screenBrightness = 0.01f
            window.attributes = lp
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
                setTurnScreenOn(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
        } catch (_: Throwable) {
            // Safe fallback
        }
        disableSystemTransition()
        hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
        isCurrentlyVisible = true
        if (checkSmartKeyguardUnlock()) return
        AodLiveStateHolder.refreshMediaSessions(applicationContext)
        hideSystemBars()
        syncProximityWakeLock()
    }

    override fun onPause() {
        isResumedState = false
        isCurrentlyVisible = false
        lastPausedAtMs = System.currentTimeMillis()
        releaseProximityWakeLock()
        AodScreenOffController.restoreSystemBrightnessIfNeeded(applicationContext)
        super.onPause()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        releaseProximityWakeLock()
        AodScreenOffController.restoreSystemBrightnessIfNeeded(applicationContext)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        hasWindowFocusState = hasFocus
        if (checkSmartKeyguardUnlock()) return
        if (hasFocus) hideSystemBars()
    }

    private fun isKeyguardCurrentlyLocked(): Boolean {
        return try {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.isKeyguardLocked == true
        } catch (_: Throwable) {
            false
        }
    }

    private fun isKeyguardSecure(): Boolean {
        return try {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.isKeyguardSecure == true || km?.isDeviceSecure == true
        } catch (_: Throwable) {
            false
        }
    }

    private fun checkSmartKeyguardUnlock(): Boolean {
        if (isFinishingSmartly) return true
        if (exitPhase == AodExitPhase.UNLOCK) return true
        val lockedNow = isKeyguardCurrentlyLocked()
        if (lockedNow) {
            observedKeyguardLocked = true
            return false
        }
        if (observedKeyguardLocked) {
            beginAnimatedExit(AodExitPhase.UNLOCK)
            return true
        }
        return false
    }

    @Suppress("DEPRECATION")
    private fun syncProximityWakeLock() {
        if (!isResumedState || !wantProximityScreenOff) {
            releaseProximityWakeLock()
            return
        }
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        if (!pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            return
        }
        if (proximityWakeLock == null) {
            proximityWakeLock = pm.newWakeLock(
                PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                "AlwaysOn:ProximityScreenOff"
            ).apply {
                setReferenceCounted(false)
            }
        }
        val wl = proximityWakeLock ?: return
        if (!wl.isHeld) {
            try {
                wl.acquire()
            } catch (_: Exception) {
                // Ignored if restricted on device
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun releaseProximityWakeLock() {
        proximityWakeLock?.let { wl ->
            if (wl.isHeld) {
                try {
                    wl.release()
                } catch (_: Exception) {
                    // Ignored
                }
            }
        }
    }

    private fun selectLowRefreshDisplayModeId(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return 0
        return try {
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return 0
            val activeMode = currentDisplay.mode
            val sameResModes = currentDisplay.supportedModes.filter {
                it.physicalWidth == activeMode.physicalWidth &&
                    it.physicalHeight == activeMode.physicalHeight &&
                    it.refreshRate >= 47f
            }
            val lowest = sameResModes.minByOrNull { it.refreshRate } ?: return 0
            if (lowest.modeId != activeMode.modeId) lowest.modeId else 0
        } catch (_: Throwable) {
            0
        }
    }

    private fun applyWindowPowerState(
        covered: Boolean,
        brightnessRampFraction: Float,
        targetBrightness: Float,
        preferLowRefreshHz: Boolean
    ) {
        if (exitPhase == AodExitPhase.POWER_PRESS || isFinishingSmartly) return
        try {
            if (covered) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val updatedLp = window.attributes
                updatedLp.screenBrightness = 0.0f
                window.attributes = updatedLp
            } else {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val clampedTarget = targetBrightness.coerceIn(0.03f, 0.45f)
                val ramped = 0.01f + (clampedTarget - 0.01f) * brightnessRampFraction.coerceIn(0f, 1f)
                val updatedLp = window.attributes
                var changed = false
                if (abs(updatedLp.screenBrightness - ramped) > 0.0005f) {
                    updatedLp.screenBrightness = ramped
                    changed = true
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    val targetModeId = if (preferLowRefreshHz) selectLowRefreshDisplayModeId() else 0
                    if (updatedLp.preferredDisplayModeId != targetModeId) {
                        updatedLp.preferredDisplayModeId = targetModeId
                        changed = true
                    }
                }
                if (changed) {
                    window.attributes = updatedLp
                }
            }
        } catch (_: Throwable) {
            // Safe fallback
        }
    }

    override fun finish() {
        super.finish()
        disableSystemTransition()
    }

    private fun beginAnimatedExit(phase: AodExitPhase) {
        if (isFinishingSmartly || phase == AodExitPhase.NONE) return
        if (exitPhase == AodExitPhase.UNLOCK) return
        if (exitPhase == phase) return
        exitPhase = phase
        mainHandler.removeCallbacks(forceFinishRunnable)

        if (phase == AodExitPhase.POWER_PRESS) {
            releaseProximityWakeLock()
            clearLockScreenWindowFlags()
            AodScreenOffController.wakeLockScreenFromAod(applicationContext)
        }

        val timeoutMs = when (phase) {
            AodExitPhase.UNLOCK -> 280L
            AodExitPhase.DISCONNECT -> 360L
            AodExitPhase.POWER_PRESS -> 400L
            else -> 430L
        }
        mainHandler.postDelayed(forceFinishRunnable, timeoutMs)
    }

    private fun completeAnimatedExit() {
        mainHandler.removeCallbacks(forceFinishRunnable)
        when (exitPhase) {
            AodExitPhase.UNLOCK -> finishUnlockedSmartly()
            AodExitPhase.DISCONNECT -> finishDismissedOnDisconnect()
            AodExitPhase.POWER_PRESS -> finishCleanly()
            else -> finishCleanly()
        }
    }

    private fun finishDismissedOnDisconnect() {
        if (isFinishingSmartly) return
        isFinishingSmartly = true
        mainHandler.removeCallbacks(forceFinishRunnable)
        releaseProximityWakeLock()
        clearLockScreenWindowFlags()
        AodScreenOffController.restoreSystemBrightnessIfNeeded(applicationContext)
        finishAndRemoveTask()
        disableSystemTransition()
    }

    private fun finishCleanly() {
        if (isFinishingSmartly) return
        isFinishingSmartly = true
        mainHandler.removeCallbacks(forceFinishRunnable)
        releaseProximityWakeLock()
        AodScreenOffController.restoreSystemBrightnessIfNeeded(applicationContext)
        finish()
        disableSystemTransition()
    }

    private fun handlePowerPressedWhileAod(pocketCovered: Boolean) {
        if (isFinishingSmartly || exitPhase != AodExitPhase.NONE) return
        if (System.currentTimeMillis() - createdAtMs <= 400L) return
        if (pocketCovered) {
            finishCleanly()
            return
        }
        exitPhase = AodExitPhase.POWER_PRESS
        releaseProximityWakeLock()
        clearLockScreenWindowFlags()

        if (Settings.canDrawOverlays(this) || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            AodScreenOffController.wakeLockScreenFromAod(applicationContext)
            finishCleanly()
        } else {
            // Without Overlay permission on Android 10+, launch handover directly from this
            // foreground Activity after the brief sleep-settle window so it isn't delayed by BAL.
            AodScreenOffController.prepareWakeFromForegroundAod(applicationContext)
            mainHandler.postDelayed({
                if (!isDestroyed && !isFinishingSmartly) {
                    AodScreenOffController.triggerWakePulseOnly(applicationContext)
                    try {
                        val options = ActivityOptions.makeCustomAnimation(this, 0, 0)
                        startActivity(
                            AodScreenOffController.createWakeHandoverIntent(applicationContext),
                            options.toBundle()
                        )
                    } catch (_: Throwable) {
                        AodScreenOffController.wakeLockScreenFromAod(applicationContext)
                    }
                    finishCleanly()
                }
            }, 85L)
        }
    }

    private fun finishUnlockedSmartly() {
        if (isFinishingSmartly) return
        isFinishingSmartly = true
        mainHandler.removeCallbacks(forceFinishRunnable)
        AodScreenOffController.notifyUnlocked()
        releaseProximityWakeLock()
        clearLockScreenWindowFlags()
        AodScreenOffController.restoreSystemBrightnessIfNeeded(applicationContext)

        finishAndRemoveTask()
        disableSystemTransition()
    }

    private fun clearLockScreenWindowFlags() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(false)
                setTurnScreenOn(false)
            } else {
                @Suppress("DEPRECATION")
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                )
            }
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            val updatedLp = window.attributes
            updatedLp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                updatedLp.preferredDisplayModeId = 0
            }
            window.attributes = updatedLp
        } catch (_: Throwable) {
            // Safe fallback
        }
    }

    private fun disableSystemTransition() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            } else {
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
        } catch (_: Throwable) {
            // Safe fallback
        }
    }

    private fun hideSystemBars() {
        try {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } catch (_: Throwable) {
            // Safe fallback
        }
    }
}

@Composable
private fun AodFullscreenScreen(
    preferences: AodPreferences,
    prefsLoaded: Boolean,
    entryReady: Boolean,
    brightnessRampFraction: Float,
    startedInAutoChargingMode: Boolean,
    isResumed: Boolean,
    isExiting: Boolean,
    exitDurationMs: Int,
    transitionGeneration: Int,
    onProximityPowerStateChanged: (Boolean, Float, Boolean) -> Unit,
    onCheckSmartUnlock: () -> Boolean,
    onUnlockDismiss: () -> Unit,
    onPowerDisconnectedDismiss: () -> Unit,
    onPowerProtectionDismiss: () -> Unit,
    onPowerPressedWhileAod: (Boolean) -> Unit,
    onExit: () -> Unit,
    onExitAnimationFinished: () -> Unit
) {
    val context = LocalContext.current
    val notifications by AodLiveStateHolder.notifications.collectAsStateWithLifecycle()
    val samsungMusic by AodLiveStateHolder.samsungMusic.collectAsStateWithLifecycle()
    val initialTelemetry = remember(context) { SmartPowerGovernor.readTelemetry(context) }
    var batteryPercent by remember { mutableStateOf(initialTelemetry.batteryPercent) }
    var isCharging by remember { mutableStateOf(initialTelemetry.isCharging) }
    var batteryTempC by remember { mutableStateOf(initialTelemetry.batteryTempC) }
    var thermalStatus by remember { mutableIntStateOf(initialTelemetry.thermalStatus) }
    var isPowerSaveMode by remember { mutableStateOf(initialTelemetry.isPowerSaveMode) }
    var ambientLux by remember { mutableStateOf<Float?>(null) }
    var wasChargingDuringSession by remember { mutableStateOf(initialTelemetry.isCharging) }
    var showHint by remember(transitionGeneration) { mutableStateOf(false) }
    var isPocketCovered by remember { mutableStateOf(false) }
    val latestOnlyCharging by androidx.compose.runtime.rememberUpdatedState(preferences.autoAodOnlyCharging)
    val latestAutoAodEnabled by androidx.compose.runtime.rememberUpdatedState(preferences.autoAodOnScreenOff)
    val latestStartedAutoCharging by androidx.compose.runtime.rememberUpdatedState(startedInAutoChargingMode)

    val smartPolicy = remember(
        preferences.smartPowerGuardEnabled,
        preferences.brightnessLevel,
        batteryPercent,
        isCharging,
        batteryTempC,
        thermalStatus,
        isPowerSaveMode,
        ambientLux
    ) {
        SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = preferences.smartPowerGuardEnabled,
            targetBrightness = preferences.brightnessLevel,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            batteryTempC = batteryTempC,
            thermalStatus = thermalStatus,
            isPowerSaveMode = isPowerSaveMode,
            ambientLux = ambientLux
        )
    }

    val effectivePreferences = remember(preferences, smartPolicy) {
        SmartPowerGovernor.applyToPreferences(preferences, smartPolicy)
    }
    val latestPocketCovered by androidx.compose.runtime.rememberUpdatedState(isPocketCovered)
    val latestResumed by androidx.compose.runtime.rememberUpdatedState(isResumed)
    val latestPollIntervalMs by androidx.compose.runtime.rememberUpdatedState(smartPolicy.keyguardPollIntervalMs)

    LaunchedEffect(
        isPocketCovered,
        brightnessRampFraction,
        smartPolicy.effectiveBrightness,
        smartPolicy.preferredLowRefreshHz
    ) {
        onProximityPowerStateChanged(
            isPocketCovered,
            smartPolicy.effectiveBrightness,
            smartPolicy.preferredLowRefreshHz
        )
    }

    LaunchedEffect(smartPolicy.pauseAod, entryReady, prefsLoaded, isExiting) {
        if (prefsLoaded && entryReady && !isExiting && smartPolicy.pauseAod) {
            onPowerProtectionDismiss()
        }
    }

    // Watch Keyguard lock->unlock transitions cleanly without hammering KeyguardManager
    LaunchedEffect(Unit) {
        delay(60L)
        while (true) {
            if (latestResumed && !latestPocketCovered) {
                if (onCheckSmartUnlock()) break
                delay(latestPollIntervalMs.coerceIn(600L, 2000L))
            } else {
                delay(1500L)
            }
        }
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent == null) return
                when (intent.action) {
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                        val rawTempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
                        if (level >= 0 && scale > 0) {
                            batteryPercent = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                        }
                        if (rawTempTenths > 0) {
                            batteryTempC = rawTempTenths / 10f
                        }
                        val nowCharging = plugged > 0 ||
                            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                            status == BatteryManager.BATTERY_STATUS_FULL
                        isCharging = nowCharging
                        if (nowCharging) {
                            wasChargingDuringSession = true
                        } else if (wasChargingDuringSession &&
                            latestOnlyCharging &&
                            (latestStartedAutoCharging || latestAutoAodEnabled)
                        ) {
                            onPowerDisconnectedDismiss()
                        }
                    }
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        isCharging = false
                        if (latestOnlyCharging &&
                            (latestStartedAutoCharging || (latestAutoAodEnabled && wasChargingDuringSession))
                        ) {
                            onPowerDisconnectedDismiss()
                        }
                    }
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                        isPowerSaveMode = pm?.isPowerSaveMode == true
                    }
                    Intent.ACTION_USER_PRESENT -> onUnlockDismiss()
                    Intent.ACTION_SCREEN_ON -> onCheckSmartUnlock()
                    Intent.ACTION_SCREEN_OFF -> {
                        // Pressing Power while AOD is displayed wakes the normal lock screen
                        onPowerPressedWhileAod(isPocketCovered)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val sticky = try {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        } catch (_: Throwable) {
            try {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                context.registerReceiver(receiver, filter)
            } catch (_: Throwable) {
                null
            }
        }
        sticky?.let { receiver.onReceive(context, it) }

        val pm = try {
            context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        } catch (_: Throwable) {
            null
        }
        val thermalListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            PowerManager.OnThermalStatusChangedListener { status ->
                thermalStatus = status
            }.also { listener ->
                try {
                    pm.addThermalStatusListener(ContextCompat.getMainExecutor(context), listener)
                } catch (_: Throwable) {
                    // Safe fallback
                }
            }
        } else {
            null
        }

        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Throwable) {
                // Already unregistered
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null && thermalListener != null) {
                try {
                    pm.removeThermalStatusListener(thermalListener)
                } catch (_: Throwable) {
                    // Safe fallback
                }
            }
        }
    }

    DisposableEffect(context, preferences.pocketModeEnabled, preferences.smartPowerGuardEnabled) {
        val sensorManager = try {
            context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        } catch (_: Throwable) {
            null
        }
        val proximitySensor = if (preferences.pocketModeEnabled) {
            try {
                sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
            } catch (_: Throwable) {
                null
            }
        } else {
            isPocketCovered = false
            null
        }
        val lightSensor = if (preferences.smartPowerGuardEnabled) {
            try {
                sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
            } catch (_: Throwable) {
                null
            }
        } else {
            ambientLux = null
            null
        }

        if (sensorManager == null || (proximitySensor == null && lightSensor == null)) {
            if (proximitySensor == null) isPocketCovered = false
            if (lightSensor == null) ambientLux = null
            return@DisposableEffect onDispose {}
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val sensorType = event?.sensor?.type ?: return
                val value = event.values.firstOrNull() ?: return
                when (sensorType) {
                    Sensor.TYPE_PROXIMITY -> {
                        val proxMax = proximitySensor?.maximumRange ?: 1f
                        val threshold = if (proxMax > 0f) proxMax else 1f
                        isPocketCovered = value < threshold
                    }
                    Sensor.TYPE_LIGHT -> {
                        // Bucketed hysteresis prevents brightness flicker from minor lux fluctuations
                        val currentBucket = ambientLux
                        val nextBucket = when {
                            currentBucket == null -> when {
                                value < 6f -> 3f
                                value <= 35f -> 20f
                                else -> 100f
                            }
                            currentBucket < 6f -> when {
                                value > 40f -> 100f
                                value > 9f -> 20f
                                else -> 3f
                            }
                            currentBucket <= 35f -> when {
                                value < 4.5f -> 3f
                                value > 42f -> 100f
                                else -> 20f
                            }
                            else -> when {
                                value < 4.5f -> 3f
                                value < 28f -> 20f
                                else -> 100f
                            }
                        }
                        if (ambientLux != nextBucket) {
                            ambientLux = nextBucket
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        try {
            if (proximitySensor != null) {
                sensorManager.registerListener(listener, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
            if (lightSensor != null) {
                sensorManager.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
        } catch (_: Throwable) {
            isPocketCovered = false
            ambientLux = null
        }

        onDispose {
            try {
                sensorManager.unregisterListener(listener)
            } catch (_: Throwable) {
                // Safe fallback
            }
        }
    }

    LaunchedEffect(entryReady, transitionGeneration) {
        if (entryReady) {
            delay(220L)
            showHint = true
        } else {
            showHint = false
        }
    }

    LaunchedEffect(showHint, transitionGeneration) {
        if (showHint) {
            delay(3500)
            showHint = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { onExit() },
                    onTap = { showHint = true }
                )
            }
    ) {
        if (!isPocketCovered && prefsLoaded) {
            key(transitionGeneration) {
                AodTransitionContainer(
                    visible = entryReady && !isExiting,
                    transitionStyle = effectivePreferences.transitionStyle,
                    accentColor = effectivePreferences.accentColor.color,
                    replayTrigger = transitionGeneration,
                    animateOnInitialShow = true,
                    exitDurationMs = exitDurationMs,
                    onExitAnimationFinished = onExitAnimationFinished,
                    modifier = Modifier.fillMaxSize()
                ) {
                    AodClockCanvas(
                        preferences = effectivePreferences,
                        batteryPercent = batteryPercent,
                        isCharging = isCharging,
                        isPreview = false,
                        allowContinuousAnimations = smartPolicy.allowContinuousAnimations,
                        compactNowBarIntervalMs = smartPolicy.compactNowBarIntervalMs,
                        notifications = notifications,
                        samsungMusic = samsungMusic,
                        onMusicPrevious = AodLiveStateHolder::skipToPrevious,
                        onMusicPlayPause = AodLiveStateHolder::togglePlayPause,
                        onMusicNext = AodLiveStateHolder::skipToNext
                    )
                }
            }

            AnimatedVisibility(
                visible = entryReady && showHint && !isExiting,
                enter = fadeIn(tween(550, easing = LinearOutSlowInEasing)),
                exit = fadeOut(tween(240)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 22.dp)
            ) {
                Text(
                    text = "Toca dos veces para salir de Always On",
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.55f)
                )
            }
        }
    }
}
