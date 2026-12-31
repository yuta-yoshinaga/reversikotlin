package reversi.adapter

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import reversi.domain.Color
import reversi.domain.Level
import reversi.domain.Mode
import reversi.domain.Setting
import reversi.domain.Speed

/** Parses and validates a page setting object, returning null for invalid input. */
fun parseSetting(para: String): Setting? {
    if (!validStructure(para)) return null
    val root = runCatching { Json.parseToJsonElement(para) }.getOrNull() as? JsonObject ?: return null
    return runCatching {
        val setting =
            Setting(
                mode = root.number("Mode")?.let { Mode.entries.single { item -> item.number == it } } ?: Setting().mode,
                level = root.number("Type")?.let { Level.entries.single { item -> item.number == it } } ?: Setting().level,
                player = root.number("Player")?.let { Color.fromNumber(it) ?: error("color") } ?: Setting().player,
                assist = root.number("Assist")?.let { it.toBooleanSetting() } ?: Setting().assist,
                speed = root.number("GameSpd")?.let { Speed.entries.single { item -> item.number == it } } ?: Setting().speed,
                endAnimation = root.number("EndAnim")?.let { it.toBooleanSetting() } ?: Setting().endAnimation,
                boardSizeMenu = root.number("MasuCntMenu") ?: Setting().boardSizeMenu,
                boardSize = root.number("MasuCnt") ?: Setting().boardSize,
                endInterval = root.numberLong("EndInterVal") ?: Setting().endInterval,
                playerColor1 = root.string("PlayerColor1") ?: Setting().playerColor1,
                playerColor2 = root.string("PlayerColor2") ?: Setting().playerColor2,
                backgroundColor = root.string("BackGroundColor") ?: Setting().backgroundColor,
                borderColor = root.string("BorderColor") ?: Setting().borderColor,
            )
        if (setting.validate() != null) null else setting
    }.getOrNull()
}

private fun JsonObject.number(name: String): Int? =
    get(name)?.let { value ->
        val primitive = value as? JsonPrimitive ?: error("not a number")
        require(!primitive.isString && primitive.content.matches(Regex("-?(0|[1-9][0-9]*)")))
        primitive.content.toInt()
    }

private fun JsonObject.numberLong(name: String): Long? =
    get(name)?.let { value ->
        val primitive = value as? JsonPrimitive ?: error("not a number")
        require(!primitive.isString && primitive.content.matches(Regex("-?(0|[1-9][0-9]*)")))
        primitive.content.toLong()
    }

private fun JsonObject.string(name: String): String? =
    get(name)?.let { value ->
        val primitive = value as? JsonPrimitive ?: error("not a string")
        require(primitive.isString)
        primitive.content
    }

private fun Int.toBooleanSetting(): Boolean =
    when (this) {
        0 -> false
        1 -> true
        else -> error("boolean setting")
    }

private fun validStructure(text: String): Boolean {
    var depth = 0
    var inString = false
    var escaped = false
    for (char in text) {
        if (inString) {
            if (escaped) {
                escaped = false
            } else if (char == '\\') {
                escaped = true
            } else if (char == '"') {
                inString = false
            }
        } else {
            when (char) {
                '"' -> {
                    inString = true
                }

                '{', '[' -> {
                    depth++
                    if (depth > 128) return false
                }

                '}', ']' -> {
                    depth--
                }
            }
        }
    }
    if (depth != 0 || inString) return false
    return !hasDuplicateTopLevelKeys(text)
}

private fun hasDuplicateTopLevelKeys(text: String): Boolean {
    var i = text.indexOf('{')
    if (i < 0) return false
    i++
    val keys = mutableSetOf<String>()
    while (i < text.length) {
        while (i < text.length && (text[i].isWhitespace() || text[i] == ',')) i++
        if (i >= text.length || text[i] == '}') return false
        if (text[i] != '"') return false
        val start = i++
        var escaped = false
        while (i < text.length) {
            val c = text[i++]
            if (escaped) {
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == '"') {
                break
            }
        }
        val key =
            runCatching { Json.parseToJsonElement(text.substring(start, i)).let { (it as JsonPrimitive).content } }.getOrNull()
                ?: return true
        if (!keys.add(key)) return true
        while (i < text.length && text[i].isWhitespace()) i++
        if (i >= text.length || text[i++] != ':') return false
        var nested = 0
        var string = false
        var slash = false
        while (i < text.length) {
            val c = text[i]
            if (string) {
                if (slash) {
                    slash = false
                } else if (c == '\\') {
                    slash = true
                } else if (c == '"') {
                    string = false
                }
            } else {
                when (c) {
                    '"' -> string = true
                    '{', '[' -> nested++
                    '}', ']' -> if (nested == 0) return c != '}' else nested--
                    ',' -> if (nested == 0) break
                }
            }
            i++
        }
    }
    return false
}
