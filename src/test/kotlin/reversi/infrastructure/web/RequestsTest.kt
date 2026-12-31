package reversi.infrastructure.web

import io.ktor.http.HeadersBuilder
import kotlin.test.Test
import kotlin.test.assertEquals

class RequestsTest {
    @Test
    fun `form decoding keeps first value and tolerates malformed escapes`() {
        assertEquals(mapOf("a" to "first value", "bad%" to "x%2"), parseForm("a=first+value&a=second&bad%25=x%252".toByteArray()))
        assertEquals(mapOf("bad%" to "x%2"), parseForm("bad%=x%2".toByteArray()))
        assertEquals(mapOf("face" to "😀"), parseForm("face=😀".toByteArray()))
    }

    @Test
    fun `cookies keep first value and skip malformed entries`() {
        assertEquals(mapOf("id" to "one", "ok" to "yes"), parseCookies(listOf("id=one; bad=日本語; ok=yes", "id=two; =empty")))
    }

    @Test
    fun `same site follows fetch metadata then origin and host`() {
        fun headers(vararg pairs: Pair<String, String>) = HeadersBuilder().apply { pairs.forEach { append(it.first, it.second) } }.build()
        assertEquals(true, sameSite(headers("Sec-Fetch-Site" to "same-origin")))
        assertEquals(true, sameSite(headers("Sec-Fetch-Site" to "none")))
        assertEquals(false, sameSite(headers("Sec-Fetch-Site" to "same-site")))
        assertEquals(false, sameSite(headers("Sec-Fetch-Site" to "cross-site")))
        assertEquals(true, sameSite(headers("Origin" to "https://local.test:8443/path", "Host" to "local.test:8443")))
        assertEquals(false, sameSite(headers("Origin" to "https://local.test", "Host" to "local.test:8443")))
        assertEquals(false, sameSite(headers("Origin" to "https://local.test")))
        assertEquals(true, sameSite(headers()))
    }
}
