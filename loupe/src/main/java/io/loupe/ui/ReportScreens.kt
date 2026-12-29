@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.loupe.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.loupe.internal.BugReportBuilder
import io.loupe.internal.BugReportDraft
import io.loupe.internal.CrashReport
import io.loupe.internal.LoupeCore
import io.loupe.internal.Files
import io.loupe.internal.Format
import io.loupe.internal.Severity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun BugReportScreen(core: LoupeCore, a: Actions, attach: String?, crashPath: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val draft by DraftHolder.draft.collectAsState()
    val captures by core.captures.items.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var titleError by remember { mutableStateOf(false) }
    fun update(f: (BugReportDraft) -> BugReportDraft) { DraftHolder.draft.value = f(DraftHolder.draft.value) }

    val crashes by core.crashes.items.collectAsState() // still loading when opened from the crash notification
    LaunchedEffect(attach, crashPath, crashes.isNotEmpty()) {
        update { d ->
            var n = d
            if (n.steps.isBlank() || n.steps == DraftHolder.autoSteps) {
                DraftHolder.autoSteps = stepsText(core)
                n = n.copy(steps = DraftHolder.autoSteps)
            }
            // A capture deleted meanwhile cannot be attached any more.
            n = n.copy(attachments = n.attachments.filter { it.exists() })
            if (attach != null && n.attachments.none { it.absolutePath == attach }) n = n.copy(attachments = n.attachments + File(attach))
            if (crashPath != null) {
                val crash = crashes.firstOrNull { it.file.absolutePath == crashPath }
                if (crash != null) {
                    core.crashes.markSeen()
                    n = n.copy(
                        crash = crash, severity = Severity.Critical,
                        title = n.title.ifBlank { "Crash: ${crash.title}".take(120) },
                        actual = n.actual.ifBlank { "The app crashed (${crash.exception.substringAfterLast('.')})." },
                        steps = crash.timeline.filter { "[Screen]" in it || "[Tap]" in it || "[Event]" in it }.takeLast(15)
                            .mapIndexed { i, s -> "${i + 1}. ${crashStep(s)}" }.joinToString("\n").ifBlank { n.steps },
                    )
                }
            }
            n
        }
    }

    fun build(share: Boolean) {
        if (draft.title.isBlank()) { titleError = true; return }
        busy = true
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val md = BugReportBuilder.markdown(core, draft)
                    if (share) BugReportBuilder.zip(core, draft) to md else null to md
                }
            }
            busy = false
            result.onSuccess { (zip, md) ->
                if (zip != null) Files.share(context, listOf(zip), "Bug: ${draft.title}", md) else copy(context, "Bug report", md)
            }.onFailure { core.toast("Could not build the report: ${it.message}") }
        }
    }

    LoupeScreen(
        title = "Report a bug",
        subtitle = "Shared as one ZIP file",
        onBack = a.back,
        actions = {
            TextButton(onClick = { DraftHolder.autoSteps = stepsText(core); DraftHolder.draft.value = BugReportDraft(steps = DraftHolder.autoSteps) }) { Text("New") }
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                if (busy) Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text("  Collecting logs, network and logcat…")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { build(false) }, enabled = !busy, modifier = Modifier.weight(1f).height(52.dp)) { Text("Copy as text") }
                    Button(onClick = { build(true) }, enabled = !busy, modifier = Modifier.weight(1.4f).height(52.dp)) {
                        Icon(Icons.Default.Share, contentDescription = null); Text("  Share report")
                    }
                }
            }
        },
    ) { pad ->
        // Not contentPadding: the list must end above the bottom bar (and the keyboard under it), or a focused field stays hidden.
        LazyColumn(Modifier.padding(pad)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        draft.title, { v -> titleError = false; update { it.copy(title = v) } },
                        label = { Text("Title") }, placeholder = { Text("Checkout button does nothing on the second tap") },
                        isError = titleError, supportingText = if (titleError) { { Text("Add a short title") } } else null,
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Severity", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Severity.entries.forEach { s ->
                            FilterChip(selected = draft.severity == s, onClick = { update { it.copy(severity = s) } }, label = { Text(s.name) })
                        }
                    }
                    OutlinedTextField(draft.description, { v -> update { it.copy(description = v) } }, label = { Text("What happened?") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        draft.steps, { v -> update { it.copy(steps = v) } }, label = { Text("Steps to reproduce") }, minLines = 3, modifier = Modifier.fillMaxWidth(),
                        supportingText = { Text("Filled in from the timeline. Edit as needed.") },
                    )
                    OutlinedTextField(draft.expected, { v -> update { it.copy(expected = v) } }, label = { Text("Expected result") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(draft.actual, { v -> update { it.copy(actual = v) } }, label = { Text("Actual result") }, modifier = Modifier.fillMaxWidth())
                }
            }
            draft.crash?.let { c ->
                item {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp)) {
                            Text("Crash attached", fontWeight = FontWeight.SemiBold, color = Red)
                            Text(c.title, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { update { it.copy(crash = null) } }, modifier = Modifier.align(Alignment.End)) { Text("Remove") }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.Bottom) {
                    SectionTitle(if (draft.attachments.isEmpty()) "Screenshots & recordings" else "Screenshots & recordings (${draft.attachments.size} selected)", Modifier.weight(1f))
                    TextButton(onClick = a.screenshot) { Text("+ Screenshot") }
                }
            }
            item {
                if (captures.isEmpty()) Text(
                    "None yet. \"+ Screenshot\" captures the app screen behind Loupe and lets you draw on it.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp),
                ) else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(captures, key = { it.absolutePath }) { f ->
                        val selected = draft.attachments.any { it.absolutePath == f.absolutePath }
                        Box(
                            Modifier.size(84.dp, 150.dp).clip(RoundedCornerShape(8.dp))
                                .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Gray, RoundedCornerShape(8.dp))
                                .clickableRow {
                                    update { d -> d.copy(attachments = if (selected) d.attachments.filterNot { it.absolutePath == f.absolutePath } else d.attachments + f) }
                                },
                        ) {
                            Thumbnail(f, Modifier.fillMaxWidth().height(150.dp))
                            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
                        }
                    }
                }
            }
            item { SectionTitle("Attach automatically") }
            item { Include("App & device info", "Version, device, OS, permissions, developer panel values", draft.includeDevice) { v -> update { it.copy(includeDevice = v) } } }
            item { Include("Timeline", core.timeline.items.value.size.let { "$it ${plural(it, "event", "events")}" }, draft.includeTimeline) { v -> update { it.copy(includeTimeline = v) } } }
            item { Include("App logs", core.logs.items.value.size.let { "$it ${plural(it, "entry", "entries")}" }, draft.includeLogs) { v -> update { it.copy(includeLogs = v) } } }
            item { Include("Network (HAR + text)", core.networkStore.items.value.size.let { "$it ${plural(it, "request", "requests")}, secrets redacted" }, draft.includeNetwork) { v -> update { it.copy(includeNetwork = v) } } }
            item { Include("Logcat", "This app's system log", draft.includeLogcat) { v -> update { it.copy(includeLogcat = v) } } }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** "12:00:01.000  [Tap] \"Pay\" Button" -> "Tap \"Pay\" Button", matching TimelineStore.steps(). */
