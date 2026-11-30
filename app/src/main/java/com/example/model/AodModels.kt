package com.example.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.example.ui.theme.BebasNeueFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayfairFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

enum class AodClockStyle(
    val id: String,
    val title: String,
    val subtitle: String,
    val supportsAlignment: Boolean = true
) {
    STACKED_ONE_UI(
        id = "stacked_one_ui",
        title = "Apilado Clásico",
        subtitle = "Hora vertical fluida"
    ),
    DIGITAL_MINIMAL(
        id = "digital_minimal",
        title = "Digital",
        subtitle = "Clásico horizontal"
    ),
    TYPOGRAPHIC_BOLD(
        id = "typographic_bold",
        title = "Editorial Dinámico",
        subtitle = "Números grandes dinámicos"
    ),
    POSTER_TALL(
        id = "poster_tall",
        title = "Póster Alto",
        subtitle = "Números altos de impacto"
    ),
    DUO_CAPSULE(
        id = "duo_capsule",
        title = "Cápsula Dúo",
        subtitle = "Bloques contrastados OLED"
    ),
    BOLD_SPLIT(
        id = "bold_split",
        title = "Bloque Dúo",
        subtitle = "Hora grande con cápsula"
    ),
    OUTLINE_NEON(
        id = "outline_neon",
        title = "Neón Hueco",
        subtitle = "Contorno luminoso OLED"
    ),
    WORD_ESSENCE(
        id = "word_essence",
        title = "Esencia Fina",
        subtitle = "Contraste ligero y acento"
    ),
    ORBIT_CHRONO(
        id = "orbit_chrono",
        title = "Orbital",
        subtitle = "Anillos de progreso en vivo",
        supportsAlignment = false
    ),
    HORIZON_ARC(
        id = "horizon_arc",
        title = "Horizonte",
        subtitle = "Arco solar del día",
        supportsAlignment = false
    ),
    CYBER_HUD(
        id = "cyber_hud",
        title = "HUD Táctico",
        subtitle = "Marco técnico de telemetría"
    ),
    DOT_MATRIX(
        id = "dot_matrix",
        title = "Matriz LED",
        subtitle = "Estilo puntos retro OLED"
    ),
    SEGMENT_RETRO(
        id = "segment_retro",
        title = "LCD Retro",
        subtitle = "Display de 7 segmentos"
    ),
    RETRO_FLIP(
        id = "retro_flip",
        title = "Tarjetas Flip",
        subtitle = "Reloj de solapas clásico"
    ),
    EDGE_NEON(
        id = "edge_neon",
        title = "Borde Edge",
        subtitle = "Barra luminosa lateral"
    ),
    ANALOG_GALAXY(
        id = "analog_galaxy",
        title = "Analógico",
        subtitle = "Esfera de precisión",
        supportsAlignment = false
    ),
    ANALOG_NUMBERS(
        id = "analog_numbers",
        title = "Esfera 12·6",
        subtitle = "Analógico minimalista",
        supportsAlignment = false
    ),
    ROMAN_CLASSIC(
        id = "roman_classic",
        title = "Romano",
        subtitle = "Esfera clásica XII·VI",
        supportsAlignment = false
    );

    companion object {
        fun fromId(id: String?): AodClockStyle =
            entries.firstOrNull { it.id == id } ?: STACKED_ONE_UI
    }
}

enum class AodClockFont(
    val id: String,
    val label: String,
    val fontFamily: FontFamily
) {
    ONE_UI_ROUNDED("one_ui_rounded", "Redondeada", OutfitFontFamily),
    GEOMETRIC("geometric", "Moderna", SpaceGroteskFontFamily),
    ELEGANT_SERIF("elegant_serif", "Elegante", PlayfairFontFamily),
    TECH_MONO("tech_mono", "Técnica", JetBrainsMonoFontFamily),
    POSTER_CONDENSED("poster_condensed", "Póster", BebasNeueFontFamily),
    CYBER_FUTURA("cyber_futura", "Futurista", OrbitronFontFamily);

    companion object {
        fun fromId(id: String?): AodClockFont =
            entries.firstOrNull { it.id == id } ?: ONE_UI_ROUNDED
    }
}

