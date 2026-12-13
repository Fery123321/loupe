@file:OptIn(ExperimentalMaterial3Api::class)

package io.loupe.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.loupe.internal.BugReportBuilder
import io.loupe.internal.Files
import io.loupe.internal.Format
import io.loupe.internal.Highlighter
import io.loupe.internal.HttpTransaction
import io.loupe.internal.LoupeCore
import io.loupe.internal.MockRule
import io.loupe.internal.TokenType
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
                t.requestBody?.takeIf { it.isNotEmpty() }?.let { body ->
                    DropdownMenuItem(text = { Text("Copy request body") }, onClick = { menu = false; copy(context, "Request body", Format.prettyJson(body)) })
                }
                t.responseBody?.takeIf { it.isNotEmpty() }?.let { body ->
                    DropdownMenuItem(text = { Text("Copy response body") }, onClick = { menu = false; copy(context, "Response body", Format.prettyJson(body)) })
                }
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
                    // Distinct keys so Show/Wrap state is not carried between the Request and Response tabs.
                    1 -> {
                        item(key = "request-headers") { Headers(t.requestHeaders) }
                        item(key = "request-body") { Body(t.requestBody, null) }
                    }
                    else -> {
                        item(key = "response-headers") { Headers(t.responseHeaders) }
                        item(key = "response-body") { Body(t.responseBody, t.responseImage) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Overview(t: HttpTransaction) {
    val status = when {
        t.error != null -> "Failed"
        t.responseCode == null -> "Pending…"
        else -> "${t.responseCode} ${t.responseMessage.orEmpty()}".trim()
    }
    Column(Modifier.padding(bottom = 24.dp)) {
        OverviewGroup("Request") {
            KeyValue("URL", t.url)
            KeyValue("Method", t.method)
            KeyValue("Host", t.host)
            if (t.mockedBy != null) {
                KeyValue("Connection", "None, served by a Loupe mock", Orange)
            } else {
                KeyValue("Host IP", t.hostIp ?: if (t.isPending) "…" else "-")
                KeyValue("Protocol", t.protocol ?: "-")
            }
        }
        OverviewGroup("Result") {
            KeyValue("Status", status, statusColor(t))
            t.error?.let { KeyValue("Error", it, Red) }
            t.mockedBy?.let { KeyValue("Mocked by", it, Orange) }
            t.simulated?.let { KeyValue("Simulated", it, Orange) }
            KeyValue("Content type", t.responseContentType ?: "-")
        }
        if (t.mockedBy == null) OverviewGroup("Security") {
            KeyValue("SSL", if (t.isHttps) "Yes" else "No", if (t.isHttps) Color.Unspecified else Orange)
            if (t.isHttps) {
                KeyValue("TLS version", t.tlsVersion ?: "-")
                KeyValue("Cipher suite", t.cipherSuite ?: "-")
            }
        }
        OverviewGroup("Timing") {
            KeyValue("Request time", Format.dateTime(t.startedAt))
            KeyValue("Response time", t.receivedAt?.let { Format.dateTime(it) } ?: "-")
            KeyValue("Duration", Format.duration(t.durationMs), if ((t.durationMs ?: 0) > 1000) Orange else Color.Unspecified)
        }
        OverviewGroup("Size") {
            KeyValue("Request size", Format.bytes(t.requestSize))
            KeyValue("Response size", Format.bytes(t.responseSize))
            KeyValue("Total size", Format.bytes(t.totalSize))
        }
    }
}

/** A titled card of key/value rows, so the Overview reads in groups like Chucker's. */
@Composable
private fun OverviewGroup(title: String, content: @Composable () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
    )
    Column(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(vertical = 4.dp),
    ) { content() }
}

/**
 * Compact header list: one `name: value` line each (value wraps under itself only when long).
 * Long lists start collapsed so the body is visible without scrolling.
 */
@Composable
private fun Headers(headers: List<Pair<String, String>>) {
    val context = LocalContext.current
    var expanded by rememberSaveable(headers.size) { mutableStateOf(headers.size <= COLLAPSE_HEADERS_ABOVE) }
    SectionHeader(
        title = "Headers",
        detail = if (headers.isEmpty()) null else "${headers.size} · tap one to copy",
        copyLabel = "Headers",
        copyText = headers.takeIf { it.isNotEmpty() }?.joinToString("\n") { (k, v) -> "$k: $v" },
    ) {
        if (headers.size > COLLAPSE_HEADERS_ABOVE) {
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide" else "Show") }
        }
    }
    if (headers.isEmpty()) {
        Text("None", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    if (!expanded) return
    val nameColor = MaterialTheme.colorScheme.primary
    Column(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(vertical = 4.dp),
    ) {
        headers.forEach { (k, v) ->
            Text(
                remember(k, v, nameColor) {
                    buildAnnotatedString {
                        pushStyle(SpanStyle(color = nameColor, fontWeight = FontWeight.SemiBold))
                        append(k)
                        pop()
                        append(": ")
                        append(v)
                    }
                },
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { copy(context, k, v) }
                    .padding(horizontal = 12.dp, vertical = 3.dp),
            )
        }
    }
}

private const val COLLAPSE_HEADERS_ABOVE = 4
private const val MAX_HIGHLIGHT_CHARS = 30_000

@Composable
private fun Body(body: String?, image: ByteArray?) {
    if (image != null) {
        val bmp = remember(image) { runCatching { BitmapFactory.decodeByteArray(image, 0, image.size) }.getOrNull() }
        if (bmp != null) {
            SectionHeader("Body", "Image · ${Format.bytes(image.size.toLong())}")
            Image(bmp.asImageBitmap(), contentDescription = "Response image", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(12.dp))
            Text("${bmp.width} × ${bmp.height} px", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
            return
        }
    }
    if (body.isNullOrEmpty()) {
        SectionHeader("Body")
        Text("Empty", Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val pretty = remember(body) { Format.prettyJson(body) }
    val kind = when {
        pretty.trimStart().let { it.startsWith("{") || it.startsWith("[") } -> "JSON"
        Highlighter.isForm(body) -> "Form"
        else -> "Text"
    }
    var wrap by rememberSaveable { mutableStateOf(false) }
    SectionHeader("Body", "$kind · ${Format.bytes(body.toByteArray().size.toLong())}", copyLabel = "Body", copyText = pretty) {
        TextButton(onClick = { wrap = !wrap }) { Text(if (wrap) "No wrap" else "Wrap") }
    }
    CodeView(pretty, wrap)
    Spacer(Modifier.height(24.dp))
}

/** Section title with an optional detail ("JSON · 274 B") and a Copy button on the right. */
@Composable
private fun SectionHeader(
    title: String,
    detail: String? = null,
    copyLabel: String = title,
    copyText: String? = null,
    extra: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        detail?.let {
            Text(
                "  $it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.weight(1f))
        extra()
        if (copyText != null) TextButton(onClick = { copy(context, copyLabel, copyText) }) { Text("Copy") }
    }
}

/**
 * Syntax-coloured, selectable code view: keys, strings, numbers and true/false/null each get a colour.
 * Unwrapped (default) it keeps the JSON structure intact, shows line numbers and scrolls sideways.
 */
@Composable
private fun CodeView(text: String, wrap: Boolean) {
    val shown = remember(text) {
        if (text.length > 120_000) text.take(120_000) + "\n… (${text.length - 120_000} more characters, use Copy or Share to get everything)" else text
    }
    val dark = isSystemInDarkTheme()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val annotated = remember(shown, dark) {
        val key = if (dark) Color(0xFFA5B4FC) else Color(0xFF4338CA)
        val string = if (dark) Color(0xFF86EFAC) else Color(0xFF15803D)
        val number = if (dark) Color(0xFFFDBA74) else Color(0xFFC2410C)
        val literal = if (dark) Color(0xFFF9A8D4) else Color(0xFFBE185D)
        buildAnnotatedString {
            append(shown)
            // One span per token: past this size colouring costs more than it helps, so show plain text.
            if (shown.length > MAX_HIGHLIGHT_CHARS) return@buildAnnotatedString
            Highlighter.tokens(shown).forEach { tk ->
                val style = when (tk.type) {
                    TokenType.KEY -> SpanStyle(color = key, fontWeight = FontWeight.SemiBold)
                    TokenType.STRING -> SpanStyle(color = string)
                    TokenType.NUMBER -> SpanStyle(color = number)
                    TokenType.LITERAL -> SpanStyle(color = literal, fontWeight = FontWeight.SemiBold)
                    TokenType.PUNCTUATION -> SpanStyle(color = muted)
                }
                addStyle(style, tk.start, tk.end)
            }
        }
    }
    val lineCount = remember(shown) { shown.count { it == '\n' } + 1 }
    val codeStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(vertical = 10.dp),
    ) {
        if (!wrap) {
            Text(
                remember(lineCount) { (1..lineCount).joinToString("\n") },
                style = codeStyle.copy(color = muted.copy(alpha = 0.55f), textAlign = TextAlign.End),
                modifier = Modifier.padding(start = 8.dp, end = 10.dp),
            )
        }
        val scroll = if (wrap) Modifier.padding(horizontal = 12.dp) else Modifier.horizontalScroll(rememberScrollState()).padding(end = 16.dp)
        SelectionContainer(Modifier.weight(1f).then(scroll)) {
            Text(annotated, style = codeStyle, softWrap = wrap)
        }
    }
}
