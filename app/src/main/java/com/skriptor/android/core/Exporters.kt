package com.skriptor.android.core

import com.skriptor.android.model.Segment
import com.skriptor.android.model.Summary
import com.skriptor.android.model.Transcript
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToLong

/**
 * Export von Transkripten in gaengige Zielformate.
 * Alle Exporter sind reine Funktionen: Transcript rein, String raus.
 */
object Exporters {
    data class Format(val id: String, val label: String, val mime: String, val render: (Transcript) -> String)

    val FORMATS: List<Format> = listOf(
        Format("txt", "Text", "text/plain", ::toTxt),
        Format("md", "Markdown", "text/markdown", ::toMarkdown),
        Format("srt", "Untertitel (SRT)", "application/x-subrip", ::toSrt),
        Format("vtt", "Untertitel (VTT)", "text/vtt", ::toVtt),
        Format("json", "JSON", "application/json", ::toJson),
        Format("csv", "Tabelle (CSV)", "text/csv", ::toCsv),
    )

    fun export(transcript: Transcript, fmt: String): String {
        val format = FORMATS.firstOrNull { it.id == fmt }
            ?: throw IllegalArgumentException(
                "Unbekanntes Exportformat '$fmt'. Verfuegbar: ${FORMATS.joinToString(", ") { it.id }}"
            )
        return format.render(transcript)
    }

    /** HH:MM:SS,mmm (SRT) bzw. HH:MM:SS.mmm (VTT). */
    fun formatTimestamp(seconds: Double, separator: String = ","): String {
        val totalMs = maxOf(0L, (seconds * 1000).roundToLong())
        val hours = totalMs / 3_600_000
        val minutes = totalMs % 3_600_000 / 60_000
        val secs = totalMs % 60_000 / 1000
        val millis = totalMs % 1000
        return "%02d:%02d:%02d%s%03d".format(hours, minutes, secs, separator, millis)
    }

    /** Kurzer Zeitstempel fuer Fliesstext: MM:SS oder H:MM:SS. */
    fun formatClock(seconds: Double): String {
        val total = maxOf(0L, seconds.toLong())
        val hours = total / 3600
        val minutes = total % 3600 / 60
        val secs = total % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, secs)
        else "%02d:%02d".format(minutes, secs)
    }

    /** Zusammenfassung als Markdown — zum Teilen; [rename] setzt Klarnamen ein. */
    fun summaryToMarkdown(title: String, s: Summary, rename: (String) -> String = { it }): String {
        val lines = mutableListOf("# Zusammenfassung: $title", "")
        fun section(heading: String, items: List<String>) {
            lines += "## $heading"
            lines += if (items.isEmpty()) listOf("_Keine._") else items.map { "- ${rename(it)}" }
            lines += ""
        }
        section("Schlüsselthemen", s.keyTopics)
        section("Getroffene Entscheidungen", s.decisions)
        section("Aufgaben", s.actionItems.map { a ->
            val extra = listOfNotNull(a.owner?.let { "Verantwortlich: $it" }, a.due?.let { "Bis: $it" })
            if (extra.isEmpty()) a.task else "${a.task} (${extra.joinToString(", ")})"
        })
        section("Wichtige Punkte & Erkenntnisse", s.keyPoints)
        section("Offene Fragen / Ausstehende Punkte", s.openQuestions)
        return lines.joinToString("\n").trimEnd() + "\n"
    }

    fun toTxt(t: Transcript): String =
        t.segments.joinToString("\n\n") { "${it.speaker}: ${it.text}" } + "\n"

    fun toMarkdown(t: Transcript): String {
        val lines = mutableListOf("# Transkript", "")
        lines += "- **Dienst:** ${t.provider} (${t.model})"
        lines += "- **Sprache:** ${t.language ?: "automatisch erkannt"}"
        lines += "- **Sprecher:** ${t.speakers.joinToString(", ").ifEmpty { "keine erkannt" }}"
        t.duration?.takeIf { it > 0 }?.let { lines += "- **Laenge:** ${formatClock(it)}" }
        lines += listOf("", "---", "")
        lines += t.segments.map { "**${it.speaker}** · `${formatClock(it.start)}`\n\n${it.text}" }
        return lines.joinToString("\n") + "\n"
    }

    private fun cue(index: Int, segment: Segment, separator: String): List<String> = listOf(
        index.toString(),
        "${formatTimestamp(segment.start, separator)} --> ${formatTimestamp(segment.end, separator)}",
        "${segment.speaker}: ${segment.text}",
        "",
    )

    fun toSrt(t: Transcript): String =
        t.segments.flatMapIndexed { i, seg -> cue(i + 1, seg, ",") }.joinToString("\n")

    fun toVtt(t: Transcript): String =
        (listOf("WEBVTT", "") + t.segments.flatMapIndexed { i, seg -> cue(i + 1, seg, ".") }).joinToString("\n")

    private fun round3(value: Double): Double = (value * 1000).roundToLong() / 1000.0

    fun toJson(t: Transcript): String {
        val payload = JSONObject()
        payload.put("provider", t.provider)
        payload.put("model", t.model)
        payload.put("language", t.language ?: JSONObject.NULL)
        payload.put("language_confidence", t.languageConfidence ?: JSONObject.NULL)
        payload.put("duration", t.duration ?: JSONObject.NULL)
        payload.put("speakers", JSONArray(t.speakers))
        payload.put("text", t.text)
        payload.put("segments", JSONArray().apply {
            t.segments.forEach { seg ->
                put(JSONObject().apply {
                    put("index", seg.index)
                    put("speaker", seg.speaker)
                    put("start", round3(seg.start))
                    put("end", round3(seg.end))
                    put("text", seg.text)
                    put("words", JSONArray().apply {
                        seg.words.forEach { w ->
                            put(JSONObject().apply {
                                put("text", w.text)
                                put("start", round3(w.start))
                                put("end", round3(w.end))
                                put("speaker", w.speaker)
                                put("confidence", w.confidence ?: JSONObject.NULL)
                            })
                        }
                    })
                })
            }
        })
        return payload.toString(2)
    }

    private fun csvField(value: String): String =
        if (value.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"${value.replace("\"", "\"\"")}\""
        else value

    fun toCsv(t: Transcript): String {
        val rows = mutableListOf("start;end;speaker;text")
        rows += t.segments.map { seg ->
            listOf(formatTimestamp(seg.start), formatTimestamp(seg.end), seg.speaker, seg.text)
                .joinToString(";") { csvField(it) }
        }
        return rows.joinToString("\n") + "\n"
    }
}
