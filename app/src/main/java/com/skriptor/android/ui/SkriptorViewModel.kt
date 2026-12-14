package com.skriptor.android.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.skriptor.android.audio.AudioRemux
import com.skriptor.android.data.PendingRecording
import com.skriptor.android.data.RecordingStore
import com.skriptor.android.data.SessionDetail
import com.skriptor.android.data.SessionMeta
import com.skriptor.android.data.SessionStore
import com.skriptor.android.data.Settings
import com.skriptor.android.service.JobBus
import com.skriptor.android.service.JobState
import com.skriptor.android.service.RecordingBus
import com.skriptor.android.service.RecordingService
import com.skriptor.android.service.RecordingState
import com.skriptor.android.service.TranscriptionService
import com.skriptor.android.service.analyzeSession
import com.skriptor.android.service.summarizeSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Verbindungsdaten fuer die Zusammenfassung, wie in den Einstellungen bearbeitet. */
data class SummaryConfig(val url: String, val model: String, val apiKey: String)

/** Eine ausgewaehlte, noch nicht gestartete Quelle (Datei oder frische Aufnahme). */
data class PendingSource(val name: String, val uri: Uri? = null, val file: File? = null)

data class UiState(
    val sessions: List<SessionMeta> = emptyList(),
    /** Aufnahmen, die noch nicht transkribiert wurden — der Inhalt des Aufnahme-Ordners. */
    val recordings: List<PendingRecording> = emptyList(),
    val hasApiKey: Boolean = false,
    val hasSummaryKey: Boolean = false,
    val defaultLanguage: String = "de",
    val job: JobState = JobState.Idle,
    val recording: RecordingState = RecordingState.Idle,
    /** Sitzung, deren Zusammenfassung gerade von Hand erzeugt wird. */
    val summarizingId: String? = null,
    val summaryError: String? = null,
    /** Sitzung, deren freie Auswertung gerade laeuft. */
    val analyzingId: String? = null,
    val analysisError: String? = null,
    /** Zuletzt benutzte Anweisung — Vorbelegung fuer die naechste Auswertung. */
    val analysisPrompt: String = "",
    val pending: PendingSource? = null,
    val detail: SessionDetail? = null,
    /** Einmaliges Navigationsziel nach erfolgreicher Transkription. */
    val openSessionId: String? = null,
    val toast: String? = null,
)

class SkriptorViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SessionStore(app)
    private val settings = Settings(app)
    private val recordings = RecordingStore.of(app)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        refresh()
        // Der Service meldet Fortschritt und Ergebnis ueber den JobBus.
        viewModelScope.launch {
            JobBus.state.collect { job ->
                when (job) {
                    is JobState.Done -> {
                        JobBus.clear()
                        _state.update {
                            it.copy(job = JobState.Idle, sessions = store.list(), recordings = recordings.list(), openSessionId = job.sessionId)
                        }
                    }
                    // Fehlgeschlagen oder abgebrochen: die Aufnahme liegt weiter im Ordner und gehoert wieder in die Liste.
                    is JobState.Running -> _state.update { it.copy(job = job) }
                    else -> _state.update { it.copy(job = job, recordings = recordings.list()) }
                }
            }
        }
        // Die Aufnahme laeuft im RecordingService; fertige Dateien werden hier uebernommen.
        viewModelScope.launch {
            RecordingBus.state.collect { rec ->
                if (rec is RecordingState.Finished) {
                    recordingFinished(rec.file)
                    RecordingBus.clear()
                } else {
                    _state.update { it.copy(recording = rec) }
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            val sessions = store.list()
            val open = recordings.list()
            _state.update {
                it.copy(
                    sessions = sessions,
                    recordings = open,
                    hasApiKey = settings.hasApiKey,
                    hasSummaryKey = settings.hasSummaryKey,
                    defaultLanguage = settings.language,
                    analysisPrompt = settings.analysisPrompt,
                )
            }
        }
    }

    // ── Quelle waehlen ────────────────────────────────────────────────────

    fun pickFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val name = store.displayName(uri)
            _state.update { it.copy(pending = PendingSource(name = name, uri = uri)) }
        }
    }

    // ── Aufnahme ──────────────────────────────────────────────────────────

    fun startRecording() {
        dismissRecordingError() // alte Fehlermeldung weg — eine unabgeholte Aufnahme bleibt
        try {
            RecordingService.start(getApplication())
        } catch (e: Exception) {
            // z. B. ForegroundServiceStartNotAllowedException, wenn die App nicht im Vordergrund ist
            RecordingBus.set(RecordingState.Failed("Aufnahme konnte nicht gestartet werden: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    fun stopRecording() {
        RecordingService.stop(getApplication())
    }

    fun discardRecording() {
        RecordingService.discard(getApplication())
    }

    fun dismissRecordingError() {
        if (RecordingBus.state.value is RecordingState.Failed) RecordingBus.clear()
    }

    fun recordingFinished(file: File) {
        _state.update { it.copy(pending = PendingSource(name = file.name, file = file), recordings = recordings.list()) }
    }

    /** Schliesst nur die Auswahl. Die Aufnahme bleibt in der Liste — entfernt wird sie allein ueber [deleteRecording]. */
    fun clearPending() {
        _state.update { it.copy(pending = null) }
    }

    /** Eine liegengebliebene Aufnahme aus der Liste zur Transkription vorschlagen. */
    fun transcribeRecording(recording: PendingRecording) {
        _state.update { it.copy(pending = PendingSource(name = recording.file.name, file = recording.file)) }
    }

    fun deleteRecording(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            recordings.delete(id)
            _state.update { it.copy(recordings = recordings.list()) }
        }
    }

    // ── Transkription ─────────────────────────────────────────────────────

    fun startTranscription(title: String, numSpeakers: Int?, language: String) {
        val source = _state.value.pending ?: return
        val cleanTitle = title.trim().ifBlank { source.name.substringBeforeLast('.') }
        _state.update { it.copy(pending = null) }
        JobBus.set(JobState.Running(cleanTitle, "Datei wird vorbereitet …"))

        viewModelScope.launch(Dispatchers.IO) {
            try {
                when {
                    source.uri != null -> {
                        val (id, audio) = store.importAudio(source.uri, source.name)
                        // Ab hier laeuft der Auftrag im Foreground-Service weiter.
                        TranscriptionService.start(getApplication(), id, audio, cleanTitle, language, numSpeakers)
                    }
                    source.file != null -> {
                        if (!source.file.isFile) error("Die Aufnahme wurde nicht gefunden.")
                        // Nach einem Absturz liegt nur die .aac vor: jetzt nachtraeglich umpacken, sonst die .aac selbst senden.
                        val audio = AudioRemux.toM4a(recordings, source.file) ?: source.file
                        TranscriptionService.start(getApplication(), store.newId(), audio, cleanTitle, language, numSpeakers, isRecording = true)
                    }
                    else -> error("Keine Quelle.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                JobBus.set(JobState.Failed(cleanTitle, "Datei konnte nicht uebernommen werden: ${e.message}"))
            }
        }
    }

    fun cancelTranscription() {
        TranscriptionService.cancel(getApplication())
    }

    fun dismissFailure() {
        JobBus.clear()
    }

    /** Aus der Benachrichtigung heraus direkt eine Sitzung oeffnen. */
    fun requestOpen(id: String) {
        _state.update { it.copy(openSessionId = id) }
    }

    fun consumeNavigation() {
        _state.update { it.copy(openSessionId = null) }
    }

    // ── Sitzungen ─────────────────────────────────────────────────────────

    fun open(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val detail = store.load(id)
            _state.update { it.copy(detail = detail) }
        }
    }

    fun closeDetail() {
        _state.update { it.copy(detail = null, summaryError = null, analysisError = null) }
    }

    // ── Zusammenfassung ───────────────────────────────────────────────────

    fun generateSummary(id: String) {
        if (_state.value.summarizingId != null) return
        _state.update { it.copy(summarizingId = id, summaryError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val summary = summarizeSession(store, settings, id)
                _state.update { s ->
                    val detail = s.detail?.takeIf { it.meta.id == id }?.copy(summary = summary) ?: s.detail
                    s.copy(summarizingId = null, detail = detail)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(summarizingId = null, summaryError = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    // ── Freie Auswertung ──────────────────────────────────────────────────

    fun generateAnalysis(id: String, prompt: String) {
        if (_state.value.analyzingId != null || prompt.isBlank()) return
        _state.update { it.copy(analyzingId = id, analysisError = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val analysis = analyzeSession(store, settings, id, prompt)
                _state.update { s ->
                    val detail = s.detail?.takeIf { it.meta.id == id }?.copy(analysis = analysis) ?: s.detail
                    s.copy(analyzingId = null, detail = detail, analysisPrompt = analysis.prompt)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(analyzingId = null, analysisError = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    fun renameSpeaker(id: String, speaker: String, name: String) {
        val detail = _state.value.detail ?: return
        val trimmed = name.trim()
        val names = detail.meta.speakerNames.toMutableMap()
        if (trimmed.isEmpty() || trimmed == speaker) names.remove(speaker) else names[speaker] = trimmed
        val updated = detail.copy(meta = detail.meta.copy(speakerNames = names))
        _state.update { it.copy(detail = updated) }
        viewModelScope.launch(Dispatchers.IO) {
            store.updateSpeakerNames(id, names)
            _state.update { it.copy(sessions = store.list()) }
        }
    }

    fun renameSession(id: String, title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        _state.value.detail?.let { d ->
            if (d.meta.id == id) _state.update { it.copy(detail = d.copy(meta = d.meta.copy(title = clean))) }
        }
        viewModelScope.launch(Dispatchers.IO) {
            store.rename(id, clean)
            _state.update { it.copy(sessions = store.list()) }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            store.delete(id)
            _state.update { it.copy(sessions = store.list(), detail = it.detail?.takeIf { d -> d.meta.id != id }) }
        }
    }

    fun audioFile(meta: SessionMeta): File = store.audioFile(meta)

    // ── Einstellungen ─────────────────────────────────────────────────────

    suspend fun apiKey(): String = withContext(Dispatchers.IO) { settings.apiKey }

    suspend fun summaryConfig(): SummaryConfig = withContext(Dispatchers.IO) {
        SummaryConfig(settings.summaryUrl, settings.summaryModel, settings.summaryApiKey)
    }

    fun saveSettings(apiKey: String, language: String, summary: SummaryConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            settings.apiKey = apiKey
            settings.language = language
            settings.summaryUrl = summary.url
            settings.summaryModel = summary.model
            settings.summaryApiKey = summary.apiKey
            _state.update {
                it.copy(
                    hasApiKey = settings.hasApiKey,
                    hasSummaryKey = settings.hasSummaryKey,
                    defaultLanguage = language,
                    toast = "Einstellungen gespeichert",
                )
            }
        }
    }

    fun showToast(message: String) {
        _state.update { it.copy(toast = message) }
    }

    fun consumeToast() {
        _state.update { it.copy(toast = null) }
    }

    /** Export in den Cache schreiben — der Aufrufer teilt die Datei per FileProvider. */
    suspend fun writeExport(detail: SessionDetail, fmt: String): File = withContext(Dispatchers.IO) {
        val format = com.skriptor.android.core.Exporters.FORMATS.first { it.id == fmt }
        val renamed = detail.transcript.withSegments(
            com.skriptor.android.core.Segments.renameSpeakers(
                detail.transcript.segments,
                detail.transcript.speakers.associateWith {
                    com.skriptor.android.core.SpeakerLabels.displayName(it, detail.meta.speakerNames)
                },
            )
        )
        val dir = File(getApplication<Application>().cacheDir, "exports").apply { mkdirs() }
        val safe = detail.meta.title.replace(Regex("[^\\w.\\- ]+"), "_").trim().ifBlank { "transkript" }.take(80)
        File(dir, "$safe.${format.id}").apply { writeText(format.render(renamed)) }
    }
}
