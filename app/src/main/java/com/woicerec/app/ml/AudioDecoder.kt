package com.woicerec.app.ml

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodifica un archivo (M4A/AAC u otro soportado) a PCM mono 16 kHz, el formato
 * que esperan los modelos. Escribe a disco a medida que decodifica, ver [PcmFile].
 */
object AudioDecoder {

    fun decodeToMono16k(path: String, target: File, checkActive: () -> Unit = {}) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var writer: PcmWriter? = null
        try {
            extractor.setDataSource(path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("El archivo no tiene audio")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT

            val c = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(format, null, null, 0)
            c.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                checkActive()
                if (!inputDone) {
                    val inIdx = c.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val size = extractor.readSampleData(c.getInputBuffer(inIdx)!!, 0)
                        if (size < 0) {
                            c.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            c.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = c.dequeueOutputBuffer(info, 10_000)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // Puede diferir del archivo: HE-AAC, por ejemplo, sale al doble de frecuencia.
                    val f = c.outputFormat
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                } else if (outIdx >= 0) {
                    val w = writer ?: PcmWriter(target, rate).also { writer = it }
                    mixDown(c.getOutputBuffer(outIdx)!!.order(ByteOrder.LITTLE_ENDIAN), channels, encoding, w)
                    c.releaseOutputBuffer(outIdx, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
            }
        } finally {
            writer?.close()
            codec?.release()
            extractor.release()
        }
    }

    private fun mixDown(buf: ByteBuffer, channels: Int, encoding: Int, out: PcmWriter) {
        when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> {
                val s = buf.asShortBuffer()
                while (s.remaining() >= channels) {
                    var sum = 0f
                    repeat(channels) { sum += s.get() / 32768f }
                    out.add(sum / channels)
                }
            }
            AudioFormat.ENCODING_PCM_FLOAT -> {
                val f = buf.asFloatBuffer()
                while (f.remaining() >= channels) {
                    var sum = 0f
                    repeat(channels) { sum += f.get() }
                    out.add(sum / channels)
                }
            }
            else -> throw IOException("Formato PCM no admitido: $encoding")
        }
    }
}
