package com.skriptor.android.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.skriptor.android.data.RecordingStore
import java.io.File
import java.nio.ByteBuffer

/**
 * Packt eine live geschriebene AAC/ADTS-Datei ohne Neukodierung in einen m4a-Container.
 * Die Quelle bleibt unangetastet: scheitert der Lauf, ist die `.aac` weiter die Aufnahme.
 */
object AudioRemux {

    /** Liefert die fertige `.m4a` — oder null, wenn sie nicht erzeugt werden konnte. */
    fun toM4a(store: RecordingStore, live: File): File? {
        if (live.extension != RecordingStore.LIVE_EXT || !live.isFile || live.length() == 0L) return null
        val target = store.finalFileFor(live)
        if (target.isFile && target.length() > 0) return target
        val tmp = store.tmpFileFor(live)
        return try {
            remux(live, tmp)
            if (tmp.length() > 0 && tmp.renameTo(target)) target else null
        } catch (_: Exception) {
            null
        } finally {
            tmp.delete() // nach erfolgreichem Umbenennen existiert sie nicht mehr
        }
    }

    private fun remux(source: File, target: File) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var started = false
        try {
            extractor.setDataSource(source.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("Keine Tonspur.")
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)

            muxer = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val out = muxer.addTrack(format)
            muxer.start()
            started = true

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.set(0, size, extractor.sampleTime, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                muxer.writeSampleData(out, buffer, info)
                extractor.advance()
            }
        } finally {
            extractor.release()
            try {
                if (started) muxer?.stop()
            } finally {
                muxer?.release()
            }
        }
    }
}
