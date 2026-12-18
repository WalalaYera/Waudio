package com.woicerec.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Estado del análisis (VAD + transcripción + etiquetas de sonido) de una grabación. */
/** NEEDS_MODEL: no se pudo transcribir porque falta descargar el modelo. */
enum class AnalysisStatus { PENDING, PROCESSING, DONE, FAILED, NEEDS_MODEL }

@Entity(tableName = "recordings")
data class Recording(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** Ruta absoluta del archivo de audio original. Nunca se modifica. */
    val filePath: String,
    val createdAt: Long,
    val durationMs: Long,
    val favorite: Boolean = false,
    val status: AnalysisStatus = AnalysisStatus.PENDING,
    /** Avance del análisis, de 0 a 100. */
    val progress: Int = 0,
    /** Resumen corto que se muestra al desplegar la fila de la biblioteca. */
    val summary: String? = null,
    /** Cuántas personas hablan, si el usuario lo indicó. null = detectar solo. */
    val speakerCount: Int? = null,
)

/** Tipo de tramo dentro de la línea de tiempo de una grabación. */
enum class SegmentKind { SPEECH, SOUND, SILENCE }

/**
 * Un tramo de la línea de tiempo: una frase transcrita (SPEECH) o una etiqueta
 * de sonido sin voz (SOUND), por ejemplo "música, aplausos".
 */
@Entity(
    tableName = "segments",
    foreignKeys = [
        ForeignKey(
            entity = Recording::class,
            parentColumns = ["id"],
            childColumns = ["recordingId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("recordingId")],
)
data class Segment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordingId: Long,
    val startMs: Long,
    val endMs: Long,
    val kind: SegmentKind,
    /** Texto transcrito (SPEECH) o descripción del sonido (SOUND). */
    val text: String,
    /** Hablante estimado, si la diarización está activa. */
    val speaker: String? = null,
    /** Confianza del modelo, de 0 a 1. */
    val confidence: Float? = null,
    /** Vector de voz de la frase (float32 little-endian), para reagrupar hablantes. */
    val embedding: ByteArray? = null,
)

fun FloatArray.toBytes(): ByteArray {
    val buf = java.nio.ByteBuffer.allocate(size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    forEach { buf.putFloat(it) }
    return buf.array()
}

fun ByteArray.toFloats(): FloatArray {
    val buf = java.nio.ByteBuffer.wrap(this).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    return FloatArray(size / 4) { buf.getFloat() }
}

data class RecordingWithSegments(
    @Embedded val recording: Recording,
    @Relation(parentColumn = "id", entityColumn = "recordingId")
    val segments: List<Segment>,
)
