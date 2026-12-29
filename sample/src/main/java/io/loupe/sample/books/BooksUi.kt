package io.loupe.sample.books

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import java.util.Locale
import kotlin.math.roundToInt

/** An entry in the app's overflow menu, e.g. a way into the debug tools. */
class MenuEntry(val label: String, val onClick: () -> Unit)

/**
 * The whole book app. [track] receives one line per screen and user action (for logs and timelines);
 * [pageSize] is how many rows a ranking shows before loading the next page.
 */
@Composable
fun BooksApp(
    api: BookApi,
    menu: List<MenuEntry>,
    track: (String) -> Unit = {},
    pageSize: () -> Int = { 25 },
) {
    // Routes as strings ("book/dune") so the back stack survives rotation and process death.
    val stack = rememberSaveable(saver = listSaver({ it.toList() }, { it.toMutableStateList() })) { mutableListOf("home").toMutableStateList() }
    val route = stack.last()
    val open: (String) -> Unit = { next ->
        stack.add(next)
        track("Opened $next")
    }
    // Keeps each screen's own state (category, filter, scroll position) while another one is on top of it.
    val states = rememberSaveableStateHolder()
    val back = { states.removeState("${stack.lastIndex}:${stack.last()}"); stack.removeAt(stack.lastIndex); Unit }
    BackHandler(enabled = stack.size > 1, onBack = back)
    val (kind, arg) = route.substringBefore('/') to route.substringAfter('/', "")
    states.SaveableStateProvider("${stack.lastIndex}:$route") {
        when (kind) {
            "book" -> BookScreen(api, arg, back, open)
            "author" -> AuthorScreen(api, arg, back, open)
            "series" -> SeriesScreen(api, arg, back, open)
            "category" -> CategoryScreen(api, arg, pageSize, back, open)
            else -> HomeScreen(api, menu, pageSize, track, open)
        }
    }
}

@Composable
fun BooksTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFFB4A7FF), secondary = Color(0xFFF2B880))
        else -> lightColorScheme(primary = Color(0xFF4F46E5), secondary = Color(0xFFB45309))
    }
    MaterialTheme(colorScheme = colors, content = content)
}

