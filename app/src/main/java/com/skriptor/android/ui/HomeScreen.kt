package com.skriptor.android.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skriptor.android.core.Exporters
import com.skriptor.android.data.LANGUAGES
import com.skriptor.android.data.PendingRecording
import com.skriptor.android.data.SessionMeta
import com.skriptor.android.service.JobState
import android.Manifest
import android.os.Build
import androidx.compose.foundation.lazy.LazyRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: SkriptorViewModel,
    onOpen: (String) -> Unit,
    onRecord: () -> Unit,
    onSettings: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { vm.pickFile(it) }
    }
    var toDelete by remember { mutableStateOf<SessionMeta?>(null) }
    var recordingToDelete by remember { mutableStateOf<PendingRecording?>(null) }
    // Ab Android 13 braucht die Fortschrittsmeldung des Service eine Erlaubnis.
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    LaunchedEffect(Unit) { vm.refresh() }
    LaunchedEffect(state.toast) {
        state.toast?.let {
            snackbar.showSnackbar(it)
            vm.consumeToast()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Skriptor", fontWeight = FontWeight.SemiBold) },
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, contentDescription = "Einstellungen") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(onClick = onRecord, modifier = Modifier.weight(1f).height(56.dp), enabled = state.job !is JobState.Running) {
                    Icon(Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Aufnehmen")
                }
                FilledTonalButton(
                    onClick = { picker.launch(arrayOf("audio/*", "video/*")) },
                    modifier = Modifier.weight(1f).height(56.dp),
                    enabled = state.job !is JobState.Running,
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Datei wählen")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!state.hasApiKey) {
                item { ApiKeyBanner(onSettings) }
            }
            when (val job = state.job) {
                is JobState.Running -> item { RunningCard(job, onCancel = vm::cancelTranscription) }
                is JobState.Failed -> item { FailedCard(job, onDismiss = vm::dismissFailure) }
                else -> Unit
            }
            if (state.sessions.isEmpty() && state.recordings.isEmpty() && state.job is JobState.Idle) {
                item { EmptyState() }
            }
            // Aufnahmen ohne Protokoll: sie bleiben hier stehen, bis sie transkribiert oder bewusst geloescht werden.
            if (state.recordings.isNotEmpty()) {
                item(key = "recordings-header") {
                    Text(
                        "Noch nicht transkribiert",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(state.recordings, key = { "rec-" + it.id }) { rec ->
                    RecordingCard(
                        rec,
                        enabled = state.job !is JobState.Running,
                        onTranscribe = { vm.transcribeRecording(rec) },
                        onDelete = { recordingToDelete = rec },
                    )
                }
            }
            items(state.sessions, key = { it.id }) { meta ->
                SessionCard(meta, onClick = { onOpen(meta.id) }, onDelete = { toDelete = meta })
            }
        }
    }

    state.pending?.let { pending ->
        ModalBottomSheet(onDismissRequest = vm::clearPending) {
            StartSheet(
                name = pending.name,
                defaultLanguage = state.defaultLanguage,
                onStart = { title, speakers, lang -> vm.startTranscription(title, speakers, lang) },
            )
        }
    }

    recordingToDelete?.let { rec ->
        AlertDialog(
            onDismissRequest = { recordingToDelete = null },
            title = { Text("Aufnahme löschen?") },
            text = { Text("Die Aufnahme vom ${formatDate(rec.createdAt)} wurde noch nicht transkribiert und wird endgültig entfernt.") },
            confirmButton = { TextButton(onClick = { vm.deleteRecording(rec.id); recordingToDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { recordingToDelete = null }) { Text("Behalten") } },
        )
    }

    toDelete?.let { meta ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Sitzung löschen?") },
            text = { Text("„${meta.title}“ wird samt Aufnahme und Protokoll entfernt.") },
            confirmButton = { TextButton(onClick = { vm.delete(meta.id); toDelete = null }) { Text("Löschen") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun ApiKeyBanner(onSettings: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text("API-Key fehlt", style = MaterialTheme.typography.titleMedium)
            Text(
                "Skriptor schickt Aufnahmen an ElevenLabs Scribe. Dafür brauchst du einen eigenen API-Key.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onSettings) { Text("Key eintragen") }
        }
    }
}

@Composable
private fun RunningCard(job: JobState.Running, onCancel: () -> Unit) {
    ElevatedCard {
        Column(Modifier.padding(16.dp)) {
            Text(job.title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(job.stage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Läuft im Hintergrund weiter — du kannst die App schließen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onCancel) { Text("Abbrechen") }
        }
    }
}

@Composable
private fun FailedCard(job: JobState.Failed, onDismiss: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text("Das hat nicht geklappt", style = MaterialTheme.typography.titleMedium)
            Text(job.title, style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(6.dp))
            Text(job.message, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onDismiss) { Text("Verstanden") }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.GraphicEq, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("Wer hat gesprochen?", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "Nimm ein Gespräch auf oder wähle eine Datei. Skriptor schreibt mit und ordnet jeden Satz seiner Stimme zu.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun SessionCard(meta: SessionMeta, onClick: () -> Unit, onDelete: () -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(meta.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                val parts = buildList {
                    add(formatDate(meta.createdAt))
                    meta.duration?.let { add(Exporters.formatClock(it)) }
                    add("${meta.speakerCount} ${if (meta.speakerCount == 1) "Stimme" else "Stimmen"}")
                    add(languageName(meta.language))
                }
                Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Löschen") }
        }
    }
}

@Composable
private fun RecordingCard(rec: PendingRecording, enabled: Boolean, onTranscribe: () -> Unit, onDelete: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Aufnahme vom ${formatDate(rec.createdAt)}", style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${formatSize(rec.sizeBytes)} · ${rec.file.extension}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onTranscribe, enabled = enabled, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("Transkribieren")
                }
            }
            IconButton(onClick = onDelete, enabled = enabled) { Icon(Icons.Default.Delete, contentDescription = "Aufnahme löschen") }
        }
    }
}

private fun formatSize(bytes: Long): String =
    if (bytes >= 1024 * 1024) String.format(java.util.Locale.GERMANY, "%.1f MB", bytes / 1048576.0) else "${maxOf(1, bytes / 1024)} kB"

@Composable
private fun StartSheet(name: String, defaultLanguage: String, onStart: (String, Int?, String) -> Unit) {
    var title by remember { mutableStateOf(name.substringBeforeLast('.')) }
    var speakers by remember { mutableStateOf("") }
    var language by remember { mutableStateOf(defaultLanguage) }

    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Transkription starten", style = MaterialTheme.typography.titleLarge)
        Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "Später geht auch: Die Aufnahme bleibt in der Übersicht, bis du sie transkribierst oder löschst.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Titel") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        OutlinedTextField(
            value = speakers,
            onValueChange = { v -> speakers = v.filter { it.isDigit() }.take(2) },
            label = { Text("Anzahl Sprecher") },
            placeholder = { Text("automatisch erkennen") },
            supportingText = { Text("Bekannte Anzahl trennt die Stimmen spürbar sauberer.") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Sprache", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LANGUAGES) { (code, label) ->
                FilterChip(selected = language == code, onClick = { language = code }, label = { Text(label) })
            }
        }

        Button(
            onClick = { onStart(title, speakers.toIntOrNull()?.coerceIn(1, 32), language) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("Transkribieren") }
    }
}
