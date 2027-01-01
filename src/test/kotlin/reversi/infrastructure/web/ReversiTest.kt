package reversi.infrastructure.web

import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeout
import reversi.adapter.Status
import reversi.domain.Picker
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReversiTest {
    private class FirstPicker : Picker {
        override fun pick(n: Int): Int = 0
    }

    private class BrokenPicker : Picker {
        override fun pick(n: Int): Int = error("picker failure")
    }

    @Test
    fun conflicts_do_not_create_sessions_and_saved_box_is_shared() =
        kotlinx.coroutines.runBlocking {
            val sessions = Sessions<reversi.domain.Game>()
            val processor = GameRequestProcessor(sessions, FirstPicker(), Semaphore(1))
            repeat(3) {
                val conflict = processor.execute("unknown", null, mapOf("func" to "undo"))
                assertEquals(Status.CONFLICT, conflict.reply.status)
            }
            assertEquals(0, sessions.size())
            val saved = processor.execute(null, null, mapOf("func" to "setSetting", "para" to "null"))
            assertEquals(1, sessions.size())
            val stored = requireNotNull(saved.saved)
            assertSame(stored.box, sessions.find(stored.id, System.currentTimeMillis()))
        }

    @Test
    fun cross_site_requests_are_refused_and_security_headers_are_present() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val denied =
                client.post("/FrontController") {
                    header("Sec-Fetch-Site", "cross-site")
                    setBody("func=reset")
                }
            assertEquals(HttpStatusCode.Forbidden, denied.status)
            assertEquals("nosniff", denied.headers["X-Content-Type-Options"])
            assertEquals("same-origin", denied.headers["Referrer-Policy"])
            assertTrue(denied.headers.getAll(HttpHeaders.SetCookie).isNullOrEmpty())
            val missing = client.get("/missing")
            assertEquals(HttpStatusCode.NotFound, missing.status)
            assertEquals("nosniff", missing.headers["X-Content-Type-Options"])
        }

    @Test
    fun page_version_and_static_revalidation_work() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val home = client.get("/")
            assertEquals(HttpStatusCode.OK, home.status)
            assertTrue(home.bodyAsText().startsWith("<!DOCTYPE html>"))
            assertTrue("storage: 'kotlin'" in home.bodyAsText())
            assertEquals(HttpStatusCode.OK, client.head("/").status)
            assertEquals(HttpStatusCode.NotFound, client.post("/").status)
            val script = client.get("/js/func.js")
            val etag = script.headers[HttpHeaders.ETag]
            assertTrue(!etag.isNullOrBlank())
            val cached = client.get("/js/func.js") { header(HttpHeaders.IfNoneMatch, etag) }
            assertEquals(HttpStatusCode.NotModified, cached.status)
            assertEquals("no-cache", cached.headers[HttpHeaders.CacheControl])
            val head = client.head("/js/func.js")
            assertEquals(HttpStatusCode.OK, head.status)
            assertEquals("nosniff", head.headers["X-Content-Type-Options"])
            val version = client.get("/version")
            assertEquals(HttpStatusCode.OK, version.status)
            assertEquals("no-store", version.headers[HttpHeaders.CacheControl])
            val versionHead = client.head("/version")
            assertEquals(HttpStatusCode.OK, versionHead.status)
            assertEquals(version.headers[HttpHeaders.ContentLength], versionHead.headers[HttpHeaders.ContentLength])
            assertEquals(version.headers[HttpHeaders.ContentType], versionHead.headers[HttpHeaders.ContentType])
            val versionPost = client.post("/version")
            assertEquals(HttpStatusCode.NotFound, versionPost.status)
            assertEquals("no-cache", versionPost.headers[HttpHeaders.CacheControl])
        }

    @Test
    fun game_sessions_continue_from_cookie_and_conflicts_do_not_issue_cookies() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val start = client.post("/FrontController") { setBody("func=setSetting&para=null") }
            assertEquals(HttpStatusCode.OK, start.status)
            val cookies = start.headers.getAll(HttpHeaders.SetCookie).orEmpty()
            assertEquals(2, cookies.size)
            assertTrue(cookies[0].startsWith("cookie-name=") && "; Path=/; Max-Age=2592000; HttpOnly; SameSite=Lax" in cookies[0])
            assertTrue(
                cookies[1].startsWith("reversi-game=") && "; Path=/FrontController; Max-Age=2592000; HttpOnly; SameSite=Lax" in cookies[1],
            )
            val session = cookies[0].substringAfter('=').substringBefore(';')
            val gameCookie = cookies[1].substringAfter('=').substringBefore(';')
            val redraw =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=$session; reversi-game=$gameCookie")
                    setBody("func=redraw")
                }
            assertEquals(HttpStatusCode.OK, redraw.status)
            val lost =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=unknown-session")
                    setBody("func=undo")
                }
            assertEquals(HttpStatusCode.Conflict, lost.status)
            assertEquals("{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}", lost.bodyAsText())
            assertTrue(lost.headers.getAll(HttpHeaders.SetCookie).isNullOrEmpty())
        }

    @Test
    fun a_game_continues_without_its_session_and_damaged_state_is_lost() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val started = client.post("/FrontController") { setBody("func=setSetting&para=%7B%22Mode%22%3A1%7D") }
            val values =
                started.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .map { it.substringAfter('=').substringBefore(';') }
            val resumed =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=expired; reversi-game=${values[1]}")
                    setBody("func=reversiPlay&y=2&x=4")
                }
            assertEquals(HttpStatusCode.OK, resumed.status)
            assertEquals("application/json", resumed.headers[HttpHeaders.ContentType])
            assertTrue("1e3" in resumed.bodyAsText())
            val broken =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=expired; reversi-game=2.0.1.1.1.1.1.8.0.99")
                    setBody("func=redraw")
                }
            assertEquals(HttpStatusCode.Conflict, broken.status)
            assertEquals("{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}", broken.bodyAsText())
        }

    @Test
    fun `restored games get a new session that survives without the game cookie`() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val started = client.post("/FrontController") { setBody("func=setSetting&para=%7B%22Mode%22%3A1%7D") }
            val gameCookie =
                started.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .last()
                    .substringAfter('=')
                    .substringBefore(';')
            val restored =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=unknown-id; reversi-game=$gameCookie")
                    setBody("func=reversiPlay&y=2&x=4")
                }
            assertEquals(HttpStatusCode.OK, restored.status)
            val newId =
                restored.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .first()
                    .substringAfter('=')
                    .substringBefore(';')
            assertNotEquals("unknown-id", newId)
            val redraw =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=$newId")
                    setBody("func=redraw")
                }
            assertEquals(HttpStatusCode.OK, redraw.status)
            val nextMove =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=$newId")
                    setBody("func=reversiPlay&y=2&x=3")
                }
            assertEquals(HttpStatusCode.OK, nextMove.status)
            assertTrue("そのマスには置けません。" !in nextMove.bodyAsText())
        }

    @Test
    fun `restored finished games remain available from the session cookie`() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val started = client.post("/FrontController") { setBody("func=setSetting&para=%7B%22Mode%22%3A1%2C%22MasuCnt%22%3A6%7D") }
            val gameCookie =
                started.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .last()
                    .substringAfter('=')
                    .substringBefore(';')
            val restored =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=unknown-id; reversi-game=$gameCookie")
                    setBody("func=redraw")
                }
            val id =
                restored.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .first()
                    .substringAfter('=')
                    .substringBefore(';')
            var ended = false
            for (turn in 0 until 100) {
                for (square in 0 until 36) {
                    val response =
                        client.post("/FrontController") {
                            header(HttpHeaders.Cookie, "cookie-name=$id")
                            setBody("func=reversiPlay&y=${square / 6}&x=${square % 6}")
                        }
                    if ("ゲーム終了" in response.bodyAsText()) {
                        ended = true
                        val redraw =
                            client.post("/FrontController") {
                                header(HttpHeaders.Cookie, "cookie-name=$id")
                                setBody("func=redraw")
                            }
                        assertEquals(HttpStatusCode.OK, redraw.status)
                        assertTrue("ゲーム終了" in redraw.bodyAsText())
                        break
                    }
                }
                if (ended) break
            }
            assertTrue(ended)
        }

    @Test
    fun `unsupported methods on static paths return uncached not found`() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            for ((method, path) in listOf(
                HttpMethod.Post to "/",
                HttpMethod.Post to "/js/func.js",
                HttpMethod.Put to "/FrontController",
                HttpMethod.Get to "/FrontController",
            )) {
                val response = client.request(path) { this.method = method }
                assertEquals(HttpStatusCode.NotFound, response.status)
                assertEquals("no-cache", response.headers[HttpHeaders.CacheControl])
            }
            assertEquals(HttpStatusCode.OK, client.head("/").status)
        }

    @Test
    fun a_lost_game_is_reported_for_commands_that_need_it() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            for (command in listOf("reset", "redraw", "undo", "reversiPlay")) {
                val response =
                    client.post("/FrontController") {
                        header(HttpHeaders.Cookie, "cookie-name=lost")
                        setBody("func=$command")
                    }
                assertEquals(HttpStatusCode.Conflict, response.status, command)
                assertEquals("{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}", response.bodyAsText())
                assertTrue(response.headers.getAll(HttpHeaders.SetCookie).isNullOrEmpty())
            }
            for (command in listOf("setSetting", "resume")) {
                val response =
                    client.post("/FrontController") {
                        header(HttpHeaders.Cookie, "cookie-name=lost")
                        setBody("func=$command&para=null")
                    }
                assertEquals(HttpStatusCode.OK, response.status, command)
            }
        }

    @Test
    fun japanese_cookie_values_do_not_hide_a_valid_session() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val started = client.post("/FrontController") { setBody("func=setSetting&para=null") }
            val session =
                started.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .first()
                    .substringAfter('=')
                    .substringBefore(';')
            val response =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=$session; other-cookie=日本語")
                    setBody("func=redraw")
                }
            assertEquals(HttpStatusCode.OK, response.status)
        }

    @Test
    fun cookies_are_secure_over_https() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val response =
                client.post("/FrontController") {
                    header("X-Forwarded-Proto", "https")
                    setBody("func=setSetting&para=null")
                }
            val cookies = response.headers.getAll(HttpHeaders.SetCookie).orEmpty()
            assertEquals(2, cookies.size)
            assertTrue(cookies.all { "; Secure; SameSite=Lax" in it })
            assertTrue(cookies.all { "; HttpOnly; Secure; SameSite=Lax" in it })
        }

    @Test
    fun the_game_cookie_ends_with_the_game() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val jar = linkedMapOf<String, String>()

            suspend fun send(form: String): io.ktor.client.statement.HttpResponse =
                client
                    .post("/FrontController") {
                        if (jar.isNotEmpty()) header(HttpHeaders.Cookie, jar.entries.joinToString("; ") { "${it.key}=${it.value}" })
                        setBody(form)
                    }.also { response ->
                        response.headers.getAll(HttpHeaders.SetCookie).orEmpty().forEach { line ->
                            val name = line.substringBefore('=')
                            if ("; Max-Age=0" in line) jar.remove(name) else jar[name] = line.substringAfter('=').substringBefore(';')
                        }
                    }
            send("func=setSetting&para=%7B%22Mode%22%3A1%2C%22MasuCnt%22%3A6%7D")
            var ended = false
            for (turn in 0 until 100) {
                for (square in 0 until 36) {
                    val response = send("func=reversiPlay&y=${square / 6}&x=${square % 6}")
                    if ("ゲーム終了" in response.bodyAsText()) {
                        ended = true
                        assertTrue(
                            response.headers.getAll(HttpHeaders.SetCookie).orEmpty().any {
                                it.startsWith("reversi-game=") &&
                                    "; Max-Age=0" in it
                            },
                        )
                        break
                    }
                }
                if (ended) break
            }
            assertTrue(ended)
        }

    @Test
    fun every_error_and_not_modified_reply_has_security_headers() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val bad = client.post("/FrontController") { setBody("func=setSetting&para=%7B") }
            val conflict =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=lost")
                    setBody("func=undo")
                }
            val notModified =
                client.get("/") {
                    header(HttpHeaders.IfNoneMatch, "*")
                }
            for (response in listOf(bad, conflict, notModified)) {
                assertEquals("nosniff", response.headers["X-Content-Type-Options"])
                assertEquals("same-origin", response.headers["Referrer-Policy"])
            }
            assertEquals(HttpStatusCode.BadRequest, bad.status)
            assertEquals(HttpStatusCode.Conflict, conflict.status)
            assertEquals(HttpStatusCode.NotModified, notModified.status)
        }

    @Test
    fun requests_of_one_session_run_one_after_another() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val started = client.post("/FrontController") { setBody("func=setSetting&para=%7B%22Mode%22%3A1%7D") }
            val cookie =
                started.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .joinToString("; ") { it.substringBefore(';') }
            val responses =
                coroutineScope {
                    (0 until 8)
                        .map {
                            async {
                                client.post("/FrontController") {
                                    header(HttpHeaders.Cookie, cookie)
                                    setBody("func=reversiPlay&y=2&x=4")
                                }
                            }
                        }.awaitAll()
                }
            assertTrue(responses.all { it.status == HttpStatusCode.OK })
            assertEquals(1, responses.count { "そのマスには置けません。" !in it.bodyAsText() })
        }

    @Test
    fun `requests waiting for one game do not stop requests for other games`() =
        testApplication {
            val sessions = Sessions<reversi.domain.Game>()
            val game = reversi.domain.Game(FirstPicker())
            val id = sessions.insert(SessionBox(game), System.currentTimeMillis())
            val box = requireNotNull(sessions.find(id, System.currentTimeMillis()))
            val processor = GameRequestProcessor(sessions, FirstPicker(), Semaphore(1))
            coroutineScope {
                box.mutex.lock()
                val waiting =
                    (0 until 600).map {
                        async { processor.execute(id, null, mapOf("func" to "redraw")) }
                    }
                try {
                    val other = withTimeout(5_000) { processor.execute(null, null, mapOf("func" to "redraw")) }
                    assertEquals(Status.OK, other.reply.status)
                } finally {
                    box.mutex.unlock()
                }
                waiting.forEach { it.await() }
            }
        }

    @Test
    fun malformed_form_escapes_and_oversized_bodies_are_processed_as_empty_forms() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val malformed = client.post("/FrontController") { setBody("func%Q=redraw") }
            assertEquals(HttpStatusCode.OK, malformed.status)
            assertEquals("{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}", malformed.bodyAsText())
            val oversized = client.post("/FrontController") { setBody("x".repeat(1_048_577)) }
            assertEquals(HttpStatusCode.OK, oversized.status)
            assertEquals("{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}", oversized.bodyAsText())
        }

    @Test
    fun exceptions_return_an_empty_internal_error_without_a_trace() =
        testApplication {
            application { reversi(Path.of("public"), BrokenPicker()) }
            val response =
                client.post("/FrontController") {
                    setBody("func=setSetting&para=%7B%22Player%22%3A2%7D")
                }
            assertEquals(HttpStatusCode.InternalServerError, response.status)
            assertEquals("", response.bodyAsText())
            assertEquals("nosniff", response.headers["X-Content-Type-Options"])
            assertEquals("same-origin", response.headers["Referrer-Policy"])
        }

    @Test
    fun duplicate_cookie_names_use_the_first_value() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val created = client.post("/FrontController") { setBody("func=setSetting&para=null") }
            val session =
                created.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .first()
                    .substringAfter('=')
                    .substringBefore(';')
            val response =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, "cookie-name=$session; cookie-name=unknown")
                    setBody("func=redraw")
                }
            assertEquals(HttpStatusCode.OK, response.status)
            assertNotEquals("unknown", session)
        }

    @Test
    fun invalid_setting_does_not_change_game_state() =
        testApplication {
            application { reversi(Path.of("public"), FirstPicker()) }
            val start = client.post("/FrontController") { setBody("func=setSetting&para=%7B%22Mode%22%3A1%7D") }
            val cookie =
                start.headers
                    .getAll(HttpHeaders.SetCookie)
                    .orEmpty()
                    .joinToString("; ") { it.substringBefore(';') }
            val before =
                client
                    .post("/FrontController") {
                        header(HttpHeaders.Cookie, cookie)
                        setBody("func=redraw")
                    }.bodyAsText()
            val invalid =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, cookie)
                    setBody("func=setSetting&para=%7B%22Mode%22%3A1%2C%22MasuCnt%22%3A21%7D")
                }
            assertEquals(HttpStatusCode.BadRequest, invalid.status)
            assertEquals("{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}", invalid.bodyAsText())
            val after =
                client.post("/FrontController") {
                    header(HttpHeaders.Cookie, cookie)
                    setBody("func=redraw")
                }
            assertEquals(before, after.bodyAsText())
        }
}
