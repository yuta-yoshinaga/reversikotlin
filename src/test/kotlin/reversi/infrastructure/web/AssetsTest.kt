package reversi.infrastructure.web

import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AssetsTest {
    @Test
    fun `serves cached startup snapshot with validators and content types`() =
        testApplication {
            val root = Files.createTempDirectory("assets-test")
            Files.writeString(root.resolve("index.html"), "<h1>ok</h1>")
            Files.writeString(root.resolve("app.js"), "let x=1")
            Files.writeString(root.resolve("style.css"), "body { color: red; }")
            val assets = Assets(root)
            Files.writeString(root.resolve("app.js"), "changed")
            application {
                routing {
                    get("/{...}") { assets.serve(call) }
                    head("/{...}") { assets.serve(call) }
                }
            }
            val page = client.get("/")
            assertEquals(200, page.status.value)
            assertTrue(page.headers[HttpHeaders.ContentType].orEmpty().contains("text/html; charset=utf-8"))
            assertEquals("no-cache", page.headers[HttpHeaders.CacheControl])
            val js = client.get("/app.js")
            assertEquals("let x=1", js.bodyAsText())
            assertEquals("text/javascript; charset=utf-8", js.headers[HttpHeaders.ContentType])
            assertEquals(1, js.headers.getAll(HttpHeaders.ContentType)?.size)
            assertEquals(1, js.headers.getAll(HttpHeaders.ContentLength)?.size)
            assertEquals(1, js.headers.getAll(HttpHeaders.ETag)?.size)
            assertEquals(1, js.headers.getAll(HttpHeaders.CacheControl)?.size)
            val tag = requireNotNull(js.headers[HttpHeaders.ETag])
            for (value in listOf(tag, "W/$tag", "\"other\", $tag", "\"other\", W/$tag", "*")) {
                val cached = client.get("/app.js") { header(HttpHeaders.IfNoneMatch, value) }
                assertEquals(304, cached.status.value)
                assertEquals("", cached.bodyAsText())
            }
            assertEquals(
                200,
                client.get("/app.js") { header(HttpHeaders.IfNoneMatch, "\"different\"") }.status.value,
            )
            val css = client.get("/style.css")
            assertTrue(css.headers[HttpHeaders.ContentType].orEmpty().contains("text/css; charset=utf-8"))
            val head = client.head("/app.js")
            assertEquals(200, head.status.value)
            assertEquals("7", head.headers[HttpHeaders.ContentLength])
            assertEquals("", head.bodyAsText())
            assertEquals(404, client.get("/../outside").status.value)
            assertEquals(404, client.get("/../pom.xml").status.value)
            assertEquals(404, client.get("/%2e%2e/pom.xml").status.value)
            assertEquals(404, client.request("/app.js") { method = HttpMethod.Post }.status.value)
            assertEquals(404, client.get("/missing").status.value)
        }
}
