package io.loupe.sample.books

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/*
 * Client for the BookRank open-data API (https://openbookrank.com/en/open-data): static JSON files,
 * no key. Scores and ranks are CC BY 4.0, credit "BookRank (openbookrank.com)".
 */

data class Category(val id: String, val name: String, val count: Int)

data class RankedBook(
    val rank: Int,
    val slug: String,
    val title: String,
    val author: String,
    val year: Int?,
    val score: Double?,
    val ratings: Int,
)

data class Ranking(val category: Category, val books: List<RankedBook>, val snapshot: String)

data class BookRef(val slug: String, val title: String, val author: String?, val score: Double?, val ratings: Int?)

data class Book(
    val slug: String,
    val title: String,
    val author: String,
    val authorSlug: String?,
    val year: Int?,
    val pages: Int?,
    val language: String?,
    val score: Double?,
    val ratings: Int,
    val confidence: Double?,
    val ranks: List<CategoryRank>,
    val series: SeriesPlace?,
    val awards: List<String>,
    val adaptations: List<String>,
    val sources: List<RatingSource>,
    val similar: List<BookRef>,
    val citation: String?,
    val url: String,
    val coverUrls: List<String>,
)

data class CategoryRank(val categoryId: String, val name: String, val rank: Int)
data class SeriesPlace(val slug: String, val title: String, val position: Int?, val volumes: Int?)
data class RatingSource(val name: String, val average: Double?, val ratings: Int?)

data class Author(
    val slug: String,
    val name: String,
    val books: List<BookRef>,
    val series: List<Pair<String, String>>,
    val similar: List<Pair<String, String>>,
)

data class Series(
    val slug: String,
    val title: String,
    val author: String?,
    val authorSlug: String?,
    val score: Double?,
    val ratings: Int?,
    val volumes: List<Volume>,
)

data class Volume(val position: Int?, val slug: String, val title: String, val year: Int?, val score: Double?, val ratings: Int?)

class NotFoundException(path: String) : IOException("Not found: $path")

