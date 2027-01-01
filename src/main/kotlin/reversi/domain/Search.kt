package reversi.domain

/** Work budget for a strong CPU move. */
internal const val SEARCH_BUDGET: Long = 300_000L
private const val FAIR_BUDGET_PER_SQUARE = 100L
private const val INFINITY = 1 shl 30
private const val STONE_VALUE = 100_000

private data class Square(
    val at: Int,
    val value: Int,
    val corner: Int?,
)

/** Budgeted alpha-beta search over a private, bordered board copy. */
internal class Search(
    board: Board,
    budget: Long,
) {
    private val width = board.size + 2
    private val directions = listOf(-width - 1, -width, -width + 1, -1, 1, width - 1, width, width + 1)
    private val cells = arrayOfNulls<Color>(width * width)
    private val squares: List<Square>
    private val flipped = mutableListOf<Int>()
    private var budgetLeft = budget
    private var exhausted = false

    init {
        val size = board.size
        val rated = mutableListOf<Square>()
        for (y in 0 until size) {
            for (x in 0 until size) {
                val at = at(y, x)
                cells[at] = board.stone(Point(y, x))
                rated += square(y, x, size)
            }
        }
        squares = rated.sortedByDescending { it.value }
    }

    private fun at(point: Point): Int = at(point.y, point.x)

    private fun at(
        y: Int,
        x: Int,
    ): Int = (y + 1) * width + x + 1

    private fun square(
        y: Int,
        x: Int,
        size: Int,
    ): Square {
        val dy = minOf(y, size - 1 - y)
        val dx = minOf(x, size - 1 - x)
        val near = minOf(dy, dx)
        val far = maxOf(dy, dx)
        val location = at(y, x)
        var corner: Int? = null
        val value =
            when {
                far == 0 -> {
                    100
                }

                far == 1 -> {
                    val cy = if (y > dy) size - 1 else 0
                    val cx = if (x > dx) size - 1 else 0
                    corner = at(cy, cx)
                    if (near == 1) -50 else -25
                }

                near == 0 -> {
                    8
                }

                near == 1 -> {
                    -2
                }

                else -> {
                    1
                }
            }
        return Square(location, value, corner)
    }

    /** Returns all indexes tied for the best completed search depth. */
    fun bestMoves(
        moves: List<Point>,
        color: Color,
    ): List<Int> {
        val empty = squares.count { cells[it.at] == null }
        var order = moves.indices.toList()
        var best = emptyList<Int>()
        for (depth in 0 until empty) {
            val equal = mutableListOf<Int>()
            var value = -INFINITY
            for (index in order) {
                val location = at(moves[index])
                val mark = flipped.size
                play(location, color)
                val score = -search(color.opponent(), depth, -INFINITY, -(value - 1))
                undo(location, color, mark)
                if (exhausted && depth > 0) return best
                if (score > value) {
                    value = score
                    equal.clear()
                }
                if (score == value) equal += index
            }
            best = equal
            order = best + order.filterNot { it in best }
            if (exhausted) break
        }
        return best
    }

    private fun search(
        color: Color,
        depth: Int,
        alphaValue: Int,
        beta: Int,
    ): Int {
        if (depth == 0) return estimate(color)
        spend()
        if (exhausted) return 0
        var alpha = alphaValue
        var value = -INFINITY
        var moved = false
        for (square in squares) {
            val mark = flipped.size
            if (cells[square.at] != null || !play(square.at, color)) continue
            moved = true
            value = maxOf(value, -search(color.opponent(), depth - 1, -beta, -alpha))
            undo(square.at, color, mark)
            if (exhausted) return 0
            alpha = maxOf(alpha, value)
            if (alpha >= beta) break
        }
        if (moved) return value
        if (canMove(color.opponent())) return -search(color.opponent(), depth, -beta, -alpha)
        return stones(color) * STONE_VALUE
    }

    private fun spend() {
        budgetLeft -= squares.size.toLong()
        exhausted = exhausted || budgetLeft < 0
    }

    /** Estimates a position for the player to move. */
    internal fun estimate(color: Color): Int {
        spend()
        var value = 0
        var own = 0
        var other = 0
        for (square in squares) {
            when (val stone = cells[square.at]) {
                null -> {
                    if (legal(square.at, color)) own++
                    if (legal(square.at, color.opponent())) other++
                }

                color -> {
                    value += squareValue(square)
                }

                else -> {
                    value -= squareValue(square)
                }
            }
        }
        return if (own == 0 && other == 0) stones(color) * STONE_VALUE else value + 6 * (own - other)
    }

    /** Checks a coordinate with the search's fast rules. */
    internal fun legalAt(
        point: Point,
        color: Color,
    ): Boolean {
        val location = at(point)
        return cells[location] == null && legal(location, color)
    }

    /** Plays a coordinate on the search copy. */
    internal fun playAt(
        point: Point,
        color: Color,
    ): Boolean = play(at(point), color)

    /** Restores a search copy to a prior flip mark. */
    internal fun undoAt(
        point: Point,
        color: Color,
        mark: Int,
    ) = undo(at(point), color, mark)

    /** Returns the current flip stack size. */
    internal fun flipCount(): Int = flipped.size

    /** Returns the bordered board copy for restoration checks. */
    internal fun snapshot(): List<Color?> = cells.toList()

    /** Returns the remaining work budget. */
    internal fun remainingBudget(): Long = budgetLeft

    private fun squareValue(square: Square): Int = if (square.corner?.let { cells[it] != null } == true) 8 else square.value

    private fun stones(color: Color): Int =
        squares.sumOf { square ->
            when (cells[square.at]) {
                null -> 0
                color -> 1
                else -> -1
            }
        }

    private fun canMove(color: Color): Boolean = squares.any { cells[it.at] == null && legal(it.at, color) }

    private fun legal(
        location: Int,
        color: Color,
    ): Boolean {
        for (step in directions) {
            var index = location + step
            if (cells[index] != color.opponent()) continue
            while (cells[index] == color.opponent()) index += step
            if (cells[index] == color) return true
        }
        return false
    }

    private fun play(
        location: Int,
        color: Color,
    ): Boolean {
        val mark = flipped.size
        for (step in directions) {
            var index = location + step
            while (cells[index] == color.opponent()) index += step
            if (cells[index] != color) continue
            index -= step
            while (index != location) {
                cells[index] = color
                flipped += index
                index -= step
            }
        }
        if (flipped.size == mark) return false
        cells[location] = color
        return true
    }

    private fun undo(
        location: Int,
        color: Color,
        mark: Int,
    ) {
        for (index in mark until flipped.size) cells[flipped[index]] = color.opponent()
        while (flipped.size > mark) flipped.removeAt(flipped.lastIndex)
        cells[location] = null
    }
}

/** Returns the reply budget for a CPU move numbered from zero. */
internal fun cpuBudget(moveNumber: Int): Long = SEARCH_BUDGET shr moveNumber.coerceAtMost(62)

/** Applies the board-size cap for the fairly strong CPU level. */
internal fun levelBudget(
    level: Level,
    size: Int,
    budget: Long,
): Long = if (level == Level.FAIRLY_STRONG) minOf(budget, FAIR_BUDGET_PER_SQUARE * size * size) else budget
