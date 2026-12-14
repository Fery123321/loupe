# Loupe Sample

A sample app that shows the whole Loupe integration in an ordinary app.

The app is **Top Books**, a chart of the best-rated books on the [BookRank open-data API](https://openbookrank.com/en/open-data) (free JSON, no key). Browse a category, open a book, its author and its series; pull to refresh; filter by title or author. Every call is real traffic for Loupe: JSON from openbookrank.com, cover images from Google Books and Open Library, and each screen opened is a step in the timeline. The ⋮ menu opens Loupe and the **Debug playground**, the older screen with every feature on buttons.

| File | Contents |
|---|---|
| `BooksActivity.kt` | Launcher. Its own OkHttp client with `LoupeInterceptor`; page size comes from the developer panel |
| `books/BookApi.kt` | BookRank client: rankings, books, authors, series (OkHttp + `org.json`), covers |
| `books/BooksUi.kt` | Compose + Material 3 screens: ranking, book, author, series |
| `build.gradle.kts` | `debugImplementation(:loupe)` + `releaseImplementation(:loupe-noop)` |
| `SampleApp.kt` | `Loupe.install` with extra redaction rules, Timber |
| `DebugSettings.kt` | Developer panel: environment (restart), user id, flags, slider, actions, info |
| `Api.kt` | OkHttp + `LoupeInterceptor` (last), 10 sample requests (200/401/404/422/500, slow, image, gzip, form, unknown host) |
| `MainActivity.kt` | Debug playground: buttons for requests, logs, events, a crash, and opening Loupe |
| `CheckoutActivity.kt` | A second Activity with 2 Fragments (screen/fragment timeline) |

```bash
./gradlew :sample:installDebug     # with Loupe
./gradlew :sample:installRelease   # no-op (signed with the debug key, for testing only)
```

Scores and ranks are CC BY 4.0, credit "BookRank (openbookrank.com)"; the app shows that line under every list.
