package com.skriptor.android.provider

import com.skriptor.android.model.ActionItem
import com.skriptor.android.model.Segment
import com.skriptor.android.model.Transcript
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryProviderTest {
    private val transcript = Transcript(
        text = "",
        words = emptyList(),
        segments = listOf(
            Segment(0, "speaker_0", 0.0, 2.0, "Wir starten am Montag."),
            Segment(1, "speaker_1", 65.0, 67.0, "Ich schreibe das Angebot."),
        ),
    )

    @Test
    fun `Transkript wird mit Zeitmarke und Namen formatiert`() {
        val text = SummaryProvider.formatTranscript(transcript, mapOf("speaker_1" to "Anna"))
        assertEquals("[00:00] Stimme 1: Wir starten am Montag.\n[01:05] Anna: Ich schreibe das Angebot.", text)
    }

    @Test
    fun `Anfrage verlangt JSON und enthaelt Titel und Transkript`() {
        val body = SummaryProvider.buildRequest("gpt-x", "Kickoff", "[00:00] Stimme 1: Hallo")
        assertEquals("gpt-x", body.getString("model"))
        assertEquals("json_object", body.getJSONObject("response_format").getString("type"))
        val user = body.getJSONArray("messages").getJSONObject(1).getString("content")
        assertTrue(user.contains("Titel: Kickoff"))
        assertTrue(user.contains("Stimme 1: Hallo"))
    }

    @Test
    fun `Antwort wird vollstaendig geparst`() {
        val content = """
            {"key_topics":["Projektstart"],"decisions":["Start am Montag"],
             "action_items":[{"task":"Angebot schreiben","owner":"Anna","due":"Freitag"},{"task":"Raum buchen","owner":null,"due":null}],
             "key_points":["Budget steht"],"open_questions":["Wer moderiert?"]}
        """.trimIndent()
        val body = JSONObject().put("choices", org.json.JSONArray().put(
            JSONObject().put("message", JSONObject().put("role", "assistant").put("content", content))
        )).toString()

        val summary = SummaryProvider.parseResponse(body, "gpt-x", now = 42)
        assertEquals(listOf("Projektstart"), summary.keyTopics)
        assertEquals(listOf("Start am Montag"), summary.decisions)
        assertEquals(listOf(ActionItem("Angebot schreiben", "Anna", "Freitag"), ActionItem("Raum buchen")), summary.actionItems)
        assertEquals(listOf("Budget steht"), summary.keyPoints)
        assertEquals(listOf("Wer moderiert?"), summary.openQuestions)
        assertEquals("gpt-x", summary.model)
        assertEquals(42L, summary.createdAt)
    }

    @Test
    fun `Code-Fences, fehlende Listen und Aufgaben als Text werden toleriert`() {
        val content = "Hier:\n```json\n{\"key_topics\":[\"A\", \"\"],\"action_items\":[\"Nur Text\"]}\n```"
        val summary = SummaryProvider.parseSummary(content, "m")
        assertEquals(listOf("A"), summary.keyTopics)
        assertEquals(listOf(ActionItem("Nur Text")), summary.actionItems)
        assertTrue(summary.decisions.isEmpty())
        assertTrue(summary.openQuestions.isEmpty())
    }

    @Test
    fun `kaputte Antworten ergeben verstaendliche Fehler`() {
        val noJson = runCatching { SummaryProvider.parseSummary("Tut mir leid.", "m") }.exceptionOrNull()
        assertTrue(noJson is ProviderException)
        val noChoices = runCatching { SummaryProvider.parseResponse("{}", "m") }.exceptionOrNull()
        assertTrue(noChoices is ProviderException)
    }

    @Test
    fun `Fehlermeldungen sind verstaendlich`() {
        assertTrue(SummaryProvider.describeError(401, "").contains("API-Key"))
        assertTrue(SummaryProvider.describeError(404, "").contains("Modell"))
        assertEquals(
            "Fehler beim Zusammenfassen (400): model not found",
            SummaryProvider.describeError(400, """{"error":{"message":"model not found"}}"""),
        )
        assertEquals("Fehler beim Zusammenfassen (500): kaputt", SummaryProvider.describeError(500, "kaputt"))
    }

    @Test
    fun `ohne Key wird nicht gesendet`() {
        val provider = SummaryProvider(apiKey = "", baseUrl = "https://example.invalid/v1", model = "m")
        val error = runCatching { runBlocking { provider.summarize(transcript, emptyMap(), "T") } }.exceptionOrNull()
        assertTrue(error is ConfigException)
    }

    @Test
    fun `unverschluesselte Adresse wird abgelehnt`() {
        val provider = SummaryProvider(apiKey = "k", baseUrl = "http://example.invalid/v1", model = "m")
        val error = runCatching { runBlocking { provider.summarize(transcript, emptyMap(), "T") } }.exceptionOrNull()
        assertTrue(error is ConfigException)
    }
}