class BookApi(
    private val client: OkHttpClient,
    private val baseUrl: String = "https://openbookrank.com/api/v1",
) {
    // The files change once per snapshot, so keep what we have for the session; pull-to-refresh skips it.
    private val cache = ConcurrentHashMap<String, Any>()
    private val covers = LruCache<String, Bitmap>(60)

    suspend fun categories(fresh: Boolean = false): List<Category> = get("/rankings/index.json", fresh) { o ->
        o.getJSONArray("categories").objects().map { Category(it.getString("category"), it.getString("name"), it.optInt("count")) }
    }

    suspend fun ranking(category: String, fresh: Boolean = false): Ranking = get("/rankings/$category.json", fresh) { o ->
        Ranking(
            category = Category(o.getString("category"), o.getString("name"), o.optInt("count")),
            books = o.getJSONArray("items").objects().map {
                RankedBook(
                    rank = it.getInt("rank"),
                    slug = it.getString("slug"),
                    title = it.getString("title"),
                    author = it.optStringOrNull("author") ?: "Unknown author",
                    year = it.optIntOrNull("year"),
                    score = it.optDoubleOrNull("score"),
                    ratings = it.optInt("ratings"),
                )
            },
            snapshot = o.optString("snapshot"),
        )
    }

    suspend fun book(slug: String, fresh: Boolean = false): Book = get("/books/$slug.json", fresh) { o ->
        val author = o.optJSONObject("author")
        val score = o.optJSONObject("score")
        val ids = o.optJSONObject("identifiers")
        Book(
            slug = o.getString("slug"),
            title = o.getString("title"),
            author = author?.optStringOrNull("name") ?: "Unknown author",
            authorSlug = author?.optStringOrNull("id")?.slugFromId(),
            year = o.optIntOrNull("year"),
            pages = o.optIntOrNull("pages"),
            language = o.optStringOrNull("originalLanguage"),
            score = score?.optDoubleOrNull("value"),
            ratings = score?.optInt("ratings") ?: 0,
            confidence = score?.optDoubleOrNull("confidence"),
            ranks = o.optJSONArray("ranks").objects().map { CategoryRank(it.getString("category"), it.getString("name"), it.getInt("rank")) },
            series = o.optJSONObject("series")?.let {
                SeriesPlace(it.getString("slug"), it.getString("title"), it.optIntOrNull("position"), it.optIntOrNull("volumes"))
            },
            awards = o.optJSONArray("awards").strings(),
            adaptations = o.optJSONArray("adaptations").objects().map { a ->
                val title = a.optJSONObject("title")?.optStringOrNull("en") ?: a.optStringOrNull("title")
                listOfNotNull(a.optStringOrNull("kind")?.replaceFirstChar(Char::uppercase), a.optIntOrNull("year")?.toString(), title).joinToString(" · ")
            },
            sources = o.optJSONArray("sources").objects().map { RatingSource(it.optString("name"), it.optDoubleOrNull("average"), it.optIntOrNull("ratings")) },
            similar = o.optJSONArray("similar").objects().map { it.toBookRef() },
            citation = o.optStringOrNull("citation"),
            url = o.optString("url"),
            coverUrls = listOfNotNull(
                ids?.optStringOrNull("googleBooks")?.let { "https://books.google.com/books/content?id=$it&printsec=frontcover&img=1&zoom=1" },
                ids?.optStringOrNull("openLibrary")?.let { "https://covers.openlibrary.org/w/olid/$it-M.jpg?default=false" },
            ),
        )
    }

    suspend fun author(slug: String, fresh: Boolean = false): Author = get("/authors/$slug.json", fresh) { o ->
        Author(
            slug = o.getString("slug"),
            name = o.getString("name"),
            books = o.optJSONArray("books").objects().map { it.toBookRef() },
            series = o.optJSONArray("series").objects().map { it.getString("id").slugFromId() to it.getString("title") },
            similar = o.optJSONArray("similar").objects().map { it.getString("id").slugFromId() to it.getString("name") },
        )
    }

    suspend fun series(slug: String, fresh: Boolean = false): Series = get("/series/$slug.json", fresh) { o ->
        val author = o.optJSONObject("author")
        val score = o.optJSONObject("score")
        Series(
            slug = o.getString("slug"),
            title = o.getString("title"),
            author = author?.optStringOrNull("name"),
            authorSlug = author?.optStringOrNull("id")?.slugFromId(),
            score = score?.optDoubleOrNull("value"),
            ratings = score?.optIntOrNull("ratings"),
            volumes = o.optJSONArray("volumes").objects().map {
                Volume(it.optIntOrNull("position"), it.getString("slug"), it.getString("title"), it.optIntOrNull("year"), it.optDoubleOrNull("score"), it.optIntOrNull("ratings"))
            },
        )
    }

    /** First cover that loads, or null. Covers are best effort: many books have none. */
    suspend fun cover(urls: List<String>): Bitmap? = withContext(Dispatchers.IO) {
        for (url in urls) {
            covers.get(url)?.let { return@withContext it }
            val bitmap = runCatching {
                client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (r.isSuccessful) BitmapFactory.decodeStream(r.body.byteStream()) else null
                }
            }.getOrNull()
            // Google Books answers a tiny "no image" picture instead of a 404.
            if (bitmap != null && bitmap.width > 20) {
                covers.put(url, bitmap)
                return@withContext bitmap
            }
        }
        null
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> get(path: String, fresh: Boolean, parse: (JSONObject) -> T): T = withContext(Dispatchers.IO) {
        if (!fresh) cache[path]?.let { return@withContext it as T }
        val request = Request.Builder().url(baseUrl + path).header("Accept", "application/json").build()
        val value = client.newCall(request).execute().use { r ->
            if (r.code == 404) throw NotFoundException(path)
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            parse(JSONObject(r.body.string()))
        }
        cache[path] = value
        value
    }
}

/** A short message for the screen. */
fun Throwable.userMessage(): String = when (this) {
    is NotFoundException -> "We could not find this one."
    is UnknownHostException -> "No internet connection."
    is SocketTimeoutException -> "The server took too long to answer."
    is org.json.JSONException -> "The server sent something we could not read."
    else -> message?.let { "Something went wrong ($it)." } ?: "Something went wrong."
}

private fun JSONObject.toBookRef() = BookRef(
    slug = optStringOrNull("slug") ?: getString("id").slugFromId(),
    title = getString("title"),
    author = optStringOrNull("author"),
    score = optDoubleOrNull("score"),
    ratings = optIntOrNull("ratings"),
)

/** "obr:work:the-way-of-kings" → "the-way-of-kings". */
private fun String.slugFromId() = substringAfterLast(':')

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).ifBlank { null } }
private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else optString(key).ifBlank { null }
private fun JSONObject.optIntOrNull(key: String): Int? = if (isNull(key)) null else optInt(key, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
private fun JSONObject.optDoubleOrNull(key: String): Double? = if (isNull(key)) null else optDouble(key).takeUnless { it.isNaN() }
