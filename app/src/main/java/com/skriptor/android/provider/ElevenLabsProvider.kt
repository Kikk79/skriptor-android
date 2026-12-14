package com.skriptor.android.provider

import com.skriptor.android.core.Segments
import com.skriptor.android.model.Transcript
import com.skriptor.android.model.TranscriptionRequest
import com.skriptor.android.model.UNKNOWN_SPEAKER
import com.skriptor.android.model.Word
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)
class ConfigException(message: String) : Exception(message)

/**
 * ElevenLabs Scribe — Transkription mit Sprecherzuordnung.
 * API: POST https://api.elevenlabs.io/v1/speech-to-text
 */
class ElevenLabsProvider(
    private val apiKey: String?,
    preferredModel: String = MODEL_FALLBACKS[0],
    private val client: OkHttpClient = defaultClient(),
    private val apiUrl: String = API_URL,
) {
    val name = "elevenlabs"
    private val model = preferredModel.ifBlank { MODEL_FALLBACKS[0] }

    fun isConfigured(): Boolean = !apiKey.isNullOrBlank()

    private fun candidates(): List<String> = listOf(model) + MODEL_FALLBACKS.filter { it != model }

    suspend fun transcribe(audio: File, request: TranscriptionRequest): Transcript {
        val key = apiKey?.takeIf { it.isNotBlank() }
            ?: throw ConfigException("Kein ElevenLabs-API-Key hinterlegt. Bitte in den Einstellungen eintragen.")
        if (!audio.isFile) throw ProviderException("Audiodatei nicht gefunden: ${audio.name}")

        var lastError: ProviderException? = null
        for (modelId in candidates()) {
            val payload = try {
                post(key, audio, modelId, request)
            } catch (e: ProviderException) {
                // Nur bei abgelehntem Modell weiterprobieren; echte Fehler sofort durchreichen.
                if (!e.message.orEmpty().contains("unsupported_model")) throw e
                lastError = e
                continue
            }
            return toTranscript(payload, modelId)
        }
        throw lastError ?: ProviderException("ElevenLabs hat kein verfuegbares Scribe-Modell akzeptiert.")
    }

    private suspend fun post(key: String, audio: File, modelId: String, request: TranscriptionRequest): JSONObject {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("model_id", modelId)
            .addFormDataPart("diarize", if (request.diarize) "true" else "false")
            .addFormDataPart("timestamps_granularity", "word")
            .addFormDataPart("tag_audio_events", "false")
            .apply {
                request.language?.takeIf { it.isNotBlank() }?.let { addFormDataPart("language_code", it) }
                request.numSpeakers?.let { addFormDataPart("num_speakers", minOf(it, MAX_SPEAKERS).toString()) }
                addFormDataPart("file", audio.name, audio.asRequestBody("application/octet-stream".toMediaType()))
            }
            .build()

        val httpRequest = Request.Builder().url(apiUrl).header("xi-api-key", key).post(body).build()

        val response = try {
            client.newCall(httpRequest).await()
        } catch (e: SocketTimeoutException) {
            throw ProviderException(
                "Zeitueberschreitung bei ElevenLabs. Bei sehr langen Aufnahmen die Datei aufteilen.", e
            )
        } catch (e: IOException) {
            throw ProviderException("Verbindung zu ElevenLabs fehlgeschlagen: ${e.message}", e)
        }

        response.use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code >= 400) throw ProviderException(describeError(resp.code, text))
            return try {
                JSONObject(text)
            } catch (e: Exception) {
                throw ProviderException("ElevenLabs lieferte keine gueltige JSON-Antwort.", e)
            }
        }
    }

    private fun toTranscript(payload: JSONObject, modelId: String): Transcript {
        // Mehrkanal-Antworten kapseln die Transkripte in "transcripts".
        val channels = payload.optJSONArray("transcripts")
        val source = if (channels != null && channels.length() > 0) channels.getJSONObject(0) else payload

        val words = parseWords(source)
        val segments = Segments.buildSegments(words)
        val text = source.optString("text").ifBlank { segments.joinToString(" ") { it.text } }

        return Transcript(
            text = text.trim(),
            words = words,
            segments = segments,
            language = source.optString("language_code").ifBlank { null },
            languageConfidence = if (source.has("language_probability")) source.optDouble("language_probability") else null,
            provider = name,
            model = modelId,
            duration = words.lastOrNull()?.end,
        )
    }

    companion object {
        const val API_URL = "https://api.elevenlabs.io/v1/speech-to-text"
        const val MAX_SPEAKERS = 32
        val MODEL_FALLBACKS = listOf("scribe_v2", "scribe_v1")

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.MINUTES)
            .readTimeout(60, TimeUnit.MINUTES)
            .build()

        /** Uebersetzt die Scribe-Wortliste in interne [Word]-Objekte. */
        fun parseWords(source: JSONObject): List<Word> {
            val raw = source.optJSONArray("words") ?: return emptyList()
            val words = ArrayList<Word>(raw.length())
            for (i in 0 until raw.length()) {
                val item = raw.optJSONObject(i) ?: continue
                if (!item.has("text") || item.isNull("text")) continue
                val start = if (item.isNull("start")) 0.0 else item.optDouble("start", 0.0)
                val end = if (item.isNull("end")) start else item.optDouble("end", start)
                words += Word(
                    text = item.getString("text"),
                    start = start,
                    end = end,
                    speaker = item.optString("speaker_id").ifBlank { UNKNOWN_SPEAKER },
                    kind = item.optString("type").ifBlank { "word" },
                    confidence = if (item.has("logprob") && !item.isNull("logprob")) item.optDouble("logprob") else null,
                )
            }
            return words
        }

        fun describeError(code: Int, body: String): String {
            if (code == 401) return "ElevenLabs lehnt den API-Key ab (401). Bitte den Key in den Einstellungen pruefen."
            if (code == 429) return "ElevenLabs-Kontingent erschoepft oder Rate-Limit erreicht (429)."
            val detail = try {
                JSONObject(body).opt("detail")
            } catch (_: Exception) {
                null
            }
            if (detail is JSONObject) {
                return "ElevenLabs-Fehler $code: ${detail.optString("code")} ${detail.optString("message")}".trim()
            }
            return "ElevenLabs-Fehler $code: ${(detail?.toString() ?: body).take(400)}"
        }
    }
}