enum class AodAccentColor(
    val id: String,
    val label: String,
    val color: Color
) {
    PURE_WHITE("pure_white", "Blanco Puro", Color(0xFFF8FAFC)),
    GLACIER_SILVER("glacier_silver", "Plata", Color(0xFFCBD5E1)),
    CYAN_ICE("cyan_ice", "Cian Hielo", Color(0xFF38BDF8)),
    SAPPHIRE("sapphire", "Zafiro", Color(0xFF60A5FA)),
    ELECTRIC_INDIGO("electric_indigo", "Índigo", Color(0xFF818CF8)),
    AQUA_TEAL("aqua_teal", "Turquesa", Color(0xFF2DD4BF)),
    MINT_GREEN("emerald", "Menta", Color(0xFF34D399)),
    LIME_NEON("lime_neon", "Lima Neón", Color(0xFFA3E635)),
    AMBER_GOLD("amber_gold", "Ámbar", Color(0xFFFBBF24)),
    SOLAR_ORANGE("solar_orange", "Naranja", Color(0xFFFB923C)),
    ROSE_GOLD("rose_gold", "Oro Rosa", Color(0xFFFDA4AF)),
    CORAL_ROSE("coral_rose", "Coral", Color(0xFFFB7185)),
    CRIMSON_RED("crimson_red", "Carmesí", Color(0xFFF87171)),
    LAVENDER("lavender", "Lavanda", Color(0xFFC4B5FD)),
    NEON_VIOLET("neon_violet", "Violeta", Color(0xFFA78BFA)),
    AURORA_MAGENTA("aurora_magenta", "Magenta", Color(0xFFE879F9));

    companion object {
        fun fromId(id: String?): AodAccentColor =
            entries.firstOrNull { it.id == id } ?: CYAN_ICE
    }
}

enum class AodBackgroundStyle(
    val id: String,
    val title: String,
    val subtitle: String
) {
    PURE_BLACK("pure_black", "Negro Puro", "AMOLED 0% píxeles"),
    WALLPAPER_MONO("wallpaper_mono", "Fondo B/N", "Tu foto en blanco y negro"),
    TOP_AURORA("top_aurora", "Aurora", "Brillo superior suave"),
    RADIAL_HALO("radial_halo", "Halo", "Aura tras el reloj"),
    EDGE_GLOW("edge_glow", "Marco Edge", "Bordes luminosos"),
    STARFIELD_MIST("starfield_mist", "Estelar", "Cielo OLED sutil"),
    HORIZON_WAVE("horizon_wave", "Horizonte", "Onda inferior");

    companion object {
        fun fromId(id: String?): AodBackgroundStyle =
            entries.firstOrNull { it.id == id } ?: PURE_BLACK
    }
}

enum class AodWallpaperFinish(
    val id: String,
    val title: String,
    val subtitle: String
) {
    SOFT_DIM("soft_dim", "Tenue OLED", "Grises suaves y detalle natural en sombras"),
    HIGH_CONTRAST("high_contrast", "Noir Leica", "Negros OLED puros con luces plateadas"),
    SILHOUETTE_DARK("silhouette_dark", "Silueta Borde", "Contornos luminosos sobre negro absoluto"),
    DUOTONE_ACCENT("duotone_accent", "Matiz Acento", "Monocromo teñido con el color de tu reloj");

    companion object {
        fun fromId(id: String?): AodWallpaperFinish =
            entries.firstOrNull { it.id == id } ?: HIGH_CONTRAST
    }
}

