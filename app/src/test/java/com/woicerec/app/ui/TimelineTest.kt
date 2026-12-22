package com.woicerec.app.ui

import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind
import com.woicerec.app.ml.TimeSpan
import com.woicerec.app.ui.player.speechSpans
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineTest {
    private fun seg(start: Long, end: Long, kind: SegmentKind = SegmentKind.SPEECH) =
        Segment(recordingId = 1, startMs = start, endMs = end, kind = kind, text = "x")

    @Test
    fun `une frases seguidas y separa los silencios`() {
        val spans = speechSpans(
            listOf(seg(5_000, 6_000), seg(0, 1_000), seg(1_200, 2_000), seg(3_000, 4_000, SegmentKind.SOUND)),
        )
        assertEquals(listOf(TimeSpan(0, 2_000), TimeSpan(5_000, 6_000)), spans)
        assertEquals(emptyList<TimeSpan>(), speechSpans(emptyList()))
    }
}
