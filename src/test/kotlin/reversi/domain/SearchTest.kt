package reversi.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchTest {
    @Test
    fun `reply budgets and level caps match Go values`() {
        assertEquals(SEARCH_BUDGET, cpuBudget(0))
        assertTrue((0 until 400).sumOf(::cpuBudget) <= 2 * SEARCH_BUDGET)
        assertEquals(3_600L, levelBudget(Level.FAIRLY_STRONG, 6, SEARCH_BUDGET))
        assertEquals(6_400L, levelBudget(Level.FAIRLY_STRONG, 8, SEARCH_BUDGET))
        assertEquals(25_600L, levelBudget(Level.FAIRLY_STRONG, 16, SEARCH_BUDGET))
        assertEquals(1_000L, levelBudget(Level.FAIRLY_STRONG, 16, 1_000))
        assertEquals(SEARCH_BUDGET, levelBudget(Level.STRONG, 8, SEARCH_BUDGET))
    }

    @Test
    fun `opening search returns every tied move`() {
        val board = Board(8)
        assertEquals((0..3).toList(), Search(board, 100_000).bestMoves(board.legalMoves(Color.BLACK), Color.BLACK))
    }

    @Test
    fun `search move rules match board and undo restores the copy`() {
        val board = Board(8)
        val search = Search(board, 0)
        val moves = board.legalMoves(Color.BLACK)
        assertEquals(moves.indices.toList(), Search(board, 100_000).bestMoves(moves, Color.BLACK))
        for (color in Color.entries) {
            for (y in 0 until board.size) {
                for (x in 0 until board.size) {
                    val point = Point(y, x)
                    val expected = point in board.legalMoves(color)
                    assertEquals(expected, search.legalAt(point, color))
                    if (expected) {
                        val before = search.snapshot()
                        val mark = search.flipCount()
                        assertTrue(search.playAt(point, color))
                        assertEquals(board.captureCount(color, point), search.flipCount() - mark)
                        search.undoAt(point, color, mark)
                        assertEquals(before, search.snapshot())
                    }
                }
            }
        }
    }

    @Test
    fun `search rules track a full deterministic game on supported sizes`() {
        for (size in listOf(6, 8, 10, 16, 20)) {
            val board = Board(size)
            var color = Color.BLACK
            var passes = 0
            while (passes < 2) {
                val search = Search(board, 0)
                for (side in Color.entries) {
                    for (y in 0 until size) {
                        for (x in 0 until size) {
                            val point = Point(y, x)
                            val legal = board.stone(point) == null && point in board.legalMoves(side)
                            assertEquals(legal, search.legalAt(point, side))
                            if (legal) {
                                val before = search.snapshot()
                                assertTrue(search.playAt(point, side))
                                assertEquals(board.captureCount(side, point), search.flipCount())
                                search.undoAt(point, side, 0)
                                assertEquals(before, search.snapshot())
                            }
                        }
                    }
                }
                val moves = board.legalMoves(color)
                if (moves.isEmpty()) {
                    passes++
                } else {
                    board.play(color, moves[(passes * 7) % moves.size])
                    passes = 0
                }
                color = color.opponent()
            }
        }
    }

    @Test
    fun `search stays within one board of its work budget`() {
        val size = 20
        val board = Board(size)
        val search = Search(board, 100_000)
        assertTrue(search.bestMoves(board.legalMoves(Color.BLACK), Color.BLACK).isNotEmpty())
        assertTrue(search.remainingBudget() >= -size.toLong() * size)
    }

    @Test
    fun `estimate prefers Go reference positions and is symmetric`() {
        fun estimate(stones: List<Triple<Int, Int, Color?>>): Int {
            val board = Board(8)
            for (y in 0 until 8) for (x in 0 until 8) board.setForcibly(null, Point(y, x))
            for ((y, x, color) in stones) board.setForcibly(color, Point(y, x))
            val black = Search(board, SEARCH_BUDGET).estimate(Color.BLACK)
            assertEquals(-black, Search(board, SEARCH_BUDGET).estimate(Color.WHITE))
            return black
        }
        val pairs =
            listOf(
                listOf(Triple(3, 2, Color.WHITE), Triple(3, 3, Color.BLACK), Triple(3, 4, Color.WHITE), Triple(5, 5, Color.BLACK)) to
                    listOf(Triple(3, 2, Color.BLACK), Triple(3, 3, Color.WHITE), Triple(3, 4, Color.BLACK), Triple(5, 5, Color.WHITE)),
                listOf(Triple(2, 5, Color.BLACK), Triple(4, 3, Color.BLACK), Triple(4, 4, Color.WHITE)) to
                    listOf(Triple(1, 1, Color.BLACK), Triple(4, 3, Color.BLACK), Triple(4, 4, Color.WHITE)),
                listOf(Triple(0, 0, Color.WHITE), Triple(1, 1, Color.BLACK), Triple(4, 3, Color.BLACK), Triple(4, 4, Color.WHITE)) to
                    listOf(Triple(0, 0, Color.WHITE), Triple(1, 6, Color.BLACK), Triple(4, 3, Color.BLACK), Triple(4, 4, Color.WHITE)),
            )
        for ((better, worse) in pairs) assertTrue(estimate(better) > estimate(worse))
    }

    @Test
    fun `shallow search takes corner on both sides and supported sizes`() {
        for (size in listOf(6, 8, 16)) {
            val last = size - 1
            val cases =
                listOf(
                    Triple(Point(0, 0), Point(0, 1), Point(0, 2)),
                    Triple(Point(last, last), Point(last - 1, last), Point(last - 2, last)),
                )
            for ((corner, first, second) in cases) {
                val board = Board(size)
                for (y in 0 until size) for (x in 0 until size) board.setForcibly(null, Point(y, x))
                board.setForcibly(Color.BLACK, first)
                board.setForcibly(Color.WHITE, second)
                val legal =
                    (0 until size)
                        .flatMap { y -> (0 until size).map { x -> Point(y, x) } }
                        .filter { point ->
                            val probe = Search(board, 1)
                            probe.legalAt(point, Color.WHITE)
                        }
                val chosen = Search(board, 1).bestMoves(legal, Color.WHITE).map { legal[it] }
                assertEquals(listOf(corner), chosen)
            }
        }
    }

    @Test
    fun `exact endgame search returns only maximum final differences`() {
        val board = Board(6)
        var turn = Color.BLACK
        val history = mutableListOf<Pair<Color, Point>>()
        while ((0 until 6).sumOf { y -> (0 until 6).count { x -> board.stone(Point(y, x)) == null } } > 5) {
            board.legalMoves(turn).firstOrNull()?.let {
                board.play(turn, it)
                history += turn to it
            }
            turn = turn.opponent()
        }
        if (board.legalMoves(turn).isEmpty()) turn = turn.opponent()
        val moves = board.legalMoves(turn)

        fun finalDifference(
            position: Board,
            color: Color,
            path: List<Pair<Color, Point>>,
        ): Int {
            val legal = position.legalMoves(color)
            if (legal.isEmpty()) {
                if (position.legalMoves(color.opponent()).isEmpty()) {
                    return position.stoneCount(color) -
                        position.stoneCount(color.opponent())
                }
                return -finalDifference(position, color.opponent(), path)
            }
            return legal.maxOf { point ->
                val nextPath = path + (color to point)
                val next = copyBoard(nextPath, position.size)
                -finalDifference(next, color.opponent(), nextPath)
            }
        }
        val values =
            moves.map { point ->
                val next = copyBoard(history, board.size)
                // The candidate is played after replaying the position history.
                next.play(turn, point)
                -finalDifference(next, turn.opponent(), history + (turn to point))
            }
        val best = values.max()
        assertTrue(values.any { it < best })
        assertEquals(values.indices.filter { values[it] == best }, Search(board, SEARCH_BUDGET).bestMoves(moves, turn))
    }

    private fun copyBoard(
        history: List<Pair<Color, Point>>,
        size: Int,
    ): Board {
        val copy = Board(size)
        for ((color, point) in history) copy.play(color, point)
        return copy
    }
}
