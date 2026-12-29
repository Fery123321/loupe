package io.loupe.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import io.loupe.internal.BugReportDraft
import io.loupe.internal.LoupeCore
import io.loupe.internal.MockRule
import io.loupe.internal.ScreenRecordService
import io.loupe.internal.nextId
import kotlinx.coroutines.flow.MutableStateFlow

/** Destinations of the Loupe UI. */
internal sealed interface Route {
    data object Home : Route
    data object Network : Route
    data class NetworkDetail(val id: Long) : Route
    data object Logs : Route
    data object Timeline : Route
    data object Simulator : Route
    data class RuleEditor(val rule: MockRule?) : Route
    data object Panel : Route
    data object Info : Route
    data object Tools : Route
    data object Captures : Route
    data class CaptureView(val path: String) : Route
    data class Annotate(val path: String) : Route
    data class BugReport(val attach: String? = null, val crashPath: String? = null) : Route
    data object Crashes : Route
    data class CrashDetail(val path: String) : Route
}

/** Things screens ask the activity to do. */
internal class Actions(
    val navigate: (Route) -> Unit,
    val back: () -> Unit,
    val screenshot: () -> Unit,
    val record: () -> Unit,
    val requestNotifications: () -> Unit,
    val close: () -> Unit,
)

/** The bug report being written survives navigation (e.g. leaving to take a screenshot and coming back). */
internal object DraftHolder {
    val draft = MutableStateFlow(BugReportDraft())

    /** The steps Loupe filled in. While the draft still has exactly these, they may be replaced by newer ones. */
    var autoSteps = ""
}

class LoupeActivity : ComponentActivity() {

    /** One screen in the back stack; [key] ties its saved UI state (filter, search, scroll position) to it. */
    private class Entry(val route: Route, val key: String = nextId().toString())

    private val stack = mutableStateListOf(Entry(Route.Home))
    private var screenStates: SaveableStateHolder? = null

    private val recordConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val core = LoupeCore.instance ?: return@registerForActivityResult
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            ScreenRecordService.start(this, result.resultCode, data)
            core.returnToApp(this)
        }
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        LoupeCore.instance?.notifier?.refreshPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val core = LoupeCore.instance
        if (core == null) {
            finish()
            return
        }
        handle(intent)
        val actions = Actions(
            navigate = { stack.add(Entry(it)) },
            back = { back() },
            screenshot = { core.screenshotFlow(this) },
            record = {
                if (core.recording.value) ScreenRecordService.stop(this)
                else runCatching { recordConsent.launch(ScreenRecordService.consentIntent(this)) }
            },
            requestNotifications = {
                if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            close = { finish() },
        )
        setContent {
            val dark = isSystemInDarkTheme()
            // The activity handles uiMode changes itself, so the bar icons must be switched here too.
            LaunchedEffect(dark) { enableEdgeToEdge() }
            val states = rememberSaveableStateHolder().also { screenStates = it }
            LoupeTheme {
                BackHandler { back() }
                val top = stack.last()
                states.SaveableStateProvider(top.key) { Screen(top.route, core, actions) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The user may have allowed or blocked notifications in system settings meanwhile.
        LoupeCore.instance?.notifier?.refreshPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun back() {
        if (stack.size > 1) screenStates?.removeState(stack.removeAt(stack.lastIndex).key) else finish()
    }

    private fun handle(intent: Intent?) {
        val route = intent?.getStringExtra(EXTRA_ROUTE) ?: return
        intent.removeExtra(EXTRA_ROUTE)
        val target: Route = when {
            route == ROUTE_BUG_REPORT -> Route.BugReport()
            route == ROUTE_NETWORK -> Route.Network
            route.startsWith(ROUTE_CRASH) -> Route.CrashDetail(route.removePrefix(ROUTE_CRASH))
            route.startsWith(ROUTE_ANNOTATE) -> Route.Annotate(route.removePrefix(ROUTE_ANNOTATE))
            route.startsWith(ROUTE_CAPTURE) -> Route.CaptureView(route.removePrefix(ROUTE_CAPTURE))
            else -> return
        }
        if (stack.lastOrNull()?.route != target) stack.add(Entry(target))
    }

    companion object {
        const val EXTRA_ROUTE = "io.loupe.ROUTE"
        const val ROUTE_BUG_REPORT = "bugreport"
        const val ROUTE_NETWORK = "network"
        const val ROUTE_CRASH = "crash:"
        const val ROUTE_ANNOTATE = "annotate:"
        const val ROUTE_CAPTURE = "capture:"
    }
}

@Composable
private fun Screen(route: Route, core: LoupeCore, a: Actions) {
    when (route) {
        Route.Home -> HomeScreen(core, a)
        Route.Network -> NetworkListScreen(core, a)
        is Route.NetworkDetail -> NetworkDetailScreen(core, a, route.id)
        Route.Logs -> LogsScreen(core, a)
        Route.Timeline -> TimelineScreen(core, a)
        Route.Simulator -> SimulatorScreen(core, a)
        is Route.RuleEditor -> RuleEditorScreen(core, a, route.rule)
        Route.Panel -> PanelScreen(core, a)
        Route.Info -> InfoScreen(core, a)
        Route.Tools -> ToolsScreen(core, a)
        Route.Captures -> CapturesScreen(core, a)
        is Route.CaptureView -> CaptureViewScreen(core, a, route.path)
        is Route.Annotate -> AnnotateScreen(core, a, route.path)
        is Route.BugReport -> BugReportScreen(core, a, route.attach, route.crashPath)
        Route.Crashes -> CrashesScreen(core, a)
        is Route.CrashDetail -> CrashDetailScreen(core, a, route.path)
    }
}
