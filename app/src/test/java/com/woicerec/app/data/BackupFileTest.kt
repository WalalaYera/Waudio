package com.woicerec.app.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupFileTest {
    private val audios = List(3) { Random(it).nextBytes(200_000) }

    private fun recordings() = audios.mapIndexed { i, bytes ->
        val file = File.createTempFile("audio", ".m4a").apply { writeBytes(bytes); deleteOnExit() }
        RecordingWithSegments(
            Recording(
                id = 10L + i, title = "Reunión «$i» ñ \"x\"", filePath = file.path, createdAt = 1_000L + i, durationMs = 5_000,
                favorite = i == 1, status = if (i == 2) AnalysisStatus.PROCESSING else AnalysisStatus.DONE,
                summary = if (i == 0) "Hola" else null,
            ),
            listOf(Segment(id = 7, recordingId = 10L + i, startMs = 0, endMs = 900, kind = SegmentKind.SPEECH, text = "Línea\n1 😀", edited = i == 0)),
            listOf(Mark(recordingId = 10L + i, positionMs = 300), Mark(recordingId = 10L + i, positionMs = 100)),
        )
    }

    private fun backup(): ByteArray = ByteArrayOutputStream().also { BackupFile.write(it, recordings()) {} }.toByteArray()

    private fun read(bytes: ByteArray, into: MutableList<Pair<BackupFile.Item, ByteArray>> = mutableListOf()) = runBlocking {
        BackupFile.read(ByteArrayInputStream(bytes), {}) { item, audio -> into += item to audio.readBytes() }
        into
    }

    @Test
    fun `lo guardado se restaura igual`() {
        val restored = read(backup())
        assertEquals(3, restored.size)
        restored.forEachIndexed { i, (item, audio) ->
            assertArrayEquals(audios[i], audio)
            assertEquals(audio.size.toLong(), item.bytes)
            assertEquals("m4a", item.extension)
            val original = recordings()[i]
            val r = item.content.recording
            assertEquals(original.recording.title, r.title)
            assertEquals(original.recording.createdAt, r.createdAt)
            assertEquals(original.recording.favorite, r.favorite)
            assertEquals(original.recording.summary, r.summary)
            assertEquals("Línea\n1 😀", item.content.segments.single().text)
            assertEquals(i == 0, item.content.segments.single().edited)
            assertEquals(listOf(100L, 300L), item.content.marks.map { it.positionMs })
        }
        assertEquals(AnalysisStatus.PENDING, restored[2].first.content.recording.status)
    }

    @Test
    fun `de una copia cortada se rescata lo que esta completo`() {
        val whole = backup()
        val saved = mutableListOf<Pair<BackupFile.Item, ByteArray>>()
        assertThrows(IOException::class.java) { read(whole.copyOf(whole.size / 2), saved) }
        assertEquals(1, saved.size)
        assertArrayEquals(audios[0], saved[0].second)
    }

    @Test
    fun `detecta un audio alterado`() {
        val bytes = backup()
        bytes[bytes.size / 2] = (bytes[bytes.size / 2] + 1).toByte()
        assertThrows(IOException::class.java) { read(bytes) }
    }

    @Test
    fun `rechaza otros archivos y versiones nuevas`() {
        fun zip(name: String, text: String) = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { it.putNextEntry(ZipEntry(name)); it.write(text.toByteArray()); it.closeEntry() }
        }.toByteArray()
        assertThrows(BackupFile.NotABackup::class.java) { read(ByteArray(500)) }
        assertThrows(BackupFile.NotABackup::class.java) { read(zip("foto.jpg", "x")) }
        assertThrows(BackupFile.NotABackup::class.java) { read(zip("waudio.json", "no es json")) }
        assertThrows(BackupFile.NotABackup::class.java) { read(zip("waudio.json", "{}")) }
        assertThrows(BackupFile.TooNew::class.java) { read(zip("waudio.json", """{"app":"Waudio","version":99}""")) }
    }

    @Test
    fun `la papelera cuenta los dias que quedan`() {
        val day = 24 * 60 * 60 * 1000L
        assertEquals(30, RecordingRepository.daysLeft(0, 1000))
        assertEquals(1, RecordingRepository.daysLeft(0, 29 * day))
        assertEquals(0, RecordingRepository.daysLeft(0, 31 * day))
        assertTrue(RecordingRepository.daysLeft(5 * day, 0) == 30)
    }
}
