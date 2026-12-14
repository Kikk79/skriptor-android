package com.skriptor.android.core

import com.skriptor.android.model.Segment
import com.skriptor.android.model.Transcript
import com.skriptor.android.model.Word
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportersTest {
    private val transcript = Transcript(
        text = "Guten Morgen. Hallo auch.",
        words = emptyList(),
        segments = listOf(
            Segment(0, "Georg", 0.0, 0.9, "Guten Morgen.", listOf(Word("Guten", 0.0, 0.4, "Georg", confidence = -0.1))),
            Segment(1, "Anna", 1.5, 2.4, "Hallo; auch.", emptyList()),
        ),
        language = "de",
        provider = "elevenlabs",
        model = "scribe_v2",
        duration = 3725.5,
    )

    @Test
    fun `Zeitstempel im SRT- und VTT-Format`() {
        assertEquals("01:02:05,500", Exporters.formatTimestamp(3725.5))
        assertEquals("00:00:00.000", Exporters.formatTimestamp(-1.0, "."))
        assertEquals("1:02:05", Exporters.formatClock(3725.5))
        assertEquals("00:07", Exporters.formatClock(7.9))
    }

    @Test
    fun `txt ein Absatz pro Beitrag`() {
        assertEquals("Georg: Guten Morgen.\n\nAnna: Hallo; auch.\n", Exporters.toTxt(transcript))
    }

    @Test
    fun `srt und vtt`() {
        val srt = Exporters.toSrt(transcript)
        assertTrue(srt.startsWith("1\n00:00:00,000 --> 00:00:00,900\nGeorg: Guten Morgen.\n"))
        val vtt = Exporters.toVtt(transcript)
        assertTrue(vtt.startsWith("WEBVTT\n\n1\n00:00:00.000 --> 00:00:00.900\n"))
    }

    @Test
    fun `markdown enthaelt Metadaten`() {
        val md = Exporters.toMarkdown(transcript)
        assertTrue(md.contains("- **Sprecher:** Georg, Anna"))
        assertTrue(md.contains("- **Laenge:** 1:02:05"))
        assertTrue(md.contains("**Anna** · `00:01`"))
    }

    @Test
    fun `json ist vollstaendig und parsebar`() {
        val json = JSONObject(Exporters.toJson(transcript))
        assertEquals("scribe_v2", json.getString("model"))
        assertEquals(2, json.getJSONArray("segments").length())
        val word = json.getJSONArray("segments").getJSONObject(0).getJSONArray("words").getJSONObject(0)
        assertEquals(-0.1, word.getDouble("confidence"), 1e-9)
    }

    @Test
    fun `csv maskiert Trennzeichen im Text`() {
        val csv = Exporters.toCsv(transcript)
        val lines = csv.trimEnd().split("\n")
        assertEquals("start;end;speaker;text", lines[0])
        assertEquals("00:00:01,500;00:00:02,400;Anna;\"Hallo; auch.\"", lines[2])
    }

    @Test
    fun `unbekanntes Format wirft`() {
        val error = runCatching { Exporters.export(transcript, "docx") }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `Zusammenfassung als Markdown mit allen Abschnitten`() {
        val summary = com.skriptor.android.model.Summary(
            keyTopics = listOf("Stimme 1 stellt das Budget vor"),
            actionItems = listOf(com.skriptor.android.model.ActionItem("Angebot", "Stimme 1", "Freitag")),
        )
        val md = Exporters.summaryToMarkdown("Kickoff", summary) { it.replace("Stimme 1", "Anna") }
        assertTrue(md.startsWith("# Zusammenfassung: Kickoff"))
        assertTrue(md.contains("## Schlüsselthemen\n- Anna stellt das Budget vor"))
        assertTrue(md.contains("## Getroffene Entscheidungen\n_Keine._"))
        assertTrue(md.contains("- Angebot (Verantwortlich: Anna, Bis: Freitag)"))
        assertTrue(md.contains("## Offene Fragen / Ausstehende Punkte"))
    }
}
