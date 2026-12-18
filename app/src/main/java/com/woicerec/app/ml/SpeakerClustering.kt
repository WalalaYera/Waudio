package com.woicerec.app.ml

import kotlin.math.sqrt

/**
 * Agrupa frases por hablante a partir de un embedding de voz por frase.
 *
 * Clustering aglomerativo con enlace promedio sobre similitud coseno: se unen
 * los dos grupos más parecidos hasta que ninguno supera [threshold], o hasta que
 * quedan [numSpeakers] si el usuario dijo cuántas personas hablan.
 *
 * En modo automático, después se unen al grupo más parecido los que tienen menos
 * de [SMALL_FRACTION] del tiempo total de voz: así desaparecen los hablantes
 * "fantasma" (una persona partida en varios grupos por cambios de tono o ruido).
 * Probado en PC con 5 grabaciones (umbral 0,45 + 12 %): número correcto en 4.
 *
 * Las frases muy cortas dan embeddings poco fiables, así que no participan del
 * clustering: al final se asignan al grupo más parecido.
 */
object SpeakerClustering {

    const val DEFAULT_THRESHOLD = 0.45f
    const val SMALL_FRACTION = 0.12f
    const val MIN_RELIABLE_MS = 1_000L

    /**
     * @param embeddings un vector por frase (null si no se pudo calcular).
     * @param durationsMs duración de cada frase.
     * @return índice de hablante por frase (0, 1, 2… en orden de aparición), o null.
     */
    fun cluster(
        embeddings: List<FloatArray?>,
        durationsMs: List<Long>,
        threshold: Float = DEFAULT_THRESHOLD,
        numSpeakers: Int? = null,
    ): List<Int?> {
        val unit = embeddings.map { it?.let(::normalize) }
        val reliable = unit.indices.filter { unit[it] != null && durationsMs[it] >= MIN_RELIABLE_MS }
        if (reliable.isEmpty()) return unit.map { if (it == null) null else 0 }

        // Cada grupo guarda la suma de sus vectores unitarios y su tamaño.
        // Con eso, la similitud promedio entre A y B es (SA · SB) / (|A| |B|).
        val sums = reliable.map { unit[it]!!.copyOf() }.toMutableList()
        val sizes = MutableList(reliable.size) { 1 }
        val members = reliable.map { mutableListOf(it) }.toMutableList()
        val n = reliable.size
        val sim = Array(n) { i -> FloatArray(n) { j -> if (i == j) -1f else dot(sums[i], sums[j]) } }
        val alive = BooleanArray(n) { true }

        while (true) {
            var best = -1f
            var bi = -1
            var bj = -1
            for (i in 0 until n) {
                if (!alive[i]) continue
                for (j in i + 1 until n) {
                    if (alive[j] && sim[i][j] > best) {
                        best = sim[i][j]; bi = i; bj = j
                    }
                }
            }
            if (bi < 0) break
            if (numSpeakers == null && best < threshold) break
            if (numSpeakers != null && alive.count { it } <= numSpeakers) break
            merge(bi, bj, sums, sizes, members, alive, sim)
        }

        if (numSpeakers == null) {
            // Unir grupos con poca voz al más parecido.
            val voice = { g: Int -> members[g].sumOf { durationsMs[it] } }
            val total = (0 until n).filter { alive[it] }.sumOf(voice).toFloat()
            while (alive.count { it } > 1) {
                val small = (0 until n).filter { alive[it] }.minBy(voice)
                if (voice(small) >= SMALL_FRACTION * total) break
                val target = (0 until n).filter { alive[it] && it != small }.maxBy { sim[small][it] }
                merge(target, small, sums, sizes, members, alive, sim)
            }
        }

        val groups = (0 until n).filter { alive[it] }
        val label = arrayOfNulls<Int>(unit.size)
        groups.forEachIndexed { g, i -> members[i].forEach { label[it] = g } }

        // Frases cortas: al grupo de centroide más parecido.
        val centroids = groups.map { i -> normalize(sums[i]) }
        for (i in unit.indices) {
            val v = unit[i] ?: continue
            if (label[i] != null) continue
            label[i] = centroids.indices.maxBy { dot(v, centroids[it]) }
        }

        // Renumerar por orden de aparición: el primero en hablar es el 0.
        val order = mutableMapOf<Int, Int>()
        return label.map { l -> l?.let { order.getOrPut(it) { order.size } } }
    }

    /** Une el grupo [b] en [a] y recalcula las similitudes de [a] con el resto. */
    private fun merge(
        a: Int,
        b: Int,
        sums: MutableList<FloatArray>,
        sizes: MutableList<Int>,
        members: MutableList<MutableList<Int>>,
        alive: BooleanArray,
        sim: Array<FloatArray>,
    ) {
        for (k in sums[a].indices) sums[a][k] += sums[b][k]
        sizes[a] += sizes[b]
        members[a].addAll(members[b])
        alive[b] = false
        for (k in alive.indices) {
            if (k == a || !alive[k]) continue
            val s = dot(sums[a], sums[k]) / (sizes[a] * sizes[k])
            sim[a][k] = s
            sim[k][a] = s
        }
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var s = 0f
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    private fun normalize(v: FloatArray): FloatArray {
        val norm = sqrt(dot(v, v))
        return if (norm == 0f) v.copyOf() else FloatArray(v.size) { v[it] / norm }
    }
}
