@file:OptIn(ExperimentalMaterial3Api::class)

package io.loupe.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.loupe.LoupeLevel
import io.loupe.internal.LoupeCore
import io.loupe.internal.Files
import io.loupe.internal.Format
import io.loupe.internal.LogEntry
import io.loupe.internal.TimelineEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun levelColor(l: LoupeLevel): Color = when (l) {
    LoupeLevel.VERBOSE -> Gray
    LoupeLevel.DEBUG -> Blue
    LoupeLevel.INFO -> Green
    LoupeLevel.WARN -> Orange
    LoupeLevel.ERROR -> Red
}

@Composable
internal fun LogsScreen(core: LoupeCore, a: Actions) {
    val all by core.logs.items.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var minLevel by rememberSaveable { mutableStateOf(LoupeLevel.VERBOSE) }
    val context = LocalContext.current
    // Up to thousands of entries: filter off the main thread; the last result stays until the new one is ready.
    val shown by produceState(remember { all.filter { matches(it, minLevel, query) } }, all, minLevel, query) {
        value = withContext(Dispatchers.Default) { all.filter { matches(it, minLevel, query) } }
    }
    // Entries per level, counted once per change instead of once per chip.
    val atLeast = remember(all) {
        IntArray(LoupeLevel.entries.size).also { n -> all.forEach { e -> for (l in 0..e.level.ordinal) n[l]++ } }
    }
    LoupeScreen(
        title = "Logs",
        subtitle = atLeast[LoupeLevel.ERROR.ordinal].let { e -> "${all.size} ${plural(all.size, "entry", "entries")} · $e ${plural(e, "error", "errors")}" },
        onBack = a.back,
        actions = {
            IconButton(onClick = { Files.shareText(context, "App logs", shown.reversed().joinToString("\n") { it.format() }) }) {
                Icon(Icons.Default.Share, contentDescription = "Share logs")
            }
            IconButton(onClick = { core.logs.clear() }) { Icon(Icons.Default.Delete, contentDescription = "Clear") }
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            SearchField(query, { query = it }, "Search message or tag")
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LoupeLevel.entries.forEach { l ->
                    FilterChip(
                        selected = minLevel == l, onClick = { minLevel = l },
                        label = { Text(if (l == LoupeLevel.VERBOSE) "All" else "${l.name.lowercase().replaceFirstChar { it.uppercase() }}+ (${atLeast[l.ordinal]})") },
                    )
                }
            }
            if (shown.isEmpty()) {
                EmptyState(
                    if (all.isEmpty()) "No logs yet" else "Nothing matches",
                    if (all.isEmpty()) "Developers: plant LoupeTimberTree() or call Loupe.log(…)." else null,
                )
            } else {
                LazyColumn {
                    items(shown, key = { it.id }) { LogRow(it); HorizontalDivider() }
                }
            }
        }
    }
}

private fun matches(e: LogEntry, minLevel: LoupeLevel, query: String): Boolean =
    e.level >= minLevel && (query.isBlank() || e.message.contains(query, true) || e.tag?.contains(query, true) == true)

@Composable
private fun LogRow(e: LogEntry) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickableRow { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Pill(e.level.letter, levelColor(e.level), Modifier.width(26.dp))
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(Format.time(e.time), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                e.tag?.let { Text(it, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Text(
                e.message, fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                color = if (e.level >= LoupeLevel.WARN) levelColor(e.level) else Color.Unspecified,
            )
            if (e.stackTrace != null) {
                if (expanded) CodeBlock(e.stackTrace, Modifier.padding(top = 4.dp))
                else Text("Tap to show stack trace", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun TimelineScreen(core: LoupeCore, a: Actions) {
    val all by core.timeline.items.collectAsState()
    val context = LocalContext.current
    LoupeScreen(
        title = "Timeline",
        subtitle = "Becomes \"Steps to reproduce\" in bug reports",
        onBack = a.back,
        actions = {
            IconButton(onClick = { Files.shareText(context, "Timeline", all.reversed().joinToString("\n") { it.format() }) }) {
                Icon(Icons.Default.Share, contentDescription = "Share timeline")
            }
            IconButton(onClick = { core.timeline.clear() }) { Icon(Icons.Default.Delete, contentDescription = "Clear") }
        },
    ) { pad ->
        if (all.isEmpty()) {
            Column(Modifier.padding(pad)) { EmptyState("Nothing yet", "Screens, taps, requests and Loupe.event(…) calls appear here.") }
        } else {
            LazyColumn(contentPadding = pad) {
                items(all, key = { it.id }) { e ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(Format.time(e.time).take(8), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        Pill(e.type.label, typeColor(e.type), Modifier.width(72.dp))
                        Text(e.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

private fun typeColor(t: TimelineEvent.Type) = when (t) {
    TimelineEvent.Type.SCREEN -> Indigo
    TimelineEvent.Type.TAP -> Blue
    TimelineEvent.Type.NETWORK -> Green
    TimelineEvent.Type.LOG -> Orange
    TimelineEvent.Type.EVENT -> Color(0xFF9333EA)
    TimelineEvent.Type.APP -> Gray
}
