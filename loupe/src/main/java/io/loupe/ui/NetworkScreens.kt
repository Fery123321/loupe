@file:OptIn(ExperimentalMaterial3Api::class)

package io.loupe.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.loupe.internal.BugReportBuilder
import io.loupe.internal.LoupeCore
import io.loupe.internal.Files
import io.loupe.internal.Format
import io.loupe.internal.HttpTransaction
import io.loupe.internal.MockRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class NetFilter(val label: String, val test: (HttpTransaction) -> Boolean) {
    All("All", { true }),
    Failed("Failed", { it.isError }),
    C4xx("4xx", { (it.responseCode ?: 0) in 400..499 }),
    C5xx("5xx", { (it.responseCode ?: 0) >= 500 }),
    Errors("No response", { it.isFailed }),
    Slow("Slow > 1 s", { (it.durationMs ?: 0) > 1000 }),
    Mocked("Mocked", { it.mockedBy != null || it.simulated != null }),
}

@Composable
internal fun NetworkListScreen(core: LoupeCore, a: Actions) {
    val all by core.networkStore.items.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(NetFilter.All) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val q = query.trim()
    val shown = all.filter { t ->
        filter.test(t) && (q.isEmpty() || t.url.contains(q, true) || t.method.equals(q, true) || t.statusText == q ||
            (q.length >= 3 && (t.responseBody?.contains(q, true) == true || t.requestBody?.contains(q, true) == true)))
    }
    LoupeScreen(
        title = "Network",
        subtitle = "${all.size} ${plural(all.size, "request", "requests")} · ${all.count { it.isError }} failed",
        onBack = a.back,
        actions = {
            IconButton(onClick = {
                scope.launch {
                    val file = withContext(Dispatchers.IO) {
                        File(core.app.cacheDir, "loupe/network-${Format.fileStamp()}.har").apply {
                            parentFile?.mkdirs()
                            writeText(BugReportBuilder.har(core.app, shown.reversed()).toString(2))
                        }
                    }
                    Files.share(context, listOf(file), "Network log (HAR)")
                }
            }) { Icon(Icons.Default.Share, contentDescription = "Share as HAR") }
            IconButton(onClick = { core.networkStore.clear() }) { Icon(Icons.Default.Delete, contentDescription = "Clear") }
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            SearchField(query, { query = it }, "Search URL, status, method or body")
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NetFilter.entries.forEach { f ->
                    val count = if (f == NetFilter.All) all.size else all.count(f.test)
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text("${f.label} ($count)") })
                }
            }
            if (shown.isEmpty()) {
                EmptyState(
                    if (all.isEmpty()) "No requests yet" else "Nothing matches",
                    if (all.isEmpty()) "Use the app to make some network calls. Developers: add LoupeInterceptor() to your OkHttpClient." else "Try another search or filter.",
                )
            } else {
                LazyColumn {
                    items(shown, key = { it.id }) { t ->
                        TransactionRow(t) { a.navigate(Route.NetworkDetail(t.id)) }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionRow(t: HttpTransaction, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickableRow(onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Pill(t.statusText, statusColor(t), Modifier.width(46.dp))
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t.method, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(t.path, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t.host, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(Format.time(t.startedAt).take(8), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Format.duration(t.durationMs), style = MaterialTheme.typography.bodySmall, color = if ((t.durationMs ?: 0) > 1000) Orange else MaterialTheme.colorScheme.onSurfaceVariant)
                if (t.responseSize > 0) Text(Format.bytes(t.responseSize), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (t.error != null) Text(t.error, color = Red, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (t.mockedBy != null || t.simulated != null) Pill("SIM", Orange)
    }
}

@Composable
internal fun NetworkDetailScreen(core: LoupeCore, a: Actions, id: Long) {
    val all by core.networkStore.items.collectAsState()
    val t = all.firstOrNull { it.id == id }
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    if (t == null) {
        LoupeScreen("Request", a.back) { pad -> Column(Modifier.padding(pad)) { EmptyState("This request was cleared") } }
        return
    }
    LoupeScreen(
        title = "${t.method} ${t.path.substringBefore('?')}",
        subtitle = "${t.statusText} · ${Format.duration(t.durationMs)} · ${t.host}",
        onBack = a.back,
        actions = {
            IconButton(onClick = { Files.shareText(context, "${t.method} ${t.url}", Format.transactionText(t)) }) {
                Icon(Icons.Default.Share, contentDescription = "Share")
            }
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Copy URL") }, onClick = { menu = false; copy(context, "URL", t.url) })
                DropdownMenuItem(text = { Text("Copy as cURL") }, onClick = { menu = false; copy(context, "cURL", Format.curl(t)) })
                DropdownMenuItem(text = { Text("Copy everything") }, onClick = { menu = false; copy(context, "Request", Format.transactionText(t)) })
                t.responseBody?.let { body -> DropdownMenuItem(text = { Text("Copy response body") }, onClick = { menu = false; copy(context, "Body", body) }) }
                DropdownMenuItem(text = { Text("Mock this response…") }, onClick = {
                    menu = false
                    a.navigate(
                        Route.RuleEditor(
                            MockRule(
                                name = "${t.method} ${t.path.substringBefore('?')}",
                                method = t.method,
                                urlContains = t.path.substringBefore('?'),
                                code = t.responseCode ?: 500,
                                contentType = t.responseContentType?.substringBefore(';') ?: "application/json",
                                body = t.responseBody?.takeUnless { it.startsWith("(") }?.let { Format.prettyJson(it) } ?: "",
                            ),
                        ),
                    )
                })
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                listOf("Overview", "Request", "Response").forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                }
            }
            LazyColumn(Modifier.fillMaxWidth()) {
                when (tab) {
                    0 -> item { Overview(t) }
                    1 -> item { Headers(t.requestHeaders); Body(t.requestBody, null) }
                    else -> item { Headers(t.responseHeaders); Body(t.responseBody, t.responseImage) }
                }
            }
        }
    }
}

@Composable
private fun Overview(t: HttpTransaction) {
    Column(Modifier.padding(vertical = 8.dp)) {
        KeyValue("URL", t.url)
        KeyValue("Method", t.method)
        KeyValue("Status", t.error?.let { "Failed" } ?: t.responseCode?.let { "$it ${t.responseMessage.orEmpty()}" } ?: "Pending…", statusColor(t))
        t.error?.let { KeyValue("Error", it, Red) }
        t.mockedBy?.let { KeyValue("Mocked by", it, Orange) }
        t.simulated?.let { KeyValue("Simulated", it, Orange) }
        KeyValue("Protocol", t.protocol ?: "-")
        KeyValue("Started", Format.dateTime(t.startedAt))
        KeyValue("Duration", Format.duration(t.durationMs), if ((t.durationMs ?: 0) > 1000) Orange else androidx.compose.ui.graphics.Color.Unspecified)
        KeyValue("Request size", Format.bytes(t.requestSize))
        KeyValue("Response size", Format.bytes(t.responseSize))
        KeyValue("Content type", t.responseContentType ?: "-")
    }
}

@Composable
private fun Headers(headers: List<Pair<String, String>>) {
    SectionTitle("Headers (${headers.size})")
    if (headers.isEmpty()) Text("None", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    headers.forEach { (k, v) ->
        Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
            Text("$k: ", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(v, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Body(body: String?, image: ByteArray?) {
    SectionTitle("Body")
    if (image != null) {
        val bmp = remember(image) { runCatching { BitmapFactory.decodeByteArray(image, 0, image.size) }.getOrNull() }
        if (bmp != null) {
            Image(bmp.asImageBitmap(), contentDescription = "Response image", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(12.dp))
            Text("${bmp.width} × ${bmp.height} px", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
            return
        }
    }
    if (body.isNullOrEmpty()) {
        Text("Empty", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        val pretty = remember(body) { Format.prettyJson(body) }
        CodeBlock(pretty)
    }
}
