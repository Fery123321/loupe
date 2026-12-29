package io.loupe.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.loupe.LoupeLevel
import io.loupe.internal.LoupeCore
import io.loupe.internal.PanelRegistry

@Composable
internal fun HomeScreen(core: LoupeCore, a: Actions) {
    val tx by core.networkStore.items.collectAsState()
    val logs by core.logs.items.collectAsState()
    val timeline by core.timeline.items.collectAsState()
    val crashes by core.crashes.items.collectAsState()
    val unseenCrash by core.crashes.unseenFlow.collectAsState()
    val notificationsAllowed by core.notifier.permission.collectAsState()
    val sim by core.simulator.state.collectAsState()
    val recording by core.recording.collectAsState()
    val captures by core.captures.items.collectAsState()
    val panel by PanelRegistry.items.collectAsState()
    val pm = core.app.packageManager
    val appLabel = core.app.applicationInfo.loadLabel(pm).toString()
    val version = runCatching { pm.getPackageInfo(core.app.packageName, 0).versionName }.getOrNull() ?: ""

    LoupeScreen(
        title = "Loupe",
        subtitle = "$appLabel $version",
        onBack = null,
        actions = { IconButton(onClick = a.close) { Icon(Icons.Default.Close, contentDescription = "Close Loupe") } },
    ) { pad ->
        LazyColumn(contentPadding = pad) {
            if (unseenCrash) item {
                val c = core.crashes.unseen()
                Banner(
                    color = Red, title = "The app crashed in the last session",
                    text = c?.title ?: "",
                    primary = "Report bug" to { a.navigate(Route.BugReport(crashPath = c?.file?.absolutePath)) },
                    secondary = "View crash" to { c?.let { a.navigate(Route.CrashDetail(it.file.absolutePath)) } },
                )
            }
            if (sim.isActive) item {
                Banner(
                    color = Orange, title = "Network simulator is on", text = sim.describe(),
                    primary = "Turn off" to { core.simulator.turnOff() },
                    secondary = "Settings" to { a.navigate(Route.Simulator) },
                )
            }
            if (core.config.showNotification && !notificationsAllowed) item {
                Banner(
                    color = Color.Unspecified, title = "Allow notifications",
                    text = "Live counters and a \"Report bug\" shortcut appear in the notification shade.",
                    primary = "Allow" to a.requestNotifications, secondary = null,
                )
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Button(
                        onClick = { a.navigate(Route.BugReport()) },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Report a bug", style = MaterialTheme.typography.titleMedium) }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = a.screenshot, modifier = Modifier.weight(1f).height(48.dp)) { Text("Screenshot") }
                        OutlinedButton(
                            onClick = a.record, modifier = Modifier.weight(1f).height(48.dp),
                            colors = if (recording) ButtonDefaults.outlinedButtonColors(contentColor = Red) else ButtonDefaults.outlinedButtonColors(),
                        ) { Text(if (recording) "Stop recording" else "Record screen") }
                    }
                }
            }
            item {
                val failed = tx.count { it.isError }
                HomeRow("Network", "${tx.size} ${plural(tx.size, "request", "requests")}", if (failed > 0) "$failed failed" else null, Red) { a.navigate(Route.Network) }
            }
            item {
                val errors = logs.count { it.level >= LoupeLevel.ERROR }
                HomeRow("Logs", "${logs.size} ${plural(logs.size, "entry", "entries")}", if (errors > 0) "$errors ${plural(errors, "error", "errors")}" else null, Red) { a.navigate(Route.Logs) }
            }
            item { HomeRow("Timeline", "${timeline.size} ${plural(timeline.size, "event", "events")}") { a.navigate(Route.Timeline) } }
            item {
                if (crashes.isEmpty()) HomeRow("Crashes", "None") { a.navigate(Route.Crashes) }
                else HomeRow("Crashes", null, "${crashes.size} saved", Red) { a.navigate(Route.Crashes) }
            }
            item { HomeRow("Screenshots & recordings", if (captures.isEmpty()) "None" else "${captures.size} saved") { a.navigate(Route.Captures) } }
            item { SectionTitle("This app") }
            item { HomeRow("Network simulator", if (sim.isActive) null else "Off", sim.describe().ifEmpty { null }, Orange) { a.navigate(Route.Simulator) } }
            if (panel.isNotEmpty()) item { HomeRow("Developer panel", "${panel.size} ${plural(panel.size, "option", "options")}") { a.navigate(Route.Panel) } }
            item { HomeRow("Tools", "Grid, dark mode, reset") { a.navigate(Route.Tools) } }
            item { HomeRow("App & device info", null) { a.navigate(Route.Info) } }
            item {
                Text(
                    "Tip: long-press the Loupe bubble to take a screenshot from any screen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

/** Something that needs attention. Only the title carries [color]. */
@Composable
private fun Banner(color: Color, title: String, text: String, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>?) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface, shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(title, color = color, fontWeight = FontWeight.SemiBold)
            if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (secondary != null) TextButton(onClick = secondary.second) { Text(secondary.first) }
                TextButton(onClick = primary.second) { Text(primary.first) }
            }
        }
    }
}

/** A destination with what is in it: a neutral [value], and an [alert] when something needs a look. */
@Composable
private fun HomeRow(title: String, value: String?, alert: String? = null, alertColor: Color = Color.Unspecified, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickableRow(onClick).heightIn(min = 52.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            buildAnnotatedString {
                value?.let { append(it) }
                if (value != null && alert != null) append(", ")
                alert?.let { withStyle(SpanStyle(color = alertColor, fontWeight = FontWeight.SemiBold)) { append(it) } }
            },
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 16.dp, end = 4.dp),
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
    }
    HorizontalDivider(Modifier.padding(start = 16.dp))
}
