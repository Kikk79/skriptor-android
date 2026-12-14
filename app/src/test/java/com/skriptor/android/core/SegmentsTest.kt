package com.skriptor.android.core

import com.skriptor.android.model.UNKNOWN_SPEAKER
import com.skriptor.android.model.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests der Sprecher-Segmentierung — Portierung von tests/test_segments.py. */
class SegmentsTest {
    private fun word(text: String, start: Double, end: Double, speaker: String = "speaker_0") =
        Word(text = text, start = start, end = end, speaker = speaker)

    private val dialog = listOf(
        word("Guten", 0.0, 0.4, "speaker_0"),
        word("Morgen.", 0.5, 0.9, "speaker_0"),
        word("Hallo", 1.5, 1.9, "speaker_1"),
        word("auch.", 2.0, 2.4, "speaker_1"),
        word("Wie", 4.0, 4.3, "speaker_1"),
        word("geht", 4.4, 4.7, "speaker_1"),
        word("es?", 4.8, 5.0, "speaker_1"),
    )

    @Test
    fun `gruppiert Woerter zu Segmenten`() {
        val segments = Segments.buildSegments(dialog)
        assertEquals(3, segments.size)
        assertEquals("Guten Morgen.", segments[0].text)
        assertEquals("Hallo auch.", segments[1].text)
        assertEquals("Wie geht es?", segments[2].text)
    }

    @Test
    fun `Sprecherwechsel erzwingt neues Segment`() {
        val segments = Segments.buildSegments(listOf(word("Ja", 0.0, 0.3, "speaker_0"), word("nein", 0.3, 0.6, "speaker_1")))
        assertEquals(2, segments.size)
        assertEquals("speaker_0", segments[0].speaker)
        assertEquals("speaker_1", segments[1].speaker)
    }

    @Test
    fun `Pause ueber Schwellwert erzwingt neues Segment`() {
        val segments = Segments.buildSegments(listOf(word("Erstens", 0.0, 0.5), word("zweitens", 3.0, 3.5)), gapThreshold = 0.8)
        assertEquals(2, segments.size)
    }

    @Test
    fun `kurze Pause teilt nicht`() {
        val segments = Segments.buildSegments(listOf(word("Erstens", 0.0, 0.5), word("zweitens", 0.7, 1.2)), gapThreshold = 0.8)
        assertEquals(1, segments.size)
        assertEquals("Erstens zweitens", segments[0].text)
    }

    @Test
    fun `Segment traegt Start- und Endzeit`() {
        val segments = Segments.buildSegments(dialog)
        assertEquals(0.0, segments[0].start, 1e-9)
        assertEquals(0.9, segments[0].end, 1e-9)
        assertEquals(5.0, segments[2].end, 1e-9)
        assertEquals(1.0, segments[2].duration, 1e-9)
    }

    @Test
    fun `leere Eingabe liefert leeres Ergebnis`() {
        assertTrue(Segments.buildSegments(emptyList()).isEmpty())
    }

    @Test
    fun `Woerter ohne Sprecher erben vom Vorgaenger`() {
        val words = listOf(
            word("Anfang", 0.0, 0.4, "speaker_0"),
            Word("Mitte", 0.4, 0.8, UNKNOWN_SPEAKER),
            word("Ende", 0.8, 1.2, "speaker_0"),
        )
        assertEquals(listOf("speaker_0", "speaker_0", "speaker_0"), Segments.resolveSpeakers(words).map { it.speaker })
        assertEquals(1, Segments.buildSegments(words).size)
    }

    @Test
    fun `fuehrende Woerter ohne Sprecher erben rueckwirkend`() {
        val words = listOf(Word("Hm", 0.0, 0.2, UNKNOWN_SPEAKER), word("also", 0.2, 0.6, "speaker_1"))
        assertEquals("speaker_1", Segments.resolveSpeakers(words)[0].speaker)
    }

    @Test
    fun `Leerzeichen-Token teilen nicht`() {
        val words = listOf(
            word("Ein", 0.0, 0.3),
            Word(" ", 0.3, 0.3, "speaker_0", kind = "spacing"),
            word("Satz", 0.3, 0.7),
        )
        val segments = Segments.buildSegments(words)
        assertEquals(1, segments.size)
        assertEquals("Ein Satz", segments[0].text)
    }

    @Test
    fun `Umbenennen ersetzt Sprecher und laesst Original unveraendert`() {
        val segments = Segments.buildSegments(dialog)
        val renamed = Segments.renameSpeakers(segments, mapOf("speaker_0" to "Klaus", "speaker_1" to "Anna"))
        assertEquals(listOf("Klaus", "Anna", "Anna"), renamed.map { it.speaker })
        assertEquals("speaker_0", segments[0].speaker)
        assertEquals(segments, Segments.renameSpeakers(segments, emptyMap()))
    }

    @Test
    fun `langer Beitrag wird am Satzende getrennt`() {
        val words = (0 until 200).map { i ->
            val text = if (i == 99) "Ende." else "Wort"
            word(text, i * 0.3, i * 0.3 + 0.25)
        }
        assertTrue(Segments.buildSegments(words, maxChars = 100).size > 1)
    }
}
