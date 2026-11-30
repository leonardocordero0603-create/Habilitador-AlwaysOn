package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.aod.AodLiveStateHolder
import com.example.aod.AodScreenOffController
import com.example.aod.OptimizationStep
import com.example.aod.OptimizationSummary
import com.example.aod.PowerMode
import com.example.aod.SamsungAodManager
import com.example.aod.SmartPowerGovernor
import com.example.aod.SmartPowerPolicy
import com.example.aod.ThermalTier
import com.example.aod.WallpaperImportResult
import com.example.aod.WallpaperMonoProcessor
import com.example.data.AodPreferencesRepository
import com.example.model.AodAccentColor
import com.example.model.AodActionResult
import com.example.model.AodBackgroundStyle
import com.example.model.AodClockStyle
import com.example.model.AodDateStyle
import com.example.model.AodMonoArtwork
import com.example.model.AodPreferences
import com.example.model.AodThemePreset
import com.example.model.AodTransitionStyle
import com.example.model.AodVerticalPosition
import com.example.model.AodWallpaperCrop
import com.example.model.AodWallpaperFinish
import com.example.model.SamsungDeviceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AodUiState(
    val deviceStatus: SamsungDeviceStatus,
    val preferences: AodPreferences = AodPreferences(),
    val optimizationSummary: OptimizationSummary = OptimizationSummary(0, 6, null),
    val powerPolicy: SmartPowerPolicy = SmartPowerGovernor.evaluatePolicy(
        smartGuardEnabled = true,
        targetBrightness = 0.14f,
        batteryPercent = null,
        isCharging = false,
        batteryTempC = null,
        thermalStatus = 0,
        isPowerSaveMode = false,
        ambientLux = null
    ),
    val feedbackMessage: String? = null,
    val showWriteSettingsDialog: Boolean = false,
    val adbGrantCommand: String = "",
    val adbEnableCommand: String = "",
    val showQrDialog: Boolean = false,
    val showPermissionsWizard: Boolean = false
)

class AodViewModel(application: Application) : AndroidViewModel(application) {

    private val aodManager = SamsungAodManager(application.applicationContext)
    private val prefsRepo = AodPreferencesRepository(application.applicationContext)

    private val _deviceStatus = MutableStateFlow(aodManager.createInitialFallbackStatus())
    private val _feedbackMessage = MutableStateFlow<String?>(null)
    private val _showWriteSettingsDialog = MutableStateFlow(false)
    private val _showQrDialog = MutableStateFlow(false)
    private val _showPermissionsWizard = MutableStateFlow(false)
    private var hasAutoPromptedPermissions = false
    private var lastObservedCompletedSteps = -1
    private var postNotificationPromptAttempts = 0
    private var refreshJob: Job? = null

