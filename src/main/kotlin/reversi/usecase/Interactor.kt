package reversi.usecase

import reversi.domain.Game
import reversi.domain.Setting

/** Applies game commands and sends their events to a presenter. */
class Interactor(
    private val game: Game,
    private val presenter: Presenter,
) {
    /** Starts a game with validated settings. */
    fun setSetting(setting: Setting): String {
        game.start(setting)
        return outputEvents()
    }

    /** Continues a compatible game or starts a new one. */
    fun resume(setting: Setting): String {
        require(setting.validate() == null)
        if (!game.continueWith(setting)) game.start(setting)
        return outputEvents()
    }

    /** Resets the current game. */
    fun reset(): String {
        game.reset()
        return outputEvents()
    }

    /** Redraws the current game. */
    fun redraw(): String {
        game.redraw()
        return outputEvents()
    }

    /** Plays a move at the supplied row and column. */
    fun play(
        y: Int,
        x: Int,
    ): String {
        game.play(y, x)
        return outputEvents()
    }

    /** Takes back the last move. */
    fun undo(): String {
        game.undo()
        return outputEvents()
    }

    /** Formats an unknown command. */
    fun unknown(): String = presenter.outputUnknown()

    private fun outputEvents(): String = presenter.output(game.takeEvents())
}
