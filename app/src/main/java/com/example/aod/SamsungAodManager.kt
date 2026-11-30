package com.example.aod

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.AodActionResult
import com.example.model.DeviceCompatibilityTier
import com.example.model.SamsungDeviceStatus

enum class OptimizationStep(
    val shortTitle: String,
    val title: String,
    val description: String,
    val howToEnable: String,
    val actionLabel: String
) {
    OVERLAY(
        shortTitle = "Aparecer encima",
        title = "Mostrar reloj al apagar la pantalla",
        description = "Es clave para que Always On se abra automáticamente al instante de bloquear tu teléfono.",
        howToEnable = "Busca «Always On» en la lista y activa el interruptor.",
        actionLabel = "Permitir"
    ),
    POST_NOTIFICATIONS(
        shortTitle = "Notificaciones",
        title = "Permiso de notificaciones",
        description = "Android 13+ lo necesita para mantener activo el motor de Always On sin bloqueos del sistema.",
        howToEnable = "Pulsa «Permitir» en el diálogo del sistema.",
        actionLabel = "Permitir"
    ),
    NOTIFICATION_LISTENER(
        shortTitle = "Acceso a avisos",
        title = "Modo silencioso, iconos y Samsung Music",
        description = "Elimina la notificación fija molesta, muestra iconos reales de tus apps y activa la Now Bar musical.",
        howToEnable = "Elige «Always On» y activa «Permitir acceso a notificaciones».",
        actionLabel = "Permitir"
    ),
    FULL_SCREEN_INTENT(
        shortTitle = "Pantalla completa",
        title = "Mostrar sobre la pantalla de bloqueo",
        description = "Evita que el bloqueo nativo de Android 14+ cubra o interrumpa tu reloj Always On.",
        howToEnable = "Activa «Notificaciones en pantalla completa».",
        actionLabel = "Permitir"
    ),
    UNRESTRICTED_BATTERY(
        shortTitle = "Batería sin límites",
        title = "Batería sin restricciones",
        description = "Impide que Samsung o Android cierren Always On tras unos minutos con la pantalla apagada.",
        howToEnable = "Toca «Batería» y selecciona «No restringido».",
        actionLabel = "Configurar"
    ),
    WRITE_SETTINGS(
        shortTitle = "Ajustes pantalla",
        title = "Sincronizar ajustes de pantalla del sistema",
        description = "Permite regular automáticamente el brillo ideal de Always On y opciones nativas.",
        howToEnable = "Activa «Permitir modificar ajustes del sistema».",
        actionLabel = "Permitir"
    )
}

data class OptimizationSummary(
    val completedSteps: Int,
    val totalSteps: Int,
    val nextPendingStep: OptimizationStep?,
    val stepStatuses: List<Pair<OptimizationStep, Boolean>> = emptyList()
) {
    val isFullyOptimized: Boolean get() = nextPendingStep == null
    val pendingStepsCount: Int get() = (totalSteps - completedSteps).coerceAtLeast(0)
    val completionPercent: Int
        get() = if (totalSteps <= 0) 100 else ((completedSteps * 100f) / totalSteps).toInt().coerceIn(0, 100)
}

class SamsungAodManager(private val context: Context) {

    companion object {
        const val SAMSUNG_AOD_PACKAGE = "com.samsung.android.app.aodservice"
        const val KEY_AOD_MODE = "aod_mode"
        const val KEY_AOD_TAP_TO_SHOW = "aod_tap_to_show_mode"
        const val KEY_AOD_START_TIME = "aod_mode_start_time"
        const val KEY_AOD_END_TIME = "aod_mode_end_time"
        const val KEY_DOZE_ALWAYS_ON = "doze_always_on"
        const val APP_PACKAGE_ID = "com.aistudio.alwayson.kxpqzm"
        const val OPEN_TESTING_URL = "https://play.google.com/apps/testing/$APP_PACKAGE_ID"
        const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=$APP_PACKAGE_ID"
        const val APP_SHARE_URL = PLAY_STORE_URL
    }

