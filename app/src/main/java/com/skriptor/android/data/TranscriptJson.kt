package com.skriptor.android.data

import com.skriptor.android.model.Segment
import com.skriptor.android.model.Transcript
import com.skriptor.android.model.Word
import org.json.JSONArray
import org.json.JSONObject

/** Verlustfreie Ablage eines Transkripts als JSON (Woerter + Segmente). */
object TranscriptJson {
    fun encode(t: Transcript): String = JSONObject().apply {
        put("text", t.text)
        put("language", t.language ?: JSONObject.NULL)
        put("language_confidence", t.languageConfidence ?: JSONObject.NULL)
        put("provider", t.provider)
        put("model", t.model)
        put("duration", t.duration ?: JSONObject.NULL)
        put("words", JSONArray().apply { t.words.forEach { put(word(it)) } })
        put("segments", JSONArray().apply {
            t.segments.forEach { seg ->
                put(JSONObject().apply {
                    put("index", seg.index)
                    put("speaker", seg.speaker)
                    put("start", seg.start)
                    put("end", seg.end)
                    put("text", seg.text)
                    put("words", JSONArray().apply { seg.words.forEach { put(word(it)) } })
                })
            }
        })
    }.toString()

    fun decode(json: String): Transcript {
        val o = JSONObject(json)
        val segments = o.getJSONArray("segments")
        return Transcript(
            text = o.optString("text"),
            words = words(o.optJSONArray("words")),
            segments = (0 until segments.length()).map { i ->
                val s = segments.getJSONObject(i)
                Segment(
                    index = s.getInt("index"),
                    speaker = s.getString("speaker"),
                    start = s.getDouble("start"),
                    end = s.getDouble("end"),
                    text = s.getString("text"),
                    words = words(s.optJSONArray("words")),
                )
            },
            language = o.optString("language").ifBlank { null },
            languageConfidence = if (o.isNull("language_confidence")) null else o.optDouble("language_confidence"),
            provider = o.optString("provider"),
            model = o.optString("model"),
            duration = if (o.isNull("duration")) null else o.optDouble("duration"),
        )
    }

    private fun word(w: Word) = JSONObject().apply {
        put("text", w.text)
        put("start", w.start)
        put("end", w.end)
        put("speaker", w.speaker)
        put("kind", w.kind)
        put("confidence", w.confidence ?: JSONObject.NULL)
    }

    private fun words(arr: JSONArray?): List<Word> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val w = arr.getJSONObject(i)
            Word(
                text = w.getString("text"),
                start = w.getDouble("start"),
                end = w.getDouble("end"),
                speaker = w.getString("speaker"),
                kind = w.optString("kind").ifBlank { "word" },
                confidence = if (w.isNull("confidence")) null else w.optDouble("confidence"),
            )
        }
    }
}
