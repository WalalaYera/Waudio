package com.woicerec.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class TranscriptFont { SANS, SERIF, MONO, ROUNDED }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
/**
 * Paletas de uno y de dos colores. WALLPAPER usa los del fondo de pantalla (Android 12 o superior)
 * y CUSTOM, los que eligió el usuario.
 */
enum class AppPalette {
    FOREST, CORAL, OCEAN, INDIGO, PLUM, GRAPHITE, WALLPAPER,
    FOREST_ORANGE, OCEAN_CORAL, INDIGO_AMBER, PLUM_MINT, WINE_GOLD, GRAPHITE_TURQUOISE,
    CUSTOM,
}
/** Fondo decorativo. HOLIDAYS es Navidad y Año Nuevo; PHOTO, una foto del usuario. */
enum class AppBackdrop { NONE, HOLIDAYS, JAGUAR, CATS, DOGS, PHOTO }
/** [aacBitRate] solo se usa en M4A; WAV va sin comprimir. */
enum class AudioQuality(val sampleRate: Int, val aacBitRate: Int) {
    LOW(16_000, 32_000),
    STANDARD(44_100, 96_000),
    HIGH(48_000, 192_000);

    fun bytesPerSecond(format: RecordFormat): Int =
        (if (format == RecordFormat.WAV) sampleRate * 16 else aacBitRate) / 8

    fun megabytesPerHour(format: RecordFormat): Int = (bytesPerSecond(format) * 3600L / 1_000_000).toInt()
}

enum class RecordFormat(val extension: String) { M4A("m4a"), WAV("wav") }

/** [strength]: parte del ruido que se quita. "Suave" lo baja unos 10 dB y conserva algo del ambiente. */
enum class NoiseLevel(val strength: Float) { OFF(0f), LIGHT(0.7f), STRONG(1f) }

/**
 * Modelo de supresión de ruido: GTCRN (FAST) o DPDFNet2 (QUALITY). Medido en PC con voces
 * en español y seis ruidos: mejoran la relación señal a ruido en 10 y 13 dB, y DPDFNet2
 * tarda algo más del doble.
 */
enum class NoiseModel { FAST, QUALITY }

/**
 * Modelo de transcripción. Medido en PC con 100 frases en español, palabras erradas en
 * audio limpio y con murmullo: Canary 4,4 y 13,7 %, Parakeet 2,9 y 11,8 %. Canary es el más liviano y el que viene por defecto.
 */
enum class AsrModel { CANARY_180M, PARAKEET_V3 }

data class AppSettings(
    val font: TranscriptFont = TranscriptFont.SANS,
    val fontScale: Float = 1f,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val palette: AppPalette = AppPalette.FOREST_ORANGE,
    /** Colores de [AppPalette.CUSTOM]. Su claridad no se usa. */
    val customMain: Tone = Tone(155f, 0.75f),
    val customAccent: Tone = Tone(55f, 1f),
    /** Colores del logo para el acceso en la pantalla de inicio. */
    val logoBack: Tone = Tone(155f, 0.24f, 0.32f),
    val logoString: Tone = Tone(55f, 0.6f, 0.77f),
    /** Fondo negro puro con el tema oscuro. */
    val amoled: Boolean = false,
    val backdrop: AppBackdrop = AppBackdrop.NONE,
    /** Cuánto se nota el fondo, de 0 (apenas) a 1. */
    val backdropStrength: Float = 0.5f,
    /** Nombre del archivo que guarda [BackdropPhoto]. */
    val backdropPhoto: String? = null,
    val quality: AudioQuality = AudioQuality.STANDARD,
    val format: RecordFormat = RecordFormat.M4A,
    val asrModel: AsrModel = AsrModel.CANARY_180M,
    val language: String = "es",
    val autoTranscribe: Boolean = true,
    /** Mostrar la burbuja al cambiar de app mientras se graba. */
    val bubbleOnLeave: Boolean = false,
    val soundTags: Boolean = true,
    /** Ya vio el tutorial de inicio. */
    val onboardingDone: Boolean = false,
    val noiseModel: NoiseModel = NoiseModel.FAST,
    val noiseLevel: NoiseLevel = NoiseLevel.OFF,
    /** Ya se pidió permiso para las notificaciones; no se insiste. */
    val askedNotifications: Boolean = false,
    /** Cuándo se guardó la última copia de seguridad; 0 si nunca. */
    val lastBackupAt: Long = 0,
    val librarySort: LibrarySort = LibrarySort.NEWEST,
)

