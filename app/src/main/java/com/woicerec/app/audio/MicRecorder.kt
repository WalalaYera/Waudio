package com.woicerec.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.abs

/** Archivo donde se va guardando el audio. Lo ya escrito se puede recuperar aunque la app se cierre. */
interface AudioSink {
    /** PCM de 16 bits, mono. */
    fun write(pcm: ByteArray, bytes: Int)

    /** Completa el archivo. Devuelve false si no quedó audio. */
    fun close(): Boolean
}

/**
 * Graba el micrófono. Un hilo propio lee el audio y lo pasa a [AudioSink].
 * El permiso de micrófono se pide antes, en la pantalla de grabar.
 */
@SuppressLint("MissingPermission")
class MicRecorder(private val rate: Int, openSink: () -> AudioSink, private val onError: () -> Unit) {
    private val record: AudioRecord
    private val sink: AudioSink
    private val worker: Thread

    @Volatile private var running = true
    @Volatile private var paused = false
    @Volatile private var peak = 0
    @Volatile private var hasAudio = false
    @Volatile private var closeError: Exception? = null

    /** Android entrega silencio porque otra app usa el micrófono o porque el usuario lo bloqueó. */
    @Volatile var silenced = false
        private set

    private val silenceCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        @SuppressLint("NewApi")
        object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
                silenced = configs.any { it.isClientSilenced }
            }
        }
    } else {
        null
    }

    init {
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) throw IOException("El micrófono no admite $rate Hz")
        // Un segundo de margen, por si el almacenamiento se demora.
        record = AudioRecord(
            MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate * 2),
        )
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED) { "No se pudo abrir el micrófono" }
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "El micrófono está ocupado" }
            sink = openSink()
        } catch (e: Exception) {
            record.release()
            throw e
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            silenceCallback?.let { record.registerAudioRecordingCallback(Runnable::run, it) }
        }
        worker = thread(name = "MicRecorder", priority = Thread.MAX_PRIORITY) { loop() }
    }

    private fun loop() {
        val samples = ShortArray(rate / 20)
        val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        var zeros = 0
        try {
            while (running) {
                if (paused) {
                    record.stop()
                    while (paused && running) Thread.sleep(20)
                    if (!running) break
                    record.startRecording()
                }
                val n = record.read(samples, 0, samples.size)
                if (n < 0) throw IOException("El micrófono devolvió el error $n")
                bytes.clear()
                bytes.asShortBuffer().put(samples, 0, n)
                sink.write(bytes.array(), n * 2)
                var max = 0
                for (i in 0 until n) max = maxOf(max, abs(samples[i].toInt()))
                peak = maxOf(peak, max)
                if (silenceCallback == null) {
                    // Antes de Android 10 no hay aviso: un micrófono real nunca da ceros exactos por tanto rato.
                    zeros = if (max == 0) zeros + n else 0
                    silenced = zeros > rate * 3
                }
            }
        } catch (e: Exception) {
            Log.e("MicRecorder", "La grabación se cortó", e)
            Handler(Looper.getMainLooper()).post(onError)
        } finally {
            // Primero el micrófono: así queda libre aunque completar el archivo tome tiempo.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                silenceCallback?.let { runCatching { record.unregisterAudioRecordingCallback(it) } }
            }
            runCatching { record.stop() }
            record.release()
            try {
                hasAudio = sink.close()
            } catch (e: Exception) {
                Log.e("MicRecorder", "No se pudo completar el archivo", e)
                closeError = e
            }
        }
    }

    fun pause() { paused = true }
    fun resume() { paused = false }

    /** Amplitud máxima desde la última llamada (0..32767), para dibujar la onda. */
    fun maxAmplitude(): Int = peak.also { peak = 0 }.coerceAtMost(32767)

    /**
     * Detiene. Devuelve false si no quedó audio, y falla si el archivo quedó sin completar:
     * en ese caso no hay que borrarlo, porque se puede reparar.
     */
    fun stop(): Boolean {
        running = false
        worker.join()
        closeError?.let { throw it }
        return hasAudio
    }
}

