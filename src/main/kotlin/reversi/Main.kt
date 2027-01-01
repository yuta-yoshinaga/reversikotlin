package reversi

import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.EngineConnectorBuilder
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import reversi.domain.Picker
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
    val server = createServer(port, Path.of("public"), RandomPicker)
    server.start(wait = true)
}

internal fun createServer(
    port: Int,
    publicDir: Path,
    picker: Picker,
): EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration> =
    embeddedServer(Netty, environment = applicationEnvironment {}, configure = {
        connectors.add(EngineConnectorBuilder().apply { this.port = port })
        requestReadTimeoutSeconds = 180
        responseWriteTimeoutSeconds = 60
        shutdownGracePeriod = 100
        shutdownTimeout = 500
    }, module = { reversi(publicDir, picker) })

internal fun readPort(value: String?): Int? {
    if (value.isNullOrEmpty()) return 80
    return value.toIntOrNull()?.takeIf { it in 1..65_535 }
}
