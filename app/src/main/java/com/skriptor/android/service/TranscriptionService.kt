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
import androidx.core.content.ContextCompat
import com.skriptor.android.MainActivity
import com.skriptor.android.R
import com.skriptor.android.data.RecordingStore
import com.skriptor.android.data.SessionStore
import com.skriptor.android.data.Settings
import com.skriptor.android.model.TranscriptionRequest
import com.skriptor.android.provider.ConfigException
import com.skriptor.android.provider.ElevenLabsProvider
import com.skriptor.android.provider.ProviderException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File

/**
 * Fuehrt Upload und Transkription als Foreground-Service aus, damit lange
 * Aufnahmen auch dann fertig werden, wenn die App in den Hintergrund geht
 * oder die Oberflaeche geschlossen wird. Der Fortschritt laeuft ueber [JobBus].
 */
class TranscriptionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            scope.cancel()
            JobBus.clear()
            stopSelf()
            return START_NOT_STICKY
        }
        val sessionId = intent?.getStringExtra(EXTRA_SESSION_ID)
        val audioPath = intent?.getStringExtra(EXTRA_AUDIO_PATH)
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Transkription"
        if (sessionId == null || audioPath == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val language = intent.getStringExtra(EXTRA_LANGUAGE).orEmpty()
        val numSpeakers = intent.getIntExtra(EXTRA_NUM_SPEAKERS, 0).takeIf { it > 0 }
        // Eigene Aufnahme: sie bleibt an ihrem Ort, bis das Protokoll gespeichert ist.
        val isRecording = intent.getBooleanExtra(EXTRA_IS_RECORDING, false)

        startInForeground(title, "Wird hochgeladen und transkribiert …")
        JobBus.set(JobState.Running(title, "Wird hochgeladen und transkribiert …"))

        scope.launch {
            val store = SessionStore(applicationContext)
            val settings = Settings(applicationContext)
            var saved = false
            try {
                val provider = ElevenLabsProvider(settings.apiKey, settings.model)
                val transcript = provider.transcribe(
                    File(audioPath),
                    TranscriptionRequest(language = language.ifBlank { null }, numSpeakers = numSpeakers),
                )
                JobBus.set(JobState.Running(title, "Wird gespeichert …"))
                val source = File(audioPath)
                val audio = if (isRecording) store.adoptRecording(sessionId, source) else source
                store.save(sessionId, title, transcript, audio)
                saved = true // ab hier gilt: Abbruch kostet hoechstens die Zusammenfassung
                if (isRecording) RecordingStore.of(applicationContext).dropLeftovers(source.nameWithoutExtension)
                val summaryNote = summarize(store, settings, sessionId, title)
                JobBus.set(JobState.Done(sessionId))
                notifyFinished(title, "Protokoll ist fertig$summaryNote", sessionId)
            } catch (e: CancellationException) {
                if (!saved) store.discard(sessionId)
                throw e
            } catch (e: Exception) {
                if (saved) {
                    // Nur Benachrichtigung/Zustand gescheitert — das Protokoll liegt bereits vor.
                    JobBus.set(JobState.Done(sessionId))
                    return@launch
                }
                store.discard(sessionId)
                val message = when (e) {
                    is ConfigException, is ProviderException -> e.message ?: "Dienst hat einen Fehler gemeldet."
                    else -> "Unerwarteter Fehler: ${e.message ?: e.javaClass.simpleName}"
                }
                JobBus.set(JobState.Failed(title, message))
                notifyFinished(title, "Das hat nicht geklappt: $message", null)
            } finally {
                stopSelf()
            }
        }
        // Kein Neustart durch das System — eine eigene Aufnahme bleibt in der Liste und kann erneut gestartet werden.
        return START_NOT_STICKY
    }

    /**
     * Zusammenfassung im Anschluss — ein Fehler hier kostet nicht das Transkript.
     * Liefert einen Zusatz fuer die Benachrichtigung.
     */
    private suspend fun summarize(store: SessionStore, settings: Settings, sessionId: String, title: String): String {
        if (!settings.hasSummaryKey) return ""
        JobBus.set(JobState.Running(title, "Zusammenfassung wird erstellt …"))
        updateProgress(title, "Zusammenfassung wird erstellt …")
        return try {
            summarizeSession(store, settings, sessionId)
            " — mit Zusammenfassung"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            " — Zusammenfassung fehlgeschlagen: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun updateProgress(title: String, text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(title, text, ongoing = true, sessionId = null))
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun startInForeground(title: String, text: String) {
        ensureChannel()
        val notification = buildNotification(title, text, ongoing = true, sessionId = null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun notifyFinished(title: String, text: String, sessionId: String?) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID + 1, buildNotification(title, text, ongoing = false, sessionId = sessionId))
    }

    private fun buildNotification(title: String, text: String, ongoing: Boolean, sessionId: String?): Notification {
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            sessionId?.let { putExtra(MainActivity.EXTRA_OPEN_SESSION, it) }
        }
        val pending = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_skriptor)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setAutoCancel(!ongoing)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (ongoing) {
            builder.setProgress(0, 0, true)
            val cancel = Intent(this, TranscriptionService::class.java).setAction(ACTION_CANCEL)
            val cancelPending = PendingIntent.getService(this, 1, cancel, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(0, "Abbrechen", cancelPending)
        }
        return builder.build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Transkription", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Fortschritt laufender Transkriptionen"
                }
            )
        }
    }

    companion object {
        const val CHANNEL_ID = "transcription"
        const val NOTIFICATION_ID = 42
        const val ACTION_CANCEL = "com.skriptor.android.action.CANCEL"
        private const val EXTRA_SESSION_ID = "session_id"
        private const val EXTRA_AUDIO_PATH = "audio_path"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_LANGUAGE = "language"
        private const val EXTRA_NUM_SPEAKERS = "num_speakers"
        private const val EXTRA_IS_RECORDING = "is_recording"

        fun start(
            context: Context,
            sessionId: String,
            audio: File,
            title: String,
            language: String,
            numSpeakers: Int?,
            isRecording: Boolean = false,
        ) {
            val intent = Intent(context, TranscriptionService::class.java)
                .putExtra(EXTRA_SESSION_ID, sessionId)
                .putExtra(EXTRA_AUDIO_PATH, audio.absolutePath)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_LANGUAGE, language)
                .putExtra(EXTRA_NUM_SPEAKERS, numSpeakers ?: 0)
                .putExtra(EXTRA_IS_RECORDING, isRecording)
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            context.startService(Intent(context, TranscriptionService::class.java).setAction(ACTION_CANCEL))
        }
    }
}
