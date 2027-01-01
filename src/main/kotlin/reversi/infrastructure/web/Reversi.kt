package reversi.infrastructure.web

import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.ApplicationStopPreparing
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.head
import io.ktor.server.routing.post
import io.ktor.server.routing.route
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
    val requests = GameRequestProcessor(sessions, picker, thinking)
    val logger = LoggerFactory.getLogger("reversi.infrastructure.web")
    val inFlight = InFlightRequests()
    monitor.subscribe(ApplicationStopPreparing) { inFlight.awaitZero(5_000) }

    intercept(ApplicationCallPipeline.Call) {
        val requestCall = context
        inFlight.begin()
        try {
            requestCall.secureHeaders()
            try {
                proceed()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                logger.error("HTTP request failed", failure)
                if (!requestCall.response.isCommitted) requestCall.respondBytes(ByteArray(0), status = HttpStatusCode.InternalServerError)
            }
        } finally {
            inFlight.finish()
        }
    }

    routing {
        get("/version") { call.respondVersion(System.getenv("RENDER_GIT_COMMIT")) }
        head("/version") { call.respondVersion(System.getenv("RENDER_GIT_COMMIT")) }
        post("/version") { call.respondBytes(ByteArray(0), status = HttpStatusCode.NotFound) }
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
            try {
                val result = requests.execute(sessionId, cookies[GAME_NAME], form)
                val reply = result.reply
                result.saved?.let { saved -> appendCookies(call, saved, secure) }
                call.respond(JsonBytes(reply.body.toByteArray(Charsets.UTF_8), reply.status.toHttpStatus()))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                logger.error("Game request failed", failure)
                call.respondBytes(ByteArray(0), status = HttpStatusCode.InternalServerError)
            }
        }
        route("/{path...}") { handle { assets.serve(call) } }
    }
}

internal data class GameResult(
    val reply: reversi.adapter.Reply,
    val saved: SavedGame?,
)

/** A processed game session that has been stored. */
internal data class SavedGame(
    val box: SessionBox<Game>,
    val id: String,
    val cookieValue: String,
)

private fun Status.toHttpStatus(): HttpStatusCode =
    when (this) {
        Status.OK -> HttpStatusCode.OK
        Status.BAD_REQUEST -> HttpStatusCode.BadRequest
        Status.CONFLICT -> HttpStatusCode.Conflict
    }

private fun appendCookies(
    call: ApplicationCall,
    saved: SavedGame,
    secure: Boolean,
) {
    val gameAge = if (saved.cookieValue.isEmpty()) 0 else MAX_AGE
    call.response.headers.append(
        HttpHeaders.SetCookie,
        "$SESSION_NAME=${saved.id}; Path=/; Max-Age=$MAX_AGE; HttpOnly${if (secure) "; Secure" else ""}; SameSite=Lax",
    )
    call.response.headers.append(
        HttpHeaders.SetCookie,
        "$GAME_NAME=${saved.cookieValue}; Path=/FrontController; Max-Age=$gameAge; HttpOnly${if (secure) "; Secure" else ""}; SameSite=Lax",
    )
}

private fun cookieValue(game: Game): String = if (game.ended) "" else GameCookie.encode(game)

internal class GameRequestProcessor(
    private val sessions: Sessions<Game>,
    private val picker: Picker,
    private val thinking: Semaphore,
) {
    suspend fun execute(
        sessionId: String?,
        gameCookie: String?,
        form: Map<String, String>,
    ): GameResult {
        val stored = sessionId?.let { sessions.find(it, System.currentTimeMillis()) }
        return if (stored != null) {
            stored.mutex.withLock {
                thinking.withPermit {
                    withContext(Dispatchers.Default) {
                        val reply = execute(form, stored.game, false)
                        val id = requireNotNull(sessionId)
                        sessions.store(id, stored, System.currentTimeMillis())
                        GameResult(reply, SavedGame(stored, id, cookieValue(stored.game)))
                    }
                }
            }
        } else {
            thinking.withPermit {
                withContext(Dispatchers.Default) {
                    val restored = gameCookie?.let { GameCookie.decode(it, picker) }
                    val lost = sessionId != null && restored == null
                    val game = restored ?: Game(picker)
                    val reply = execute(form, game, lost)
                    if (reply.status == Status.CONFLICT) {
                        GameResult(reply, null)
                    } else {
                        val box = SessionBox(game)
                        val id = sessions.insert(box, System.currentTimeMillis())
                        GameResult(reply, SavedGame(box, id, cookieValue(game)))
                    }
                }
            }
        }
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
