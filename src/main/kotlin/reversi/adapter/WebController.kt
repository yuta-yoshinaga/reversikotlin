package reversi.adapter

import reversi.domain.Game
import reversi.domain.Setting
import reversi.usecase.Interactor

/** Response category selected by a form command. */
enum class Status {
    /** The command was handled. */
    OK,

    /** The command or its setting was invalid. */
    BAD_REQUEST,

    /** The session lost a game that the command needs. */
    CONFLICT,
}

/** Response status and compact JSON body. */
data class Reply(
    /** HTTP response category. */
    val status: Status,
    /** Compact JSON body. */
    val body: String,
)

/** Executes a form command against a game without depending on an HTTP framework. */
fun execute(
    form: Map<String, String>,
    game: Game,
    lost: Boolean,
): Reply {
    val presenter = WebPresenter
    val command = form["func"] ?: ""
    if (lost && command in setOf("reset", "redraw", "reversiPlay", "undo")) {
        return Reply(Status.CONFLICT, presenter.outputUnknown())
    }
    val interactor = Interactor(game, presenter)
    return when (command) {
        "setSetting", "resume" -> {
            val setting =
                when (val para = form["para"]) {
                    "null" -> Setting()
                    null -> null
                    else -> parseSetting(para)
                }
            if (setting == null) {
                Reply(Status.BAD_REQUEST, interactor.unknown())
            } else {
                val body = if (command == "resume") interactor.resume(setting) else interactor.setSetting(setting)
                Reply(Status.OK, body)
            }
        }

        "reset" -> {
            Reply(Status.OK, interactor.reset())
        }

        "redraw" -> {
            Reply(Status.OK, interactor.redraw())
        }

        "reversiPlay" -> {
            Reply(Status.OK, interactor.play(goAtoi(form["y"]), goAtoi(form["x"])))
        }

        "undo" -> {
            Reply(Status.OK, interactor.undo())
        }

        else -> {
            Reply(Status.OK, interactor.unknown())
        }
    }
}

private fun goAtoi(value: String?): Int {
    if (value == null || !value.matches(Regex("[+-]?[0-9]+"))) return 0
    val number = value.toLongOrNull() ?: return if (value.startsWith('-')) Int.MIN_VALUE else Int.MAX_VALUE
    return number.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
}
