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
internal fun parseSetting(para: String): Setting? {
    if (!validNesting(para)) return null
    val root = runCatching { Json.parseToJsonElement(para) }.getOrNull() as? JsonObject ?: return null
    return runCatching {
        val defaults = Setting()
        val setting =
            Setting(
                mode = root.number("Mode")?.let { modeFromNumber(it) ?: error("mode") } ?: defaults.mode,
                level = root.number("Type")?.let { levelFromNumber(it) ?: error("level") } ?: defaults.level,
                player = root.number("Player")?.let { Color.fromNumber(it) ?: error("color") } ?: defaults.player,
                assist = root.number("Assist")?.let { it.toBooleanSetting() } ?: defaults.assist,
                speed = root.number("GameSpd")?.let { speedFromNumber(it) ?: error("speed") } ?: defaults.speed,
                endAnimation = root.number("EndAnim")?.let { it.toBooleanSetting() } ?: defaults.endAnimation,
                boardSizeMenu = root.number("MasuCntMenu") ?: defaults.boardSizeMenu,
                boardSize = root.number("MasuCnt") ?: defaults.boardSize,
                endInterval = root.numberLong("EndInterVal") ?: defaults.endInterval,
                playerColor1 = root.string("PlayerColor1") ?: defaults.playerColor1,
                playerColor2 = root.string("PlayerColor2") ?: defaults.playerColor2,
                backgroundColor = root.string("BackGroundColor") ?: defaults.backgroundColor,
                borderColor = root.string("BorderColor") ?: defaults.borderColor,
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

private fun validNesting(text: String): Boolean {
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
    return depth == 0 && !inString
}

private fun modeFromNumber(number: Int) = Mode.entries.firstOrNull { it.number == number }

private fun levelFromNumber(number: Int) = Level.entries.firstOrNull { it.number == number }

private fun speedFromNumber(number: Int) = Speed.entries.firstOrNull { it.number == number }
