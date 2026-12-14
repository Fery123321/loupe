@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package io.loupe.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.loupe.internal.LoupeCore
import io.loupe.internal.DeviceInfo
import io.loupe.internal.Files
import io.loupe.internal.MockRule
import io.loupe.internal.PanelItem
import io.loupe.internal.PanelRegistry
import io.loupe.internal.Tools
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ------------------------------------------------------------------------------- Network simulator

@Composable
internal fun SimulatorScreen(core: LoupeCore, a: Actions) {
    val s by core.simulator.state.collectAsState()
    LoupeScreen(
        title = "Network simulator",
        subtitle = if (s.isActive) "ON · ${s.describe()}" else "Off — requests go to the real server",
        onBack = a.back,
        actions = { TextButton(onClick = { core.simulator.turnOff() }, enabled = s.isActive) { Text("Turn all off") } },
    ) { pad ->
        LazyColumn(contentPadding = pad) {
            item {
                Text(
                    "Affects every request that goes through LoupeInterceptor. Settings survive app restarts, and the bubble turns orange while anything is on.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            item { SectionTitle("Quick presets") }
            item {
                FlowRow(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Preset("Offline", s.offline && s.delayMs == 0 && s.failureRate == 0) { core.simulator.update { it.copy(offline = true, delayMs = 0, failureRate = 0) } }
                    Preset("Slow network (+3 s)", !s.offline && s.delayMs == 3000 && s.failureRate == 0) { core.simulator.update { it.copy(offline = false, delayMs = 3000, failureRate = 0) } }
                    Preset("Flaky (30% fail)", !s.offline && s.failureRate == 30) { core.simulator.update { it.copy(offline = false, delayMs = 800, failureRate = 30) } }
                    Preset("Timeout-ish (+15 s)", s.delayMs == 15000) { core.simulator.update { it.copy(offline = false, delayMs = 15000, failureRate = 0) } }
                }
            }
            item { SectionTitle("Connection") }
            item {
                SwitchRow("Offline mode", "Every request fails with UnknownHostException, like airplane mode.", s.offline) { v ->
                    core.simulator.update { it.copy(offline = v) }
                }
            }
            item {
                SliderRow("Extra delay", s.delayMs, 0..15000, 250, "ms") { v -> core.simulator.update { it.copy(delayMs = v) } }
            }
            item {
                SliderRow("Random failures", s.failureRate, 0..100, 5, "%") { v -> core.simulator.update { it.copy(failureRate = v) } }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Mock responses (${s.rules.size})", Modifier.weight(1f))
                    TextButton(onClick = { a.navigate(Route.RuleEditor(null)) }) {
                        Icon(Icons.Default.Add, contentDescription = null); Text("Add")
                    }
                }
            }
            if (s.rules.isEmpty()) item {
                Text(
                    "Return any status code or body without changing the backend. Fastest way: open a request in Network › ⋮ › \"Mock this response…\".",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            s.rules.forEach { rule ->
                item(key = rule.id) {
                    ListItem(
                        headlineContent = { Text(rule.name, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text("${rule.method} …${rule.urlContains} → ${rule.code}${if (rule.delayMs > 0) " after ${rule.delayMs} ms" else ""}") },
                        trailingContent = { Switch(checked = rule.enabled, onCheckedChange = { v -> core.simulator.upsertRule(rule.copy(enabled = v)) }) },
                        modifier = Modifier.clickableRow { a.navigate(Route.RuleEditor(rule)) },
                    )
                    HorizontalDivider()
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun Preset(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
internal fun SwitchRow(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = description?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickableRow { onChange(!checked) },
    )
}

@Composable
private fun SliderRow(title: String, value: Int, range: IntRange, step: Int, unit: String, onChange: (Int) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row {
            Text(title, Modifier.weight(1f))
            Text("${local.roundToInt()} $unit", fontWeight = FontWeight.Bold, color = if (local > 0) Orange else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = local,
            onValueChange = { local = ((it / step).roundToInt() * step).toFloat() },
            onValueChangeFinished = { onChange(local.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
internal fun RuleEditorScreen(core: LoupeCore, a: Actions, initial: MockRule?) {
    val base = initial ?: MockRule(name = "", urlContains = "", body = "{\n  \"message\": \"mocked by Loupe\"\n}")
    var name by remember { mutableStateOf(base.name) }
    var method by remember { mutableStateOf(base.method) }
    var url by remember { mutableStateOf(base.urlContains) }
    var code by remember { mutableStateOf(base.code.toString()) }
    var type by remember { mutableStateOf(base.contentType) }
    var delay by remember { mutableStateOf(base.delayMs.toString()) }
    var body by remember { mutableStateOf(base.body) }
    val exists = core.simulator.state.value.rules.any { it.id == base.id }
    val codeInt = code.toIntOrNull()
    val valid = codeInt != null && codeInt in 100..599
    LoupeScreen(
        title = if (exists) "Edit mock" else "New mock",
        subtitle = "Served instead of the real response",
        onBack = a.back,
        actions = {
            if (exists) IconButton(onClick = { core.simulator.deleteRule(base.id); a.back() }) { Icon(Icons.Default.Delete, contentDescription = "Delete rule") }
        },
        bottomBar = {
            Button(
                onClick = {
                    core.simulator.upsertRule(
                        base.copy(
                            name = name.ifBlank { "$method $url" }, method = method, urlContains = url.trim(), code = codeInt ?: 200,
                            contentType = type.ifBlank { "application/json" }, delayMs = delay.toIntOrNull() ?: 0, body = body, enabled = true,
                        ),
                    )
                    a.back()
                },
                enabled = valid,
                modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
            ) { Text("Save and enable") }
        },
    ) { pad ->
        // Not contentPadding: the list must end above the bottom bar (and the keyboard under it), or a focused field stays hidden.
        BoxWithConstraints(Modifier.padding(pad)) {
            // A fixed height that always fits above the keyboard: the body field then scrolls itself to keep the
            // cursor and a dragged selection handle in view. A field that grew with its text would push them
            // off screen, since the list does not follow a growing field.
            val bodyHeight = (maxHeight - 24.dp).coerceIn(96.dp, 360.dp)
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text("Method", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("ANY", "GET", "POST", "PUT", "PATCH", "DELETE").forEach { m ->
                                FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                            }
                        }
                        OutlinedTextField(url, { url = it }, label = { Text("URL contains") }, supportingText = { Text("e.g. /v1/profile — empty matches every request") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Text("Status code", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("200", "201", "204", "400", "401", "403", "404", "409", "422", "429", "500", "502", "503").forEach { c ->
                                FilterChip(selected = code == c, onClick = { code = c }, label = { Text(c) })
                            }
                        }
                        OutlinedTextField(
                            code, { code = it.filter(Char::isDigit).take(3) }, label = { Text("Custom status code") }, singleLine = true,
                            isError = !valid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            delay, { delay = it.filter(Char::isDigit).take(6) }, label = { Text("Delay before responding (ms)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(type, { type = it }, label = { Text("Content-Type") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            body, { body = it }, label = { Text("Response body") },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                            modifier = Modifier.fillMaxWidth().height(bodyHeight),
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------- Developer panel

@Composable
internal fun PanelScreen(core: LoupeCore, a: Actions) {
    val items by PanelRegistry.items.collectAsState()
    val snackbar = rememberSnackbar()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var confirmReset by remember { mutableStateOf(false) }
    val changed: (PanelItem) -> Unit = { item ->
        if (item.requiresRestart) scope.launch {
            val r = snackbar.showSnackbar("\"${item.title}\" applies after a restart", actionLabel = "Restart now", duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) Tools.restartApp(context)
        }
    }
    LoupeScreen(
        title = "Developer panel",
        subtitle = "Options provided by the app team",
        onBack = a.back,
        snackbar = snackbar,
        actions = { IconButton(onClick = { confirmReset = true }) { Icon(Icons.Default.Refresh, contentDescription = "Reset to defaults") } },
    ) { pad ->
        if (items.isEmpty()) {
            Column(Modifier.padding(pad)) { EmptyState("No options yet", "Developers: declare them with Loupe.toggle / choice / text / slider / action / info.") }
            return@LoupeScreen
        }
        // Not contentPadding: text options must scroll above the keyboard, not stay hidden behind it.
        LazyColumn(Modifier.padding(pad)) {
            items.groupBy { it.section }.forEach { (section, list) ->
                item { SectionTitle(section) }
                list.forEach { item -> item { PanelRow(item, core) { changed(item) } } }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset all options?") },
        text = { Text("Every value goes back to the default defined by the app.") },
        confirmButton = { TextButton(onClick = { PanelRegistry.resetAll(); confirmReset = false }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
    )
}

@Composable
private fun PanelRow(item: PanelItem, core: LoupeCore, onChanged: () -> Unit) {
    val restart = if (item.requiresRestart) " · needs restart" else ""
    when (item) {
        is PanelItem.Toggle -> {
            val v by item.value.flow.collectAsState()
            SwitchRow(item.title, (item.description ?: "") + restart, v) { item.value.set(it); onChanged() }
        }
        is PanelItem.Choice -> {
            val v by item.value.flow.collectAsState()
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text(item.title, style = MaterialTheme.typography.bodyLarge)
                (item.description ?: restart.removePrefix(" · ").takeIf { it.isNotEmpty() })?.let {
                    Text(it + if (item.description != null) restart else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item.options.forEach { o ->
                    Row(Modifier.fillMaxWidth().clickableRow { if (o != v) { item.value.set(o); onChanged() } }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = o == v, onClick = { if (o != v) { item.value.set(o); onChanged() } })
                        Text(o)
                    }
                }
            }
            HorizontalDivider()
        }
        is PanelItem.Text -> {
            val v by item.value.flow.collectAsState()
            var draft by remember(v) { mutableStateOf(v) }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                OutlinedTextField(
                    draft, { draft = it }, label = { Text(item.title) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = (item.description ?: restart.removePrefix(" · ").takeIf { it.isNotEmpty() })?.let { { Text(it) } },
                    trailingIcon = {
                        if (draft != v) TextButton(onClick = { item.value.set(draft); onChanged() }) { Text("Save") }
                    },
                )
            }
        }
        is PanelItem.Slider -> {
            val v by item.value.flow.collectAsState()
            Column {
                SliderRow(item.title, v, item.range, 1.coerceAtLeast((item.range.last - item.range.first) / 100), item.unit) { item.value.set(it); onChanged() }
                item.description?.let { Text(it + restart, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        is PanelItem.Action -> {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                OutlinedButton(onClick = {
                    runCatching { item.action.run() }.onFailure { core.toast("${item.title} failed: ${it.message}") }
                }, modifier = Modifier.fillMaxWidth()) { Text(item.title) }
                item.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        is PanelItem.Info -> KeyValue(item.title, runCatching { item.value() }.getOrElse { "error: ${it.message}" })
    }
}

// ------------------------------------------------------------------------------- App & device info

@Composable
internal fun InfoScreen(core: LoupeCore, a: Actions) {
    val context = LocalContext.current
    val sections = remember { DeviceInfo.sections(core.app) }
    LoupeScreen(
        title = "App & device info",
        onBack = a.back,
        actions = {
            TextButton(onClick = { copy(context, "Device info", DeviceInfo.text(core.app)) }) { Text("Copy all") }
            IconButton(onClick = { Files.shareText(context, "Device info", DeviceInfo.text(core.app)) }) { Icon(Icons.Default.Share, contentDescription = "Share") }
        },
    ) { pad ->
        LazyColumn(contentPadding = pad) {
            sections.forEach { s ->
                item { SectionTitle(s.title) }
                s.rows.forEach { (k, v) ->
                    item {
                        KeyValue(k, v, if (s.title == "Permissions") (if (v == "granted") Green else Red) else androidx.compose.ui.graphics.Color.Unspecified)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

// ------------------------------------------------------------------------------- Tools

@Composable
internal fun ToolsScreen(core: LoupeCore, a: Actions) {
    val context = LocalContext.current
    val grid by core.gridOverlay.collectAsState()
    val slow by core.slowAnimations.collectAsState()
    val hidden by core.bubbleHidden.collectAsState()
    var night by remember { mutableIntStateOf(Tools.nightMode(context)) }
    var confirm by remember { mutableStateOf<String?>(null) }
    LoupeScreen(title = "Tools", onBack = a.back) { pad ->
        LazyColumn(contentPadding = pad) {
            item { SectionTitle("Inspect the UI") }
            item { SwitchRow("Grid overlay", "8 dp grid and 16 dp keylines on every screen", grid) { core.gridOverlay.value = it } }
            item {
                SwitchRow("Slow animations (5×)", "Only this app; no developer options needed", slow) {
                    if (Tools.setAnimationScale(if (it) 5f else 1f)) core.slowAnimations.value = it
                    else core.toast("Not supported on this device")
                }
            }
            item { SwitchRow("Hide the Loupe bubble", "Until the app restarts. Open Loupe from the notification or the Loupe launcher icon.", hidden) { core.bubbleHidden.value = it } }
            if (Build.VERSION.SDK_INT >= 31) {
                item { SectionTitle("Dark mode (this app only)") }
                item {
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("System", "Light", "Dark").forEachIndexed { i, label ->
                            FilterChip(selected = night == i, onClick = { if (Tools.setNightMode(context, i)) night = i }, label = { Text(label) })
                        }
                    }
                }
            }
            item { SectionTitle("Shortcuts") }
            item { ToolButton("App settings (permissions, notifications, storage)") { Tools.openAppSettings(context) } }
            item { ToolButton("App language") { Tools.openLanguageSettings(context) } }
            item { ToolButton("Developer options") { if (!Tools.openDeveloperOptions(context)) core.toast("Developer options are not enabled on this device") } }
            item { SectionTitle("Reset") }
            item { ToolButton("Restart the app") { confirm = "restart" } }
            item { ToolButton("Clear Loupe data (requests, logs, timeline, captures, crashes)") { confirm = "loupe" } }
            item { ToolButton("Clear ALL app data (logs out, like a fresh install)", danger = true) { confirm = "wipe" } }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    confirm?.let { what ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = {
                Text(
                    when (what) {
                        "restart" -> "Restart the app?"
                        "loupe" -> "Clear Loupe data?"
                        else -> "Clear all app data?"
                    },
                )
            },
            text = {
                Text(
                    when (what) {
                        "restart" -> "The app closes and opens again on its start screen."
                        "loupe" -> "Requests, logs, timeline, screenshots, recordings and crash reports are deleted. App data is not touched."
                        else -> "Everything the app stored is deleted (accounts, settings, cache). The app closes. This cannot be undone."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    when (what) {
                        "restart" -> Tools.restartApp(context)
                        "loupe" -> {
                            core.networkStore.clear(); core.logs.clear(); core.timeline.clear(); core.captures.clear(); core.crashes.clear()
                            core.toast("Loupe data cleared")
                        }
                        else -> Tools.clearAppData(context)
                    }
                }) { Text(if (what == "wipe") "Delete everything" else "OK", color = if (what == "wipe") Red else MaterialTheme.colorScheme.primary) }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToolButton(label: String, danger: Boolean = false, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        colors = if (danger) ButtonDefaults.outlinedButtonColors(contentColor = Red) else ButtonDefaults.outlinedButtonColors(),
    ) { Text(label) }
}
