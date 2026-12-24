package com.woicerec.app.audio

import com.woicerec.app.data.AudioQuality
import com.woicerec.app.data.RecordFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingSpaceTest {
    @Test
    fun `calcula los minutos dejando una reserva`() {
        val m4a = AudioQuality.STANDARD.bytesPerSecond(RecordFormat.M4A)
        assertEquals(0, RecordingSession.minutesLeft(50_000_000, m4a))
        assertEquals(0, RecordingSession.minutesLeft(100_000_000, m4a))
        // 96 kbps son 720 000 bytes por minuto.
        assertEquals(10, RecordingSession.minutesLeft(107_200_000, m4a))
        assertEquals(43, AudioQuality.STANDARD.megabytesPerHour(RecordFormat.M4A))
    }
}
