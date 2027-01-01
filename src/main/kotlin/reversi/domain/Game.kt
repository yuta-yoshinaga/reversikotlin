package reversi.domain

/** One stone placed during a game. */
data class Move(
    /** The color that moved. */
    val color: Color,
    /** The square that received the stone. */
    val point: Point,
)

/** Runs a game and records the events the page must display. */
class Game(
    private val picker: Picker,
) {
    private var board = Board(Setting().boardSize)
    private var currentSetting = Setting()
    private var turn = Color.BLACK
    private var history = emptyList<Move>()
    private val events = mutableListOf<Event>()
    private var isEnded = false
    private var wasUndone = false

    init {
        reset()
        events.clear()
    }

    /** The current game settings. */
    val setting: Setting get() = currentSetting

    /** The recorded moves in play order. */
    val moves: List<Move> get() = history.toList()

    /** Whether a move was taken back during this game. */
    val undone: Boolean get() = wasUndone

    /** Whether the game result has been announced. */
    val ended: Boolean get() = isEnded

    /** Returns recorded events and clears the event queue. */
    fun takeEvents(): List<Event> = events.toList().also { events.clear() }

    /** Starts a new game with valid settings. */
    fun start(setting: Setting) {
        require(setting.validate() == null) { setting.validate() ?: "invalid setting" }
        currentSetting = setting
        reset()
    }

    /** Resets the board and draws a new game with current settings. */
    fun reset() {
        board = Board(currentSetting.boardSize)
        history = emptyList()
        isEnded = false
        wasUndone = false
        turn = if (currentSetting.mode == Mode.CPU) currentSetting.player else Color.BLACK
        if (turn == Color.WHITE) {
            val opening = board.legalMoves(Color.BLACK)
            place(Color.BLACK, opening[picker.pick(opening.size)])
        }
        drawGame(currentSetting.assist)
    }

    /** Changes display settings and redraws the active game when game identity matches. */
    fun continueWith(setting: Setting): Boolean {
        if (isEnded || currentSetting.mode != setting.mode || currentSetting.level != setting.level ||
            currentSetting.player != setting.player || currentSetting.boardSize != setting.boardSize
        ) {
            return false
        }
        currentSetting = setting
        redraw()
        return true
    }

    /** Redraws the board and repeats the result when the game has ended. */
    fun redraw() {
        drawGame(if (isEnded) false else currentSetting.assist)
        if (isEnded) showResult()
    }

    /** Plays a move for the current player, followed by any CPU response. */
    fun play(
        y: Int,
        x: Int,
    ) {
        if (!isEnded) {
            val point = Point(y, x)
            if (board.mark(turn, point) == Mark.NONE) {
                message("エラー", "そのマスには置けません。")
            } else {
                playLegal(point)
            }
        }
        showMoves()
    }

    /** Takes back the last available turn and redraws the game. */
    fun undo() {
        val keep = movesToKeep()
        if (keep != null) {
            replayMoves(history.take(keep).map { it.point })
            wasUndone = true
        }
        redraw()
    }

    private fun playLegal(point: Point) {
        place(turn, point)
        if (currentSetting.assist) drawAll(false)
        showMove(point)
        val other = turn.opponent()
        var cpuMoves = false
        when {
            isOver() -> {
                end()
            }

            !canMove(other) -> {
                showPass(other)
                if (currentSetting.assist) drawAll(true)
            }

            currentSetting.mode == Mode.CPU -> {
                cpuMoves = true
            }

            else -> {
                turn = other
                if (currentSetting.assist) drawAll(true)
                drawChanges()
            }
        }
        events += Event.Wait(if (cpuMoves) currentSetting.playCpuInterval() else 0)
        if (cpuMoves) playCpu(other)
    }

    private fun playCpu(color: Color) {
        var number = 0
        while (true) {
            val point = chooseCpuMove(board, currentSetting.level, color, cpuBudget(number), picker) ?: return
            place(color, point)
            showMove(point)
            if (currentSetting.assist) drawAll(true)
            if (isOver()) {
                end()
                return
            }
            if (canMove(turn)) return
            showPass(turn)
            number++
        }
    }

    private fun end() {
        isEnded = true
        if (currentSetting.endAnimation) animateEnd()
        events += Event.Wait(0)
        showResult()
        if (currentSetting.endAnimation) showTurnAndScore()
    }

    private fun animateEnd() {
        var black = board.stoneCount(Color.BLACK)
        var white = board.stoneCount(Color.WHITE)
        events += Event.CurColMsg("")
        events += Event.CurStsMsg("")
        events += Event.Wait(currentSetting.endInterval)
        points().forEach { board.setForcibly(null, it) }
        drawAll(false)
        showLastMove()
        val last = board.size - 1
        for (point in points()) {
            if (black == 0 && white == 0) break
            if (black > 0) {
                black--
                board.setForcibly(Color.BLACK, point)
                draw(point)
            }
            if (white > 0) {
                white--
                val mirrored = Point(last - point.y, last - point.x)
                board.setForcibly(Color.WHITE, mirrored)
                draw(mirrored)
            }
            events += Event.Wait(currentSetting.endDrawInterval())
        }
    }

    private fun replayMoves(points: List<Point>) {
        board = Board(currentSetting.boardSize)
        history = emptyList()
        var next = Color.BLACK
        points.forEachIndexed { index, point ->
            if (!canMove(next)) next = next.opponent()
            require(board.play(next, point)) { "move ${index + 1} is illegal" }
            history = history + Move(next, point)
            next = next.opponent()
        }
        turn = if (canMove(next)) next else next.opponent()
    }

    private fun movesToKeep(): Int? {
        if (isEnded) return null
        return history.indexOfLast { currentSetting.mode == Mode.TWO_PLAYERS || it.color == turn }.takeIf { it >= 0 }
    }

    private fun points(): List<Point> = (0 until board.size).flatMap { y -> (0 until board.size).map { x -> Point(y, x) } }

    private fun draw(point: Point) {
        events += Event.DrawSingle(point, board.stone(point), board.mark(turn, point), board.captureCount(turn, point) ?: 0)
    }

    private fun drawAll(withMarks: Boolean) {
        for (point in points()) {
            if (withMarks) draw(point) else events += Event.DrawSingle(point, board.stone(point), Mark.NONE, 0)
        }
    }

    private fun drawGame(assist: Boolean) {
        drawAll(true)
        drawAll(assist)
        showLastMove()
        showMoves()
        showTurnAndScore()
    }

    private fun showMove(point: Point) {
        draw(point)
        showLastMove()
        drawChanges()
    }

    private fun drawChanges() {
        for (point in points()) {
            if (board.stone(point) != board.oldStone(point)) {
                events += Event.Wait(currentSetting.playDrawInterval())
                draw(point)
            }
        }
        showTurnAndScore()
    }

    private fun showTurnAndScore() {
        val number = turn.number
        events += Event.CurColMsg(if (currentSetting.mode == Mode.CPU) "あなたはプレイヤー${number}です " else "プレイヤー${number}の番です ")
        events += Event.CurStsMsg(score())
    }

    private fun score(): String = "プレイヤー1 = ${board.stoneCount(Color.BLACK)} プレイヤー2 = ${board.stoneCount(Color.WHITE)}"

    private fun showLastMove() {
        events += Event.LastMove(history.lastOrNull()?.point.takeUnless { isEnded && currentSetting.endAnimation })
    }

    private fun showMoves() {
        val text = history.joinToString(" ") { "${it.color.number}${'a' + it.point.x}${it.point.y + 1}" }
        events += Event.Moves(text, movesToKeep() != null)
    }

    private fun showPass(color: Color) {
        val text =
            when (currentSetting.mode) {
                Mode.CPU -> if (color == turn) "あなたはパスです。" else "CPUはパスです。"
                Mode.TWO_PLAYERS -> "プレイヤー${color.number}はパスです。"
            }
        message("", text)
    }

    private fun message(
        title: String,
        text: String,
    ) {
        events += Event.ViewMsgDlg(title, text)
    }

    private fun showResult() {
        val black = board.stoneCount(Color.BLACK)
        val white = board.stoneCount(Color.WHITE)
        val winner =
            when {
                black > white -> Color.BLACK
                white > black -> Color.WHITE
                else -> null
            }
        var text =
            when {
                winner == null -> "引き分けです。"
                currentSetting.mode == Mode.TWO_PLAYERS -> "プレイヤー${winner.number}の勝ちです。"
                winner == turn -> "あなたの勝ちです。"
                else -> "あなたの負けです。"
            }
        if (currentSetting.mode == Mode.CPU && wasUndone) text += "\n待ったを使ったので、戦績には数えません。"
        val counts = currentSetting.mode == Mode.CPU && !wasUndone
        events += Event.GameResult(winner, if (counts) turn else null, if (counts) currentSetting.level else null)
        message("ゲーム終了", "${score()}\n$text")
    }

    private fun place(
        color: Color,
        point: Point,
    ) {
        check(board.play(color, point)) { "move is illegal: $point" }
        history = history + Move(color, point)
    }

    private fun canMove(color: Color): Boolean = board.legalMoves(color).isNotEmpty()

    private fun isOver(): Boolean = !canMove(Color.BLACK) && !canMove(Color.WHITE)

    /** Rebuilds games from a recorded move sequence. */
    companion object {
        /** Rebuilds a playable game from moves, returning null for invalid state. */
        fun replay(
            setting: Setting,
            moves: List<Point>,
            undone: Boolean,
            picker: Picker,
        ): Game? {
            if (setting.validate() != null) return null
            val game = Game(picker)
            game.currentSetting = setting
            game.board = Board(setting.boardSize)
            game.history = emptyList()
            game.isEnded = false
            game.wasUndone = false
            try {
                game.replayMoves(moves)
            } catch (_: IllegalArgumentException) {
                return null
            }
            if (setting.mode == Mode.CPU && game.turn != setting.player) return null
            if (!game.canMove(game.turn)) return null
            game.wasUndone = undone
            game.events.clear()
            return game
        }
    }
}
