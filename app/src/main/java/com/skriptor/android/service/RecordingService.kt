package com.skriptor.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.skriptor.android.MainActivity
import com.skriptor.android.R
import com.skriptor.android.audio.AudioRemux
import com.skriptor.android.audio.Recorder
import com.skriptor.android.data.RecordingStore
import kotlin.concurrent.thread

/**
 * Haelt die Mikrofon-Aufnahme als Foreground-Service (Typ "microphone").
 * Ohne ihn liefert Android einer App im Hintergrund — etwa bei ausgeschaltetem
 * Bildschirm — nur noch Stille und darf den Prozess jederzeit beenden.
 * Der Zustand laeuft ueber [RecordingBus].
 */
class RecordingService : Service() {
    private var recorder: Recorder? = null
    private val store by lazy { RecordingStore.of(this) }

    /** Laeuft gerade der Abschluss (Umpacken nach m4a)? Dann ist ein zweites Stop wirkungslos. */
    @Volatile private var finishing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start()
            ACTION_STOP -> finish(keep = true)
            ACTION_DISCARD -> finish(keep = false)
            else -> if (recorder == null && !finishing) stopSelf() // Neustart durch das System: nichts fortzusetzen
        }
        return START_NOT_STICKY
    }

    private fun start() {
        if (recorder != null) return // Doppeltipp: laeuft bereits
        val startedAt = System.currentTimeMillis()
        try {
            // Erst Foreground, dann Mikrofon: sonst gilt die App beim Start schon als Hintergrund.
            ensureChannel()
            val notification = buildNotification(startedAt)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification) // Typ "microphone" gibt es erst ab Android 11
            }
            // Direkt in den dauerhaften App-Speicher — der Cache darf jederzeit geleert werden.
            recorder = Recorder(this).apply { start(store.newFile(startedAt)) }
            RecordingBus.set(RecordingState.Recording(startedAt))
        } catch (e: Exception) {
            recorder = null
            RecordingBus.set(RecordingState.Failed("Aufnahme konnte nicht gestartet werden: ${e.message ?: e.javaClass.simpleName}"))
            shutdown()
        }
    }

    /**
     * [keep] = false nur nach ausdruecklichem "Verwerfen". [convert] = false, wenn das System
     * den Service gerade beendet: dann bleibt die .aac liegen und wird spaeter umgepackt.
     */
    private fun finish(keep: Boolean, convert: Boolean = true) {
        // Doppeltes Stop (Button + Benachrichtigung) darf ein fertiges Ergebnis nicht ueberschreiben.
        if (finishing) return
        val active = recorder ?: return shutdown()
        val file = active.stop()
        recorder = null
        when {
            !keep -> {
                file?.let { store.delete(it.nameWithoutExtension) }
                RecordingBus.clear()
            }
            file == null || !file.exists() -> RecordingBus.set(RecordingState.Failed("Die Aufnahme war zu kurz."))
            convert -> {
                // Zweites Format: m4a aus der live geschriebenen .aac. Scheitert das, bleibt die .aac die Aufnahme.
                finishing = true
                thread(name = "skriptor-remux") {
                    val result = AudioRemux.toM4a(store, file) ?: file
                    RecordingBus.set(RecordingState.Finished(result))
                    finishing = false
                    shutdown()
                }
                return
            }
            else -> RecordingBus.set(RecordingState.Finished(file))
        }
        shutdown()
    }

    private fun shutdown() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        // Vom System beendet, waehrend noch aufgenommen wurde: Datei retten statt verwerfen.
        if (recorder != null) finish(keep = true, convert = false)
        super.onDestroy()
    }

    private fun buildNotification(startedAt: Long): Notification {
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(this, 2, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = Intent(this, RecordingService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(this, 3, stop, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_skriptor)
            .setContentTitle("Aufnahme läuft")
            .setContentText("Tippen zum Öffnen")
            .setContentIntent(pending)
            .setWhen(startedAt)
            .setUsesChronometer(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Beenden", stopPending)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Aufnahme", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Laufende Mikrofon-Aufnahmen"
                }
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "recording"
        const val NOTIFICATION_ID = 41
        private const val ACTION_START = "com.skriptor.android.action.RECORD_START"
        private const val ACTION_STOP = "com.skriptor.android.action.RECORD_STOP"
        private const val ACTION_DISCARD = "com.skriptor.android.action.RECORD_DISCARD"

        /** Muss aus dem Vordergrund aufgerufen werden (Android 14: Mikrofon-FGS nur von dort). */
        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java).setAction(ACTION_START))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_STOP))
        }

        fun discard(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).setAction(ACTION_DISCARD))
        }
    }
}
