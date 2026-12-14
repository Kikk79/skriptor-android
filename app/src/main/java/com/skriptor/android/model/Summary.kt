package com.skriptor.android.model

/** Eine Aufgabe aus dem Gespraech — Verantwortliche und Frist nur, wenn genannt. */
data class ActionItem(
    val task: String,
    val owner: String? = null,
    val due: String? = null,
)

/** Freie Auswertung eines Transkripts nach einer eigenen Anweisung. */
data class Analysis(
    val prompt: String,
    val text: String,
    val model: String = "",
    val createdAt: Long = 0,
)

/** Strukturierte Zusammenfassung eines Transkripts, erzeugt von einem Sprachmodell. */
data class Summary(
    val keyTopics: List<String> = emptyList(),
    val decisions: List<String> = emptyList(),
    val actionItems: List<ActionItem> = emptyList(),
    val keyPoints: List<String> = emptyList(),
    val openQuestions: List<String> = emptyList(),
    val model: String = "",
    val createdAt: Long = 0,
) {
    val isEmpty: Boolean
        get() = keyTopics.isEmpty() && decisions.isEmpty() && actionItems.isEmpty() &&
            keyPoints.isEmpty() && openQuestions.isEmpty()
}
