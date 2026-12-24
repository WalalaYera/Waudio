package com.woicerec.app.data

import java.text.Collator

/** Orden de la biblioteca. */
enum class LibrarySort(val label: String) {
    NEWEST("Más nuevas"),
    OLDEST("Más antiguas"),
    NAME("Nombre"),
    LONGEST("Más largas"),
    SHORTEST("Más cortas");

    /** Con títulos o duraciones iguales, primero la más nueva. */
    fun sort(items: List<Recording>): List<Recording> {
        val newest = compareByDescending<Recording> { it.createdAt }
        return items.sortedWith(
            when (this) {
                NEWEST -> newest
                OLDEST -> compareBy { it.createdAt }
                // Ordena las tildes y la ñ como corresponde, sin separar mayúsculas de minúsculas.
                NAME -> compareBy<Recording, String>(Collator.getInstance().apply { strength = Collator.SECONDARY }::compare) { it.title }
                    .then(newest)
                LONGEST -> compareByDescending<Recording> { it.durationMs }.then(newest)
                SHORTEST -> compareBy<Recording> { it.durationMs }.then(newest)
            },
        )
    }
}
