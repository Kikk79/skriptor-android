package com.skriptor.android.data

import com.skriptor.android.model.ActionItem
import com.skriptor.android.model.Summary
import org.junit.Assert.assertEquals
import org.junit.Test

class SummaryJsonTest {
    @Test
    fun `Zusammenfassung uebersteht Speichern und Laden verlustfrei`() {
        val summary = Summary(
            keyTopics = listOf("Thema"),
            decisions = listOf("Entscheidung"),
            actionItems = listOf(ActionItem("Aufgabe", "Anna", "Freitag"), ActionItem("Ohne Details")),
            keyPoints = listOf("Punkt"),
            openQuestions = emptyList(),
            model = "gpt-x",
            createdAt = 1_761_400_000_000,
        )
        assertEquals(summary, SummaryJson.decode(SummaryJson.encode(summary)))
    }
}
