package reversi

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.TextContent
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import reversi.domain.Picker
import reversi.infrastructure.web.reversi
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Compares the replies with those of reversigo v1.9.3, byte for byte.
 *
 * The records come from reversirust, whose `tests/golden/generate.sh` made them from reversigo with
 * [Sequence] in place of its random numbers. Never change them to match this server.
 */
class GoldenTest {
    /** The fixed sequence that replaced the random numbers of reversigo. */
    private class Sequence(
        private var state: ULong,
    ) : Picker {
        @Synchronized
        override fun pick(n: Int): Int {
            state = state * 6364136223846793005uL + 1442695040888963407uL
            return ((state shr 33) % n.toULong()).toInt()
        }
    }

    private class Reply(
        val status: Int,
        val contentType: String?,
        val body: String,
        val gameCookie: String,
    )

    /** A client that keeps cookies the way a browser does. */
    private class Player(
        private val client: HttpClient,
    ) {
        val cookies = mutableMapOf<String, String>()

        suspend fun send(form: String): Reply {
            val response =
                client.post("/FrontController") {
                    if (cookies.isNotEmpty()) {
                        header(HttpHeaders.Cookie, cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
                    }
                    setBody(TextContent(form, ContentType.Application.FormUrlEncoded))
                }
            var gameCookie = ""
            for (line in response.headers.getAll(HttpHeaders.SetCookie).orEmpty()) {
                val name = line.substringBefore('=')
                if (name == "reversi-game") gameCookie = line
                if ("; Max-Age=0" in line) {
                    cookies.remove(name)
                } else {
                    cookies[name] = line.substringAfter('=').substringBefore(';')
                }
            }
            return Reply(
                response.status.value,
                response.headers[HttpHeaders.ContentType],
                response.bodyAsBytes().decodeToString(),
                gameCookie,
            )
        }

        suspend fun text(form: String): String {
            val reply = send(form)
            assertEquals(200 to "application/json", reply.status to reply.contentType, form)
            return reply.body
        }
    }

    private fun withPlayer(
        seed: ULong,
        block: suspend (Player) -> Unit,
    ) = testApplication {
        application { reversi(Path.of("public"), Sequence(seed)) }
        block(Player(client))
    }

    @Test
    fun `two player replies match reversigo`() =
        withPlayer(1uL) { player ->
            val steps =
                listOf(
                    "no command" to "",
                    "unknown command" to "func=unknown",
                    "setSetting" to twoPlayers(8),
                    "black 2,4" to play(2, 4),
                    "white 2,5" to play(2, 5),
                    "illegal 0,0" to play(0, 0),
                    "off board 8,0" to play(8, 0),
                    "reset" to "func=reset",
                )
            val transcript = StringBuilder()
            for ((name, form) in steps) transcript.append("== $name\n${player.text(form)}\n")
            assertEquals(resource("two_player.golden"), transcript.toString())
        }

    @Test
    fun `full game matches reversigo`() =
        withPlayer(1uL) { player ->
            val size = 6
            val hash = MessageDigest.getInstance("SHA-256")
            hash.update(player.text(twoPlayers(size)).encodeToByteArray())
            var moves = 0
            var ended = false
            var progressed = true
            while (progressed && !ended) {
                progressed = false
                for (square in 0 until size * size) {
                    val body = player.text(play(square / size, square % size))
                    hash.update(body.encodeToByteArray())
                    if ("そのマスには置けません。" !in body) {
                        moves++
                        progressed = true
                    }
                    if ("ゲーム終了" in body) {
                        ended = true
                        break
                    }
                }
            }
            assertTrue(ended, "the game did not end after $moves moves")
            assertEquals(resource("full_game.golden"), "moves=$moves sha256=${hash.digest().toHexString()}\n")
        }

    /** Replays the recorded games of one CPU level, and of two players for `mode1`. */
    @ParameterizedTest
    @CsvSource("mode0-type0-,24", "mode0-type1-,24", "mode0-type2-,24", "mode0-type3-,24", "mode1-,6")
    fun `recorded games match reversigo`(
        kind: String,
        wantGames: Int,
    ) {
        val games =
            resource("cpu_games.jsonl")
                .lineSequence()
                .filter { it.isNotEmpty() }
                .map { Json.parseToJsonElement(it).jsonObject }
                .filter {
                    it
                        .getValue("name")
                        .jsonPrimitive.content
                        .startsWith(kind)
                }.toList()
        assertEquals(wantGames, games.size, "recorded games of $kind")
        for (game in games) {
            withPlayer(
                game
                    .getValue("seed")
                    .jsonPrimitive.long
                    .toULong(),
            ) { player ->
                game.getValue("steps").jsonArray.map { it.jsonObject }.forEachIndexed { index, step ->
                    if (step["drop_session"]?.jsonPrimitive?.boolean == true) player.cookies.remove("cookie-name")
                    val form = step.getValue("form").jsonPrimitive.content
                    val reply = player.send(form)
                    assertEquals(
                        Triple(
                            step.getValue("status").jsonPrimitive.int,
                            step.getValue("body").jsonPrimitive.content,
                            step.getValue("cookie").jsonPrimitive.content,
                        ),
                        Triple(reply.status, digest(reply.body), if (reply.gameCookie.isEmpty()) "" else digest(reply.gameCookie)),
                        "${game["name"]} step $index ($form) differs from reversigo\n" +
                            "cookie: ${reply.gameCookie}\nbody: ${reply.body.take(2000)}",
                    )
                }
            }
        }
    }

    private companion object {
        fun resource(name: String): String =
            checkNotNull(GoldenTest::class.java.getResource("/golden/$name")) { "missing $name" }.readText()

        /** The start of the SHA-256 of [text], as the generator writes it. */
        fun digest(text: String): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest(text.encodeToByteArray())
                .copyOf(8)
                .toHexString()

        /** `{"Mode":1,"MasuCnt":<size>}`; the other fields take their defaults. */
        fun twoPlayers(size: Int) = "func=setSetting&para=%7B%22Mode%22%3A1%2C%22MasuCnt%22%3A$size%7D"

        fun play(
            y: Int,
            x: Int,
        ) = "func=reversiPlay&y=$y&x=$x"
    }
}
