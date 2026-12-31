package reversi.infrastructure.web

import io.ktor.http.Headers

/** Decides whether request headers identify a same-site request. */
fun sameSite(headers: Headers): Boolean {
    headers["Sec-Fetch-Site"]?.let { return it == "same-origin" || it == "none" }
    val origin = headers["Origin"] ?: return true
    val host = headers["Host"] ?: return false
    val authority = origin.substringAfter("://", "").substringBefore('/')
    return origin.contains("://") && authority.equals(host, ignoreCase = true)
}
