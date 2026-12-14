package com.skriptor.android.data

import android.content.Context
import java.io.File

/**
 * Eine Aufnahme, die noch nicht transkribiert wurde.
 * [file] ist die Datei, die transkribiert wird: die fertige `.m4a`, sonst die live geschriebene `.aac`.
 */
data class PendingRecording(
    val id: String,
    val file: File,
    val createdAt: Long,
    val sizeBytes: Long,
)

/**
 * Dauerhafte Ablage frischer Aufnahmen im privaten App-Speicher:
 *   recordings/<id>.aac   live geschrieben (ADTS) — bis zum Abbruchpunkt lesbar
 *   recordings/<id>.m4a   nach sauberem Stopp daraus erzeugt
 *
 * Die Liste der offenen Aufnahmen ist der Ordnerinhalt. Es gibt keinen Zustand,
 * der nur im Arbeitsspeicher lebt: was hier liegt, ueberlebt Absturz, Neustart
 * und das Schliessen der Oberflaeche. Geloescht wird ausschliesslich ueber [delete].
 */
class RecordingStore(private val root: File, legacyDir: File? = null) {

    init {
        root.mkdirs()
        // Halbfertige Remux-Dateien eines abgebrochenen Laufs.
        root.listFiles { f -> f.name.endsWith(TMP_SUFFIX) }?.forEach { it.delete() }
        // Aeltere App-Versionen legten Aufnahmen im Cache ab — dort gehen sie verloren.
        legacyDir?.listFiles { f -> f.isFile && isAudio(f) && f.length() > 0 }?.forEach { old ->
            val target = File(root, old.name)
            if (!target.exists() && !old.renameTo(target)) {
                old.copyTo(target, overwrite = false)
                old.delete()
            }
        }
    }

    /** Zieldatei fuer eine neue Aufnahme. */
    fun newFile(now: Long = System.currentTimeMillis()): File = File(root, "$PREFIX$now.$LIVE_EXT")

    /** Alle offenen Aufnahmen, neueste zuerst. Leere Dateien zaehlen nicht. */
    fun list(): List<PendingRecording> =
        root.listFiles { f -> f.isFile && isAudio(f) && f.length() > 0 }
            .orEmpty()
            .groupBy { it.nameWithoutExtension }
            .map { (id, files) ->
                val best = files.firstOrNull { it.extension == FINAL_EXT } ?: files.first()
                PendingRecording(
                    id = id,
                    file = best,
                    createdAt = id.removePrefix(PREFIX).toLongOrNull() ?: files.minOf { it.lastModified() },
                    sizeBytes = best.length(),
                )
            }
            .sortedByDescending { it.createdAt }

    fun find(id: String): PendingRecording? = list().firstOrNull { it.id == id }

    /** Wohin die `.m4a` zu einer live geschriebenen Datei gehoert. */
    fun finalFileFor(live: File): File = File(root, live.nameWithoutExtension + ".$FINAL_EXT")

    /** Temp-Ziel fuer den Remux — erst nach Erfolg umbenennen. */
    fun tmpFileFor(live: File): File = File(root, live.nameWithoutExtension + ".$FINAL_EXT$TMP_SUFFIX")

    /** Entfernt eine Aufnahme in allen Formaten. Nur auf ausdruecklichen Wunsch aufrufen. */
    fun delete(id: String) {
        root.listFiles { f -> f.nameWithoutExtension == id || f.name.startsWith("$id.") }?.forEach { it.delete() }
    }

    /** Nach dem Verschieben in eine Sitzung: uebrige Formate derselben Aufnahme wegraeumen. */
    fun dropLeftovers(id: String) = delete(id)

    private fun isAudio(f: File) = f.extension == LIVE_EXT || f.extension == FINAL_EXT

    companion object {
        const val PREFIX = "aufnahme_"
        const val LIVE_EXT = "aac"
        const val FINAL_EXT = "m4a"
        const val TMP_SUFFIX = ".tmp"

        fun of(context: Context): RecordingStore =
            RecordingStore(File(context.filesDir, "recordings"), File(context.cacheDir, "recordings"))
    }
}
