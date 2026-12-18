package com.woicerec.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class TranscriptFont { SANS, SERIF, MONO, ROUNDED }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AudioQuality { LOW, STANDARD, HIGH }
enum class NoiseLevel { OFF, LIGHT, STRONG }

/** Modelo de supresión de ruido. Ver la matriz de selección del estado del arte. */
enum class NoiseModel { RNNOISE, DEEPFILTERNET, ANDROID_BUILTIN }

/** Modelo de transcripción. Whisper-small cuantizado ganó la matriz de selección. */
enum class AsrModel { WHISPER_SMALL, WHISPER_TURBO, PARAKEET_V3 }

data class AppSettings(
    val font: TranscriptFont = TranscriptFont.SANS,
    val fontScale: Float = 1f,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val quality: AudioQuality = AudioQuality.STANDARD,
    val asrModel: AsrModel = AsrModel.WHISPER_SMALL,
    val language: String = "es",
    val autoTranscribe: Boolean = true,
    val soundTags: Boolean = true,
    /** Distinguir hablantes (necesita el modelo de hablantes descargado). */
    val speakers: Boolean = true,
    /** Ya vio el tutorial de inicio. */
    val onboardingDone: Boolean = false,
    val noiseModel: NoiseModel = NoiseModel.RNNOISE,
    val noiseLevel: NoiseLevel = NoiseLevel.OFF,
    /** Aplicar supresión también al grabar (modifica el archivo original). */
    val noiseOnRecord: Boolean = false,
    /** Usar el audio limpio para transcribir. Activar solo tras medir el WER. */
    val noiseForAsr: Boolean = false,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val font = stringPreferencesKey("font")
        val fontScale = floatPreferencesKey("font_scale")
        val theme = stringPreferencesKey("theme")
        val quality = stringPreferencesKey("quality")
        val asrModel = stringPreferencesKey("asr_model")
        val language = stringPreferencesKey("language")
        val autoTranscribe = booleanPreferencesKey("auto_transcribe")
        val soundTags = booleanPreferencesKey("sound_tags")
        val speakers = booleanPreferencesKey("speakers")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val noiseModel = stringPreferencesKey("noise_model")
        val noiseLevel = stringPreferencesKey("noise_level")
        val noiseOnRecord = booleanPreferencesKey("noise_on_record")
        val noiseForAsr = booleanPreferencesKey("noise_for_asr")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val s = transform(prefs.toSettings())
            prefs[Keys.font] = s.font.name
            prefs[Keys.fontScale] = s.fontScale
            prefs[Keys.theme] = s.theme.name
            prefs[Keys.quality] = s.quality.name
            prefs[Keys.asrModel] = s.asrModel.name
            prefs[Keys.language] = s.language
            prefs[Keys.autoTranscribe] = s.autoTranscribe
            prefs[Keys.soundTags] = s.soundTags
            prefs[Keys.speakers] = s.speakers
            prefs[Keys.onboardingDone] = s.onboardingDone
            prefs[Keys.noiseModel] = s.noiseModel.name
            prefs[Keys.noiseLevel] = s.noiseLevel.name
            prefs[Keys.noiseOnRecord] = s.noiseOnRecord
            prefs[Keys.noiseForAsr] = s.noiseForAsr
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            font = enumOr(this[Keys.font], d.font),
            fontScale = this[Keys.fontScale] ?: d.fontScale,
            theme = enumOr(this[Keys.theme], d.theme),
            quality = enumOr(this[Keys.quality], d.quality),
            asrModel = enumOr(this[Keys.asrModel], d.asrModel),
            language = this[Keys.language] ?: d.language,
            autoTranscribe = this[Keys.autoTranscribe] ?: d.autoTranscribe,
            soundTags = this[Keys.soundTags] ?: d.soundTags,
            speakers = this[Keys.speakers] ?: d.speakers,
            onboardingDone = this[Keys.onboardingDone] ?: d.onboardingDone,
            noiseModel = enumOr(this[Keys.noiseModel], d.noiseModel),
            noiseLevel = enumOr(this[Keys.noiseLevel], d.noiseLevel),
            noiseOnRecord = this[Keys.noiseOnRecord] ?: d.noiseOnRecord,
            noiseForAsr = this[Keys.noiseForAsr] ?: d.noiseForAsr,
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() } ?: default
}