/** WAV sin comprimir. El encabezado se actualiza cada segundo. */
class WavSink(file: File, private val rate: Int) : AudioSink {
    private val out = RandomAccessFile(file, "rw").apply { write(WavFile.header(rate, 0)) }
    private var written = 0L
    private var sinceHeader = 0

    override fun write(pcm: ByteArray, bytes: Int) {
        if (written + bytes > WavFile.MAX_DATA) throw IOException("El archivo llegó al máximo de WAV")
        out.write(pcm, 0, bytes)
        written += bytes
        sinceHeader += bytes
        if (sinceHeader >= rate * 2) {
            writeHeader()
            sinceHeader = 0
        }
    }

    private fun writeHeader() {
        out.seek(0)
        out.write(WavFile.header(rate, written))
        out.seek(WavFile.HEADER + written)
    }

    override fun close(): Boolean {
        out.use { writeHeader() }
        return written > 0
    }
}

/** M4A comprimido con el codificador AAC del teléfono; ver [M4aFile]. */
class AacSink(file: File, private val rate: Int, bitRate: Int) : AudioSink {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val out: RandomAccessFile
    private val sizes = M4aFile.Sizes()
    private val info = MediaCodec.BufferInfo()
    private var fed = 0L

    init {
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            out = RandomAccessFile(file, "rw").apply { write(M4aFile.start()) }
        } catch (e: Exception) {
            codec.release()
            throw e
        }
    }

    override fun write(pcm: ByteArray, bytes: Int) {
        var from = 0
        while (from < bytes) {
            from += feed(pcm, from, bytes - from)
            drain()
        }
    }

    /** Entrega audio al codificador y devuelve cuánto aceptó. [length] cero: no hay más. */
    private fun feed(pcm: ByteArray, from: Int, length: Int): Int {
        val index = codec.dequeueInputBuffer(WAIT_US)
        if (index < 0) return if (length == 0) -1 else 0
        val buffer = codec.getInputBuffer(index) ?: throw IOException("El codificador no entregó memoria")
        buffer.clear()
        val n = minOf(length, buffer.remaining())
        buffer.put(pcm, from, n)
        val flags = if (length == 0) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
        codec.queueInputBuffer(index, 0, n, fed / 2 * 1_000_000 / rate, flags)
        fed += n
        return n
    }

    /** Escribe lo que ya está comprimido. Devuelve true cuando salió lo último. */
    private fun drain(waitUs: Long = 0): Boolean {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, waitUs)
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) return false
            if (index < 0) continue
            val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            if (info.size > 0 && !config) {
                val frame = ByteArray(M4aFile.ADTS + info.size)
                M4aFile.adts(rate, info.size).copyInto(frame)
                codec.getOutputBuffer(index)!!.apply { position(info.offset) }.get(frame, M4aFile.ADTS, info.size)
                // De una vez: un corte deja a lo más un trozo a medias, que se descarta.
                out.write(frame)
                sizes.add(info.size)
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
        }
    }

    override fun close(): Boolean {
        // Si el codificador falla, igual se completa el archivo con lo que ya se escribió.
        runCatching {
            val limit = System.nanoTime() + 2_000_000_000
            while (feed(EMPTY, 0, 0) < 0 && System.nanoTime() < limit) drain()
            while (!drain(WAIT_US) && System.nanoTime() < limit) Unit
        }.onFailure { Log.w("AacSink", "El codificador no cerró bien", it) }
        runCatching { codec.stop() }
        codec.release()
        return out.use {
            if (sizes.count > 0) M4aFile.finish(it, rate, sizes.values, sizes.count)
            sizes.count > 0
        }
    }

    private companion object {
        const val WAIT_US = 10_000L
        val EMPTY = ByteArray(0)
    }
}
