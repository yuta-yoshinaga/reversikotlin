package reversi.infrastructure.web

import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.respond
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/** Loads public files into memory and serves them with revalidation support. */
class Assets(
    root: Path,
) {
    private class Asset(
        val bytes: ByteArray,
        val etag: String,
        val contentType: String,
    )

    private val files: Map<String, Asset> =
        Files.walk(root).use { paths ->
            paths.filter { Files.isRegularFile(it) }.toList().associate { path ->
                val name = "/" + root.relativize(path).toString().replace('\\', '/')
                val bytes = Files.readAllBytes(path)
                val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
                name to Asset(bytes, "\"$hash\"", contentType(path.fileName.toString()))
            }
        }

    /** Serves a file from the startup snapshot, or a not found response. */
    suspend fun serve(call: ApplicationCall) {
        val method = call.request.httpMethod
        val key = if (call.request.path() == "/") "/index.html" else call.request.path()
        val asset = files[key]
        if ((method != HttpMethod.Get && method != HttpMethod.Head) || asset == null) {
            call.respond(AssetEmptyResponse(HttpStatusCode.NotFound))
            return
        }
        val headers =
            headersOf(
                HttpHeaders.CacheControl to listOf("no-cache"),
                HttpHeaders.ETag to listOf(asset.etag),
            )
        val tags =
            call.request.headers
                .getAll(HttpHeaders.IfNoneMatch)
                .orEmpty()
                .flatMap { it.split(',') }
        if (tags.any { it.trim() == "*" || it.trim().removePrefix("W/") == asset.etag }) {
            call.respond(
                AssetEmptyResponse(
                    HttpStatusCode.NotModified,
                    ContentType.parse(asset.contentType),
                    headers,
                ),
            )
            return
        }
        if (method == HttpMethod.Head) {
            call.respond(
                AssetEmptyResponse(
                    HttpStatusCode.OK,
                    ContentType.parse(asset.contentType),
                    headers,
                    asset.bytes.size.toLong(),
                ),
            )
            return
        }
        call.respond(
            AssetResponse(
                asset.bytes,
                HttpStatusCode.OK,
                ContentType.parse(asset.contentType),
                asset.bytes.size.toLong(),
                headers,
            ),
        )
    }

    private fun contentType(name: String): String {
        val (type, textual) =
            when (name.substringAfterLast('.', "").lowercase()) {
                "html" -> "text/html" to true
                "css" -> "text/css" to true
                "js" -> "text/javascript" to true
                "svg" -> "image/svg+xml" to true
                "json" -> "application/json" to true
                "png" -> "image/png" to false
                "ico" -> "image/x-icon" to false
                "woff" -> "font/woff" to false
                "woff2" -> "font/woff2" to false
                "ttf" -> "font/ttf" to false
                "eot" -> "application/vnd.ms-fontobject" to false
                else -> "application/octet-stream" to false
            }
        return if (textual) "$type; charset=utf-8" else type
    }
}

private class AssetResponse(
    private val bytes: ByteArray,
    override val status: HttpStatusCode,
    override val contentType: ContentType?,
    override val contentLength: Long?,
    override val headers: Headers = headersOf("Cache-Control", "no-cache"),
) : OutgoingContent.ByteArrayContent() {
    override fun bytes(): ByteArray = bytes
}

private class AssetEmptyResponse(
    override val status: HttpStatusCode,
    override val contentType: ContentType? = null,
    override val headers: Headers = headersOf(HttpHeaders.CacheControl to listOf("no-cache")),
    override val contentLength: Long? = null,
) : OutgoingContent.NoContent()
