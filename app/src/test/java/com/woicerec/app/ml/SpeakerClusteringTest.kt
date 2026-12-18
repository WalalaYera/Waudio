package com.woicerec.app.ml

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class SpeakerClusteringTest {

    private val rnd = Random(7)

    /** Vector cerca de [base] con ruido. */
    private fun near(base: FloatArray, noise: Float = 0.3f) =
        FloatArray(base.size) { base[it] + (rnd.nextFloat() - 0.5f) * noise }

    private fun randomVec() = FloatArray(64) { rnd.nextFloat() - 0.5f }

    @Test
    fun separatesTwoSpeakersInOrderOfAppearance() {
        val a = randomVec()
        val b = randomVec()
        val emb = listOf(near(b), near(b), near(a), near(b), near(a), near(a))
        val labels = SpeakerClustering.cluster(emb, List(emb.size) { 3_000L })
        assertEquals(listOf(0, 0, 1, 0, 1, 1), labels)
    }

    @Test
    fun singleSpeakerStaysOne() {
        val a = randomVec()
        val emb = List(8) { near(a) }
        assertEquals(List(8) { 0 }, SpeakerClustering.cluster(emb, List(8) { 2_000L }))
    }

    @Test
    fun shortPhrasesJoinNearestSpeaker() {
        val a = randomVec()
        val b = randomVec()
        val emb = listOf(near(a), near(b), near(b, 0.6f), near(a, 0.6f), null)
        val dur = listOf(4_000L, 4_000L, 500L, 500L, 500L)
        assertEquals(listOf(0, 1, 1, 0, null), SpeakerClustering.cluster(emb, dur))
    }
}
