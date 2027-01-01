package reversi.domain

/** A board coordinate in row then column order. */
data class Point(
    /** Row coordinate, starting at zero. */
    val y: Int,
    /** Column coordinate, starting at zero. */
    val x: Int,
)

/** Legal move marker. */
enum class Mark(
    /** Page protocol number for this marker. */
    val number: Int,
) {
    /** Not legal. */
    NONE(0),

    /** Legal. */
    LEGAL(1),

    /** Tied for most captures. */
    BEST(2),
}

/** Reversi board with cached legal moves and stone counts. */
class Board(
    /** Number of rows and columns on the square board. */
    val size: Int,
) {
    private val cells: Array<Color?>
    private var old: Array<Color?>
    private val marks = Array(2) { Array(size * size) { Mark.NONE } }
    private val counts = Array(2) { IntArray(size * size) }
    private val moves = Array(2) { mutableListOf<Point>() }
    private val stones = IntArray(2)

    init {
        require(size in 6..20) { "board size $size is outside 6-20" }
        cells = arrayOfNulls(size * size)
        val c = size / 2
        cells[(c - 1) * size + c - 1] = Color.BLACK
        cells[(c - 1) * size + c] = Color.WHITE
        cells[c * size + c - 1] = Color.WHITE
        cells[c * size + c] = Color.BLACK
        old = cells.copyOf()
        recalculate()
    }

    /** Returns the stone at a square, or null when empty or off board. */
    fun stone(point: Point): Color? = index(point)?.let { cells[it] }

    /** Returns the stone at a square before the last change. */
    fun oldStone(point: Point): Color? = index(point)?.let { old[it] }

    /** Returns the move marker at a square. */
    fun mark(
        color: Color,
        point: Point,
    ): Mark = index(point)?.let { marks[slot(color)][it] } ?: Mark.NONE

    /** Returns captures at a square, or null off board. */
    fun captureCount(
        color: Color,
        point: Point,
    ): Int? = index(point)?.let { counts[slot(color)][it] }

    /** Returns legal moves in row-major order. */
    fun legalMoves(color: Color): List<Point> = moves[slot(color)].toList()

    /** Returns the number of stones of a color. */
    fun stoneCount(color: Color): Int = stones[slot(color)]

    /** Plays a legal move, leaving the board unchanged when it is invalid. */
    fun play(
        color: Color,
        point: Point,
    ): Boolean {
        val i = index(point) ?: return false
        if (marks[slot(color)][i] == Mark.NONE) return false
        val flipped = flips(point, color)
        old = cells.copyOf()
        cells[i] = color
        flipped.forEach { cells[it] = color }
        recalculate()
        return true
    }

    /** Replaces a square without flipping or refreshing cached moves and counts. */
    fun setForcibly(
        color: Color?,
        point: Point,
    ): Boolean {
        val i = index(point) ?: return false
        old = cells.copyOf()
        cells[i] = color
        return true
    }

    /** Checks a corner edge line using Go-compatible scan directions. */
    fun checkEdge(
        color: Color,
        point: Point,
    ): Boolean {
        val n = size
        val y = point.y
        val x = point.x
        val cases =
            listOf(
                Triple(y == 0 && x == 1, 0, 1),
                Triple(y == 1 && x == 0, 1, 0),
                Triple(y == 1 && x == 1, 1, 1),
                Triple(y == 0 && x == n - 2, 0, -1),
                Triple(y == 1 && x == n - 1, 1, 0),
                Triple(y == 1 && x == n - 2, 1, -1),
                Triple(y == n - 2 && x == 0, -1, 0),
                Triple(y == n - 1 && x == 1, 0, 1),
                Triple(y == n - 2 && x == 1, -1, 1),
                Triple(y == n - 2 && x == n - 1, -1, 0),
                Triple(y == n - 1 && x == n - 2, 0, -1),
                Triple(y == n - 2 && x == n - 2, -1, -1),
            )
        for ((matches, dy, dx) in cases) {
            if (matches) {
                var sy = y
                var sx = x
                var own = false
                var opponent = false
                while (sy in 0 until n && sx in 0 until n) {
                    when (cells[sy * n + sx]) {
                        color -> own = true
                        null -> if (own) break
                        else -> if (own) opponent = true
                    }
                    sy += dy
                    sx += dx
                }
                if (own && !opponent) return true
            }
        }
        return false
    }

    /** Returns edge tier zero through three, or null away from edges. */
    fun edgeTier(point: Point): Int? {
        val y = point.y
        val x = point.x
        val n = size
        if (y !in 0 until n || x !in 0 until n) return null
        if ((y == 0 || y == n - 1) && (x == 0 || x == n - 1)) return 0
        if (((y == 0 || y == n - 1) && (x == 1 || x == n - 2)) || ((x == 0 || x == n - 1) && (y == 1 || y == n - 2)) ||
            ((y == 1 || y == n - 2) && (x == 1 || x == n - 2))
        ) {
            return 1
        }
        if (((y == 0 || y == n - 1) && (x == 2 || x == n - 3)) || ((x == 0 || x == n - 1) && (y == 2 || y == n - 3)) ||
            ((y == 2 || y == n - 3) && (x == 2 || x == n - 3))
        ) {
            return 2
        }
        if (((y == 0 || y == n - 1) && x in 3..n - 4) || ((x == 0 || x == n - 1) && y in 3..n - 4)) return 3
        return null
    }

    private fun index(p: Point): Int? = if (p.y in 0 until size && p.x in 0 until size) p.y * size + p.x else null

    private fun slot(c: Color) = if (c == Color.BLACK) 0 else 1

    private fun flips(
        p: Point,
        color: Color,
    ): List<Int> {
        val result = mutableListOf<Int>()
        for ((dy, dx) in directions) {
            var y = p.y + dy
            var x = p.x + dx
            val line = mutableListOf<Int>()
            while (y in 0 until size && x in 0 until size &&
                cells[y * size + x] == color.opponent()
            ) {
                line += y * size + x
                y += dy
                x += dx
            }
            if (line.isNotEmpty() && y in 0 until size && x in 0 until size && cells[y * size + x] == color) result += line
        }
        return result
    }

    private fun recalculate() {
        for (s in 0..1) {
            marks[s].fill(Mark.NONE)
            counts[s].fill(0)
            moves[s].clear()
            stones[s] = 0
        }
        val maxes = IntArray(2)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val i = y * size + x
                val c = cells[i]
                if (c != null) {
                    stones[slot(c)]++
                } else {
                    for (color in Color.entries) {
                        val s = slot(color)
                        val count = flips(Point(y, x), color).size
                        if (count >
                            0
                        ) {
                            marks[s][i] = Mark.LEGAL
                            counts[s][i] = count
                            moves[s] += Point(y, x)
                            maxes[s] = maxOf(maxes[s], count)
                        }
                    }
                }
            }
        }
        for (s in 0..1) for (i in cells.indices) if (marks[s][i] != Mark.NONE && counts[s][i] == maxes[s]) marks[s][i] = Mark.BEST
    }

    private companion object {
        val directions = listOf(-1 to -1, -1 to 0, -1 to 1, 0 to -1, 0 to 1, 1 to -1, 1 to 0, 1 to 1)
    }
}
