package reversi.infrastructure.web

import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class SecureHeadersTest {
    @Test
    fun `adds security headers to success and not found responses`() =
        testApplication {
            application {
                routing {
                    get("/ok") {
                        call.secureHeaders()
                        call.respondVersion("unknown")
                    }
                    get("/missing") {
                        call.secureHeaders()
                        call.respondText("", status = io.ktor.http.HttpStatusCode.NotFound)
                    }
                }
            }
            for (path in listOf("/ok", "/missing")) {
                val response = client.get(path)
                assertEquals("nosniff", response.headers["X-Content-Type-Options"])
                assertEquals("same-origin", response.headers["Referrer-Policy"])
            }
        }
}
