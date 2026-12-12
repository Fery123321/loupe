package io.loupe.sample

import android.app.Application
import io.loupe.Loupe
import io.loupe.LoupeConfig
import io.loupe.LoupeTimberTree
import timber.log.Timber

class SampleApp : Application() {
    override fun onCreate() {
        super.onCreate()

        // 1) Install. In release builds this resolves to loupe-noop and does nothing.
        Loupe.install(
            this,
            LoupeConfig(
                // Extra secrets for this app, on top of the defaults (Authorization, Cookie, password, …).
                redactHeaders = LoupeConfig().redactHeaders + "X-Api-Key",
                redactBodyKeys = LoupeConfig().redactBodyKeys + "pin",
            ),
        )

        // 2) Logs: everything logged with Timber also appears in Loupe › Logs and in bug reports.
        Timber.plant(Timber.DebugTree(), LoupeTimberTree())

        // 3) Developer panel: declare once, read anywhere.
        DebugSettings.register()

        Timber.i("App started, environment=%s", DebugSettings.environment.value)
    }
}