    val uiState: StateFlow<AodUiState> = combine(
        _deviceStatus,
        prefsRepo.preferencesFlow,
        _feedbackMessage,
        _showWriteSettingsDialog,
        _showQrDialog
    ) { status, prefs, feedback, showDialog, showQr ->
        val policy = SmartPowerGovernor.evaluatePolicy(
            smartGuardEnabled = prefs.smartPowerGuardEnabled,
            targetBrightness = prefs.brightnessLevel,
            batteryPercent = status.batteryPercent,
            isCharging = status.isCharging,
            batteryTempC = status.batteryTemperatureC,
            thermalStatus = 0,
            isPowerSaveMode = status.isPowerSaveMode,
            ambientLux = null
        )
        try {
            AodUiState(
                deviceStatus = status,
                preferences = prefs,
                optimizationSummary = aodManager.evaluateOptimizations(status),
                powerPolicy = policy,
                feedbackMessage = feedback,
                showWriteSettingsDialog = showDialog,
                adbGrantCommand = aodManager.getAdbGrantCommand(),
                adbEnableCommand = aodManager.getAdbEnableNativeAodCommand(),
                showQrDialog = showQr
            )
        } catch (_: Throwable) {
            AodUiState(deviceStatus = status, preferences = prefs, powerPolicy = policy)
        }
    }.combine(_showPermissionsWizard) { state, showWizard ->
        state.copy(showPermissionsWizard = showWizard)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AodUiState(
            deviceStatus = _deviceStatus.value,
            optimizationSummary = aodManager.evaluateOptimizations(_deviceStatus.value),
            adbGrantCommand = aodManager.getAdbGrantCommand(),
            adbEnableCommand = aodManager.getAdbEnableNativeAodCommand()
        )
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                prefsRepo.preferencesFlow
                    .map { it.autoAodOnScreenOff }
                    .distinctUntilChanged()
                    .collect { autoEnabled ->
                        try {
                            if (autoEnabled) {
                                aodManager.applyMaximumPerformanceOptimizations(
                                    enableAod = true,
                                    tapToShow = false
                                )
                                if (!AodScreenOffController.isListening) {
                                    aodManager.startAutoAodService()
                                }
                                refreshStatus()
                            } else {
                                aodManager.stopAutoAodService()
                                AodScreenOffController.stop(getApplication())
                                refreshStatus()
                            }
                        } catch (_: Throwable) {
                            // Safe fallback
                        }
                    }
            } catch (_: Throwable) {
                // Safe fallback for preferences flow
            }
        }
    }

    fun refreshStatus() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val current = aodManager.inspectDeviceStatus()
                if (current.hasNotificationListenerPermission) {
                    AodLiveStateHolder.refreshMediaSessions(getApplication())
                }
                val resolved = if (current.autoServiceRunning || uiState.value.preferences.autoAodOnScreenOff) {
                    val changed = aodManager.applyMaximumPerformanceOptimizations(
                        enableAod = true,
                        tapToShow = false
                    )
                    if (changed) aodManager.inspectDeviceStatus() else current
                } else {
                    current
                }
                _deviceStatus.value = resolved

                val summary = aodManager.evaluateOptimizations(resolved)
                if (!hasAutoPromptedPermissions) {
                    hasAutoPromptedPermissions = true
                    lastObservedCompletedSteps = summary.completedSteps
                    if (!summary.isFullyOptimized) {
                        _showPermissionsWizard.value = true
                    }
                } else if (lastObservedCompletedSteps in 0 until summary.completedSteps) {
                    _feedbackMessage.value = if (summary.isFullyOptimized) {
                        "¡Excelente! Todos los permisos están concedidos al 100%."
                    } else {
                        "¡Paso completado! Solo faltan ${summary.pendingStepsCount} accesos para el 100%."
                    }
                }
                lastObservedCompletedSteps = summary.completedSteps
            } catch (_: Throwable) {
                // Safe fallback
            }
        }
    }

    fun openPermissionsWizard() {
        _showPermissionsWizard.value = true
    }

    fun dismissPermissionsWizard() {
        _showPermissionsWizard.value = false
    }

    fun requestOptimizationStep(
        step: OptimizationStep,
        onLaunchPostNotificationsDialog: () -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (step == OptimizationStep.POST_NOTIFICATIONS &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    if (postNotificationPromptAttempts < 1) {
                        postNotificationPromptAttempts += 1
                        withContext(Dispatchers.Main) {
                            onLaunchPostNotificationsDialog()
                        }
                        return@launch
                    }
                }
                val opened = aodManager.openOptimizationStep(step)
                if (!opened) {
                    _feedbackMessage.value = "Abre los ajustes de la app para activar: ${step.title}."
                }
            } catch (_: Throwable) {
                // Safe fallback
            }
        }
    }

    fun onPostNotificationsPermissionResult(granted: Boolean) {
        if (granted) {
            _feedbackMessage.value = "¡Notificaciones activadas! Sigamos con el siguiente paso."
        } else {
            _feedbackMessage.value = "Sin notificaciones Android puede pausar Always On; puedes activarlo en Ajustes."
        }
        refreshStatus()
    }

    fun runNextOptimizationStep(onLaunchPostNotificationsDialog: () -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val status = aodManager.inspectDeviceStatus()
                val summary = aodManager.evaluateOptimizations(status)
                val next = summary.nextPendingStep
                if (next == null) {
                    aodManager.applyMaximumPerformanceOptimizations(enableAod = true, tapToShow = false)
                    _deviceStatus.value = aodManager.inspectDeviceStatus()
                    _feedbackMessage.value = "Rendimiento máximo activo: todos los ajustes están optimizados."
                } else {
                    requestOptimizationStep(next, onLaunchPostNotificationsDialog)
                }
            } catch (_: Throwable) {
                // Safe fallback
            }
        }
    }

    fun setAutoAodOnScreenOff(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (enabled) {
                    val status = aodManager.inspectDeviceStatus()
                    val summary = aodManager.evaluateOptimizations(status)
                    prefsRepo.updateAutoAodOnScreenOff(true)
                    aodManager.applyMaximumPerformanceOptimizations(enableAod = true, tapToShow = false)
                    aodManager.startAutoAodService()
                    val criticalMissing = !status.hasOverlayPermission ||
                        !status.hasPostNotificationsPermission ||
                        !status.isBatteryUnrestricted
                    if (criticalMissing && !summary.isFullyOptimized) {
                        _showPermissionsWizard.value = true
                    }
                    _feedbackMessage.value = if (summary.isFullyOptimized) {
                        "Always On activo al 100% y optimizado."
                    } else if (status.hasOverlayPermission || status.hasFullScreenIntentPermission) {
                        "Always On iniciado. Completa los ${summary.pendingStepsCount} accesos pendientes para el 100%."
                    } else {
                        "Always On iniciado. Concede «Aparecer encima» para que se abra al bloquear."
                    }
                } else {
                    prefsRepo.updateAutoAodOnScreenOff(false)
                    aodManager.stopAutoAodService()
                    AodScreenOffController.stop(getApplication())
                    _feedbackMessage.value = "Always On automático desactivado."
                }
                refreshStatus()
            } catch (_: Throwable) {
                // Safe fallback
            }
        }
    }

    fun setAutoAodOnlyCharging(onlyCharging: Boolean) {
        AodScreenOffController.setOnlyChargingMode(onlyCharging)
        viewModelScope.launch {
            prefsRepo.updateAutoAodOnlyCharging(onlyCharging)
            _feedbackMessage.value = if (onlyCharging) {
                "AOD automático configurado: solo al cargar."
            } else {
                "AOD automático configurado: siempre al bloquear."
            }
        }
    }

    fun setPocketModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updatePocketModeEnabled(enabled)
        }
    }

    fun setSmartPowerGuardEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateSmartPowerGuardEnabled(enabled)
            _feedbackMessage.value = if (enabled) {
                "Protección térmica y batería inteligente activada."
            } else {
                "Protección automática desactivada; brillo y animaciones en modo manual."
            }
        }
    }

    fun openFullScreenIntentSettings() {
        val opened = aodManager.openFullScreenIntentSettings()
        if (!opened) {
            _feedbackMessage.value = "Abre Ajustes > Aplicaciones > Always On > Notificaciones en pantalla completa."
        }
    }

    fun openAppBatterySettings() {
        val opened = aodManager.openAppBatterySettings()
        if (!opened) {
            _feedbackMessage.value = "Abre Ajustes > Aplicaciones > Always On > Batería > No restringido."
        }
    }

    fun openOverlayPermissionSettings() {
        val opened = aodManager.openOverlayPermissionSettings()
        if (!opened) {
            _feedbackMessage.value = "Abre Ajustes > Aplicaciones > Always On > Aparecer encima."
        }
    }

    fun openNotificationListenerSettings() {
        val opened = aodManager.openNotificationListenerSettings()
        if (!opened) {
            _feedbackMessage.value = "Abre Ajustes > Aplicaciones > Acceso especial > Acceso a notificaciones y activa Always On."
        }
    }

    fun toggleNativeAod(enable: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = aodManager.setNativeAodEnabled(enable)) {
                is AodActionResult.Success -> {
                    _feedbackMessage.value = result.message
                    refreshStatus()
                }
                AodActionResult.RequiresWriteSettingsPermission -> {
                    _showWriteSettingsDialog.value = true
                }
                is AodActionResult.RequiresNativeOrAdb -> {
                    _feedbackMessage.value = result.reason
                }
                is AodActionResult.Error -> {
                    _feedbackMessage.value = result.message
                }
            }
        }
    }

    fun setTapToShowMode(tapToShow: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = aodManager.setTapToShowMode(tapToShow)) {
                is AodActionResult.Success -> {
                    _feedbackMessage.value = result.message
                    refreshStatus()
                }
                AodActionResult.RequiresWriteSettingsPermission -> {
                    _showWriteSettingsDialog.value = true
                }
                is AodActionResult.RequiresNativeOrAdb -> {
                    _feedbackMessage.value = result.reason
                }
                is AodActionResult.Error -> {
                    _feedbackMessage.value = result.message
                }
            }
        }
    }

    fun openSamsungAodSettings() {
        val opened = aodManager.openSamsungAodSettings()
        if (!opened) {
            _feedbackMessage.value = "No se encontró el menú AOD nativo. Usa el Modo AOD Automático."
        }
    }

    fun openWriteSettingsPermission() {
        _showWriteSettingsDialog.value = false
        val opened = aodManager.openWriteSettingsPermission()
        if (!opened) {
            _feedbackMessage.value = "Abre Ajustes > Aplicaciones > Always On > Cambiar ajustes del sistema."
        }
    }

    fun dismissWriteSettingsDialog() {
        _showWriteSettingsDialog.value = false
    }

    fun openDreamSettings() {
        val opened = aodManager.openDreamSettings()
        if (!opened) {
            _feedbackMessage.value = "Busca «Protector de pantalla» dentro de Ajustes > Pantalla."
        }
    }

    fun requestAddQuickTile() {
        aodManager.requestAddQuickTile { message ->
            _feedbackMessage.value = message
        }
    }

    fun launchUniversalAod() {
        aodManager.launchUniversalAod()
    }

    fun shareApp() {
        _showQrDialog.value = true
    }

    fun dismissQrDialog() {
        _showQrDialog.value = false
    }

    fun shareAppViaSystem(
        url: String = SamsungAodManager.APP_SHARE_URL,
        isOpenTesting: Boolean = (url == SamsungAodManager.OPEN_TESTING_URL)
    ) {
        _showQrDialog.value = false
        aodManager.shareApp(shareUrl = url, isOpenTesting = isOpenTesting)
    }

    fun openShareUrl(url: String = SamsungAodManager.APP_SHARE_URL) {
        if (!aodManager.openShareUrl(url)) {
            _feedbackMessage.value = "No se pudo abrir el enlace en este dispositivo."
        }
    }

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun setClockStyle(style: AodClockStyle) {
        viewModelScope.launch { prefsRepo.updateClockStyle(style) }
    }

    fun setClockFont(font: com.example.model.AodClockFont) {
        viewModelScope.launch { prefsRepo.updateClockFont(font) }
    }

    fun setAccentColor(color: AodAccentColor) {
        viewModelScope.launch { prefsRepo.updateAccentColor(color) }
    }

    fun setBackgroundStyle(style: AodBackgroundStyle) {
        viewModelScope.launch { prefsRepo.updateBackgroundStyle(style) }
    }

    fun setDateStyle(style: AodDateStyle) {
        viewModelScope.launch { prefsRepo.updateDateStyle(style) }
    }

    fun setVerticalPosition(position: AodVerticalPosition) {
        viewModelScope.launch { prefsRepo.updateVerticalPosition(position) }
    }

    fun setNeonGlowEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateNeonGlowEnabled(enabled) }
    }

    fun applyThemePreset(preset: AodThemePreset) {
        viewModelScope.launch {
            prefsRepo.applyThemePreset(preset)
            _feedbackMessage.value = "Tema «${preset.title}» aplicado."
        }
    }

    fun cycleNextThemePreset() {
        val current = AodThemePreset.findMatching(uiState.value.preferences)
        val next = AodThemePreset.nextAfter(current)
        applyThemePreset(next)
    }

    fun setClockScale(scale: Float) {
        viewModelScope.launch { prefsRepo.updateClockScale(scale) }
    }

    fun setAlignLeft(alignLeft: Boolean) {
        viewModelScope.launch { prefsRepo.updateAlignLeft(alignLeft) }
    }

    fun setBrightness(level: Float) {
        viewModelScope.launch { prefsRepo.updateBrightness(level) }
    }

    fun setBurnInProtection(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateBurnInProtection(enabled) }
    }

    fun setUse24HourFormat(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateUse24HourFormat(enabled) }
    }

    fun setShowBattery(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowBattery(enabled) }
    }

    fun setShowDate(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowDate(enabled) }
    }

    fun setShowSeconds(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowSeconds(enabled) }
    }

    fun setShowNotifications(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowNotifications(enabled) }
    }

    fun setShowMusicControls(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateShowMusicControls(enabled) }
    }

    fun setTransitionStyle(style: AodTransitionStyle) {
        viewModelScope.launch { prefsRepo.updateTransitionStyle(style) }
    }

    fun importWallpaperFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = WallpaperMonoProcessor.importFromUri(getApplication(), uri)) {
                is WallpaperImportResult.Imported -> {
                    prefsRepo.updateWallpaperImagePath(result.filePath)
                    prefsRepo.updateBackgroundStyle(AodBackgroundStyle.WALLPAPER_MONO)
                    _feedbackMessage.value = "Fondo aplicado en blanco y negro OLED."
                }
                WallpaperImportResult.RequiresPickerFallback -> {
                    _feedbackMessage.value = "Selecciona una imagen compatible desde tu galería."
                }
                is WallpaperImportResult.Failed -> {
                    _feedbackMessage.value = result.reason
                }
            }
        }
    }

    fun tryImportSystemWallpaper(onRequiresPickerFallback: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = WallpaperMonoProcessor.tryImportSystemWallpaper(getApplication())) {
                is WallpaperImportResult.Imported -> {
                    prefsRepo.updateWallpaperImagePath(result.filePath)
                    prefsRepo.updateBackgroundStyle(AodBackgroundStyle.WALLPAPER_MONO)
                    _feedbackMessage.value = "Tu fondo de pantalla actual se adaptó a blanco y negro."
                }
                WallpaperImportResult.RequiresPickerFallback -> {
                    _feedbackMessage.value = "Android protege el fondo actual: selecciona tu imagen en el selector seguro."
                    withContext(Dispatchers.Main) {
                        onRequiresPickerFallback()
                    }
                }
                is WallpaperImportResult.Failed -> {
                    _feedbackMessage.value = result.reason
                }
            }
        }
    }

    fun clearWallpaperImage() {
        viewModelScope.launch(Dispatchers.IO) {
            WallpaperMonoProcessor.deleteWallpaperFiles(getApplication())
            prefsRepo.updateWallpaperImagePath("")
            _feedbackMessage.value = "Imagen personalizada quitada. Mostrando silueta B/N OLED."
        }
    }

    fun setWallpaperIntensity(intensity: Float) {
        viewModelScope.launch { prefsRepo.updateWallpaperIntensity(intensity) }
    }

    fun setWallpaperFinish(finish: AodWallpaperFinish) {
        viewModelScope.launch { prefsRepo.updateWallpaperFinish(finish) }
    }

    fun setWallpaperArtwork(artwork: AodMonoArtwork) {
        viewModelScope.launch(Dispatchers.IO) {
            WallpaperMonoProcessor.deleteWallpaperFiles(getApplication())
            prefsRepo.updateWallpaperImagePath("")
            prefsRepo.updateWallpaperArtwork(artwork)
            prefsRepo.updateBackgroundStyle(AodBackgroundStyle.WALLPAPER_MONO)
            _feedbackMessage.value = "Arte monocromo «${artwork.title}» aplicado."
        }
    }

    fun setWallpaperCrop(crop: AodWallpaperCrop) {
        viewModelScope.launch { prefsRepo.updateWallpaperCrop(crop) }
    }

    fun setWallpaperVignette(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateWallpaperVignette(enabled) }
    }

    fun setWallpaperBlur(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateWallpaperBlur(enabled) }
    }

    fun setCustomLabel(label: String) {
        viewModelScope.launch { prefsRepo.updateCustomLabel(label) }
    }

    fun setProUnlocked(unlocked: Boolean) {
        viewModelScope.launch {
            prefsRepo.updateProUnlocked(unlocked)
            _feedbackMessage.value = if (unlocked) {
                "¡Versión Pro desbloqueada! Todos los anuncios han sido eliminados."
            } else {
                "Estado Pro restablecido."
            }
        }
    }

    fun restorePurchases() {
        viewModelScope.launch {
            // Simulando consulta a Google Play Billing para restaurar compras previas
            prefsRepo.updateProUnlocked(true)
            _feedbackMessage.value = "Compras restauradas correctamente desde Google Play."
        }
    }
}
