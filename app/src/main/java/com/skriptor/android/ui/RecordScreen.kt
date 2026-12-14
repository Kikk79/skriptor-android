package com.skriptor.android.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skriptor.android.core.Exporters
import com.skriptor.android.service.RecordingState
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(vm: SkriptorViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    // Die Aufnahme selbst laeuft im RecordingService — der Screen zeigt nur ihren Zustand.
    val rec = state.recording
    val recording = rec is RecordingState.Recording
    val error = (rec as? RecordingState.Failed)?.message
    var elapsed by remember { mutableLongStateOf(0L) }
    var confirmDiscard by remember { mutableStateOf(false) }
    // Wurde auf diesem Screen aufgenommen? Dann nach dem Ende zurueck zur Uebersicht.
    var sawRecording by rememberSaveable { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.RECORD_AUDIO) }

    LaunchedEffect(rec) {
        when (rec) {
            is RecordingState.Recording -> {
                sawRecording = true
                while (true) {
                    elapsed = System.currentTimeMillis() - rec.startedAt
                    delay(250)
                }
            }
            is RecordingState.Failed -> sawRecording = false
            else -> if (sawRecording) {
                // Beendet — per Button oder aus der Benachrichtigung. Das ViewModel hat die Datei uebernommen.
                sawRecording = false
                onDone()
            }
        }
    }

    fun leave() {
        if (recording) confirmDiscard = true else { vm.dismissRecordingError(); onDone() }
    }
    BackHandler(enabled = recording) { confirmDiscard = true }
    DisposableEffect(Unit) { onDispose { vm.dismissRecordingError() } }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Aufnahme verwerfen?") },
            text = { Text("Die laufende Aufnahme wird gelöscht. Zum Behalten stattdessen „Beenden und transkribieren“ wählen.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    sawRecording = false
                    vm.discardRecording()
                    onDone()
                }) { Text("Verwerfen") }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Weiter aufnehmen") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Aufnahme") },
                navigationIcon = { IconButton(onClick = ::leave) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            PulsingMic(active = recording)
            Spacer(Modifier.height(32.dp))
            Text(
                Exporters.formatClock(elapsed / 1000.0),
                style = MaterialTheme.typography.displayMedium,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (recording) "Aufnahme läuft" else "Bereit",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(40.dp))
            if (!granted) {
                Text("Ohne Mikrofon-Berechtigung geht es nicht.", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { permission.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Berechtigung erteilen") }
            } else if (recording) {
                Button(onClick = vm::stopRecording, modifier = Modifier.size(84.dp), shape = CircleShape) {
                    Icon(Icons.Default.Stop, contentDescription = "Aufnahme beenden", modifier = Modifier.size(36.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text("Beenden und transkribieren", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Läuft auch bei ausgeschaltetem Bildschirm weiter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Button(onClick = vm::startRecording, modifier = Modifier.size(84.dp), shape = CircleShape) {
                    Icon(Icons.Default.Mic, contentDescription = "Aufnahme starten", modifier = Modifier.size(36.dp))
                }
            }
        }
    }
}

@Composable
private fun PulsingMic(active: Boolean) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (active) 1.25f else 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "scale",
    )
    val tint = if (active) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.size(140.dp).scale(scale).background(tint.copy(alpha = 0.12f), CircleShape))
        Box(Modifier.size(96.dp).background(tint.copy(alpha = 0.2f), CircleShape))
        Icon(Icons.Default.Mic, contentDescription = null, tint = if (active) tint else Color.Unspecified, modifier = Modifier.size(44.dp))
    }
}
