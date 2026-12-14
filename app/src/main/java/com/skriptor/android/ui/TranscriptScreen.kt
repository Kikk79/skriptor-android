package com.skriptor.android.ui

import android.content.Intent
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skriptor.android.core.Exporters
import com.skriptor.android.core.SpeakerLabels
import com.skriptor.android.data.SessionDetail
import com.skriptor.android.model.Segment
import com.skriptor.android.ui.theme.speakerColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptScreen(vm: SkriptorViewModel, id: String, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(id) { vm.open(id) }
    DisposableEffect(Unit) { onDispose { vm.closeDetail() } }

    val detail = state.detail?.takeIf { it.meta.id == id }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    var renameSpeaker by remember { mutableStateOf<String?>(null) }
    var renameTitle by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = Protokoll, 1 = Zusammenfassung, 2 = Auswertung

    // ── Wiedergabe ────────────────────────────────────────────────────────
    val player = remember { MediaPlayer() }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var length by remember { mutableFloatStateOf(0f) }
    var ready by remember { mutableStateOf(false) }

    LaunchedEffect(detail?.meta?.id) {
        val meta = detail?.meta ?: return@LaunchedEffect
        try {
            player.reset()
            player.setDataSource(vm.audioFile(meta).absolutePath)
            player.setOnCompletionListener { playing = false }
            player.prepare()
            length = player.duration / 1000f
            ready = true
        } catch (_: Exception) {
            ready = false
        }
    }
    LaunchedEffect(playing) {
        while (playing) {
            position = player.currentPosition / 1000f
            delay(200)
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }

    fun seek(seconds: Double) {
        if (!ready) return
        player.seekTo((seconds * 1000).toInt())
        position = seconds.toFloat()
        if (!playing) {
            player.start(); playing = true
        }
    }

    fun share(fmt: String) {
        val d = detail ?: return
        scope.launch {
            val file = vm.writeExport(d, fmt)
            val format = Exporters.FORMATS.first { it.id == fmt }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, d.meta.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Protokoll teilen"))
        }
    }

    fun shareSummary() {
        val d = detail ?: return
        val summary = d.summary ?: return
        val text = Exporters.summaryToMarkdown(d.meta.title, summary) { SpeakerLabels.applyNames(it, d.meta.speakerNames) }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Zusammenfassung: ${d.meta.title}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Zusammenfassung teilen"))
    }

    fun shareAnalysis() {
        val d = detail ?: return
        val analysis = d.analysis ?: return
        val text = "Anweisung: ${analysis.prompt}\n\n" + SpeakerLabels.applyNames(analysis.text, d.meta.speakerNames)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Auswertung: ${d.meta.title}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Auswertung teilen"))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        detail?.meta?.title ?: "",
                        maxLines = 1,
                        modifier = Modifier.clickable { renameTitle = true },
                    )
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück") } },
                actions = {
                    IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                        Icon(Icons.Default.Search, contentDescription = "Suchen")
                    }
                    Box {
                        IconButton(onClick = { exportMenu = true }) { Icon(Icons.Default.Share, contentDescription = "Exportieren") }
                        DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                            Exporters.FORMATS.forEach { f ->
                                DropdownMenuItem(text = { Text(f.label) }, onClick = { exportMenu = false; share(f.id) })
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (detail != null) {
                PlayerBar(
                    ready = ready, playing = playing, position = position, length = length,
                    onToggle = {
                        if (!ready) return@PlayerBar
                        if (playing) player.pause() else player.start()
                        playing = !playing
                    },
                    onSeek = { position = it; if (ready) player.seekTo((it * 1000).toInt()) },
                )
            }
        },
    ) { padding ->
        if (detail == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }

        val speakers = detail.transcript.speakers
        val colorOf = { s: String -> speakerColor(speakers.indexOf(s)) }
        val nameOf = { s: String -> SpeakerLabels.displayName(s, detail.meta.speakerNames) }
        val matches = detail.transcript.segments.filter { query.isBlank() || it.text.contains(query, ignoreCase = true) }

        Column(Modifier.fillMaxSize().padding(padding)) {
            // Scrollbar: drei Reiter mit einem langen Wort passen auf schmalen Geraeten nicht nebeneinander.
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Protokoll") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Zusammenfassung", maxLines = 1, softWrap = false) })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Auswertung", maxLines = 1, softWrap = false) })
            }
            if (tab == 2) {
                AnalysisPane(
                    detail = detail,
                    lastPrompt = state.analysisPrompt,
                    running = state.analyzingId == id,
                    error = state.analysisError,
                    configured = state.hasSummaryKey,
                    onGenerate = { vm.generateAnalysis(id, it) },
                    onShare = ::shareAnalysis,
                    modifier = Modifier.weight(1f),
                )
                return@Column
            }
            if (tab == 1) {
                SummaryPane(
                    detail = detail,
                    running = state.summarizingId == id,
                    error = state.summaryError,
                    configured = state.hasSummaryKey,
                    onGenerate = { vm.generateSummary(id) },
                    onShare = ::shareSummary,
                    modifier = Modifier.weight(1f),
                )
                return@Column
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                if (searching) {
                    item {
                        OutlinedTextField(
                            value = query, onValueChange = { query = it },
                            placeholder = { Text("Im Protokoll suchen") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                item { MetaLine(detail) }
                item { SpeakerRow(detail, colorOf, nameOf, onRename = { renameSpeaker = it }) }
                if (matches.isEmpty()) {
                    item {
                        Text("Dazu steht nichts im Protokoll.", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                itemsIndexed(matches, key = { _, s -> s.index }) { i, segment ->
                    val continuation = i > 0 && matches[i - 1].speaker == segment.speaker && query.isBlank()
                    val active = ready && position >= segment.start && position < segment.end
                    SegmentRow(segment, colorOf(segment.speaker), nameOf(segment.speaker), continuation, active, onClick = { seek(segment.start) })
                }
            }
        }
    }

    renameSpeaker?.let { speaker ->
        RenameDialog(
            title = "Wer ist ${SpeakerLabels.defaultLabel(speaker)}?",
            initial = detail?.meta?.speakerNames?.get(speaker).orEmpty(),
            onDismiss = { renameSpeaker = null },
            onConfirm = { vm.renameSpeaker(id, speaker, it); renameSpeaker = null },
        )
    }
    if (renameTitle && detail != null) {
        RenameDialog(
            title = "Titel ändern",
            initial = detail.meta.title,
            onDismiss = { renameTitle = false },
            onConfirm = { vm.renameSession(id, it); renameTitle = false },
        )
    }
}

@Composable
private fun MetaLine(detail: SessionDetail) {
    val t = detail.transcript
    val parts = buildList {
        add(formatDate(detail.meta.createdAt))
        t.duration?.let { add(Exporters.formatClock(it)) }
        add(languageName(t.language))
        add("${t.segments.size} Beiträge")
        add(t.model)
    }
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun SpeakerRow(
    detail: SessionDetail,
    colorOf: (String) -> androidx.compose.ui.graphics.Color,
    nameOf: (String) -> String,
    onRename: (String) -> Unit,
) {
    val total = detail.transcript.segments.sumOf { it.duration }.takeIf { it > 0 } ?: 1.0
    val stats = detail.transcript.segments.groupBy { it.speaker }.mapValues { (_, segs) -> segs.size to segs.sumOf { it.duration } }

    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(detail.transcript.speakers) { speaker ->
            val (turns, seconds) = stats[speaker] ?: (0 to 0.0)
            val share = (seconds / total).toFloat()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.width(168.dp).clickable { onRename(speaker) },
            ) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(colorOf(speaker))
                        Spacer(Modifier.width(8.dp))
                        Text(nameOf(speaker), style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.Edit, contentDescription = "Umbenennen", modifier = Modifier.width(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${(share * 100).toInt()} % Redeanteil · $turns ${if (turns == 1) "Beitrag" else "Beiträge"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { share },
                        color = colorOf(speaker),
                        trackColor = colorOf(speaker).copy(alpha = 0.15f),
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentRow(
    segment: Segment,
    color: androidx.compose.ui.graphics.Color,
    name: String,
    continuation: Boolean,
    active: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (active) color.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent)
            .padding(horizontal = 16.dp, vertical = if (continuation) 4.dp else 10.dp),
    ) {
        Box(Modifier.width(4.dp).height(if (continuation) 20.dp else 40.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (!continuation) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, style = MaterialTheme.typography.labelLarge, color = color, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        Exporters.formatClock(segment.start),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
            Text(segment.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun PlayerBar(ready: Boolean, playing: Boolean, position: Float, length: Float, onToggle: () -> Unit, onSeek: (Float) -> Unit) {
    Surface(tonalElevation = 3.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledIconButton(onClick = onToggle, enabled = ready) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (playing) "Pause" else "Abspielen")
            }
            Spacer(Modifier.width(8.dp))
            Text(Exporters.formatClock(position.toDouble()), style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
            Slider(
                value = position.coerceIn(0f, maxOf(length, 0.01f)),
                onValueChange = onSeek,
                valueRange = 0f..maxOf(length, 0.01f),
                enabled = ready,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Text(Exporters.formatClock(length.toDouble()), style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun RenameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, singleLine = true, label = { Text("Name") }) },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
