package com.skriptor.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skriptor.android.data.LANGUAGES

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: SkriptorViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var apiKey by remember { mutableStateOf("") }
    var summaryUrl by remember { mutableStateOf("") }
    var summaryModel by remember { mutableStateOf("") }
    var summaryKey by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        apiKey = vm.apiKey()
        vm.summaryConfig().let { summaryUrl = it.url; summaryModel = it.model; summaryKey = it.apiKey }
    }
    var language by remember { mutableStateOf(state.defaultLanguage) }
    var reveal by remember { mutableStateOf(false) }
    var revealSummary by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("ElevenLabs", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API-Key") },
                singleLine = true,
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { reveal = !reveal }) {
                        Icon(if (reveal) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "Anzeigen")
                    }
                },
                supportingText = { Text("Erstellen unter elevenlabs.io → Settings → API Keys. Wird verschlüsselt auf dem Gerät gespeichert.") },
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Zusammenfassung", style = MaterialTheme.typography.titleMedium)
            Text(
                "Nach jeder Transkription werden Schlüsselthemen, Entscheidungen, Aufgaben, wichtige Punkte und offene Fragen " +
                    "erstellt. Benötigt einen OpenAI-kompatiblen Dienst — ohne Key wird keine Zusammenfassung erstellt.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = summaryUrl, onValueChange = { summaryUrl = it },
                label = { Text("API-Adresse") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = summaryModel, onValueChange = { summaryModel = it },
                label = { Text("Modell") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = summaryKey,
                onValueChange = { summaryKey = it },
                label = { Text("API-Key") },
                singleLine = true,
                visualTransformation = if (revealSummary) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { revealSummary = !revealSummary }) {
                        Icon(if (revealSummary) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "Anzeigen")
                    }
                },
                supportingText = { Text("Wird verschlüsselt auf dem Gerät gespeichert.") },
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Standardsprache", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LANGUAGES) { (code, label) ->
                    FilterChip(selected = language == code, onClick = { language = code }, label = { Text(label) })
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(onClick = { vm.saveSettings(apiKey, language, SummaryConfig(summaryUrl, summaryModel, summaryKey)); onBack() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Speichern")
            }

            Spacer(Modifier.height(24.dp))
            Text("Datenschutz", style = MaterialTheme.typography.titleMedium)
            Text(
                "Aufnahmen werden zur Transkription an ElevenLabs übertragen — das ist der Preis der Genauigkeit. " +
                    "Für die Zusammenfassung geht der Text des Transkripts an den oben eingetragenen Dienst. " +
                    "Alles andere bleibt auf dem Gerät: Aufnahmen, Protokolle und Sprechernamen liegen im privaten App-Speicher.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
