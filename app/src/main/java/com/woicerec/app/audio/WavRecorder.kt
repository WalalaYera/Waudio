package com.woicerec.app.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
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

/**
 * Graba a WAV sin comprimir. Un hilo propio lee el micrófono y escribe el archivo; el
 * encabezado se actualiza cada segundo, así lo grabado se puede leer aunque la app se cierre.
 * El permiso de micrófono se pide antes, en la pantalla de grabar.
 */
@SuppressLint("MissingPermission")
class WavRecorder(private val file: File, private val rate: Int, private val onError: () -> Unit) : Capture {
    private val record: AudioRecord
    private val out: RandomAccessFile
    private val worker: Thread
    private var written = 0L

    @Volatile private var running = true
    @Volatile private var paused = false
    @Volatile private var peak = 0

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
            out = RandomAccessFile(file, "rw")
            out.write(WavFile.header(rate, 0))
        } catch (e: Exception) {
            record.release()
            throw e
        }
        worker = thread(name = "WavRecorder", priority = Thread.MAX_PRIORITY) { loop() }
    }

    private fun loop() {
        val samples = ShortArray(rate / 20)
        val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        var sinceHeader = 0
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
                if (written + n * 2 > WavFile.MAX_DATA) throw IOException("El archivo llegó al máximo de WAV")
                bytes.clear()
                bytes.asShortBuffer().put(samples, 0, n)
                out.write(bytes.array(), 0, n * 2)
                written += n * 2
                var max = peak
                for (i in 0 until n) max = maxOf(max, abs(samples[i].toInt()))
                peak = max
                sinceHeader += n
                if (sinceHeader >= rate) {
                    writeHeader()
                    sinceHeader = 0
                }
            }
        } catch (e: Exception) {
            Log.e("WavRecorder", "La grabación se cortó", e)
            Handler(Looper.getMainLooper()).post(onError)
        } finally {
            runCatching { writeHeader() }
            runCatching { out.close() }
            runCatching { record.stop() }
            record.release()
        }
    }

    private fun writeHeader() {
        out.seek(0)
        out.write(WavFile.header(rate, written))
        out.seek(WavFile.HEADER + written)
    }

    override fun pause() { paused = true }
    override fun resume() { paused = false }
    override fun maxAmplitude(): Int = peak.also { peak = 0 }.coerceAtMost(32767)

    override fun stop(): Boolean {
        running = false
        worker.join()
        return written > 0
    }
}
