package com.skriptor.android.model

/**
 * Unveraenderliche Datenstrukturen fuer Transkripte.
 *
 * Die Kette ist immer dieselbe: der Provider liefert [Word]-Objekte,
 * [com.skriptor.android.core.Segments] gruppiert sie zu [Segment]-Bloecken,
 * die Exporter rendern daraus Text.
 */

/** Label fuer Woerter, denen der Dienst keinen Sprecher zuordnen konnte. */
const val UNKNOWN_SPEAKER = "unbekannt"

data class Word(
    val text: String,
    val start: Double,
    val end: Double,
    val speaker: String = UNKNOWN_SPEAKER,
    val kind: String = "word", // word | spacing | audio_event
    val confidence: Double? = null,
)

/** Ein zusammenhaengender Redebeitrag genau eines Sprechers. */
data class Segment(
    val index: Int,
    val speaker: String,
    val start: Double,
    val end: Double,
    val text: String,
    val words: List<Word> = emptyList(),
) {
    val duration: Double get() = maxOf(0.0, end - start)
}

/** Vollstaendiges Ergebnis eines Transkriptionslaufs. */
data class Transcript(
    val text: String,
    val words: List<Word>,
    val segments: List<Segment>,
    val language: String? = null,
    val languageConfidence: Double? = null,
    val provider: String = "",
    val model: String = "",
    val duration: Double? = null,
) {
    /** Alle vorkommenden Sprecher-IDs in Reihenfolge des ersten Auftretens. */
    val speakers: List<String> get() = segments.map { it.speaker }.distinct()

    fun withSegments(segments: List<Segment>): Transcript = copy(segments = segments)
}

/** Auftrag an einen Provider. */
data class TranscriptionRequest(
    val language: String? = null,
    val numSpeakers: Int? = null,
    val diarize: Boolean = true,
)
