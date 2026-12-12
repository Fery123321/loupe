package io.loupe.sample

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import io.loupe.Loupe
import kotlinx.coroutines.launch
import timber.log.Timber

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lateinit var result: android.widget.TextView
        lateinit var flags: android.widget.TextView
        setContentView(column {
            label(
                if (Loupe.isEnabled) "Loupe is ON. Tap the round bubble, shake the phone, or use the notification. Long-press the bubble for a screenshot."
                else "Release build: Loupe is the no-op version. No bubble, nothing recorded.",
            )
            flags = label()
            result = label("Result appears here")

            header("NETWORK")
            Api.samples.forEach { s -> button(s.label) { lifecycleScope.launch { result.text = "…"; result.text = Api.run(s) } } }
            button("Run all requests") { lifecycleScope.launch { Api.samples.forEach { result.text = Api.run(it) } } }

            header("LOGS & TIMELINE")
            button("Log info") { Timber.i("User opened the promo banner") }
            button("Log warning") { Timber.w("Cache is 92%% full") }
            button("Log error with exception") { Timber.e(IllegalStateException("Cart total is negative"), "Price calculation failed") }
            button("Add a business event to the timeline") { Loupe.event("Added item SKU-1001 to cart") }

            header("SCREENS")
            button("Open checkout (2nd activity with fragments)") { startActivity(Intent(this@MainActivity, CheckoutActivity::class.java)) }

            header("CRASH")
            button("Crash the app") {
                Timber.w("About to crash on purpose")
                throw IllegalStateException("Demo crash from the sample app")
            }

            header("LOUPE")
            button("Open Loupe from code") { Loupe.show(this@MainActivity) }
        })

        // Developer-panel values are observable.
        lifecycleScope.launch {
            DebugSettings.premium.flow.collect {
                flags.text = "Environment: ${DebugSettings.environment.value} · Premium: $it · Page size: ${DebugSettings.pageSize.value}"
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Timber.d("Premium = %s", DebugSettings.premium.value)
    }
}