// ------------------------------------------------------------------------------------------ Home

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(api: BookApi, menu: List<MenuEntry>, pageSize: () -> Int, track: (String) -> Unit, open: (String) -> Unit) {
    var category by rememberSaveable { mutableStateOf("fantasy") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    val categories = load(Unit) { fresh -> api.categories(fresh) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searching) {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Filter by title or author") },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Column {
                            Text("Top Books")
                            Text("The best-rated books, by category", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                actions = {
                    if (searching) {
                        IconButton(onClick = { searching = false; query = "" }) { Icon(Icons.Filled.Close, "Close filter") }
                    } else {
                        IconButton(onClick = { searching = true }) { Icon(Icons.Filled.Search, "Filter") }
                    }
                    if (menu.isNotEmpty()) {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            menu.forEach { entry -> DropdownMenuItem(text = { Text(entry.label) }, onClick = { menuOpen = false; entry.onClick() }) }
                        }
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            when (val state = categories.state) {
                is Load.Ok -> LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.value, key = { it.id }) { c ->
                        FilterChip(
                            selected = c.id == category,
                            onClick = { category = c.id; track("Category: ${c.name}") },
                            label = { Text(c.name) },
                        )
                    }
                }
                is Load.Failed -> ErrorMessage(state.error, onRetry = { categories.reload(false) }, modifier = Modifier.height(140.dp))
                Load.Loading -> Spacer(Modifier.height(48.dp))
            }
            RankingList(api, category, pageSize, query, open, Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryScreen(api: BookApi, category: String, pageSize: () -> Int, back: () -> Unit, open: (String) -> Unit) {
    // The category list is small and usually cached already; the ranking itself loads once, below.
    val title = load(category) { api.categories().firstOrNull { it.id == category }?.name ?: "Ranking" }
    Scaffold(topBar = { BackBar((title.state as? Load.Ok)?.value ?: "Ranking", back) }) { pad ->
        RankingList(api, category, pageSize, "", open, Modifier.padding(pad).fillMaxSize())
    }
}

/** A category's books, best first, a page at a time; pull down to refresh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RankingList(api: BookApi, category: String, pageSize: () -> Int, query: String, open: (String) -> Unit, modifier: Modifier = Modifier) {
    val ranking = load(category) { fresh -> api.ranking(category, fresh) }
    when (val state = ranking.state) {
        Load.Loading -> Loading(modifier)
        is Load.Failed -> ErrorMessage(state.error, onRetry = { ranking.reload(false) }, modifier = modifier)
        is Load.Ok -> {
            val listState = rememberLazyListState()
            var shown by rememberSaveable(category) { mutableIntStateOf(pageSize()) }
            val matches = remember(state.value, query) {
                val q = query.trim()
                if (q.isEmpty()) state.value.books else state.value.books.filter { it.title.contains(q, true) || it.author.contains(q, true) }
            }
            val visible = if (query.isBlank()) matches.take(shown) else matches
            // Next page when the last row comes into view.
            LaunchedEffect(listState, matches) {
                snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                    .collect { last -> if (last >= shown - 3 && shown < matches.size) shown += pageSize() }
            }
            // Only for a new category: coming back from a book keeps the place in the list.
            var listed by rememberSaveable { mutableStateOf(category) }
            LaunchedEffect(category) { if (listed != category) { listState.scrollToItem(0); listed = category } }
            PullToRefreshBox(isRefreshing = ranking.refreshing, onRefresh = { ranking.reload(true) }, modifier = modifier) {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item {
                        Text(
                            if (query.isBlank()) "${state.value.category.name} · ${"%,d".format(state.value.books.size)} books · updated ${state.value.snapshot}"
                            else "${matches.size} of ${state.value.books.size} books match \"${query.trim()}\"",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                    items(visible, key = { it.slug }) { b -> RankedRow(b) { open("book/${b.slug}") } }
                    if (visible.size < matches.size) item { Loading(Modifier.fillMaxWidth().height(64.dp)) }
                    if (matches.isEmpty()) item { Empty("No books match \"${query.trim()}\" in this category.") }
                    item { Attribution() }
                }
            }
        }
    }
}

@Composable
private fun RankedRow(b: RankedBook, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${b.rank}",
            style = MaterialTheme.typography.titleMedium,
            color = if (b.rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (b.rank <= 3) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 36.dp).padding(end = 14.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(b.author, b.year?.toString()).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ScoreBadge(b.score, b.ratings)
    }
}

// ------------------------------------------------------------------------------------------ Book

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BookScreen(api: BookApi, slug: String, back: () -> Unit, open: (String) -> Unit) {
    val book = load(slug) { fresh -> api.book(slug, fresh) }
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    Scaffold(topBar = { BackBar((book.state as? Load.Ok)?.value?.title ?: "Book", back) }) { pad ->
        Content(book, Modifier.padding(pad)) { b ->
            item {
                Row(Modifier.padding(16.dp)) {
                    Cover(api, b.coverUrls, b.title)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.title, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            b.author,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp).clickable(enabled = b.authorSlug != null) { open("author/${b.authorSlug}") },
                        )
                        Text(
                            listOfNotNull(b.year?.toString(), b.pages?.let { "$it pages" }, b.language?.let { Locale.forLanguageTag(it).displayLanguage }).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { ScoreCard(b) }
            if (b.ranks.isNotEmpty()) item {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    b.ranks.forEach { r -> AssistChip(onClick = { open("category/${r.categoryId}") }, label = { Text("#${r.rank} in ${r.name}") }) }
                }
            }
            b.series?.let { s ->
                item {
                    Card(Modifier.fillMaxWidth().padding(16.dp).clickable { open("series/${s.slug}") }) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Part of a series", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(s.title, style = MaterialTheme.typography.titleMedium)
                            if (s.position != null) Text("Book ${s.position}" + (s.volumes?.let { " of $it" } ?: ""), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (b.awards.isNotEmpty()) section("Awards") { b.awards.forEach { Line(it) } }
            if (b.adaptations.isNotEmpty()) section("Adaptations") { b.adaptations.forEach { Line(it) } }
            if (b.sources.isNotEmpty()) section("Where the ratings come from") {
                b.sources.forEach { s ->
                    Line(s.name, listOfNotNull(s.average?.let { "%.2f".format(it) }, s.ratings?.let { "%,d ratings".format(it) }).joinToString(" · "))
                }
            }
            if (b.similar.isNotEmpty()) {
                item { SectionTitle("Readers also rate") }
                items(b.similar, key = { "similar-${it.slug}" }) { s -> RefRow(s) { open("book/${s.slug}") } }
            }
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    b.citation?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        b.citation?.let { c -> OutlinedButton(onClick = { context.copy("Citation", c) }) { Text("Copy citation") } }
                        if (b.url.isNotBlank()) Button(onClick = { uri.openUri(b.url) }) { Text("Open on BookRank") }
                    }
                }
            }
            item { Attribution() }
        }
    }
}

@Composable
private fun ScoreCard(b: Book) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Star, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(12.dp))
            if (b.score != null) {
                Text("%.2f".format(b.score), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(" / 10", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("%,d ratings".format(b.ratings), style = MaterialTheme.typography.bodyMedium)
                    b.confidence?.let { Text("${(it * 100).roundToInt()}% confidence", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            } else {
                Text("Not scored yet: only %,d ratings so far.".format(b.ratings), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

// ---------------------------------------------------------------------------------- Author, series

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AuthorScreen(api: BookApi, slug: String, back: () -> Unit, open: (String) -> Unit) {
    val author = load(slug) { fresh -> api.author(slug, fresh) }
    Scaffold(topBar = { BackBar((author.state as? Load.Ok)?.value?.name ?: "Author", back) }) { pad ->
        Content(author, Modifier.padding(pad)) { a ->
            item { SectionTitle("Books, best first") }
            itemsIndexed(a.books, key = { _, b -> "book-${b.slug}" }) { i, b -> RefRow(b, rank = i + 1) { open("book/${b.slug}") } }
            if (a.series.isNotEmpty()) section("Series") {
                a.series.forEach { (s, title) -> Line(title, modifier = Modifier.clickable { open("series/$s") }) }
            }
            if (a.similar.isNotEmpty()) item {
                SectionTitle("Similar authors")
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    a.similar.forEach { (s, name) -> AssistChip(onClick = { open("author/$s") }, label = { Text(name) }) }
                }
            }
            item { Attribution() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeriesScreen(api: BookApi, slug: String, back: () -> Unit, open: (String) -> Unit) {
    val series = load(slug) { fresh -> api.series(slug, fresh) }
    Scaffold(topBar = { BackBar((series.state as? Load.Ok)?.value?.title ?: "Series", back) }) { pad ->
        Content(series, Modifier.padding(pad)) { s ->
            item {
                Column(Modifier.padding(16.dp)) {
                    s.author?.let { name ->
                        Text(
                            "by $name",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(enabled = s.authorSlug != null) { open("author/${s.authorSlug}") },
                        )
                    }
                    s.score?.let { Text("Series score %.2f · %,d ratings".format(it, s.ratings ?: 0), style = MaterialTheme.typography.bodyMedium) }
                }
            }
            item { SectionTitle("Reading order") }
            items(s.volumes, key = { "volume-${it.slug}" }) { v ->
                RefRow(BookRef(v.slug, v.title, v.year?.toString(), v.score, v.ratings), rank = v.position) { open("book/${v.slug}") }
            }
            item { Attribution() }
        }
    }
}

// ------------------------------------------------------------------------------------------ Parts

@Composable
private fun RefRow(b: BookRef, rank: Int? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (rank != null) Text("$rank", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 28.dp).padding(end = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            b.author?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        ScoreBadge(b.score, b.ratings)
    }
}

@Composable
private fun ScoreBadge(score: Double?, ratings: Int?) {
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 12.dp)) {
        Text(
            score?.let { "%.2f".format(it) } ?: "–",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 8.dp, vertical = 2.dp),
        )
        ratings?.let { Text("%,d".format(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Cover(api: BookApi, urls: List<String>, title: String) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, urls) { value = api.cover(urls) }
    val shape = RoundedCornerShape(6.dp)
    Box(Modifier.size(96.dp, 144.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) Image(b.asImageBitmap(), "Cover of $title", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(title.take(1), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackBar(title: String, back: () -> Unit) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
    )
}

/** Loading / error / the loaded list, with pull to refresh. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Content(loader: Loader<T>, modifier: Modifier, content: LazyListScope.(T) -> Unit) {
    when (val state = loader.state) {
        Load.Loading -> Loading(modifier.fillMaxSize())
        is Load.Failed -> ErrorMessage(state.error, onRetry = { loader.reload(false) }, modifier = modifier.fillMaxSize())
        is Load.Ok -> PullToRefreshBox(isRefreshing = loader.refreshing, onRefresh = { loader.reload(true) }, modifier = modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) { content(state.value) }
        }
    }
}

private fun LazyListScope.section(title: String, body: @Composable () -> Unit) = item {
    SectionTitle(title)
    body()
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp))
}

@Composable
private fun Line(text: String, detail: String? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun Empty(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(32.dp))
}

@Composable
private fun ErrorMessage(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(error.userMessage(), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onRetry) { Text("Try again") }
    }
}

@Composable
private fun Attribution() {
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        HorizontalDivider()
        Text(
            "Scores and ranks: BookRank (openbookrank.com), CC BY 4.0",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

private fun Context.copy(label: String, text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
}

// ---------------------------------------------------------------------------------------- Loading

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Failed(val error: Throwable) : Load<Nothing>
}

class Loader<T>(val state: Load<T>, val refreshing: Boolean, val reload: (fresh: Boolean) -> Unit)

/**
 * Runs [fetch] for [key] and keeps the result. reload(true) is a refresh: the old data stays on screen,
 * and if the refresh fails a toast says so instead of replacing the content with an error.
 */
@Composable
private fun <T> load(key: Any, fetch: suspend (fresh: Boolean) -> T): Loader<T> {
    val context = LocalContext.current
    var state by remember(key) { mutableStateOf<Load<T>>(Load.Loading) }
    var refreshing by remember(key) { mutableStateOf(false) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    LaunchedEffect(key, attempt) {
        val previous = state
        if (previous !is Load.Ok) state = Load.Loading
        state = try {
            Load.Ok(fetch(refreshing))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (previous is Load.Ok) {
                Toast.makeText(context, e.userMessage(), Toast.LENGTH_SHORT).show()
                previous
            } else {
                Load.Failed(e)
            }
        }
        refreshing = false
    }
    return Loader(state, refreshing) { fresh ->
        refreshing = fresh
        attempt++
    }
}
