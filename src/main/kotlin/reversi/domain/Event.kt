package reversi.domain

/** One of the presentation events understood by the Reversi page. */
sealed interface Event {
    /** Draws one square and its legal move information. */
    data class DrawSingle(
        /** Square whose drawing changed. */
        val point: Point,
        /** Stone at the square, or null when empty. */
        val stone: Color?,
        /** Legal move marker for the square. */
        val mark: Mark,
        /** Number of stones this move would capture. */
        val count: Int,
    ) : Event

    /** Displays the current color message. */
    data class CurColMsg(
        /** Text displayed by the page. */
        val text: String,
    ) : Event

    /** Displays the current stone count message. */
    data class CurStsMsg(
        /** Current score message shown by the page. */
        val text: String,
    ) : Event

    /** Displays a dialog. */
    data class ViewMsgDlg(
        /** Dialog title. */
        val title: String,
        /** Dialog message. */
        val text: String,
    ) : Event

    /** Waits for a duration in milliseconds. */
    data class Wait(
        /** Delay in milliseconds. */
        val milliseconds: Long,
    ) : Event

    /** Marks the last move, or clears it. */
    data class LastMove(
        /** Last played square, or null to clear the marker. */
        val point: Point?,
    ) : Event

    /** Announces the winner and optional CPU record context. */
    data class GameResult(
        /** Winning color, or null for a draw. */
        val winner: Color?,
        /** Human color for a counted CPU game, or null. */
        val player: Color?,
        /** CPU level for a counted CPU game, or null. */
        val level: Level?,
    ) : Event

    /** Sends formatted move history and undo availability. */
    data class Moves(
        /** Formatted move history. */
        val text: String,
        /** Whether the page may undo the current turn. */
        val canUndo: Boolean,
    ) : Event
}
