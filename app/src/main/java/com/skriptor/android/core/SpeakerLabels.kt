package com.skriptor.android.core

/** Anzeige-Helfer fuer technische Sprecher-IDs wie "speaker_0". */
object SpeakerLabels {
    private val ID_PATTERN = Regex("^speaker[_-]?(\\d+)$", RegexOption.IGNORE_CASE)

    /** "speaker_0" wird zu "Stimme 1"; alles andere bleibt unveraendert. */
    fun defaultLabel(speaker: String): String {
        val match = ID_PATTERN.find(speaker) ?: return speaker
        return "Stimme ${match.groupValues[1].toInt() + 1}"
    }

    /** Klarname aus der Zuordnung, sonst Standard-Label. */
    fun displayName(speaker: String, names: Map<String, String>): String =
        names[speaker]?.takeIf { it.isNotBlank() } ?: defaultLabel(speaker)

    /**
     * Ersetzt Standard-Labels ("Stimme 1") in freiem Text durch inzwischen vergebene
     * Klarnamen — so passt eine fruehere Zusammenfassung zu spaeteren Umbenennungen.
     */
    fun applyNames(text: String, names: Map<String, String>): String =
        names.entries.fold(text) { acc, (speaker, name) ->
            val label = defaultLabel(speaker)
            if (name.isBlank() || label == speaker) acc
            else acc.replace(Regex(Regex.escape(label) + "(?!\\d)"), Regex.escapeReplacement(name))
        }
}
