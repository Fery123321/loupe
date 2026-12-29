package io.loupe

import io.loupe.internal.Redactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactorTest {
    private val r = Redactor(setOf("Authorization", "X-Api-Key"), setOf("password", "pin", "access_token"))

    @Test fun headersAreMaskedCaseInsensitive() {
        assertEquals(Redactor.MASK, r.header("authorization", "Bearer abc"))
        assertEquals(Redactor.MASK, r.header("X-API-KEY", "k"))
        assertEquals("application/json", r.header("Content-Type", "application/json"))
    }

    @Test fun jsonValuesAreMaskedButKeysKept() {
        val out = r.body("""{"email":"a@b.c","password":"hun\"ter2","nested":{"Access_Token":"xyz","pin":1234}}""")
        assertFalse(out.contains("hun"))
        assertFalse(out.contains("xyz"))
        assertFalse(out.contains("1234"))
        assertTrue(out.contains("\"email\":\"a@b.c\""))
        assertTrue(out.contains("\"password\":\"${Redactor.MASK}\""))
    }

    @Test fun formFieldsAreMasked() {
        assertEquals("account=1234&pin=${Redactor.MASK}&x=1", r.body("account=1234&pin=9999&x=1"))
        assertEquals("password=${Redactor.MASK}", r.body("password=secret"))
        assertEquals("password=${Redactor.MASK}&x=1", r.body("password=two words&x=1"))
    }

    @Test fun similarKeysAreNotMasked() {
        assertEquals("""{"pinned":true}""", r.body("""{"pinned":true}"""))
        assertEquals("spin=1", r.body("spin=1"))
    }

    @Test fun headerNamesAreMaskedWhenEchoedInBody() {
        val out = r.body("""{"headers":{"Authorization":"Bearer abc","X-Api-Key":"k1","Host":"h"}}""")
        assertFalse(out, out.contains("abc"))
        assertFalse(out, out.contains("k1"))
        assertTrue(out.contains("\"Host\":\"h\""))
    }

    @Test fun jsonEmbeddedInAStringIsMasked() {
        // Raw string: a single backslash before each quote, exactly as a server sends it.
        val body = """{"data":"{\"email\":\"a@b.c\",\"password\":\"hunter2\",\"pin\":1234}"}"""
        val out = r.body(body)
        assertFalse(out, out.contains("hunter2"))
        assertFalse(out, out.contains("1234"))
        assertTrue(out, out.contains("a@b.c"))
        assertTrue(out, out.contains("""\"password\":\"${Redactor.MASK}\""""))
    }

    @Test fun secretCutOffByTruncationIsMasked() {
        assertFalse(r.body("""{"id":1,"access_token":"eyJhbGciOi""").contains("eyJ"))
        assertFalse(r.body("""{"data":"{\"password\":\"hunt""").contains("hunt"))
    }

    @Test fun veryLongSecretIsMasked() {
        val out = r.body("""{"access_token":"${"a".repeat(200_000)}","id":7}""")
        assertEquals("""{"access_token":"${Redactor.MASK}","id":7}""", out)
    }

    @Test fun urlInsideJsonDoesNotSwallowTheRestOfTheBody() {
        val out = r.body("""{"next":"https://x.io/?a=1&access_token=abc","total":42}""")
        assertEquals("""{"next":"https://x.io/?a=1&access_token=${Redactor.MASK}","total":42}""", out)
    }
}