    fun createInitialFallbackStatus(): SamsungDeviceStatus {
        val manufacturer = Build.MANUFACTURER ?: "Android"
        val brand = Build.BRAND ?: manufacturer
        val model = Build.MODEL ?: "Dispositivo"
        val androidVersion = Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString()
        val isSamsung = manufacturer.equals("samsung", ignoreCase = true) ||
            brand.equals("samsung", ignoreCase = true)
        return SamsungDeviceStatus(
            manufacturer = manufacturer,
            brand = brand,
            model = model,
            androidVersion = androidVersion,
            sdkInt = Build.VERSION.SDK_INT,
            oneUiVersion = null,
            hasSamsungAodPackage = false,
            nativeAodMode = -1,
            tapToShowMode = -1,
            dozeAlwaysOn = -1,
            canWriteSettings = false,
            hasWriteSecureSettings = false,
            hasPostNotificationsPermission = true,
            hasNotificationListenerPermission = false,
            hasFullScreenIntentPermission = true,
            hasOverlayPermission = false,
            hasProximitySensor = true,
            autoServiceRunning = AodScreenOffController.isListening || AODAutoService.isRunning,
            isBatteryUnrestricted = false,
            tier = if (isSamsung) DeviceCompatibilityTier.SAMSUNG_CORE_UNIVERSAL else DeviceCompatibilityTier.ANDROID_UNIVERSAL,
            batteryPercent = null,
            isCharging = false
        )
    }

