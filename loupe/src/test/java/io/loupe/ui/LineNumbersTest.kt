package io.loupe.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class LineNumbersTest {
    private val code = "{\n  \"a\": 1\n}"
    private val t = withLineNumbers(AnnotatedString(code), Color.Gray)

    @Test
    fun prefixesEveryLine() {
        assertEquals("1  {\n2    \"a\": 1\n3  }", t.text.text)
    }

    @Test
    fun everyOriginalOffsetRoundTrips() {
        for (o in 0..code.length) {
            val shown = t.offsetMapping.originalToTransformed(o)
            assertEquals(code.getOrNull(o), t.text.text.getOrNull(shown))
            assertEquals(o, t.offsetMapping.transformedToOriginal(shown))
        }
    }

    @Test
    fun offsetsInsideANumberMapToTheLineStart() {
        // "2  " occupies transformed offsets 5..7; the line's code starts at original offset 2.
        for (shown in 5..7) assertEquals(2, t.offsetMapping.transformedToOriginal(shown))
        assertEquals(0, t.offsetMapping.transformedToOriginal(0))
    }

    @Test
    fun widePrefixForManyLines() {
        val many = (1..12).joinToString("\n") { "x" }
        val w = withLineNumbers(AnnotatedString(many), Color.Gray)
        assertEquals(" 1  x", w.text.text.lines().first())
        assertEquals(many.length, w.offsetMapping.transformedToOriginal(w.text.length))
        assertEquals(w.text.length, w.offsetMapping.originalToTransformed(many.length))
    }
}
