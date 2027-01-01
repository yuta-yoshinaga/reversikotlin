package reversi.domain

/** Selects a legal CPU move without changing the board. */
internal fun chooseCpuMove(
    board: Board,
    level: Level,
    color: Color,
    budget: Long,
    picker: Picker,
): Point? {
    val moves = board.legalMoves(color)
    if (moves.isEmpty()) return null
    val initial = picker.pick(moves.size)
    if (level == Level.WEAK) return moves.getOrNull(initial)
    return when (level) {
        Level.STRONG, Level.FAIRLY_STRONG -> {
            val search = Search(board, levelBudget(level, board.size, budget))
            val best = search.bestMoves(moves, color)
            moves.getOrNull(best.getOrNull(picker.pick(best.size)) ?: return null)
        }

        Level.NORMAL -> {
            chooseNormal(board, color, moves, picker)
        }

        Level.WEAK -> {
            moves.getOrNull(initial)
        }
    }
}

private fun chooseNormal(
    board: Board,
    color: Color,
    moves: List<Point>,
    picker: Picker,
): Point? {
    val opponentCount = board.stoneCount(color.opponent())
    moves.lastOrNull { board.captureCount(color, it) == opponentCount }?.let { return it }

    val nearCorner = moves.filter { board.edgeTier(it) == 1 }
    val regular = moves.filterNot { board.edgeTier(it) == 1 }
    val candidates = if (regular.isEmpty()) nearCorner else regular
    val fallback =
        candidates.lastOrNull { board.mark(color, it) == Mark.BEST }
            ?: candidates.getOrNull(picker.pick(candidates.size))

    val preferred =
        if (regular.isEmpty()) {
            nearCorner.lastOrNull { board.checkEdge(color, it) }
        } else {
            listOf(0, 2, 3).firstNotNullOfOrNull { tier -> regular.lastOrNull { board.edgeTier(it) == tier } }
        }
    return preferred ?: fallback
}
