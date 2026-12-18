package com.woicerec.app.ml

import kotlin.math.sqrt

/**
 * Agrupa frases por hablante a partir de un embedding de voz por frase.
 *
 * Clustering aglomerativo con enlace promedio sobre similitud coseno: se unen
 * los dos grupos más parecidos hasta que ninguno supera [threshold]. Las frases
 * muy cortas dan embeddings poco fiables, así que no participan del clustering:
 * al final se asignan al grupo más parecido.
 */
object SpeakerClustering {

    const val DEFAULT_THRESHOLD = 0.4f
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
            if (bi < 0 || best < threshold) break
            // Unir bj en bi y actualizar sus similitudes.
            for (k in sums[bi].indices) sums[bi][k] += sums[bj][k]
            sizes[bi] += sizes[bj]
            members[bi].addAll(members[bj])
            alive[bj] = false
            for (k in 0 until n) {
                if (k == bi || !alive[k]) continue
                val s = dot(sums[bi], sums[k]) / (sizes[bi] * sizes[k])
                sim[bi][k] = s
                sim[k][bi] = s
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
