package io.loupe.sample

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.loupe.Loupe
import io.loupe.LoupeInterceptor
import io.loupe.sample.books.BookApi
import io.loupe.sample.books.BooksApp
import io.loupe.sample.books.BooksTheme
import io.loupe.sample.books.MenuEntry
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.concurrent.TimeUnit

/** The app itself: a book chart on the BookRank open-data API. The old demo screen is in the ⋮ menu. */
class BooksActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val menu = listOfNotNull(
            if (Loupe.isEnabled) MenuEntry("Open Loupe") { Loupe.show(this) } else null,
            MenuEntry("Debug playground") { startActivity(Intent(this, MainActivity::class.java)) },
        )
        setContent {
            BooksTheme {
                BooksApp(
                    api = Books.api,
                    menu = menu,
                    // Shows up in Loupe › Logs and as a step in the timeline / bug reports.
                    track = { Timber.i(it); Loupe.event(it) },
                    // "Items per page" in Loupe › Developer panel.
                    pageSize = { DebugSettings.pageSize.value },
                )
            }
        }
    }
}

object Books {
    val api = BookApi(
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(LoupeInterceptor())
            .build(),
    )
}
