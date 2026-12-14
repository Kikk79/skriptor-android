package com.skriptor.android.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.skriptor.android.model.Analysis
import com.skriptor.android.model.Summary
import com.skriptor.android.model.Transcript
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Kopfdaten einer gespeicherten Sitzung — reicht fuer die Liste. */
data class SessionMeta(
    val id: String,
    val title: String,
    val createdAt: Long,
    val duration: Double?,
    val language: String?,
    val model: String,
    val speakerCount: Int,
    val speakerNames: Map<String, String>,
    val audioFile: String,
)

data class SessionDetail(
    val meta: SessionMeta,
    val transcript: Transcript,
    val summary: Summary? = null,
    val analysis: Analysis? = null,
)

/**
 * Ablage der Sitzungen im privaten App-Speicher:
 *   sessions/<id>/audio.<ext>      Originalaufnahme (fuer die Wiedergabe)
 *   sessions/<id>/meta.json        Kopfdaten und Sprechernamen
 *   sessions/<id>/transcript.json  Woerter und Segmente
 *   sessions/<id>/summary.json     Zusammenfassung (optional)
 *   sessions/<id>/analysis.json    freie Auswertung samt Anweisung (optional)
 */
class SessionStore(private val context: Context) {
    private val root = File(context.filesDir, "sessions").apply { mkdirs() }

    fun list(): List<SessionMeta> =
        root.listFiles { f -> f.isDirectory }
            .orEmpty()
            .mapNotNull { readMeta(it) }
            .sortedByDescending { it.createdAt }

    fun load(id: String): SessionDetail? {
        val dir = dirOf(id)
        val meta = readMeta(dir) ?: return null
        val transcriptFile = File(dir, TRANSCRIPT_FILE)
        if (!transcriptFile.isFile) return null
        return try {
            SessionDetail(meta, TranscriptJson.decode(transcriptFile.readText()), loadSummary(dir), loadAnalysis(dir))
        } catch (_: Exception) {
            null // beschaedigtes Transkript (z. B. Prozess mitten im Schreiben beendet)
        }
    }

    private fun loadSummary(dir: File): Summary? {
        val file = File(dir, SUMMARY_FILE)
        if (!file.isFile) return null
        return try {
            SummaryJson.decode(file.readText())
        } catch (_: Exception) {
            null // beschaedigt: lieber neu erzeugen lassen als das Protokoll zu blockieren
        }
    }

    private fun loadAnalysis(dir: File): Analysis? {
        val file = File(dir, ANALYSIS_FILE)
        if (!file.isFile) return null
        return try {
            AnalysisJson.decode(file.readText())
        } catch (_: Exception) {
            null // beschaedigt: neu auswerten lassen
        }
    }

    fun saveAnalysis(id: String, analysis: Analysis) {
        writeAtomic(File(dirOf(id), ANALYSIS_FILE), AnalysisJson.encode(analysis))
    }

    fun saveSummary(id: String, summary: Summary) {
        writeAtomic(File(dirOf(id), SUMMARY_FILE), SummaryJson.encode(summary))
    }

    fun audioFile(meta: SessionMeta): File = File(dirOf(meta.id), meta.audioFile)

    /** Legt eine neue Sitzung an und kopiert die Quelle hinein. Liefert die Zieldatei. */
    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(12)

    fun importAudio(source: Uri, displayName: String): Pair<String, File> {
        val id = newId()
        val dir = dirOf(id).apply { mkdirs() }
        val target = File(dir, "audio" + extensionOf(displayName))
        context.contentResolver.openInputStream(source)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output, 1024 * 1024) }
        } ?: throw IllegalStateException("Datei konnte nicht gelesen werden.")
        if (target.length() == 0L) {
            dir.deleteRecursively()
            throw IllegalStateException("Die ausgewaehlte Datei ist leer.")
        }
        return id to target
    }

    /**
     * Kopiert eine fertige Aufnahme in die Sitzung [id]. Bewusst eine Kopie: das Original
     * bleibt liegen, bis das Protokoll gespeichert ist — erst dann raeumt der Aufrufer es weg.
     */
    fun adoptRecording(id: String, file: File): File {
        val dir = dirOf(id).apply { mkdirs() }
        val target = File(dir, "audio" + extensionOf(file.name))
        file.copyTo(target, overwrite = true)
        return target
    }

    fun save(id: String, title: String, transcript: Transcript, audio: File): SessionMeta {
        val dir = dirOf(id)
        writeAtomic(File(dir, TRANSCRIPT_FILE), TranscriptJson.encode(transcript))
        val meta = SessionMeta(
            id = id,
            title = title,
            createdAt = System.currentTimeMillis(),
            duration = transcript.duration,
            language = transcript.language,
            model = transcript.model,
            speakerCount = transcript.speakers.size,
            speakerNames = emptyMap(),
            audioFile = audio.name,
        )
        writeMeta(meta)
        return meta
    }

    fun updateSpeakerNames(id: String, names: Map<String, String>) {
        val meta = readMeta(dirOf(id)) ?: return
        writeMeta(meta.copy(speakerNames = names))
    }

    fun rename(id: String, title: String) {
        val meta = readMeta(dirOf(id)) ?: return
        writeMeta(meta.copy(title = title))
    }

    fun delete(id: String) {
        dirOf(id).deleteRecursively()
    }

    /** Raeumt Sitzungsordner ohne fertiges Transkript weg (abgebrochene Laeufe). */
    fun discard(id: String) {
        val dir = dirOf(id)
        if (!File(dir, META_FILE).exists()) dir.deleteRecursively()
    }

    fun displayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.let { return it }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "aufnahme"
    }

    private fun dirOf(id: String) = File(root, id.filter { it.isLetterOrDigit() })

    private fun extensionOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }
        return if (ext.isEmpty() || ext.length > 5) "" else ".$ext"
    }

    private fun readMeta(dir: File): SessionMeta? {
        val file = File(dir, META_FILE)
        if (!file.isFile) return null
        return try {
            val o = JSONObject(file.readText())
            val names = o.optJSONObject("speaker_names")
            SessionMeta(
                id = o.getString("id"),
                title = o.getString("title"),
                createdAt = o.getLong("created_at"),
                duration = if (o.isNull("duration")) null else o.optDouble("duration"),
                language = o.optString("language").ifBlank { null },
                model = o.optString("model"),
                speakerCount = o.optInt("speaker_count"),
                speakerNames = names?.keys()?.asSequence()?.associateWith { names.getString(it) }.orEmpty(),
                audioFile = o.optString("audio_file"),
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun writeMeta(meta: SessionMeta) {
        val o = JSONObject().apply {
            put("id", meta.id)
            put("title", meta.title)
            put("created_at", meta.createdAt)
            put("duration", meta.duration ?: JSONObject.NULL)
            put("language", meta.language ?: JSONObject.NULL)
            put("model", meta.model)
            put("speaker_count", meta.speakerCount)
            put("speaker_names", JSONObject(meta.speakerNames))
            put("audio_file", meta.audioFile)
        }
        writeAtomic(File(dirOf(meta.id), META_FILE), o.toString())
    }

    /** Erst in eine Temp-Datei, dann umbenennen — nie eine halb geschriebene Datei. */
    private fun writeAtomic(target: File, content: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    private companion object {
        const val META_FILE = "meta.json"
        const val TRANSCRIPT_FILE = "transcript.json"
        const val SUMMARY_FILE = "summary.json"
        const val ANALYSIS_FILE = "analysis.json"
    }
}
