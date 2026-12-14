package com.skriptor.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.skriptor.android.core.SpeakerLabels
import com.skriptor.android.data.SessionDetail
import com.skriptor.android.model.ActionItem

/** Inhalt des Tabs "Zusammenfassung" im Protokoll. */
@Composable
fun SummaryPane(
    detail: SessionDetail,
    running: Boolean,
    error: String?,
    configured: Boolean,
    onGenerate: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = detail.summary
    if (running || summary == null) {
        Column(
            modifier = modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                running -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Zusammenfassung wird erstellt …", style = MaterialTheme.typography.bodyLarge)
                }
                !configured -> Text(
                    "Für Zusammenfassungen in den Einstellungen einen API-Key hinterlegen.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    Text("Noch keine Zusammenfassung.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    error?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onGenerate) { Text("Zusammenfassung erstellen") }
                }
            }
        }
        return
    }

    // Spaeter vergebene Sprechernamen auch in einer aelteren Zusammenfassung zeigen.
    val rename = { text: String -> SpeakerLabels.applyNames(text, detail.meta.speakerNames) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SummarySection("Schlüsselthemen", summary.keyTopics.map(rename)) }
        item { SummarySection("Getroffene Entscheidungen", summary.decisions.map(rename)) }
        item { ActionSection(summary.actionItems, rename) }
        item { SummarySection("Wichtige Punkte & Erkenntnisse", summary.keyPoints.map(rename)) }
        item { SummarySection("Offene Fragen / Ausstehende Punkte", summary.openQuestions.map(rename)) }
        item {
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
            }
            Text(
                "Erstellt ${formatDate(summary.createdAt)} · ${summary.model} · automatisch erzeugt, bitte prüfen",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onGenerate, enabled = configured) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Neu erstellen")
                }
                Button(onClick = onShare) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Teilen")
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SummarySection(title: String, items: List<String>) {
    SectionCard(title) {
        if (items.isEmpty()) {
            Text("Keine.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items.forEach { Bullet(it) }
    }
}

@Composable
private fun ActionSection(items: List<ActionItem>, rename: (String) -> String) {
    SectionCard("Aufgaben") {
        if (items.isEmpty()) {
            Text("Keine.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items.forEach { a ->
            val extra = listOfNotNull(a.owner?.let { rename(it) }, a.due?.let { "bis $it" }).joinToString(" · ")
            Bullet(rename(a.task), extra.ifBlank { null })
        }
    }
}

@Composable
private fun Bullet(text: String, secondary: String? = null) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Box(Modifier.width(16.dp)) { Text("•", style = MaterialTheme.typography.bodyLarge) }
        Column {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            secondary?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
