package reversi.domain

/** One of the presentation events understood by the Reversi page. */
sealed interface Event {
    /** Draws one square and its legal move information. */
    data class DrawSingle(
        val point: Point,
        val stone: Color?,
        val mark: Mark,
        val count: Int,
    ) : Event

    /** Displays the current color message. */
    data class CurColMsg(
        val text: String,
    ) : Event

    /** Displays the current stone count message. */
    data class CurStsMsg(
        val text: String,
    ) : Event

    /** Displays a dialog. */
    data class ViewMsgDlg(
        val title: String,
        val text: String,
    ) : Event

    /** Waits for a duration in milliseconds. */
    data class Wait(
        val milliseconds: Long,
    ) : Event

    /** Marks the last move, or clears it. */
    data class LastMove(
        val point: Point?,
    ) : Event

    /** Announces the winner and optional CPU record context. */
    data class GameResult(
        val winner: Color?,
        val player: Color?,
        val level: Level?,
    ) : Event

    /** Sends formatted move history and undo availability. */
    data class Moves(
        val text: String,
        val canUndo: Boolean,
    ) : Event
}
