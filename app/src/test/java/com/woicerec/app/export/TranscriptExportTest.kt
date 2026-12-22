package com.woicerec.app.export

import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TranscriptExportTest {
    private fun seg(start: Long, end: Long, text: String, kind: SegmentKind = SegmentKind.SPEECH) =
        Segment(recordingId = 1, startMs = start, endMs = end, kind = kind, text = text)

    private val segments = listOf(
        seg(3_725_250, 3_727_000, "Nos vemos el lunes."),
        seg(0, 1_500, "Buenos días\na todos."),
        seg(1_500, 3_000, "lluvia", SegmentKind.SOUND),
        seg(3_000, 4_000, "", SegmentKind.SILENCE),
    )

    @Test
    fun `texto plano solo con frases y en orden`() {
        assertEquals("Buenos días a todos.\nNos vemos el lunes.", TranscriptExport.plainText(segments))
    }

    @Test
    fun `txt con y sin tiempos`() {
        assertEquals(
            "Reunión\n22 dic\n\n[00:00] Buenos días a todos.\n[00:01] [lluvia]\n[1:02:05] Nos vemos el lunes.\n",
            TranscriptExport.render(ExportFormat.TXT, "Reunión", "22 dic", segments, withTimes = true),
        )
        assertFalse(
            TranscriptExport.render(ExportFormat.TXT, "Reunión", "22 dic", segments, withTimes = false).contains("00:00"),
        )
    }

    @Test
    fun `srt con formato estandar`() {
        assertEquals(
            "1\n00:00:00,000 --> 00:00:01,500\nBuenos días a todos.\n\n" +
                "2\n00:00:01,500 --> 00:00:03,000\n[lluvia]\n\n" +
                "3\n01:02:05,250 --> 01:02:07,000\nNos vemos el lunes.\n\n",
            TranscriptExport.render(ExportFormat.SRT, "Reunión", "", segments, withTimes = false),
        )
    }

    @Test
    fun `srt recorta tramos superpuestos y nunca dura cero`() {
        val srt = TranscriptExport.render(
            ExportFormat.SRT, "", "", listOf(seg(0, 2_000, "a"), seg(1_000, 1_000, "b")), withTimes = true,
        )
        assertEquals(
            "1\n00:00:00,000 --> 00:00:01,000\na\n\n2\n00:00:01,000 --> 00:00:01,001\nb\n\n",
            srt,
        )
    }

    @Test
    fun `markdown escapa simbolos del texto`() {
        assertEquals(
            "# Plan \\*A\\*\n\n22 dic\n\n1\\. Uso snake\\_case\n\n\\- Fin\n",
            TranscriptExport.render(
                ExportFormat.MARKDOWN, "Plan *A*", "22 dic",
                listOf(seg(0, 1, "1. Uso snake_case"), seg(1, 2, "- Fin")), withTimes = false,
            ),
        )
    }

    @Test
    fun `nombre de archivo sin caracteres invalidos`() {
        assertEquals("Reunión 10 30 A B.srt", TranscriptExport.fileName("Reunión 10:30 A/B", ExportFormat.SRT))
        assertEquals("grabación.md", TranscriptExport.fileName("../", ExportFormat.MARKDOWN))
    }
}
