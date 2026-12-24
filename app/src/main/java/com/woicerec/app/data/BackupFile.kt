package com.woicerec.app.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Formato de la copia de seguridad: un ZIP común con `waudio.json` (títulos, frases y marcas) y
 * después los audios, sin modificar. El JSON va primero, para poder restaurar en una sola pasada;
 * así también se rescata lo que esté sano de una copia incompleta.
 */
object BackupFile {
    private const val INDEX = "waudio.json"
    private const val VERSION = 1

    class NotABackup : IOException("No es una copia de Waudio")
    class TooNew : IOException("La copia es de una versión más nueva")

    /** Una grabación de la copia. Su `filePath` está vacío hasta que se restaura el audio. */
    class Item(val entry: String, val extension: String, val bytes: Long, val content: RecordingWithSegments)

    /** [onBytes] recibe cuántos bytes de audio se van copiando. */
    fun write(out: OutputStream, recordings: List<RecordingWithSegments>, onBytes: (Long) -> Unit) {
        ZipOutputStream(out.buffered(1 shl 16)).use { zip ->
            // El audio ya está comprimido: intentarlo de nuevo solo tomaría tiempo.
            zip.setLevel(Deflater.NO_COMPRESSION)
            val named = recordings.mapIndexed { i, r -> "audio/${i + 1}.${extension(r.recording.filePath)}" to r }
            zip.putNextEntry(ZipEntry(INDEX))
            zip.write(encode(named).toByteArray())
            zip.closeEntry()
            for ((name, r) in named) {
                zip.putNextEntry(ZipEntry(name))
                File(r.recording.filePath).inputStream().use { copy(it, zip, onBytes) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Lee una copia. Primero entrega la lista completa a [onIndex] y después cada audio a [onAudio],
     * que puede leerlo o no.
     */
    suspend fun read(input: InputStream, onIndex: suspend (List<Item>) -> Unit, onAudio: suspend (Item, InputStream) -> Unit) {
        ZipInputStream(input.buffered(1 shl 16)).use { zip ->
            if (zip.nextEntry?.name != INDEX) throw NotABackup()
            val items = decode(zip.readBytes().decodeToString())
            onIndex(items)
            val byEntry = items.associateBy { it.entry }
            while (true) {
                val entry = zip.nextEntry ?: break
                byEntry[entry.name]?.let { onAudio(it, zip) }
            }
        }
    }

    fun copy(from: InputStream, to: OutputStream, onBytes: (Long) -> Unit): Long {
        val buffer = ByteArray(1 shl 16)
        var total = 0L
        while (true) {
            val n = from.read(buffer)
            if (n < 0) return total
            to.write(buffer, 0, n)
            total += n
            onBytes(n.toLong())
        }
    }

    /** Solo letras y números: también se usa con el nombre que trae la copia. */
    private fun extension(path: String) =
        path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
            .filter { it in 'a'..'z' || it in '0'..'9' }.take(5).ifEmpty { "audio" }

    private fun encode(named: List<Pair<String, RecordingWithSegments>>): String {
        val list = JSONArray()
        for ((name, r) in named) {
            val rec = r.recording
            list.put(
                JSONObject()
                    .put("audio", name)
                    .put("bytes", File(rec.filePath).length())
                    .put("title", rec.title)
                    .put("createdAt", rec.createdAt)
                    .put("durationMs", rec.durationMs)
                    .put("favorite", rec.favorite)
                    .put("status", rec.status.name)
                    .put("summary", rec.summary)
                    .put("marks", JSONArray(r.marks.map { it.positionMs }.sorted()))
                    .put(
                        "segments",
                        JSONArray(
                            r.segments.sortedBy { it.startMs }.map {
                                JSONObject().put("start", it.startMs).put("end", it.endMs).put("kind", it.kind.name)
                                    .put("text", it.text).put("edited", it.edited)
                            },
                        ),
                    ),
            )
        }
        return JSONObject().put("app", "Waudio").put("version", VERSION).put("recordings", list).toString()
    }

    private fun decode(json: String): List<Item> = try {
        val root = JSONObject(json)
        if (root.optString("app") != "Waudio") throw NotABackup()
        if (root.getInt("version") > VERSION) throw TooNew()
        val list = root.getJSONArray("recordings")
        List(list.length()) { i ->
            val o = list.getJSONObject(i)
            val name = o.getString("audio")
            val segments = o.getJSONArray("segments")
            val marks = o.getJSONArray("marks")
            Item(
                entry = name,
                extension = extension(name),
                bytes = o.getLong("bytes"),
                content = RecordingWithSegments(
                    Recording(
                        title = o.getString("title"),
                        filePath = "",
                        createdAt = o.getLong("createdAt"),
                        durationMs = o.getLong("durationMs"),
                        favorite = o.getBoolean("favorite"),
                        // Lo que se estaba transcribiendo al hacer la copia queda pendiente.
                        status = AnalysisStatus.entries.find { it.name == o.getString("status") }
                            ?.takeIf { it != AnalysisStatus.PROCESSING } ?: AnalysisStatus.PENDING,
                        summary = if (o.isNull("summary")) null else o.getString("summary"),
                    ),
                    List(segments.length()) { j ->
                        val s = segments.getJSONObject(j)
                        Segment(
                            recordingId = 0, startMs = s.getLong("start"), endMs = s.getLong("end"),
                            kind = SegmentKind.valueOf(s.getString("kind")), text = s.getString("text"),
                            edited = s.getBoolean("edited"),
                        )
                    },
                    List(marks.length()) { j -> Mark(recordingId = 0, positionMs = marks.getLong(j)) },
                ),
            )
        }
    } catch (e: JSONException) {
        throw NotABackup()
    } catch (e: IllegalArgumentException) {
        throw NotABackup()
    }
}
