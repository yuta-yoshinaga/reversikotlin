package reversi.infrastructure.web

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import reversi.adapter.Status
import reversi.adapter.execute
import reversi.domain.Game
import reversi.domain.Picker
import java.io.ByteArrayOutputStream
import java.nio.file.Path

private const val SESSION_NAME = "cookie-name"
private const val GAME_NAME = "reversi-game"
private const val MAX_AGE = 2_592_000
private const val MAX_BODY = 1_048_576

/** Installs the Reversi web application's routes. */
fun Application.reversi(
    publicDir: Path,
    picker: Picker,
) {
    val assets = Assets(publicDir)
    val sessions = Sessions<Game>()
    val thinking = Semaphore(Runtime.getRuntime().availableProcessors().coerceAtLeast(1))
    val logger = LoggerFactory.getLogger("reversi.infrastructure.web")

    intercept(ApplicationCallPipeline.Call) {
        val requestCall = context
        requestCall.secureHeaders()
        try {
            proceed()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            logger.error("HTTP request failed", failure)
            if (!requestCall.response.isCommitted) requestCall.respondBytes(ByteArray(0), status = HttpStatusCode.InternalServerError)
        }
    }

    routing {
        get("/version") { call.respondVersion(System.getenv("RENDER_GIT_COMMIT")) }
        post("/FrontController") {
            val headers = call.request.headers
            if (!sameSite(headers)) {
                call.respondBytes(ByteArray(0), status = HttpStatusCode.Forbidden)
                return@post
            }
            val secure = headers["X-Forwarded-Proto"] == "https"
            val cookies = parseCookies(headers.getAll(HttpHeaders.Cookie).orEmpty())
            val formBytes = readRequestBody(call)
            if (formBytes == null) {
                call.respondBytes(ByteArray(0), status = HttpStatusCode.RequestTimeout)
                return@post
            }
            val form = if (formBytes.size > MAX_BODY) emptyMap() else parseForm(formBytes)
            val sessionId = cookies[SESSION_NAME]
            val stored = sessionId?.let { sessions.find(it, System.currentTimeMillis()) }
            try {
                val result =
                    if (stored != null) {
                        stored.mutex.withLock {
                            thinking.withPermit {
                                withContext(Dispatchers.Default) {
                                    val reply = execute(form, stored.game, false)
                                    Triple(reply, null, stored)
                                }
                            }
                        }
                    } else {
                        thinking.withPermit {
                            withContext(Dispatchers.Default) {
                                val restored = cookies[GAME_NAME]?.let { GameCookie.decode(it, picker) }
                                val lost = sessionId != null && restored == null
                                val game = restored ?: Game(picker)
                                val reply = execute(form, game, lost)
                                Triple(reply, game, null)
                            }
                        }
                    }
                val reply = result.first
                val status =
                    when (reply.status) {
                        Status.OK -> HttpStatusCode.OK
                        Status.BAD_REQUEST -> HttpStatusCode.BadRequest
                        Status.CONFLICT -> HttpStatusCode.Conflict
                    }
                if (reply.status != Status.CONFLICT) {
                    val game = result.second ?: stored?.game ?: return@post
                    val id = sessionId ?: sessions.insert(game, System.currentTimeMillis())
                    if (sessionId != null && stored != null) sessions.store(id, stored, System.currentTimeMillis())
                    val gameValue = if (game.ended) "" else GameCookie.encode(game)
                    val gameAge = if (game.ended) 0 else MAX_AGE
                    call.response.headers.append(
                        HttpHeaders.SetCookie,
                        "$SESSION_NAME=$id; Path=/; Max-Age=$MAX_AGE; HttpOnly${if (secure) "; Secure" else ""}; SameSite=Lax",
                    )
                    call.response.headers.append(
                        HttpHeaders.SetCookie,
                        "$GAME_NAME=$gameValue; Path=/FrontController; Max-Age=$gameAge; HttpOnly${if (secure) "; Secure" else ""}; SameSite=Lax",
                    )
                }
                call.respond(JsonBytes(reply.body.toByteArray(Charsets.UTF_8), status))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                logger.error("Game request failed", failure)
                call.respondBytes(ByteArray(0), status = HttpStatusCode.InternalServerError)
            }
        }
        get("/") { assets.serve(call) }
        get("/{path...}") { assets.serve(call) }
        head("/{path...}") { assets.serve(call) }
    }
}

private suspend fun readRequestBody(call: ApplicationCall): ByteArray? =
    withTimeoutOrNull(30_000) {
        val channel = call.receiveChannel()
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = channel.readAvailable(buffer, 0, buffer.size)
            if (count == -1) break
            if (count == 0) continue
            total += count
            if (total > MAX_BODY) return@withTimeoutOrNull ByteArray(MAX_BODY + 1)
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }

private class JsonBytes(
    private val body: ByteArray,
    override val status: HttpStatusCode,
) : OutgoingContent.ByteArrayContent() {
    override val contentType: ContentType = ContentType.parse("application/json")
    override val contentLength: Long = body.size.toLong()

    override fun bytes(): ByteArray = body
}