private fun crashStep(line: String): String {
    val text = line.substringAfter("] ")
    return when {
        "[Screen]" in line -> "Open $text"
        "[Tap]" in line -> "Tap $text"
        else -> text
    }
}

private fun stepsText(core: LoupeCore) = core.timeline.steps(15).mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")

@Composable
private fun Include(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickableRow { onChange(!checked) }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Column {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ------------------------------------------------------------------------------- Crashes

@Composable
internal fun CrashesScreen(core: LoupeCore, a: Actions) {
    val crashes by core.crashes.items.collectAsState()
    LoupeScreen(
        title = "Crashes",
        subtitle = if (crashes.isEmpty()) null else "${crashes.size} saved",
        onBack = a.back,
        actions = { IconButton(onClick = { core.crashes.clear() }, enabled = crashes.isNotEmpty()) { Icon(Icons.Default.Delete, contentDescription = "Delete all") } },
    ) { pad ->
        if (crashes.isEmpty()) {
            Column(Modifier.padding(pad)) { EmptyState("No crashes", "When the app crashes, Loupe saves the stack trace together with the logs, requests and taps that led to it.") }
        } else LazyColumn(contentPadding = pad) {
            items(crashes, key = { it.file.name }) { c ->
                Column(Modifier.fillMaxWidth().clickableRow { a.navigate(Route.CrashDetail(c.file.absolutePath)) }.padding(16.dp)) {
                    Text(c.title, fontWeight = FontWeight.SemiBold, color = Red, maxLines = 2)
                    Text("${Format.dateTime(c.time)}${c.screen?.let { " · on $it" } ?: ""}", style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
internal fun CrashDetailScreen(core: LoupeCore, a: Actions, path: String) {
    val context = LocalContext.current
    val crash: CrashReport? = remember(path) { CrashReport.read(File(path)) }
    val loaded by core.crashes.items.collectAsState() // still loading when opened from the crash notification
    LaunchedEffect(path, loaded) { if (core.crashes.unseen()?.file?.absolutePath == path) core.crashes.markSeen() }
    if (crash == null) {
        LoupeScreen("Crash", a.back) { pad -> Column(Modifier.padding(pad)) { EmptyState("This crash report was deleted") } }
        return
    }
    LoupeScreen(
        title = crash.exception.substringAfterLast('.'),
        subtitle = Format.dateTime(crash.time),
        onBack = a.back,
        actions = {
            IconButton(onClick = { Files.shareText(context, "Crash: ${crash.title}", crash.asText() + "\n\nLogs:\n" + crash.logs.joinToString("\n")) }) {
                Icon(Icons.Default.Share, contentDescription = "Share")
            }
            IconButton(onClick = { core.crashes.delete(crash); a.back() }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        },
        bottomBar = {
            Button(onClick = { a.navigate(Route.BugReport(crashPath = path)) }, modifier = Modifier.fillMaxWidth().padding(12.dp).height(52.dp)) {
                Text("Create bug report from this crash")
            }
        },
    ) { pad ->
        LazyColumn(contentPadding = pad) {
            item { KeyValue("Exception", crash.title, Red) }
            item { KeyValue("Thread", crash.thread) }
            crash.screen?.let { s -> item { KeyValue("Screen", s) } }
            item { SectionTitle("Stack trace") }
            item { CodeBlock(crash.stackTrace) }
            item { SectionTitle("Last steps (${crash.timeline.size})") }
            item { CodeBlock(crash.timeline.takeLast(40).joinToString("\n").ifEmpty { "None" }) }
            item { SectionTitle("Last requests (${crash.network.size})") }
            item { CodeBlock(crash.network.takeLast(20).joinToString("\n").ifEmpty { "None" }) }
            item { SectionTitle("Last logs (${crash.logs.size})") }
            item { CodeBlock(crash.logs.takeLast(80).joinToString("\n").ifEmpty { "None" }) }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