enum class AodMonoArtwork(
    val id: String,
    val title: String
) {
    LUNAR_PEAKS("lunar_peaks", "Cumbre Lunar"),
    NOIR_ECLIPSE("noir_eclipse", "Eclipse Noir"),
    SILK_WAVES("silk_waves", "Ondas Seda");

    companion object {
        fun fromId(id: String?): AodMonoArtwork =
            entries.firstOrNull { it.id == id } ?: LUNAR_PEAKS
    }
}

enum class AodWallpaperCrop(
    val id: String,
    val title: String,
    val verticalBias: Float
) {
    TOP("top", "Superior", -0.55f),
    CENTER("center", "Centro", 0f),
    BOTTOM("bottom", "Inferior", 0.55f);

    companion object {
        fun fromId(id: String?): AodWallpaperCrop =
            entries.firstOrNull { it.id == id } ?: CENTER
    }
}

enum class AodDateStyle(
    val id: String,
    val title: String,
    val sample: String
) {
    CLASSIC("classic", "Clásico", "Dom, 15 de nov"),
    COMPACT_PILL("compact_pill", "Cápsula", "15 NOV · DOM"),
    WEEKDAY_STACK("weekday_stack", "Editorial", "DOMINGO · 15 nov"),
    NUMERIC_TECH("numeric_tech", "Numérico", "15 / 11 / 2026"),
    WEEK_PROGRESS("week_progress", "Semana", "Dom 15 nov · Sem 46");

    companion object {
        fun fromId(id: String?): AodDateStyle =
            entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

enum class AodVerticalPosition(
    val id: String,
    val title: String
) {
    TOP("top", "Superior"),
    CENTER("center", "Centro"),
    LOWER("lower", "Inferior");

    companion object {
        fun fromId(id: String?): AodVerticalPosition =
            entries.firstOrNull { it.id == id } ?: TOP
    }
}

enum class AodTransitionStyle(
    val id: String,
    val title: String,
    val shortTitle: String,
    val subtitle: String
) {
    ONE_UI_ZOOM(
        id = "one_ui_zoom",
        title = "One UI Elevación",
        shortTitle = "Elevación",
        subtitle = "Zoom y elevación suave estilo Good Lock"
    ),
    WONDERLAND_HALO(
        id = "wonderland_halo",
        title = "Halo Wonderland",
        shortTitle = "Wonderland",
        subtitle = "Aura radial OLED al entrar y salir"
    ),
    IRIS_PORTAL(
        id = "iris_portal",
        title = "Portal Iris",
        shortTitle = "Iris",
        subtitle = "Apertura y cierre circular luminoso"
    ),
    CURTAIN_SWEEP(
        id = "curtain_sweep",
        title = "Cortina Luminosa",
        shortTitle = "Cortina",
        subtitle = "Barrido vertical con haz de acento"
    ),
    SOFT_FADE(
        id = "soft_fade",
        title = "Desvanecimiento",
        shortTitle = "Suave",
        subtitle = "Fundido discreto sobre negro puro"
    );

    companion object {
        fun fromId(id: String?): AodTransitionStyle =
            entries.firstOrNull { it.id == id } ?: ONE_UI_ZOOM
    }
}

enum class AodThemeCategory(
    val id: String,
    val label: String
) {
    ALL("all", "Todos"),
    MINIMAL("minimal", "Minimal"),
    NEON("neon", "Neón"),
    CLASSIC("classic", "Clásico"),
    RETRO("retro", "Retro")
}

enum class AodThemePreset(
    val id: String,
    val title: String,
    val tag: String,
    val category: AodThemeCategory,
    val description: String,
    val style: AodClockStyle,
    val font: AodClockFont,
    val accent: AodAccentColor,
    val alignLeft: Boolean = false,
    val showSeconds: Boolean = false,
    val background: AodBackgroundStyle = AodBackgroundStyle.PURE_BLACK,
    val dateStyle: AodDateStyle = AodDateStyle.CLASSIC,
    val verticalPosition: AodVerticalPosition = AodVerticalPosition.TOP,
    val neonGlow: Boolean = false
) {
    GALAXY_S23(
        id = "galaxy_s23",
        title = "Estilo Estelar",
        tag = "Moderna",
        category = AodThemeCategory.MINIMAL,
        description = "Reloj vertical One UI en cian hielo sobre negro puro",
        style = AodClockStyle.STACKED_ONE_UI,
        font = AodClockFont.ONE_UI_ROUNDED,
        accent = AodAccentColor.CYAN_ICE
    ),
    CYBER_ORBIT(
        id = "cyber_orbit",
        title = "Orbital Pro",
        tag = "Futurista",
        category = AodThemeCategory.NEON,
        description = "Anillos en vivo con halo central en turquesa",
        style = AodClockStyle.ORBIT_CHRONO,
        font = AodClockFont.CYBER_FUTURA,
        accent = AodAccentColor.AQUA_TEAL,
        showSeconds = true,
        background = AodBackgroundStyle.RADIAL_HALO,
        verticalPosition = AodVerticalPosition.CENTER,
        neonGlow = true
    ),
    NOTHING_LED(
        id = "nothing_led",
        title = "Matriz LED",
        tag = "Retro Dot",
        category = AodThemeCategory.RETRO,
        description = "Puntos LED en blanco puro y fecha técnica",
        style = AodClockStyle.DOT_MATRIX,
        font = AodClockFont.TECH_MONO,
        accent = AodAccentColor.PURE_WHITE,
        dateStyle = AodDateStyle.NUMERIC_TECH
    ),
    POSTER_EDITORIAL(
        id = "poster_editorial",
        title = "Póster Oro",
        tag = "Editorial",
        category = AodThemeCategory.MINIMAL,
        description = "Tipografía alta en ámbar con aurora superior",
        style = AodClockStyle.POSTER_TALL,
        font = AodClockFont.POSTER_CONDENSED,
        accent = AodAccentColor.AMBER_GOLD,
        alignLeft = true,
        background = AodBackgroundStyle.TOP_AURORA,
        dateStyle = AodDateStyle.WEEKDAY_STACK
    ),
    LUXURY_ROMAN(
        id = "luxury_roman",
        title = "Clásico XIX",
        tag = "Lujo",
        category = AodThemeCategory.CLASSIC,
        description = "Esfera romana naranja sobre cielo estelar",
        style = AodClockStyle.ROMAN_CLASSIC,
        font = AodClockFont.ELEGANT_SERIF,
        accent = AodAccentColor.SOLAR_ORANGE,
        background = AodBackgroundStyle.STARFIELD_MIST,
        verticalPosition = AodVerticalPosition.CENTER
    ),
    RETRO_STUDIO(
        id = "retro_studio",
        title = "Estudio Flip",
        tag = "Clásico",
        category = AodThemeCategory.RETRO,
        description = "Tarjetas flip coral con cápsula compacta",
        style = AodClockStyle.RETRO_FLIP,
        font = AodClockFont.GEOMETRIC,
        accent = AodAccentColor.CORAL_ROSE,
        dateStyle = AodDateStyle.COMPACT_PILL
    ),
    NEON_NIGHT(
        id = "neon_night",
        title = "Neón Night",
        tag = "Cyber",
        category = AodThemeCategory.NEON,
        description = "Barra lateral magenta y marco Edge luminoso",
        style = AodClockStyle.EDGE_NEON,
        font = AodClockFont.CYBER_FUTURA,
        accent = AodAccentColor.AURORA_MAGENTA,
        alignLeft = true,
        showSeconds = true,
        background = AodBackgroundStyle.EDGE_GLOW,
        neonGlow = true
    ),
    DUO_MINIMAL(
        id = "duo_minimal",
        title = "Cápsula Zen",
        tag = "Minimal",
        category = AodThemeCategory.MINIMAL,
        description = "Bloques menta suaves con horizonte inferior",
        style = AodClockStyle.DUO_CAPSULE,
        font = AodClockFont.ONE_UI_ROUNDED,
        accent = AodAccentColor.MINT_GREEN,
        background = AodBackgroundStyle.HORIZON_WAVE,
        dateStyle = AodDateStyle.COMPACT_PILL
    ),
    CYBER_HUD_PRO(
        id = "cyber_hud_pro",
        title = "HUD Táctico",
        tag = "Sci-Fi",
        category = AodThemeCategory.NEON,
        description = "Marco táctico en lima neón con bordes Edge",
        style = AodClockStyle.CYBER_HUD,
        font = AodClockFont.TECH_MONO,
        accent = AodAccentColor.LIME_NEON,
        showSeconds = true,
        background = AodBackgroundStyle.EDGE_GLOW,
        dateStyle = AodDateStyle.NUMERIC_TECH,
        neonGlow = true
    ),
    NEON_OUTLINE_GLOW(
        id = "neon_outline_glow",
        title = "Neón Hueco",
        tag = "Glow",
        category = AodThemeCategory.NEON,
        description = "Contorno violeta luminoso con aura central",
        style = AodClockStyle.OUTLINE_NEON,
        font = AodClockFont.POSTER_CONDENSED,
        accent = AodAccentColor.NEON_VIOLET,
        background = AodBackgroundStyle.RADIAL_HALO,
        dateStyle = AodDateStyle.COMPACT_PILL,
        neonGlow = true
    ),
    SOLAR_HORIZON(
        id = "solar_horizon",
        title = "Horizonte",
        tag = "Ambiente",
        category = AodThemeCategory.CLASSIC,
        description = "Arco solar en oro rosa con cielo estelar",
        style = AodClockStyle.HORIZON_ARC,
        font = AodClockFont.GEOMETRIC,
        accent = AodAccentColor.ROSE_GOLD,
        background = AodBackgroundStyle.STARFIELD_MIST,
        dateStyle = AodDateStyle.WEEK_PROGRESS,
        verticalPosition = AodVerticalPosition.CENTER
    ),
    RETRO_CASIO(
        id = "retro_casio",
        title = "Digital 80s",
        tag = "7-Seg",
        category = AodThemeCategory.RETRO,
        description = "Display de 7 segmentos en índigo con aurora",
        style = AodClockStyle.SEGMENT_RETRO,
        font = AodClockFont.TECH_MONO,
        accent = AodAccentColor.ELECTRIC_INDIGO,
        showSeconds = true,
        background = AodBackgroundStyle.TOP_AURORA,
        dateStyle = AodDateStyle.NUMERIC_TECH
    ),
    NOIR_WALLPAPER(
        id = "noir_wallpaper",
        title = "Noir B/N",
        tag = "Fondo B/N",
        category = AodThemeCategory.MINIMAL,
        description = "Tu fondo de pantalla en blanco y negro de alto contraste OLED",
        style = AodClockStyle.TYPOGRAPHIC_BOLD,
        font = AodClockFont.ONE_UI_ROUNDED,
        accent = AodAccentColor.PURE_WHITE,
        background = AodBackgroundStyle.WALLPAPER_MONO,
        dateStyle = AodDateStyle.COMPACT_PILL
    );

    fun matches(prefs: AodPreferences): Boolean =
        prefs.clockStyle == style &&
            prefs.clockFont == font &&
            prefs.accentColor == accent &&
            prefs.backgroundStyle == background &&
            prefs.dateStyle == dateStyle &&
            prefs.verticalPosition == verticalPosition &&
            prefs.neonGlowEnabled == neonGlow &&
            (!style.supportsAlignment || prefs.alignLeft == alignLeft)

    companion object {
        fun findMatching(prefs: AodPreferences): AodThemePreset? =
            entries.firstOrNull { it.matches(prefs) }

        fun nextAfter(current: AodThemePreset?): AodThemePreset {
            val all = entries
            if (current == null) return all.first()
            val idx = all.indexOf(current)
            return all[(idx + 1) % all.size]
        }
    }
}

data class AodPreferences(
    val clockStyle: AodClockStyle = AodClockStyle.STACKED_ONE_UI,
    val clockFont: AodClockFont = AodClockFont.ONE_UI_ROUNDED,
    val accentColor: AodAccentColor = AodAccentColor.CYAN_ICE,
    val backgroundStyle: AodBackgroundStyle = AodBackgroundStyle.PURE_BLACK,
    val dateStyle: AodDateStyle = AodDateStyle.CLASSIC,
    val verticalPosition: AodVerticalPosition = AodVerticalPosition.TOP,
    val neonGlowEnabled: Boolean = false,
    val clockScale: Float = 1.0f,
    val alignLeft: Boolean = false,
    val brightnessLevel: Float = 0.14f,
    val burnInProtection: Boolean = true,
    val use24HourFormat: Boolean = true,
    val showBattery: Boolean = true,
    val showDate: Boolean = true,
    val showSeconds: Boolean = false,
    val customLabel: String = "",
    val autoAodOnScreenOff: Boolean = false,
    val autoAodOnlyCharging: Boolean = false,
    val pocketModeEnabled: Boolean = true,
    val smartPowerGuardEnabled: Boolean = true,
    val showNotifications: Boolean = true,
    val showMusicControls: Boolean = true,
    val transitionStyle: AodTransitionStyle = AodTransitionStyle.ONE_UI_ZOOM,
    val wallpaperImagePath: String = "",
    val wallpaperIntensity: Float = 0.42f,
    val wallpaperFinish: AodWallpaperFinish = AodWallpaperFinish.HIGH_CONTRAST,
    val wallpaperArtwork: AodMonoArtwork = AodMonoArtwork.LUNAR_PEAKS,
    val wallpaperCrop: AodWallpaperCrop = AodWallpaperCrop.CENTER,
    val wallpaperVignette: Boolean = true,
    val wallpaperBlur: Boolean = false,
    val isProUnlocked: Boolean = false
)

enum class DeviceCompatibilityTier {
    SAMSUNG_NATIVE_READY,
    SAMSUNG_CORE_UNIVERSAL,
    ANDROID_UNIVERSAL
}

data class SamsungDeviceStatus(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val oneUiVersion: String?,
    val hasSamsungAodPackage: Boolean,
    val nativeAodMode: Int,
    val tapToShowMode: Int,
    val dozeAlwaysOn: Int,
    val canWriteSettings: Boolean,
    val hasWriteSecureSettings: Boolean,
    val hasPostNotificationsPermission: Boolean,
    val hasNotificationListenerPermission: Boolean,
    val hasFullScreenIntentPermission: Boolean,
    val hasOverlayPermission: Boolean,
    val hasProximitySensor: Boolean,
    val autoServiceRunning: Boolean,
    val isBatteryUnrestricted: Boolean,
    val tier: DeviceCompatibilityTier,
    val batteryPercent: Int?,
    val isCharging: Boolean,
    val batteryTemperatureC: Float? = null,
    val isPowerSaveMode: Boolean = false
) {
    val isSamsungDevice: Boolean
        get() = manufacturer.equals("samsung", ignoreCase = true) ||
            brand.equals("samsung", ignoreCase = true)

    val isNativeAodEnabled: Boolean
        get() = nativeAodMode == 1 || dozeAlwaysOn == 1
}

sealed interface AodActionResult {
    data class Success(val message: String) : AodActionResult
    data object RequiresWriteSettingsPermission : AodActionResult
    data class RequiresNativeOrAdb(val reason: String) : AodActionResult
    data class Error(val message: String) : AodActionResult
}
