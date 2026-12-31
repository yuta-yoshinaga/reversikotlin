package reversi.infrastructure.web

import io.ktor.http.HttpHeaders
import io.ktor.server.application.ApplicationCall

/** Adds the standard security headers to a response. */
fun ApplicationCall.secureHeaders() {
    response.headers.append("X-Content-Type-Options", "nosniff")
    response.headers.append("Referrer-Policy", "same-origin")
}
