package com.skriptor.android.provider

import com.skriptor.android.data.AnalysisJson
import com.skriptor.android.model.Analysis
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisTest {
    private fun reply(content: String) =
        JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("message", JSONObject().put("content", content)))).toString()

    @Test
    fun `Anfrage traegt Anweisung und Transkript und erzwingt kein JSON`() {
        val body = SummaryProvider.buildAnalysisRequest("modell-x", "Teamrunde", "Nenne alle Einwände.", "[00:01] Anna: Hallo")
        assertEquals("modell-x", body.getString("model"))
        assertFalse("freie Auswertung ist Text, kein JSON-Zwang", body.has("response_format"))
        val messages = body.getJSONArray("messages")
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        val user = messages.getJSONObject(1).getString("content")
        assertTrue(user.startsWith("Anweisung:\nNenne alle Einwände."))
        assertTrue(user.contains("Titel: Teamrunde"))
        assertTrue(user.endsWith("Transkript:\n[00:01] Anna: Hallo"))
    }

    @Test
    fun `Anweisung steht vor dem Transkript`() {
        val user = SummaryProvider.buildAnalysisRequest("m", "t", "FRAGE", "INHALT").getJSONArray("messages").getJSONObject(1).getString("content")
        assertTrue(user.indexOf("FRAGE") < user.indexOf("INHALT"))
    }

    @Test
    fun `Antworttext wird unveraendert uebernommen`() {
        val a = SummaryProvider.parseAnalysis(reply("  Erster Absatz.\n\n- Punkt  "), "Frage", "modell-x", now = 42)
        assertEquals(Analysis("Frage", "Erster Absatz.\n\n- Punkt", "modell-x", 42), a)
    }

    @Test
    fun `leere Antwort ist ein Fehler`() {
        assertThrows(ProviderException::class.java) { SummaryProvider.parseAnalysis(reply("   "), "Frage", "m") }
    }

    @Test
    fun `unerwartete Antwort ist ein Fehler`() {
        assertThrows(ProviderException::class.java) { SummaryProvider.parseAnalysis("{\"oops\":1}", "Frage", "m") }
    }

    @Test
    fun `Auswertung uebersteht Speichern und Laden verlustfrei`() {
        val a = Analysis(prompt = "Wer sagt „nein“?\nUnd warum?", text = "Anna:\n- nein", model = "modell-x", createdAt = 1_761_400_000_000)
        assertEquals(a, AnalysisJson.decode(AnalysisJson.encode(a)))
    }
}
