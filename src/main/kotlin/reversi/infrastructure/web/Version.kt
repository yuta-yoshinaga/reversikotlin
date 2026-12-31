package reversi.infrastructure.web

import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond

/** Writes the build revision response. */
suspend fun ApplicationCall.respondVersion(revision: String?) {
    respond(
        VersionResponse(
            "${revision ?: "unknown"}\n".toByteArray(Charsets.UTF_8),
            headersOf(HttpHeaders.CacheControl to listOf("no-store")),
        ),
    )
}

private class VersionResponse(
    private val body: ByteArray,
    override val headers: Headers,
) : OutgoingContent.ByteArrayContent() {
    override val status: HttpStatusCode = HttpStatusCode.OK
    override val contentType: ContentType = ContentType.parse("text/plain; charset=utf-8")
    override val contentLength: Long = body.size.toLong()

    override fun bytes(): ByteArray = body
}
