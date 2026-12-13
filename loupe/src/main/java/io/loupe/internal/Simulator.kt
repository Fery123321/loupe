package io.loupe.internal

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A fake response served instead of the real one when [method] and [urlContains] match. */
internal data class MockRule(
    val id: Long = nextId(),
    val name: String,
    val enabled: Boolean = true,
    /** "ANY" or an HTTP method. */
    val method: String = "ANY",
    /** Plain substring of the full URL, e.g. "/v1/profile". Empty matches every URL. */
    val urlContains: String,
    val code: Int = 200,
    val contentType: String = "application/json",
    val body: String = "",
    val delayMs: Int = 0,
) {
    fun matches(method: String, url: String): Boolean =
        enabled && (this.method == "ANY" || this.method.equals(method, true)) && url.contains(urlContains)

    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("enabled", enabled).put("method", method).put("urlContains", urlContains)
        .put("code", code).put("contentType", contentType).put("body", body).put("delayMs", delayMs)

    companion object {
        fun fromJson(o: JSONObject) = MockRule(
            name = o.optString("name"),
            enabled = o.optBoolean("enabled", true),
            method = o.optString("method", "ANY"),
            urlContains = o.optString("urlContains"),
            code = o.optInt("code", 200),
            contentType = o.optString("contentType", "application/json"),
            body = o.optString("body"),
            delayMs = o.optInt("delayMs", 0),
        )
    }
}

internal data class SimulatorState(
    val offline: Boolean = false,
    val delayMs: Int = 0,
    /** 0..100 */
    val failureRate: Int = 0,
    val rules: List<MockRule> = emptyList(),
) {
    val isActive get() = offline || delayMs > 0 || failureRate > 0 || rules.any { it.enabled }

    fun rule(method: String, url: String): MockRule? = rules.firstOrNull { it.matches(method, url) }

    /** Short human description, e.g. "Offline · +2000 ms · 2 mocks". */
    fun describe(): String = buildList {
        if (offline) add("Offline")
        if (delayMs > 0) add("+$delayMs ms")
        if (failureRate > 0) add("$failureRate% failures")
        val n = rules.count { it.enabled }
        if (n > 0) add("$n mock${if (n > 1) "s" else ""}")
    }.joinToString(" · ")
}

/** Network simulator settings, persisted so they survive restarts (e.g. to test cold start while offline). */
internal class Simulator(private val prefs: SharedPreferences?) {
    private val _state = MutableStateFlow(load())
    val state: StateFlow<SimulatorState> = _state

    fun update(transform: (SimulatorState) -> SimulatorState) {
        _state.value = transform(_state.value)
        save()
    }

    fun upsertRule(rule: MockRule) = update { s ->
        if (s.rules.any { it.id == rule.id }) s.copy(rules = s.rules.map { if (it.id == rule.id) rule else it })
        else s.copy(rules = s.rules + rule)
    }

    fun deleteRule(id: Long) = update { s -> s.copy(rules = s.rules.filterNot { it.id == id }) }

    /** Back to real network: clears offline/delay/failures and disables mocks, but keeps them to re-enable later. */
    fun turnOff() = update { s -> SimulatorState(rules = s.rules.map { it.copy(enabled = false) }) }

    private fun load(): SimulatorState {
        val p = prefs ?: return SimulatorState()
        val rules = runCatching {
            val arr = JSONArray(p.getString("rules", "[]"))
            (0 until arr.length()).map { MockRule.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        return SimulatorState(p.getBoolean("offline", false), p.getInt("delay", 0), p.getInt("failure", 0), rules)
    }

    private fun save() {
        val p = prefs ?: return
        val s = _state.value
        val arr = JSONArray().apply { s.rules.forEach { put(it.toJson()) } }
        p.edit().putBoolean("offline", s.offline).putInt("delay", s.delayMs).putInt("failure", s.failureRate)
            .putString("rules", arr.toString()).apply()
    }
}
