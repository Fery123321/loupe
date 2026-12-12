package io.loupe.sample

import io.loupe.Loupe

/**
 * All options QA can change in Loupe › Developer panel.
 * Read them like normal properties: `DebugSettings.environment.value`.
 */
object DebugSettings {

    val environment = Loupe.choice(
        key = "env",
        title = "Backend environment",
        options = listOf("Production", "Staging", "Local (10.0.2.2:8080)"),
        default = "Staging",
        section = "Backend",
        description = "Which server the app talks to",
        requiresRestart = true,
    )

    val fakeUserId = Loupe.text(
        key = "user_id",
        title = "Log in as user id",
        default = "42",
        section = "Account",
    )

    val premium = Loupe.toggle(
        key = "premium",
        title = "Premium user",
        default = false,
        section = "Account",
        description = "Unlocks premium UI without paying",
    )

    val newCheckout = Loupe.toggle(
        key = "new_checkout",
        title = "New checkout flow (feature flag)",
        default = true,
        section = "Feature flags",
    )

    val pageSize = Loupe.slider(
        key = "page_size",
        title = "Items per page",
        range = 5..50,
        default = 20,
        section = "Feature flags",
        unit = "items",
    )

    val baseUrl: String
        get() = when {
            environment.value.startsWith("Production") -> "https://httpbin.org"
            environment.value.startsWith("Staging") -> "https://httpbin.org/anything/staging"
            else -> "http://10.0.2.2:8080"
        }

    fun register() {
        // Values above are created when this object is first touched; actions and info need explicit calls.
        Loupe.action("Expire access token", section = "Account", description = "Next request gets 401") {
            Session.token = "expired"
            Loupe.event("Access token expired from Loupe")
        }
        Loupe.action("Log out", section = "Account") { Session.token = null }
        Loupe.info("Build type", section = "Build") { BuildConfig.BUILD_TYPE }
        Loupe.info("Version", section = "Build") { "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" }
        Loupe.info("Base URL", section = "Backend") { baseUrl }
        Loupe.info("Access token", section = "Account") { Session.token ?: "(logged out)" }
    }
}

object Session {
    @Volatile var token: String? = "demo-token-123"
}
