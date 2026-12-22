package com.woicerec.app.export

import com.woicerec.app.data.Segment
import com.woicerec.app.data.SegmentKind

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    TXT("Texto (.txt)", "txt", "text/plain"),
    MARKDOWN("Markdown (.md)", "md", "text/markdown"),
    SRT("Subtítulos (.srt)", "srt", "application/x-subrip"),
}

/** Convierte los tramos de una grabación en texto para copiar, compartir o guardar. */
object TranscriptExport {

    /** Solo las frases, una por línea. */
    fun plainText(segments: List<Segment>): String =
        ordered(segments).filter { it.kind == SegmentKind.SPEECH }.joinToString("\n") { oneLine(it.text) }

    /** [withTimes] no afecta a SRT, que siempre lleva tiempos. */
    fun render(
        format: ExportFormat,
        title: String,
        date: String,
        segments: List<Segment>,
        withTimes: Boolean,
    ): String {
        val items = ordered(segments)
        return when (format) {
            ExportFormat.TXT -> items.joinToString("\n", prefix = "${oneLine(title)}\n$date\n\n", postfix = "\n") {
                (if (withTimes) "[${clock(it.startMs)}] " else "") + label(it)
            }
            // Un párrafo por frase: en Markdown, un solo salto de línea no separa.
            ExportFormat.MARKDOWN -> items.joinToString(
                "\n\n",
                prefix = "# ${escapeMarkdown(oneLine(title))}\n\n$date\n\n",
                postfix = "\n",
            ) {
                (if (withTimes) "**${clock(it.startMs)}** " else "") + escapeMarkdown(label(it))
            }
            ExportFormat.SRT -> srt(items)
        }
    }

    /** Nombre de archivo válido en Android y en Windows. */
    fun fileName(title: String, format: ExportFormat) = fileName(title, format.extension)

    fun fileName(title: String, extension: String): String {
        val clean = title
            .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ")
            .replace(Regex("\\s+"), " ")
            .take(80)
            .trim(' ', '.')
        return "${clean.ifEmpty { "grabación" }}.$extension"
    }

    private fun srt(items: List<Segment>): String = buildString {
        items.forEachIndexed { i, s ->
            // Los subtítulos no deben superponerse ni durar cero.
            val next = items.getOrNull(i + 1)?.startMs ?: Long.MAX_VALUE
            val end = minOf(s.endMs, maxOf(next, s.startMs + 1)).coerceAtLeast(s.startMs + 1)
            append(i + 1).append('\n')
            append(srtTime(s.startMs)).append(" --> ").append(srtTime(end)).append('\n')
            append(label(s)).append("\n\n")
        }
    }

    /** Room no garantiza el orden de los tramos; los silencios y los vacíos no se exportan. */
    private fun ordered(segments: List<Segment>) =
        segments.filter { it.kind != SegmentKind.SILENCE && it.text.isNotBlank() }.sortedBy { it.startMs }

    /** Los sonidos van entre corchetes, como en los subtítulos. */
    private fun label(s: Segment) = oneLine(s.text).let { if (s.kind == SegmentKind.SOUND) "[$it]" else it }

    private fun oneLine(text: String) = text.replace(Regex("\\s+"), " ").trim()

    /** Evita que el texto dictado se interprete como formato, lista o título. */
    private fun escapeMarkdown(text: String) = text
        .replace(Regex("""[\\`*_\[\]<>~|]"""), "\\\\$0")
        .replace(Regex("""^([#+-])"""), "\\\\$1")
        .replace(Regex("""^(\d+)([.)])(?=\s|$)"""), "$1\\\\$2")

    private fun clock(ms: Long): String {
        val s = ms / 1000
        val rest = "%02d:%02d".format(java.util.Locale.ROOT, s / 60 % 60, s % 60)
        return if (s >= 3600) "${s / 3600}:$rest" else rest
    }

    private fun srtTime(ms: Long) = "%02d:%02d:%02d,%03d".format(
        java.util.Locale.ROOT, ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000,
    )
}