    fun inspectDeviceStatus(): SamsungDeviceStatus {
        return try {
            val manufacturer = Build.MANUFACTURER ?: "Desconocido"
            val brand = Build.BRAND ?: manufacturer
            val model = Build.MODEL ?: "Dispositivo Android"
            val androidVersion = Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString()
            val sdkInt = Build.VERSION.SDK_INT

            val hasSamsungAod = isPackageInstalled(SAMSUNG_AOD_PACKAGE)
            val oneUiVersion = detectOneUiVersion()

            val nativeAodMode = readSystemInt(KEY_AOD_MODE)
            val tapToShowMode = readSystemInt(KEY_AOD_TAP_TO_SHOW)
            val dozeAlwaysOn = readSecureInt(KEY_DOZE_ALWAYS_ON)

            val canWriteSettings = try { Settings.System.canWrite(context) } catch (_: Throwable) { false }
            val hasWriteSecure = try {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_SECURE_SETTINGS
                ) == PackageManager.PERMISSION_GRANTED
            } catch (_: Throwable) { false }

            val hasPostNotifications = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                } else {
                    true
                }
            } catch (_: Throwable) { true }

            val hasFullScreenIntent = hasFullScreenIntentPermission()
            val hasProximitySensor = detectProximitySensor()

            val isSamsung = manufacturer.equals("samsung", ignoreCase = true) ||
                brand.equals("samsung", ignoreCase = true)

            val tier = when {
                isSamsung && hasSamsungAod -> DeviceCompatibilityTier.SAMSUNG_NATIVE_READY
                isSamsung -> DeviceCompatibilityTier.SAMSUNG_CORE_UNIVERSAL
                else -> DeviceCompatibilityTier.ANDROID_UNIVERSAL
            }

            val (batteryPercent, isCharging) = readBatterySnapshot()

            SamsungDeviceStatus(
                manufacturer = manufacturer,
                brand = brand,
                model = model,
                androidVersion = androidVersion,
                sdkInt = sdkInt,
                oneUiVersion = oneUiVersion,
                hasSamsungAodPackage = hasSamsungAod,
                nativeAodMode = nativeAodMode,
                tapToShowMode = tapToShowMode,
                dozeAlwaysOn = dozeAlwaysOn,
                canWriteSettings = canWriteSettings,
                hasWriteSecureSettings = hasWriteSecure,
                hasPostNotificationsPermission = hasPostNotifications,
                hasNotificationListenerPermission = hasNotificationListenerPermission(),
                hasFullScreenIntentPermission = hasFullScreenIntent,
                hasOverlayPermission = hasOverlayPermission(),
                hasProximitySensor = hasProximitySensor,
                autoServiceRunning = AodScreenOffController.isListening || AODAutoService.isRunning,
                isBatteryUnrestricted = isBatteryUnrestricted(),
                tier = tier,
                batteryPercent = batteryPercent,
                isCharging = isCharging
            )
        } catch (_: Throwable) {
            createInitialFallbackStatus()
        }
    }

    fun applyMaximumPerformanceOptimizations(
        enableAod: Boolean = true,
        tapToShow: Boolean = false
    ): Boolean {
        return try {
            val targetValue = if (enableAod) 1 else 0
            val tapValue = if (tapToShow) 1 else 0
            val canWrite = try { Settings.System.canWrite(context) } catch (_: Throwable) { false }
            val hasSecure = try {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_SECURE_SETTINGS
                ) == PackageManager.PERMISSION_GRANTED
            } catch (_: Throwable) { false }

            var anyApplied = false

        if (canWrite || hasSecure) {
            try {
                if (Settings.System.putInt(context.contentResolver, KEY_AOD_MODE, targetValue)) {
                    anyApplied = true
                }
                if (enableAod) {
                    Settings.System.putInt(context.contentResolver, KEY_AOD_START_TIME, 0)
                    Settings.System.putInt(context.contentResolver, KEY_AOD_END_TIME, 0)
                }
                if (Settings.System.putInt(context.contentResolver, KEY_AOD_TAP_TO_SHOW, tapValue)) {
                    anyApplied = true
                }
            } catch (_: Exception) {
                // Firmware does not allow or support this system key; Universal AOD remains active
            }
        }

        if (hasSecure) {
            try {
                if (Settings.Secure.putInt(context.contentResolver, KEY_DOZE_ALWAYS_ON, targetValue)) {
                    anyApplied = true
                }
            } catch (_: Exception) {
                // Ignored when restricted by OEM
            }
        }

            anyApplied
        } catch (_: Throwable) {
            false
        }
    }

    fun evaluateOptimizations(status: SamsungDeviceStatus): OptimizationSummary {
        val checks = listOf(
            OptimizationStep.OVERLAY to status.hasOverlayPermission,
            OptimizationStep.POST_NOTIFICATIONS to status.hasPostNotificationsPermission,
            OptimizationStep.NOTIFICATION_LISTENER to status.hasNotificationListenerPermission,
            OptimizationStep.FULL_SCREEN_INTENT to status.hasFullScreenIntentPermission,
            OptimizationStep.UNRESTRICTED_BATTERY to status.isBatteryUnrestricted,
            OptimizationStep.WRITE_SETTINGS to status.canWriteSettings
        )
        val completed = checks.count { it.second }
        val next = checks.firstOrNull { !it.second }?.first
        return OptimizationSummary(
            completedSteps = completed,
            totalSteps = checks.size,
            nextPendingStep = next,
            stepStatuses = checks
        )
    }

    fun openOptimizationStep(step: OptimizationStep): Boolean {
        return when (step) {
            OptimizationStep.OVERLAY -> openOverlayPermissionSettings()
            OptimizationStep.POST_NOTIFICATIONS -> openAppNotificationSettings()
            OptimizationStep.NOTIFICATION_LISTENER -> openNotificationListenerSettings()
            OptimizationStep.FULL_SCREEN_INTENT -> openFullScreenIntentSettings()
            OptimizationStep.UNRESTRICTED_BATTERY -> openAppBatterySettings()
            OptimizationStep.WRITE_SETTINGS -> openWriteSettingsPermission()
        }
    }

    fun openAppNotificationSettings(): Boolean {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            openAppBatterySettings()
        }
    }

    fun hasNotificationListenerPermission(): Boolean {
        return try {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun openNotificationListenerSettings(): Boolean {
        val component = ComponentName(context, AodNotificationListenerService::class.java)
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                        putExtra(
                            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                            component.flattenToString()
                        )
                    }
                )
            }
            add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {
                // Try fallback
            }
        }
        return false
    }

    fun setNativeAodEnabled(enabled: Boolean): AodActionResult {
        val canWrite = try { Settings.System.canWrite(context) } catch (_: Throwable) { false }
        val hasSecure = try {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_SECURE_SETTINGS
            ) == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) { false }

        if (!canWrite && !hasSecure) {
            return AodActionResult.RequiresWriteSettingsPermission
        }

        val anyWritten = applyMaximumPerformanceOptimizations(enableAod = enabled, tapToShow = false)

        return if (anyWritten) {
            val label = if (enabled) {
                "Always On del sistema activado y sincronizado."
            } else {
                "Always On nativo del sistema desactivado."
            }
            AodActionResult.Success(label)
        } else {
            AodActionResult.RequiresNativeOrAdb(
                "Tu modelo usa el motor Always On Universal automático incluido en la app."
            )
        }
    }

    fun setTapToShowMode(tapToShow: Boolean): AodActionResult {
        val targetValue = if (tapToShow) 1 else 0
        val canWrite = try { Settings.System.canWrite(context) } catch (_: Throwable) { false }
        val hasSecure = try {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_SECURE_SETTINGS
            ) == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) { false }
        if (!canWrite && !hasSecure) {
            return AodActionResult.RequiresWriteSettingsPermission
        }

        return try {
            val written = Settings.System.putInt(context.contentResolver, KEY_AOD_TAP_TO_SHOW, targetValue)
            if (written) {
                val modeName = if (tapToShow) "Tocar para mostrar" else "Mostrar siempre"
                AodActionResult.Success("Modo cambiado a: $modeName")
            } else {
                AodActionResult.RequiresNativeOrAdb("Tu modelo usa el modo continuo del motor Always On Universal.")
            }
        } catch (_: SecurityException) {
            AodActionResult.RequiresNativeOrAdb(
                "Puedes cambiar este modo directamente desde los ajustes de pantalla de tu dispositivo."
            )
        } catch (e: Exception) {
            AodActionResult.Error(e.message ?: "Error al cambiar modo de visualización.")
        }
    }

    fun startAutoAodService() {
        AodScreenOffController.start(context)
        try {
            val intent = Intent(context, AODAutoService::class.java)
            context.startService(intent)
        } catch (_: Exception) {
            // Silently rely on NotificationListenerService + AodScreenOffController when in background
        }
    }

    fun stopAutoAodService() {
        AodScreenOffController.stop(context)
        try {
            val intent = Intent(context, AODAutoService::class.java)
            context.stopService(intent)
        } catch (_: Exception) {
            // Ignored
        }
    }

    fun hasFullScreenIntentPermission(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.canUseFullScreenIntent() ?: true
            } else {
                true
            }
        } catch (_: Throwable) {
            true
        }
    }

    fun openFullScreenIntentSettings(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }
        return false
    }

    fun hasOverlayPermission(): Boolean = try {
        Settings.canDrawOverlays(context)
    } catch (_: Throwable) {
        false
    }

    fun openOverlayPermissionSettings(): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isBatteryUnrestricted(): Boolean = try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    } catch (_: Throwable) {
        false
    }

    fun openAppBatterySettings(): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSamsungAodSettings(): Boolean {
        val candidateIntents = listOf(
            Intent().apply {
                component = ComponentName(
                    SAMSUNG_AOD_PACKAGE,
                    "com.samsung.android.app.aodservice.settings.AODSettingsMainActivity"
                )
            },
            Intent().apply {
                component = ComponentName(
                    SAMSUNG_AOD_PACKAGE,
                    "com.samsung.android.app.aodservice.settings.AlwaysOnDisplaySettings"
                )
            },
            Intent("com.samsung.android.app.aodservice.action.AOD_SETTINGS"),
            Intent().apply {
                component = ComponentName(
                    "com.android.settings",
                    "com.samsung.android.settings.display.AlwaysOnDisplaySettings"
                )
            },
            Intent().apply {
                component = ComponentName(
                    "com.android.settings",
                    "com.samsung.android.settings.lockscreen.LockScreenSettings"
                )
            },
            Intent().apply {
                component = ComponentName(
                    "com.android.settings",
                    "com.android.settings.Settings\$AlwaysOnDisplaySettingsActivity"
                )
            },
            Intent(Settings.ACTION_DISPLAY_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )

        for (intent in candidateIntents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {
                // Try next fallback candidate
            }
        }
        return false
    }

    fun openWriteSettingsPermission(): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openDreamSettings(): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_DREAM_SETTINGS),
            Intent(Settings.ACTION_DISPLAY_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                    return true
                }
            } catch (_: Exception) {
                // Try fallback
            }
        }
        return false
    }

    fun launchUniversalAod() {
        try {
            val intent = Intent(context, AODDisplayActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
            // Safe fallback
        }
    }

    fun shareApp(
        shareUrl: String = APP_SHARE_URL,
        isOpenTesting: Boolean = (shareUrl == OPEN_TESTING_URL)
    ) {
        try {
            val shareText = if (isOpenTesting) {
                "¡Hola! Te invito a probar «AlwaysOn Enabler» en su prueba abierta de Google Play: " +
                    "personaliza tu pantalla Always On AMOLED estilo Samsung con relojes, temas y ahorro inteligente de batería. " +
                    "Únete como tester aquí: $shareUrl"
            } else {
                "¡Hola! Te recomiendo «AlwaysOn Enabler» en Google Play para tener Always On Display AMOLED " +
                    "estilo Samsung con relojes personalizados, Now Bar de música y ahorro inteligente de batería. " +
                    "Descárgala aquí: $shareUrl"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "AlwaysOn Enabler — Prueba en Google Play")
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Compartir AlwaysOn Enabler").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (_: Exception) {
            // Ignored if activity context unavailable
        }
    }

    fun openShareUrl(url: String = APP_SHARE_URL): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun requestAddQuickTile(onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val statusBarManager = context.getSystemService(StatusBarManager::class.java)
                if (statusBarManager != null) {
                    val componentName = ComponentName(context, AODTileService::class.java)
                    val label = context.getString(R.string.tile_aod_label)
                    val icon = Icon.createWithResource(context, R.drawable.ic_tile_aod)
                    statusBarManager.requestAddTileService(
                        componentName,
                        label,
                        icon,
                        ContextCompat.getMainExecutor(context)
                    ) { resultCode ->
                        val message = when (resultCode) {
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                                "Botón rápido añadido al panel de control."
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                                "El botón rápido Always On ya está en tu panel."
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED ->
                                "No se añadió el botón rápido."
                            else ->
                                "Puedes añadir el botón «Always On» editando tu panel rápido."
                        }
                        onResult(message)
                    }
                    return
                }
            } catch (_: Throwable) {
                // Fall through to manual guidance
            }
        }
        onResult("Desliza el panel rápido, pulsa el icono de edición y arrastra «Always On».")
    }

    fun getAdbGrantCommand(): String =
        "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    fun getAdbEnableNativeAodCommand(): String =
        "adb shell settings put system aod_mode 1 && adb shell settings put system aod_tap_to_show_mode 0 && adb shell settings put secure doze_always_on 1"

    private fun isPackageInstalled(packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun detectProximitySensor(): Boolean = try {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
    } catch (_: Throwable) {
        false
    }

    private fun readSystemInt(key: String): Int {
        return try {
            Settings.System.getInt(context.contentResolver, key, -1)
        } catch (_: Exception) {
            -1
        }
    }

    private fun readSecureInt(key: String): Int {
        return try {
            Settings.Secure.getInt(context.contentResolver, key, -1)
        } catch (_: Exception) {
            -1
        }
    }

    private fun readBatterySnapshot(): Pair<Int?, Boolean> {
        return try {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

            val percent: Int? = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale).toInt().coerceIn(0, 100)
            } else {
                val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val prop = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                if (prop in 0..100) prop else null
            }

            val charging = plugged > 0 ||
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

            percent to charging
        } catch (_: Throwable) {
            null to false
        }
    }

    @SuppressLint("PrivateApi")
    private fun detectOneUiVersion(): String? {
        try {
            val sysProps = Class.forName("android.os.SystemProperties")
            val getProp = sysProps.getMethod("get", String::class.java, String::class.java)
            val oneUiRaw = getProp.invoke(null, "ro.build.version.oneui", "") as? String
            if (!oneUiRaw.isNullOrBlank()) {
                val numeric = oneUiRaw.toIntOrNull()
                if (numeric != null && numeric >= 10000) {
                    val major = numeric / 10000
                    val minor = (numeric % 10000) / 100
                    return "One UI $major.$minor"
                }
            }
        } catch (_: Exception) {
            // Fallback below
        }

        try {
            val field = Build.VERSION::class.java.getDeclaredField("SEM_PLATFORM_INT")
            val semInt = field.getInt(null)
            if (semInt >= 100000) {
                val oneUiMajor = (semInt - 90000) / 10000
                val oneUiMinor = ((semInt - 90000) % 10000) / 100
                if (oneUiMajor >= 1) {
                    return "One UI $oneUiMajor.$oneUiMinor"
                }
            }
        } catch (_: Exception) {
            // Not a Samsung One UI ROM
        }
        return null
    }
}
