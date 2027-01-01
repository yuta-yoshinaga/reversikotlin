package reversi.infrastructure.web

import reversi.domain.Color
import reversi.domain.Game
import reversi.domain.Level
import reversi.domain.Mode
import reversi.domain.Point
import reversi.domain.Setting
import reversi.domain.Speed

/** Encodes an unfinished game for recovery when its in-memory session is lost. */
internal object GameCookie {
    /** Encodes settings, undo state, and moves in the versioned cookie format. */
    fun encode(game: Game): String {
        val setting = game.setting
        val moves = game.moves.joinToString("") { "${it.point.y.toString(36)}${it.point.x.toString(36)}" }
        return "2.${setting.mode.number}.${setting.level.number}.${setting.player.number}.${if (setting.assist) 1 else 0}." +
            "${setting.speed.number}.${if (setting.endAnimation) 1 else 0}.${setting.boardSize}.${if (game.undone) 1 else 0}.$moves"
    }

    /** Restores a cookie only when every setting and move forms a legal game. */
    fun decode(
        value: String,
        picker: reversi.domain.Picker,
    ): Game? {
        if (value.length > 864 || !value.all { it.code < 128 }) return null
        val fields = value.split('.')
        if (fields.size != 10 || fields[0] != "2") return null
        val mode = fields[1].toIntOrNull()?.let { number -> Mode.entries.firstOrNull { it.number == number } } ?: return null
        val level = fields[2].toIntOrNull()?.let { number -> Level.entries.firstOrNull { it.number == number } } ?: return null
        val player = fields[3].toIntOrNull()?.let(Color::fromNumber) ?: return null
        val assist = fields[4].toFlag() ?: return null
        val speed = fields[5].toIntOrNull()?.let { number -> Speed.entries.firstOrNull { it.number == number } } ?: return null
        val endAnimation = fields[6].toFlag() ?: return null
        val boardSize = fields[7].toIntOrNull() ?: return null
        val undone = fields[8].toFlag() ?: return null
        val state = fields[9]
        if (state.length % 2 != 0 || state.any { it !in '0'..'9' && it !in 'a'..'z' }) return null
        val points =
            state.chunked(2).map { pair ->
                val y = pair[0].digitToIntOrNull(36) ?: return null
                val x = pair[1].digitToIntOrNull(36) ?: return null
                Point(y, x)
            }
        val setting =
            Setting(
                mode = mode,
                level = level,
                player = player,
                assist = assist,
                speed = speed,
                endAnimation = endAnimation,
                boardSize = boardSize,
            )
        return Game.replay(setting, points, undone, picker)
    }

    private fun String.toFlag(): Boolean? =
        when (this) {
            "0" -> false
            "1" -> true
            else -> null
        }
}
