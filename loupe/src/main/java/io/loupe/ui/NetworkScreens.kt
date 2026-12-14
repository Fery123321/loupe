@file:OptIn(ExperimentalMaterial3Api::class)

package io.loupe.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import okio.utf8Size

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
    // Searching bodies can mean megabytes of text, so filter off the main thread; the last result stays until the new one is ready.
    val shown by produceState(remember { all.filter { matches(it, filter, q, searchBodies = false) } }, all, filter, q) {
        value = withContext(Dispatchers.Default) { all.filter { matches(it, filter, q, searchBodies = true) } }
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
                            bufferedWriter().use { BugReportBuilder.writeHar(core.app, shown.reversed(), it) }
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

private fun matches(t: HttpTransaction, filter: NetFilter, q: String, searchBodies: Boolean): Boolean =
    filter.test(t) && (q.isEmpty() || t.url.contains(q, true) || t.method.equals(q, true) || t.statusText == q ||
        (searchBodies && q.length >= 3 && (t.responseBody?.contains(q, true) == true || t.requestBody?.contains(q, true) == true)))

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
    // Only this transaction: other requests coming in must not recompose the detail.
    val t = remember(id) { core.networkStore.items.map { list -> list.firstOrNull { it.id == id } }.distinctUntilChanged() }
        .collectAsState(remember(id) { core.networkStore.find(id) }).value
    val context = LocalContext.current
    val pager = rememberPagerState { 3 }
    val scope = rememberCoroutineScope()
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
            TabRow(selectedTabIndex = pager.currentPage) {
                listOf("Overview", "Request", "Response").forEachIndexed { i, label ->
                    Tab(selected = pager.currentPage == i, onClick = { scope.launch { pager.animateScrollToPage(i) } }, text = { Text(label) })
                }
            }
            // Swipe between tabs. A body that scrolls sideways scrolls first; the page turns once it reaches its edge.
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                LazyColumn(Modifier.fillMaxSize()) {
                    when (page) {
                        0 -> item { Overview(t) }
                        1 -> {
                            item { Headers(t.requestHeaders) }
                            item { Body(t.requestBody, null) }
                        }
                        else -> {
                            item { Headers(t.responseHeaders) }
                            item { Body(t.responseBody, t.responseImage) }
                        }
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
private const val MAX_SHOWN_CHARS = 40_000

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
    val dark = isSystemInDarkTheme()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Formatting and colouring a large body takes long on a slow phone: do it off the main thread.
    val code by produceState<CodeText?>(null, body, dark, muted) {
        value = withContext(Dispatchers.Default) { CodeText.of(body, dark, muted) }
    }
    var wrap by rememberSaveable { mutableStateOf(false) }
    val c = code
    if (c == null) {
        SectionHeader("Body", "Formatting…")
        return
    }
    SectionHeader("Body", "${c.kind} · ${c.size}", copyLabel = "Body", copyText = c.pretty) {
        TextButton(onClick = { wrap = !wrap }) { Text(if (wrap) "No wrap" else "Wrap") }
    }
    CodeView(c, wrap)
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
 *
 * It is a read-only text field rather than selectable Text: a text field scrolls itself to keep a dragged
 * selection handle in view, so a long body can be selected by dragging past the bottom of the screen.
 * Its height is capped for the same reason (the field only scrolls inside a bounded height).
 */
@Composable
private fun CodeView(code: CodeText, wrap: Boolean) {
    val shown = code.shown
    val transformation = remember(code, wrap) {
        val transformed = if (wrap) code.plain else code.numbered
        VisualTransformation { transformed }
    }
    // Only the selection changes: the field is read-only, so the text always stays `shown`.
    var value by remember(shown) { mutableStateOf(TextFieldValue(shown)) }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    val sideways = if (wrap) Modifier else Modifier.horizontalScroll(rememberScrollState())
    // Selecting starts by focusing the field: scroll the whole box on screen so its own scrolling can follow the handle.
    val wholeBox = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(wholeBox)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .then(sideways),
    ) {
        BasicTextField(
            value = value,
            onValueChange = { if (it.text == shown) value = it },
            readOnly = true,
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface),
            visualTransformation = transformation,
            cursorBrush = SolidColor(Color.Transparent),
            modifier = Modifier
                .heightIn(max = maxHeight)
                .onFocusChanged { if (it.isFocused) scope.launch { wholeBox.bringIntoView() } }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

/** A body ready to show: pretty-printed, coloured, with and without line numbers. Pure data, built off the main thread. */
private class CodeText(
    val pretty: String,
    val shown: String,
    val kind: String,
    val size: String,
    val plain: TransformedText,
    val numbered: TransformedText,
) {
    companion object {
        fun of(body: String, dark: Boolean, muted: Color): CodeText {
            val pretty = Format.prettyJson(body)
            val kind = when {
                pretty.trimStart().let { it.startsWith("{") || it.startsWith("[") } -> "JSON"
                Highlighter.isForm(body) -> "Form"
                else -> "Text"
            }
            val shown = if (pretty.length > MAX_SHOWN_CHARS) {
                pretty.take(MAX_SHOWN_CHARS) + "\n… (${pretty.length - MAX_SHOWN_CHARS} more characters, use Copy or Share to get everything)"
            } else {
                pretty
            }
            val annotated = highlight(shown, dark, muted)
            return CodeText(
                pretty, shown, kind, Format.bytes(body.utf8Size()),
                TransformedText(annotated, OffsetMapping.Identity), withLineNumbers(annotated, muted.copy(alpha = 0.55f)),
            )
        }

        private fun highlight(text: String, dark: Boolean, muted: Color): AnnotatedString = buildAnnotatedString {
            append(text)
            // One span per token: past this size colouring costs more than it helps, so show plain text.
            if (text.length > MAX_HIGHLIGHT_CHARS) return@buildAnnotatedString
            val key = SpanStyle(color = if (dark) Color(0xFFA5B4FC) else Color(0xFF4338CA), fontWeight = FontWeight.SemiBold)
            val string = SpanStyle(color = if (dark) Color(0xFF86EFAC) else Color(0xFF15803D))
            val number = SpanStyle(color = if (dark) Color(0xFFFDBA74) else Color(0xFFC2410C))
            val literal = SpanStyle(color = if (dark) Color(0xFFF9A8D4) else Color(0xFFBE185D), fontWeight = FontWeight.SemiBold)
            val punctuation = SpanStyle(color = muted)
            Highlighter.tokens(text).forEach { tk ->
                val style = when (tk.type) {
                    TokenType.KEY -> key
                    TokenType.STRING -> string
                    TokenType.NUMBER -> number
                    TokenType.LITERAL -> literal
                    TokenType.PUNCTUATION -> punctuation
                }
                addStyle(style, tk.start, tk.end)
            }
        }
    }
}

/**
 * Puts a right-aligned line number in front of every line. Selection and Copy work on the original text,
 * so the numbers are never copied: an offset inside a number maps to the start of its line.
 */
internal fun withLineNumbers(code: AnnotatedString, color: Color): TransformedText {
    val starts = buildList { add(0); code.text.forEachIndexed { i, c -> if (c == '\n') add(i + 1) } }.toIntArray()
    val digits = starts.size.toString().length
    val prefix = digits + 2
    val text = buildAnnotatedString {
        starts.forEachIndexed { i, start ->
            withStyle(SpanStyle(color = color)) { append((i + 1).toString().padStart(digits) + "  ") }
            append(code.subSequence(start, starts.getOrElse(i + 1) { code.length }))
        }
    }
    val mapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            val line = starts.binarySearch(offset).let { if (it >= 0) it else -it - 2 }
            return offset + (line + 1) * prefix
        }

        override fun transformedToOriginal(offset: Int): Int {
            // Line i starts at starts[i] + i * prefix in the transformed text; its code follows the number.
            var lo = 0
            var hi = starts.lastIndex
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (starts[mid] + mid * prefix <= offset) lo = mid else hi = mid - 1
            }
            return (offset - (lo + 1) * prefix).coerceIn(starts[lo], code.length)
        }
    }
    return TransformedText(text, mapping)
}
