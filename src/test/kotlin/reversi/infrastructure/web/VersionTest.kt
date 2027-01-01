package reversi.infrastructure.web

import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class VersionTest {
    @Test
    fun `version responds with revision or unknown and no store`() =
        testApplication {
            application {
                routing {
                    get("/version") { call.respondVersion("abc123") }
                    head("/version") { call.respondVersion("abc123") }
                    get("/unknown") { call.respondVersion(null) }
                }
            }
            val revision = client.get("/version")
            assertEquals("abc123\n", revision.bodyAsText())
            assertEquals("text/plain; charset=utf-8", revision.headers[HttpHeaders.ContentType])
            assertEquals("no-store", revision.headers[HttpHeaders.CacheControl])
            val head = client.head("/version")
            assertEquals(revision.status, head.status)
            assertEquals(revision.headers[HttpHeaders.ContentLength], head.headers[HttpHeaders.ContentLength])
            assertEquals(revision.headers[HttpHeaders.ContentType], head.headers[HttpHeaders.ContentType])
            assertEquals("unknown\n", client.get("/unknown").bodyAsText())
        }
}
