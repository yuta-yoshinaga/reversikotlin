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
    val configuredPort = System.getenv("PORT")
    val port = if (configuredPort.isNullOrEmpty()) 80 else configuredPort.toIntOrNull()
    if (port == null) {
        System.err.println("PORT must be a number")
        kotlin.system.exitProcess(1)
    }
    val server =
        embeddedServer(Netty, environment = applicationEnvironment {}, configure = {
            connectors.add(EngineConnectorBuilder().apply { this.port = port })
            requestReadTimeoutSeconds = 180
            responseWriteTimeoutSeconds = 60
        }, module = { reversi(Path.of("public"), RandomPicker) })
    Runtime.getRuntime().addShutdownHook(Thread { server.stop(5_000, 5_000) })
    server.start(wait = true)
}
