package com.skriptor.android.service

import com.skriptor.android.data.SessionStore
import com.skriptor.android.data.Settings
import com.skriptor.android.model.Analysis
import com.skriptor.android.model.Summary
import com.skriptor.android.provider.ProviderException
import com.skriptor.android.provider.SummaryProvider

/** Erzeugt die Zusammenfassung einer gespeicherten Sitzung und legt sie ab. */
suspend fun summarizeSession(store: SessionStore, settings: Settings, sessionId: String): Summary {
    val detail = store.load(sessionId) ?: throw ProviderException("Sitzung nicht gefunden.")
    val provider = SummaryProvider(settings.summaryApiKey, settings.summaryUrl, settings.summaryModel)
    val summary = provider.summarize(detail.transcript, detail.meta.speakerNames, detail.meta.title)
    store.saveSummary(sessionId, summary)
    return summary
}

/** Wertet eine gespeicherte Sitzung nach einer freien Anweisung aus und legt das Ergebnis ab. */
suspend fun analyzeSession(store: SessionStore, settings: Settings, sessionId: String, prompt: String): Analysis {
    val detail = store.load(sessionId) ?: throw ProviderException("Sitzung nicht gefunden.")
    val provider = SummaryProvider(settings.summaryApiKey, settings.summaryUrl, settings.summaryModel)
    val analysis = provider.analyze(detail.transcript, detail.meta.speakerNames, detail.meta.title, prompt)
    store.saveAnalysis(sessionId, analysis)
    settings.analysisPrompt = analysis.prompt
    return analysis
}
