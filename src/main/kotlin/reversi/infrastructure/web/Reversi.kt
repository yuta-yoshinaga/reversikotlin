package reversi.infrastructure.web

import io.ktor.server.application.Application
import io.ktor.server.routing.routing
import reversi.domain.Picker
import java.nio.file.Path

/** Installs the Reversi web application's routes. */
fun Application.reversi(
    publicDir: Path,
    picker: Picker,
) {
    routing { }
}
