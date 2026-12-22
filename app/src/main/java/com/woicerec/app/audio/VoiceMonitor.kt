package com.woicerec.app.audio

import android.annotation.SuppressLint
import android.content.res.AssetManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import com.woicerec.app.ml.SAMPLE_RATE
import com.woicerec.app.ml.SileroVad
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * Dice si se está oyendo voz mientras se graba. Escucha el micrófono aparte de la grabación,
 * porque MediaRecorder no entrega el audio: si falla, la grabación no se entera.
 * Solo lo usa la pantalla de grabar, y solo mientras está visible.
 */
class VoiceMonitor(private val assets: AssetManager) {

    /**
     * true con voz, false sin voz. Termina sin emitir nada si no se puede saber: antes de
     * Android 10 abrir el micrófono dos veces podía cortar la grabación.
     */
    @SuppressLint("MissingPermission")
    fun voice(): Flow<Boolean> = flow {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@flow
        var record: AudioRecord? = null
        var vad: Vad? = null
        try {
            vad = Vad(assets, config)
            val min = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            // La misma fuente que la grabación: así Android comparte la entrada.
            record = AudioRecord(
                MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SAMPLE_RATE),
            )
            check(record.state == AudioRecord.STATE_INITIALIZED) { "No se pudo abrir el micrófono" }
            record.startRecording()
            val samples = ShortArray(SileroVad.WINDOW)
            while (true) {
                val n = record.read(samples, 0, samples.size)
                check(n >= 0) { "El micrófono devolvió el error $n" }
                if (n < samples.size) continue
                vad.acceptWaveform(FloatArray(n) { samples[it] / 32768f })
                // Los tramos terminados no se usan: se botan para que no se acumulen.
                while (!vad.empty()) vad.pop()
                emit(vad.isSpeechDetected())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("VoiceMonitor", "No se puede distinguir la voz en vivo", e)
        } finally {
            record?.release()
            vad?.release()
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    private val config = VadModelConfig(
        sileroVadModelConfig = SileroVadModelConfig(
            model = "silero_vad.onnx",
            threshold = 0.5f,
            minSilenceDuration = 0.3f,
            minSpeechDuration = 0.1f,
            windowSize = SileroVad.WINDOW,
            maxSpeechDuration = SileroVad.MAX_SPEECH_S,
        ),
        sampleRate = SAMPLE_RATE,
        numThreads = 1,
    )
}
