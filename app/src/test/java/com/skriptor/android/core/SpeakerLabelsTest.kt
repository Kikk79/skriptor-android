package com.skriptor.android.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeakerLabelsTest {
    @Test
    fun `technische IDs werden zu Stimme N`() {
        assertEquals("Stimme 1", SpeakerLabels.defaultLabel("speaker_0"))
        assertEquals("Stimme 12", SpeakerLabels.defaultLabel("SPEAKER-11"))
        assertEquals("unbekannt", SpeakerLabels.defaultLabel("unbekannt"))
    }

    @Test
    fun `Klarname hat Vorrang`() {
        assertEquals("Anna", SpeakerLabels.displayName("speaker_0", mapOf("speaker_0" to "Anna")))
        assertEquals("Stimme 1", SpeakerLabels.displayName("speaker_0", mapOf("speaker_0" to " ")))
    }

    @Test
    fun `Standard-Labels im Text werden durch Klarnamen ersetzt`() {
        val names = mapOf("speaker_0" to "Anna", "speaker_9" to "Ben", "speaker_1" to " ")
        assertEquals(
            "Anna fragt, Ben antwortet, Stimme 2 schweigt.",
            SpeakerLabels.applyNames("Stimme 1 fragt, Stimme 10 antwortet, Stimme 2 schweigt.", names),
        )
    }
}
