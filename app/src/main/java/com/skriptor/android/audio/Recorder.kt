package com.skriptor.android.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Duenne Huelle um MediaRecorder: nimmt AAC als ADTS-Strom auf.
 * Anders als ein m4a-Container braucht ADTS keinen Abschluss beim Stopp —
 * reisst der Prozess mitten in der Aufnahme ab, bleibt die Datei bis dorthin lesbar.
 */
class Recorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    var outputFile: File? = null
        private set

    val isRecording: Boolean get() = recorder != null

    /** Nimmt in [file] auf. Der Aufrufer bestimmt den Ort — dauerhafter Speicher, nie der Cache. */
    fun start(file: File): File {
        stop()
        file.parentFile?.mkdirs()
        @Suppress("DEPRECATION")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
        try {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioSamplingRate(44_100)
            mr.setAudioEncodingBitRate(96_000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
        } catch (e: Exception) {
            mr.release() // sonst bleibt das Mikrofon belegt
            file.delete() // nichts aufgenommen
            throw e
        }
        recorder = mr
        outputFile = file
        return file
    }

    /** Beendet die Aufnahme und liefert die Datei — null, wenn nichts lief oder nichts Brauchbares entstand. */
    fun stop(): File? {
        val mr = recorder ?: return null
        recorder = null
        try {
            mr.stop()
        } catch (_: RuntimeException) {
            // MediaRecorder wirft bei sehr kurzen Aufnahmen. Was schon geschrieben wurde, bleibt.
        } finally {
            mr.release()
        }
        val file = outputFile
        if (file != null && file.length() < MIN_BYTES) {
            file.delete() // nur ein Kopf ohne Ton
            outputFile = null
        }
        return outputFile
    }

    private companion object {
        const val MIN_BYTES = 2_048L
    }
}
