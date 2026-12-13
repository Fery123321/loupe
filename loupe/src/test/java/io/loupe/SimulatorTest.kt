package io.loupe

import io.loupe.internal.MockRule
import io.loupe.internal.Simulator
import io.loupe.internal.SimulatorState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SimulatorTest {

    @Test fun ruleMatchesMethodAndUrlSubstring() {
        val rule = MockRule(name = "p", method = "GET", urlContains = "/v1/profile")
        assertTrue(rule.matches("GET", "https://api.x.com/v1/profile?id=1"))
        assertTrue(rule.matches("get", "https://api.x.com/v1/profile"))
        assertFalse(rule.matches("POST", "https://api.x.com/v1/profile"))
        assertFalse(rule.matches("GET", "https://api.x.com/v1/orders"))
        assertTrue(MockRule(name = "any", urlContains = "").matches("DELETE", "https://whatever"))
        assertFalse(rule.copy(enabled = false).matches("GET", "https://api.x.com/v1/profile"))
    }

    @Test fun firstEnabledRuleWins() {
        val s = SimulatorState(rules = listOf(
            MockRule(name = "off", urlContains = "/a", enabled = false, code = 500),
            MockRule(name = "on", urlContains = "/a", code = 404),
        ))
        assertEquals(404, s.rule("GET", "https://h/a")?.code)
        assertNull(s.rule("GET", "https://h/b"))
    }

    @Test fun isActiveAndDescribe() {
        assertFalse(SimulatorState().isActive)
        val s = SimulatorState(offline = true, delayMs = 500, failureRate = 20, rules = listOf(MockRule(name = "m", urlContains = "")))
        assertTrue(s.isActive)
        val d = s.describe()
        assertTrue(d, d.contains("ffline") && d.contains("500") && d.contains("20") && d.contains("1 mock"))
    }

    @Test fun stateIsPersistedAcrossInstances() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("sim-test", 0)
        val a = Simulator(prefs)
        a.update { it.copy(offline = true, delayMs = 1200) }
        a.upsertRule(MockRule(name = "Profile 500", method = "GET", urlContains = "/profile", code = 500, body = """{"e":1}"""))

        val b = Simulator(prefs)
        assertTrue(b.state.value.offline)
        assertEquals(1200, b.state.value.delayMs)
        assertEquals(1, b.state.value.rules.size)
        assertEquals("""{"e":1}""", b.state.value.rules[0].body)

        b.deleteRule(b.state.value.rules[0].id)
        b.turnOff()
        assertFalse(Simulator(prefs).state.value.isActive)
    }

    @Test fun turnOffKeepsMocksButDisablesThem() {
        val s = Simulator(null)
        s.update { it.copy(offline = true, delayMs = 500, failureRate = 20) }
        s.upsertRule(MockRule(name = "a", urlContains = "/a", code = 500))
        s.upsertRule(MockRule(name = "b", urlContains = "/b", code = 404))

        s.turnOff()

        val st = s.state.value
        assertFalse(st.isActive)
        assertEquals(listOf("a", "b"), st.rules.map { it.name })
        assertTrue(st.rules.none { it.enabled })
        assertEquals(null, st.rule("GET", "https://x/a"))
    }

    @Test fun upsertReplacesRuleWithSameId() {
        val s = Simulator(null)
        val r = MockRule(name = "x", urlContains = "/x", code = 200)
        s.upsertRule(r)
        s.upsertRule(r.copy(code = 503))
        assertEquals(listOf(503), s.state.value.rules.map { it.code })
    }
}
