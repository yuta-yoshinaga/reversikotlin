package reversi

import io.ktor.server.engine.EngineConnectorBuilder
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import reversi.domain.RandomPicker
import reversi.infrastructure.web.reversi
import java.nio.file.Path

/** Starts the Reversi HTTP server. */
fun main() {
    val port = readPort(System.getenv("PORT"))
    if (port == null) {
        System.err.println("PORT must be an integer from 1 to 65535")
        kotlin.system.exitProcess(1)
    }
    val server =
        embeddedServer(Netty, environment = applicationEnvironment {}, configure = {
            connectors.add(EngineConnectorBuilder().apply { this.port = port })
            requestReadTimeoutSeconds = 180
            responseWriteTimeoutSeconds = 60
            shutdownGracePeriod = 100
            shutdownTimeout = 5_000
        }, module = { reversi(Path.of("public"), RandomPicker) })
    server.start(wait = true)
}

internal fun readPort(value: String?): Int? {
    if (value.isNullOrEmpty()) return 80
    return value.toIntOrNull()?.takeIf { it in 1..65_535 }
}
