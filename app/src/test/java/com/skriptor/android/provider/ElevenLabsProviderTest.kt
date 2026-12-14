package com.skriptor.android.provider

import com.skriptor.android.model.TranscriptionRequest
import com.skriptor.android.model.UNKNOWN_SPEAKER
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ElevenLabsProviderTest {
    @Test
    fun `Wortliste wird geparst, fehlende Felder ergaenzt`() {
        val source = JSONObject(
            """{"words":[
                {"text":"Hallo","start":0.0,"end":0.4,"speaker_id":"speaker_0","logprob":-0.2},
                {"text":" ","type":"spacing","start":0.4,"end":0.4},
                {"text":"Welt","start":0.5},
                {"start":1.0,"end":1.2}
            ]}"""
        )
        val words = ElevenLabsProvider.parseWords(source)
        assertEquals(3, words.size)
        assertEquals("spacing", words[1].kind)
        assertEquals(UNKNOWN_SPEAKER, words[1].speaker)
        assertEquals(0.5, words[2].end, 1e-9)
        assertNull(words[2].confidence)
    }

    @Test
    fun `Fehlermeldungen sind verstaendlich`() {
        assertTrue(ElevenLabsProvider.describeError(401, "").contains("API-Key"))
        assertTrue(ElevenLabsProvider.describeError(429, "").contains("429"))
        val detail = ElevenLabsProvider.describeError(400, """{"detail":{"code":"unsupported_model","message":"nope"}}""")
        assertEquals("ElevenLabs-Fehler 400: unsupported_model nope", detail)
        assertEquals("ElevenLabs-Fehler 500: kaputt", ElevenLabsProvider.describeError(500, "kaputt"))
    }

    @Test
    fun `ohne Key wird nicht gesendet`() {
        val provider = ElevenLabsProvider(apiKey = null)
        val error = runCatching { kotlinx.coroutines.runBlocking { provider.transcribe(File("x.wav"), TranscriptionRequest()) } }.exceptionOrNull()
        assertTrue(error is ConfigException)
    }
}
