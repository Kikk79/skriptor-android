package com.skriptor.android.data

import com.skriptor.android.model.ActionItem
import com.skriptor.android.model.Analysis
import com.skriptor.android.model.Summary
import org.json.JSONArray
import org.json.JSONObject

/** Ablage einer freien Auswertung als JSON (analysis.json neben dem Transkript). */
object AnalysisJson {
    fun encode(a: Analysis): String = JSONObject().apply {
        put("prompt", a.prompt)
        put("text", a.text)
        put("model", a.model)
        put("created_at", a.createdAt)
    }.toString()

    fun decode(json: String): Analysis {
        val o = JSONObject(json)
        return Analysis(
            prompt = o.getString("prompt"),
            text = o.getString("text"),
            model = o.optString("model"),
            createdAt = o.optLong("created_at"),
        )
    }
}

/** Ablage einer Zusammenfassung als JSON (summary.json neben dem Transkript). */
object SummaryJson {
    fun encode(s: Summary): String = JSONObject().apply {
        put("key_topics", JSONArray(s.keyTopics))
        put("decisions", JSONArray(s.decisions))
        put("action_items", JSONArray().apply {
            s.actionItems.forEach { a ->
                put(JSONObject().apply {
                    put("task", a.task)
                    put("owner", a.owner ?: JSONObject.NULL)
                    put("due", a.due ?: JSONObject.NULL)
                })
            }
        })
        put("key_points", JSONArray(s.keyPoints))
        put("open_questions", JSONArray(s.openQuestions))
        put("model", s.model)
        put("created_at", s.createdAt)
    }.toString()

    fun decode(json: String): Summary {
        val o = JSONObject(json)
        val items = o.optJSONArray("action_items") ?: JSONArray()
        return Summary(
            keyTopics = strings(o.optJSONArray("key_topics")),
            decisions = strings(o.optJSONArray("decisions")),
            actionItems = (0 until items.length()).map { i ->
                val a = items.getJSONObject(i)
                ActionItem(
                    task = a.getString("task"),
                    owner = if (a.isNull("owner")) null else a.optString("owner"),
                    due = if (a.isNull("due")) null else a.optString("due"),
                )
            },
            keyPoints = strings(o.optJSONArray("key_points")),
            openQuestions = strings(o.optJSONArray("open_questions")),
            model = o.optString("model"),
            createdAt = o.optLong("created_at"),
        )
    }

    private fun strings(arr: JSONArray?): List<String> =
        if (arr == null) emptyList() else (0 until arr.length()).map { arr.getString(it) }
}
