package reversi

import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import reversi.domain.RandomPicker
import reversi.infrastructure.web.reversi
import java.nio.file.Path

/** Starts the Reversi HTTP server. */
fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 80
    embeddedServer(Netty, port = port) {
        reversi(Path.of("public"), RandomPicker)
    }.start(wait = true)
}
