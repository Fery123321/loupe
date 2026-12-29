package io.loupe

import io.loupe.internal.Format
import io.loupe.internal.HttpTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FormatTest {
    private fun tx(method: String = "POST", headers: List<Pair<String, String>> = emptyList(), body: String? = null, type: String? = null) =
        HttpTransaction(1, 0, method, "https://h/x", "h", "/x", requestHeaders = headers, requestBody = body, requestContentType = type)

    @Test fun prettyJsonOnlyChangesWhitespace() {
        // Values must be shown exactly as the server sent them.
        val out = Format.prettyJson("""{"price":10.00,"id":12345678901234567890,"path":"a\\/b","url":"x\/y","none":{},"list":[1.50,"{,}"],"e":[]}""")
        assertEquals(
            """
            {
              "price": 10.00,
              "id": 12345678901234567890,
              "path": "a\\/b",
              "url": "x/y",
              "none": {},
              "list": [
                1.50,
                "{,}"
              ],
              "e": []
            }
            """.trimIndent(),
            out,
        )
    }

    @Test fun textThatOnlyLooksLikeJsonIsUnchanged() {
        listOf("[ERROR] disk full, retrying", "{not json", "plain", "").forEach { assertEquals(it, Format.prettyJson(it)) }
    }

    @Test fun curlSendsTheBodyContentType() {
        // OkHttp keeps the type on the body, not in the headers; without it curl would send a form.
        val curl = Format.curl(tx(body = """{"a":1}""", type = "application/json; charset=utf-8"))
        assertTrue(curl, curl.contains("-H 'Content-Type: application/json; charset=utf-8'"))
        val explicit = Format.curl(tx(headers = listOf("content-type" to "text/csv"), body = "a", type = "text/plain"))
        assertFalse(explicit, explicit.contains("text/plain"))
    }

    @Test fun pendingRequestIsNotDescribedAsNull() {
        assertFalse(Format.transactionText(tx()).contains("null"))
    }
}
