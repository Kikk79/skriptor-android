package com.skriptor.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skriptor.android.core.SpeakerLabels
import com.skriptor.android.data.SessionDetail

/**
 * Inhalt des Tabs "Auswertung": eine frei formulierte Anweisung, nach der das
 * Sprachmodell das Transkript bearbeitet. Ergebnis und Anweisung liegen bei der Sitzung.
 */
@Composable
fun AnalysisPane(
    detail: SessionDetail,
    lastPrompt: String,
    running: Boolean,
    error: String?,
    configured: Boolean,
    onGenerate: (String) -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val analysis = detail.analysis
    // Vorbelegung: die Anweisung dieser Sitzung, sonst die zuletzt benutzte.
    var prompt by rememberSaveable(detail.meta.id) { mutableStateOf(analysis?.prompt ?: lastPrompt) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Anweisung") },
                placeholder = { Text("z. B. „Welche Einwände hatte Sprecher 2, und wie wurde darauf geantwortet?“") },
                supportingText = { Text("Frei formuliert: Das Modell wertet das Protokoll genau danach aus.") },
                minLines = 3,
                maxLines = 8,
                enabled = !running,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onGenerate(prompt) }, enabled = configured && !running && prompt.isNotBlank()) {
                    Text(if (analysis == null) "Auswerten" else "Neu auswerten")
                }
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text("Wird ausgewertet …", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (!configured) {
            item {
                Text(
                    "Für Auswertungen in den Einstellungen einen API-Key hinterlegen (derselbe wie für die Zusammenfassung).",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        error?.let {
            item { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
        if (analysis != null) {
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(analysis.prompt, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(10.dp))
                        // Spaeter vergebene Sprechernamen auch in einer aelteren Auswertung zeigen.
                        SelectionContainer {
                            Text(SpeakerLabels.applyNames(analysis.text, detail.meta.speakerNames), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            item {
                Text(
                    "Erstellt ${formatDate(analysis.createdAt)} · ${analysis.model} · automatisch erzeugt, bitte prüfen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Teilen")
                }
            }
        }
    }
}
