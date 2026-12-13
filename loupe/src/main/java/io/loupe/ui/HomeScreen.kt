@file:OptIn(ExperimentalMaterial3Api::class)

package io.loupe.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                    color = Orange, title = "Network simulator is ON", text = sim.describe(),
                    primary = "Turn off" to { core.simulator.turnOff() },
                    secondary = "Settings" to { a.navigate(Route.Simulator) },
                )
            }
            if (core.config.showNotification && !notificationsAllowed) item {
                Banner(
                    color = Indigo, title = "Allow notifications",
                    text = "Live counters and a \"Report bug\" shortcut appear in the notification shade.",
                    primary = "Allow" to a.requestNotifications, secondary = null,
                )
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Button(
                        onClick = { a.navigate(Route.BugReport()) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) { Text("Report a bug", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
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
                val logErrors = logs.count { it.level >= LoupeLevel.ERROR }
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard("Network", "${tx.size}", if (failed > 0) "$failed failed" else "no failures", if (failed > 0) Red else Green, Modifier.weight(1f)) { a.navigate(Route.Network) }
                        StatCard("Logs", "${logs.size}", if (logErrors > 0) "$logErrors ${plural(logErrors, "error", "errors")}" else "no errors", if (logErrors > 0) Red else Green, Modifier.weight(1f)) { a.navigate(Route.Logs) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard("Timeline", "${timeline.size}", "screens, taps, events", Gray, Modifier.weight(1f)) { a.navigate(Route.Timeline) }
                        StatCard("Crashes", "${crashes.size}", if (crashes.isEmpty()) "none saved" else "tap to review", if (crashes.isEmpty()) Green else Red, Modifier.weight(1f)) { a.navigate(Route.Crashes) }
                    }
                }
            }
            item { SectionTitle("Test & configure") }
            item {
                NavRow(Icons.Default.Warning, "Network simulator", if (sim.isActive) sim.describe() else "Offline, slow network, failures, mock responses") { a.navigate(Route.Simulator) }
            }
            if (panel.isNotEmpty()) item {
                NavRow(Icons.Default.Settings, "Developer panel", "${panel.size} options from the app team") { a.navigate(Route.Panel) }
            }
            item { NavRow(Icons.Default.PlayArrow, "Screenshots & recordings", "${captures.size} saved") { a.navigate(Route.Captures) } }
            item { SectionTitle("About this build") }
            item { NavRow(Icons.Default.Info, "App & device info", "Version, device, permissions — copy in one tap") { a.navigate(Route.Info) } }
            item { NavRow(Icons.Default.Build, "Tools", "Grid overlay, slow animations, dark mode, restart, clear data") { a.navigate(Route.Tools) } }
            item { NavRow(Icons.AutoMirrored.Filled.List, "Timeline", "What happened, step by step") { a.navigate(Route.Timeline) } }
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

@Composable
private fun Banner(color: Color, title: String, text: String, primary: Pair<String, () -> Unit>, secondary: Pair<String, () -> Unit>?) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(title, color = color, fontWeight = FontWeight.Bold)
            if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (secondary != null) TextButton(onClick = secondary.second) { Text(secondary.first) }
                TextButton(onClick = primary.second) { Text(primary.first, fontWeight = FontWeight.Bold, color = color) }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, hint: String, hintColor: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier) {
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = hintColor)
        }
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle, maxLines = 1) },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp)) },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickableRow(onClick),
    )
    HorizontalDivider(Modifier.padding(start = 56.dp))
}

internal fun Modifier.clickableRow(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)