/** Idiomas que la app ofrece para Canary. Hasta 0.17.0 también existía "auto", solo para Whisper. */
val LANGUAGES = listOf("es", "en")

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val font = stringPreferencesKey("font")
        val fontScale = floatPreferencesKey("font_scale")
        val theme = stringPreferencesKey("theme")
        val palette = stringPreferencesKey("palette")
        val customMain = stringPreferencesKey("custom_main")
        val customAccent = stringPreferencesKey("custom_accent")
        val logoBack = stringPreferencesKey("logo_back")
        val logoString = stringPreferencesKey("logo_string")
        val amoled = booleanPreferencesKey("amoled")
        val backdrop = stringPreferencesKey("backdrop")
        val backdropStrength = floatPreferencesKey("backdrop_level")
        /** En 0.14.0 había tres intensidades: SOFT, MEDIUM y STRONG. */
        val oldBackdropStrength = stringPreferencesKey("backdrop_strength")
        val backdropPhoto = stringPreferencesKey("backdrop_photo")
        val quality = stringPreferencesKey("quality")
        val format = stringPreferencesKey("record_format")
        val asrModel = stringPreferencesKey("asr_model")
        val language = stringPreferencesKey("language")
        val autoTranscribe = booleanPreferencesKey("auto_transcribe")
        val soundTags = booleanPreferencesKey("sound_tags")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val noiseModel = stringPreferencesKey("noise_model")
        val noiseLevel = stringPreferencesKey("noise_level")
        val askedNotifications = booleanPreferencesKey("asked_notifications")
        val lastBackupAt = longPreferencesKey("last_backup_at")
        val bubbleOnLeave = booleanPreferencesKey("bubble_on_leave")
        val librarySort = stringPreferencesKey("library_sort")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val s = transform(prefs.toSettings())
            prefs[Keys.font] = s.font.name
            prefs[Keys.fontScale] = s.fontScale
            prefs[Keys.theme] = s.theme.name
            prefs[Keys.palette] = s.palette.name
            prefs[Keys.customMain] = s.customMain.encode()
            prefs[Keys.customAccent] = s.customAccent.encode()
            prefs[Keys.logoBack] = s.logoBack.encode()
            prefs[Keys.logoString] = s.logoString.encode()
            prefs[Keys.amoled] = s.amoled
            prefs[Keys.backdrop] = s.backdrop.name
            prefs[Keys.backdropStrength] = s.backdropStrength
            if (s.backdropPhoto != null) prefs[Keys.backdropPhoto] = s.backdropPhoto else prefs.remove(Keys.backdropPhoto)
            prefs[Keys.quality] = s.quality.name
            prefs[Keys.format] = s.format.name
            prefs[Keys.asrModel] = s.asrModel.name
            prefs[Keys.language] = s.language
            prefs[Keys.autoTranscribe] = s.autoTranscribe
            prefs[Keys.bubbleOnLeave] = s.bubbleOnLeave
            prefs[Keys.soundTags] = s.soundTags
            prefs[Keys.onboardingDone] = s.onboardingDone
            prefs[Keys.noiseModel] = s.noiseModel.name
            prefs[Keys.noiseLevel] = s.noiseLevel.name
            prefs[Keys.askedNotifications] = s.askedNotifications
            prefs[Keys.lastBackupAt] = s.lastBackupAt
            prefs[Keys.librarySort] = s.librarySort.name
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            font = enumOr(this[Keys.font], d.font),
            fontScale = this[Keys.fontScale] ?: d.fontScale,
            theme = enumOr(this[Keys.theme], d.theme),
            palette = enumOr(this[Keys.palette], d.palette),
            customMain = Tone.decode(this[Keys.customMain]) ?: d.customMain,
            customAccent = Tone.decode(this[Keys.customAccent]) ?: d.customAccent,
            logoBack = Tone.decode(this[Keys.logoBack]) ?: d.logoBack,
            logoString = Tone.decode(this[Keys.logoString]) ?: d.logoString,
            amoled = this[Keys.amoled] ?: d.amoled,
            backdrop = enumOr(this[Keys.backdrop], d.backdrop),
            backdropStrength = this[Keys.backdropStrength] ?: when (this[Keys.oldBackdropStrength]) {
                "SOFT" -> 0.2f
                "STRONG" -> 0.9f
                else -> d.backdropStrength
            },
            backdropPhoto = this[Keys.backdropPhoto],
            quality = enumOr(this[Keys.quality], d.quality),
            format = enumOr(this[Keys.format], d.format),
            asrModel = enumOr(this[Keys.asrModel], d.asrModel),
            language = this[Keys.language]?.takeIf { it in LANGUAGES } ?: d.language,
            autoTranscribe = this[Keys.autoTranscribe] ?: d.autoTranscribe,
            bubbleOnLeave = this[Keys.bubbleOnLeave] ?: d.bubbleOnLeave,
            soundTags = this[Keys.soundTags] ?: d.soundTags,
            onboardingDone = this[Keys.onboardingDone] ?: d.onboardingDone,
            noiseModel = enumOr(this[Keys.noiseModel], d.noiseModel),
            noiseLevel = enumOr(this[Keys.noiseLevel], d.noiseLevel),
            askedNotifications = this[Keys.askedNotifications] ?: d.askedNotifications,
            lastBackupAt = this[Keys.lastBackupAt] ?: d.lastBackupAt,
            librarySort = enumOr(this[Keys.librarySort], d.librarySort),
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default
}
