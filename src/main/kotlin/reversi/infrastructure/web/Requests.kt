package reversi.infrastructure.web

/** Decodes form fields while retaining the first value for each key. */
fun parseForm(body: ByteArray): Map<String, String> =
    buildMap {
        body.toString(Charsets.ISO_8859_1).split('&').filter { it.isNotEmpty() }.forEach { pair ->
            val at = pair.indexOf('=')
            val key = decodeForm(if (at < 0) pair else pair.substring(0, at))
            val value = decodeForm(if (at < 0) "" else pair.substring(at + 1))
            putIfAbsent(key, value)
        }
    }

/** Parses cookie lines, keeping the first valid value for each name. */
fun parseCookies(lines: Iterable<String>): Map<String, String> =
    buildMap {
        lines.forEach { line ->
            line.split(';').forEach { part ->
                val trimmed = part.trim()
                val at = trimmed.indexOf('=')
                if (at > 0) {
                    val key = trimmed.substring(0, at)
                    val value = trimmed.substring(at + 1)
                    if (key.all { it.code in 0x21..0x7e } && value.all { it.code in 0x21..0x7e }) putIfAbsent(key, value)
                }
            }
        }
    }

private fun decodeForm(value: String): String {
    val out = java.io.ByteArrayOutputStream()
    var i = 0
    while (i < value.length) {
        when {
            value[i] == '+' -> {
                out.write(32)
                i++
            }

            value[i] == '%' && i + 2 < value.length && value.substring(i + 1, i + 3).all { it.digitToIntOrNull(16) != null } -> {
                out.write(value.substring(i + 1, i + 3).toInt(16))
                i += 3
            }

            else -> {
                out.write(value[i].code)
                i++
            }
        }
    }
    return out.toByteArray().toString(Charsets.UTF_8)
}
