package io.loupe

import io.loupe.internal.LoupeCore
import io.loupe.internal.PanelItem
import io.loupe.internal.PanelRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LoupeApiTest {

    @Test fun panelValuesPersistAndDeduplicate() {
        PanelRegistry.clearForTest()
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("loupe_values_test", 0)
        val flag = Loupe.toggle("flag", "Flag", default = false)
        val env = Loupe.choice("env", "Env", listOf("Prod", "Staging"), default = "Prod")
        val size = Loupe.slider("size", "Size", 5..50, default = 99)
        assertEquals(50, size.value) // default is clamped into range
        assertSame(flag, Loupe.toggle("flag", "Flag again"))

        PanelRegistry.attach(prefs)
        flag.set(true)
        env.set("Staging")
        assertTrue(flag.value)
        assertEquals("Staging", env.flow.value)
        assertTrue(prefs.all.values.contains(true))

        // a "new process": registry cleared, same prefs
        PanelRegistry.clearForTest()
        val flag2 = Loupe.toggle("flag", "Flag")
        PanelRegistry.attach(prefs)
        assertTrue(flag2.value)

        PanelRegistry.resetAll()
        assertEquals(false, flag2.value)
    }

    @Test fun actionsAndInfoAreListed() {
        PanelRegistry.clearForTest()
        Loupe.action("Clear cache") { }
        Loupe.info("SHA", section = "Build") { "abc123" }
        val items = PanelRegistry.items.value
        assertEquals(2, items.size)
        assertEquals("abc123", (items.first { it is PanelItem.Info } as PanelItem.Info).value())
    }

    @Test fun installAndLogEndToEnd() {
        Loupe.install(RuntimeEnvironment.getApplication(), LoupeConfig(showNotification = false))
        assertTrue(Loupe.isInstalled)
        Loupe.e("Something failed", tag = "Checkout", throwable = RuntimeException("x"))
        Loupe.event("Added item to cart")
        val core = LoupeCore.instance!!
        assertTrue(core.logs.items.value.any { it.message == "Something failed" && it.tag == "Checkout" })
        assertTrue(core.timeline.items.value.any { it.text == "Added item to cart" })
    }

    @Test fun storedValuesThatNoLongerFitFallBack() {
        PanelRegistry.clearForTest()
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("loupe_values_stale", 0)
        prefs.edit().putString("value.env", "Removed server").putInt("value.size", 900).putString("value.flag", "was a text option").commit()
        val env = Loupe.choice("env", "Env", listOf("Prod", "Staging"))
        val size = Loupe.slider("size", "Size", 5..50)
        val flag = Loupe.toggle("flag", "Flag", default = true)
        PanelRegistry.attach(prefs)
        assertEquals("Prod", env.value)
        assertEquals(50, size.value)
        assertTrue(flag.value)
        flag.set(false) // still writable
        assertEquals(false, prefs.getBoolean("value.flag", true))
    }

    @Test fun timberMessageDoesNotRepeatTheStackTrace() {
        Loupe.install(RuntimeEnvironment.getApplication(), LoupeConfig(showNotification = false))
        val logs = LoupeCore.instance!!.logs
        val tree = LoupeTimberTree()
        tree.e(IllegalStateException("negative total"), "Price calculation failed")
        assertEquals("Price calculation failed", logs.items.value.first().message)
        assertTrue(logs.items.value.first().stackTrace!!.contains("negative total"))
        tree.e(IllegalStateException("negative total"))
        assertEquals("java.lang.IllegalStateException: negative total", logs.items.value.first().message)
    }
}
