package io.loupe

import io.loupe.internal.LogStore
import io.loupe.internal.RingStore
import io.loupe.internal.TimelineEvent
import io.loupe.internal.TimelineStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoresTest {
    @Test fun ringStoreKeepsNewestFirstAndBounded() {
        val s = RingStore<Int>(3)
        (1..5).forEach(s::add)
        assertEquals(listOf(5, 4, 3), s.items.value)
        s.update({ it == 4 }) { 40 }
        assertEquals(listOf(5, 40, 3), s.items.value)
        s.clear()
        assertTrue(s.items.value.isEmpty())
    }

    @Test fun timelineStepsAreChronologicalAndSkipNoise() {
        val t = TimelineStore(50)
        t.add(TimelineEvent.Type.SCREEN, "Opened MainActivity")
        t.add(TimelineEvent.Type.TAP, "Tapped \"Pay\"")
        t.custom("Cart confirmed")
        val steps = t.steps(10)
        assertEquals(3, steps.size)
        assertTrue(steps[0], steps[0].contains("MainActivity"))
        assertTrue(steps[2], steps[2].contains("Cart confirmed"))
    }

    @Test fun warningsAndErrorsGoToTimeline() {
        val timeline = TimelineStore(50)
        val logs = LogStore(50, timeline)
        logs.add(LoupeLevel.DEBUG, "t", "debug line", null)
        logs.add(LoupeLevel.ERROR, "t", "boom", IllegalStateException("x"))
        assertEquals(2, logs.items.value.size)
        assertTrue(logs.items.value.first().stackTrace!!.contains("IllegalStateException"))
        assertEquals(1, timeline.items.value.size)
    }

    @Test fun unknownHostStackTraceIsKept() {
        // android.util.Log.getStackTraceString returns "" for these.
        val logs = LogStore(50, TimelineStore(50))
        logs.add(LoupeLevel.ERROR, null, "offline", RuntimeException(java.net.UnknownHostException("api.example.com")))
        assertTrue(logs.items.value.single().stackTrace!!.contains("UnknownHostException: api.example.com"))
    }
}
