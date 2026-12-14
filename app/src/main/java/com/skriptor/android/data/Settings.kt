package com.skriptor.android.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.skriptor.android.BuildConfig
import com.skriptor.android.provider.SummaryProvider

/**
 * Einstellungen der App. Die API-Keys liegen verschluesselt (Android Keystore)
 * und verlassen das Geraet nur in Richtung des jeweiligen Dienstes.
 */
class Settings(context: Context) {
    private val prefs: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context,
            "skriptor_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    var apiKey: String
        get() = prefs.getString(KEY_API, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_API, value.trim()) }

    /** Leer = automatische Spracherkennung. */
    var language: String
        get() = prefs.getString(KEY_LANG, "de").orEmpty()
        set(value) = prefs.edit { putString(KEY_LANG, value) }

    var model: String
        get() = prefs.getString(KEY_MODEL, "scribe_v2").orEmpty()
        set(value) = prefs.edit { putString(KEY_MODEL, value) }

    val hasApiKey: Boolean get() = apiKey.isNotBlank()

    // ── Zusammenfassung (OpenAI-kompatible API) ──────────────────────────

    /** Ohne gespeicherte Adresse gilt die beim Bauen mitgegebene (BuildConfig) — im Quelltext steht keine. */
    var summaryUrl: String
        get() = prefs.getString(KEY_SUMMARY_URL, null)?.ifBlank { null } ?: BuildConfig.SUMMARY_BASE_URL
        set(value) = prefs.edit { putString(KEY_SUMMARY_URL, value.trim()) }

    var summaryModel: String
        get() = prefs.getString(KEY_SUMMARY_MODEL, null)?.ifBlank { null } ?: SummaryProvider.DEFAULT_MODEL
        set(value) = prefs.edit { putString(KEY_SUMMARY_MODEL, value.trim()) }

    /** Debug-Builds bringen den Key aus der lokalen .env mit; Release-Builds nie. */
    var summaryApiKey: String
        get() = prefs.getString(KEY_SUMMARY_API, null) ?: BuildConfig.SUMMARY_API_KEY
        set(value) = prefs.edit { putString(KEY_SUMMARY_API, value.trim()) }

    val hasSummaryKey: Boolean get() = summaryApiKey.isNotBlank()

    /** Zuletzt benutzte Anweisung fuer die freie Auswertung — Vorbelegung beim naechsten Mal. */
    var analysisPrompt: String
        get() = prefs.getString(KEY_ANALYSIS_PROMPT, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_ANALYSIS_PROMPT, value.trim()) }

    private companion object {
        const val KEY_API = "elevenlabs_api_key"
        const val KEY_LANG = "language"
        const val KEY_MODEL = "model"
        const val KEY_SUMMARY_URL = "summary_url"
        const val KEY_SUMMARY_MODEL = "summary_model"
        const val KEY_SUMMARY_API = "summary_api_key"
        const val KEY_ANALYSIS_PROMPT = "analysis_prompt"
    }
}

/** Sprachen, die in der Oberflaeche zur Auswahl stehen. */
val LANGUAGES: List<Pair<String, String>> = listOf(
    "de" to "Deutsch",
    "" to "automatisch",
    "en" to "Englisch",
    "tr" to "Türkisch",
    "ar" to "Arabisch",
    "ru" to "Russisch",
    "pl" to "Polnisch",
    "fr" to "Französisch",
    "es" to "Spanisch",
    "it" to "Italienisch",
)
