package com.skriptor.android.core

import com.skriptor.android.model.Segment
import com.skriptor.android.model.UNKNOWN_SPEAKER
import com.skriptor.android.model.Word

/**
 * Gruppierung von Wort-Zeitstempeln zu lesbaren Sprecher-Bloecken.
 *
 * Ein neuer Block beginnt, wenn einer der drei Ausloeser greift:
 * 1. Sprecherwechsel
 * 2. Sprechpause laenger als `gapThreshold`
 * 3. Block laenger als `maxChars` und endet gerade auf einem Satzzeichen
 */
object Segments {
    const val DEFAULT_GAP_THRESHOLD = 0.8
    const val DEFAULT_MAX_CHARS = 420
    private val SENTENCE_ENDINGS = listOf(".", "!", "?", "…", ":")

    /** Fuellt fehlende Sprecherzuordnungen mit dem zuletzt bekannten Sprecher. */
    fun resolveSpeakers(words: List<Word>): List<Word> {
        var current = words.firstOrNull { it.speaker != UNKNOWN_SPEAKER }?.speaker ?: UNKNOWN_SPEAKER
        return words.map { word ->
            if (word.speaker != UNKNOWN_SPEAKER) current = word.speaker
            if (word.speaker == current) word else word.copy(speaker = current)
        }
    }

    fun buildSegments(
        words: List<Word>,
        gapThreshold: Double = DEFAULT_GAP_THRESHOLD,
        maxChars: Int = DEFAULT_MAX_CHARS,
    ): List<Segment> {
        val spoken = resolveSpeakers(words).filter { it.kind != "spacing" }
        if (spoken.isEmpty()) return emptyList()

        val segments = mutableListOf<Segment>()
        var buffer = mutableListOf(spoken[0])

        for (i in 1 until spoken.size) {
            val previous = spoken[i - 1]
            val word = spoken[i]
            if (shouldSplit(buffer, word, previous, gapThreshold, maxChars)) {
                segments += finalize(buffer, segments.size)
                buffer = mutableListOf(word)
            } else {
                buffer += word
            }
        }
        segments += finalize(buffer, segments.size)
        return segments
    }

    /** Ersetzt Sprecher-IDs durch Klarnamen — ohne die Eingabe zu veraendern. */
    fun renameSpeakers(segments: List<Segment>, mapping: Map<String, String>): List<Segment> {
        if (mapping.isEmpty()) return segments
        return segments.map { it.copy(speaker = mapping[it.speaker] ?: it.speaker) }
    }

    private fun shouldSplit(
        buffer: List<Word>,
        word: Word,
        previous: Word,
        gapThreshold: Double,
        maxChars: Int,
    ): Boolean {
        if (word.speaker != previous.speaker) return true
        if (word.start - previous.end >= gapThreshold) return true
        val length = buffer.sumOf { it.text.length }
        return length >= maxChars && SENTENCE_ENDINGS.any { previous.text.endsWith(it) }
    }

    private fun join(words: List<Word>): String =
        words.asSequence()
            .filter { it.kind != "spacing" }
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    private fun finalize(buffer: List<Word>, index: Int) = Segment(
        index = index,
        speaker = buffer.first().speaker,
        start = buffer.first().start,
        end = buffer.last().end,
        text = join(buffer),
        words = buffer.toList(),
    )
}
