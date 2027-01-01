package reversi.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CpuTest {
    private class RecordingPicker(
        private val value: Int = 0,
    ) : Picker {
        val calls = mutableListOf<Int>()

        override fun pick(n: Int): Int {
            calls += n
            return value.coerceIn(0, n - 1)
        }
    }

    @Test
    fun `all levels consume the Go picker sequence`() {
        val board = Board(8)
        for ((level, expected) in listOf(
            Level.WEAK to listOf(4),
            Level.NORMAL to listOf(4),
            Level.STRONG to listOf(4, 4),
            Level.FAIRLY_STRONG to listOf(4, 4),
        )) {
            val picker = RecordingPicker()
            val selected = chooseCpuMove(board, level, Color.BLACK, 100_000, picker)
            assertTrue(selected in board.legalMoves(Color.BLACK))
            assertEquals(expected, picker.calls, level.name)
        }
    }

    @Test
    fun `weak level chooses the initial pick and no moves do not pick`() {
        val board = Board(8)
        val picker = RecordingPicker(2)
        assertEquals(Point(4, 2), chooseCpuMove(board, Level.WEAK, Color.BLACK, 1, picker))
        assertEquals(listOf(4), picker.calls)
        val finished = Board(6)
        var turn = Color.BLACK
        var passes = 0
        while (passes < 2) {
            val point = finished.legalMoves(turn).firstOrNull()
            if (point == null) {
                passes++
            } else {
                finished.play(turn, point)
                passes = 0
            }
            turn = turn.opponent()
        }
        val noMoves = RecordingPicker()
        assertEquals(null, chooseCpuMove(finished, Level.WEAK, turn, 1, noMoves))
        assertTrue(noMoves.calls.isEmpty())
    }

    @Test
    fun `normal level takes the last maximum capture without consuming fallback`() {
        val board = Board(8)
        val picker = RecordingPicker()
        assertEquals(Point(5, 3), chooseCpuMove(board, Level.NORMAL, Color.BLACK, 1, picker))
        assertEquals(listOf(4), picker.calls)
    }

    @Test
    fun `normal level takes all opposing stones`() {
        val board =
            sparseBoard(
                8,
                listOf(
                    Color.BLACK to Point(1, 2),
                    Color.BLACK to Point(2, 3),
                    Color.WHITE to Point(1, 3),
                    Color.WHITE to Point(1, 4),
                ),
            )
        board.play(Color.BLACK, Point(5, 3))
        assertEquals(listOf(Point(0, 3), Point(0, 5), Point(1, 5)), board.legalMoves(Color.BLACK))
        val picker = RecordingPicker()
        assertEquals(Point(1, 5), chooseCpuMove(board, Level.NORMAL, Color.BLACK, 1, picker))
        assertEquals(listOf(3), picker.calls)
    }

    @Test
    fun `normal level prefers corners edges and safe alternatives`() {
        fun check(
            black: List<Point>,
            white: List<Point>,
            legal: List<Point>,
            expected: Point,
        ) {
            val board = sparseBoard(8, black.map { Color.BLACK to it } + white.map { Color.WHITE to it })
            board.play(Color.BLACK, Point(5, 3))
            assertEquals(legal, board.legalMoves(Color.BLACK))
            assertEquals(expected, chooseCpuMove(board, Level.NORMAL, Color.BLACK, 1, RecordingPicker()))
        }
        check(
            listOf(Point(0, 2), Point(2, 6)),
            listOf(Point(0, 1), Point(2, 4), Point(2, 5)),
            listOf(Point(0, 0), Point(2, 3)),
            Point(0, 0),
        )
        check(
            listOf(Point(0, 5), Point(2, 6)),
            listOf(Point(0, 4), Point(2, 4), Point(2, 5)),
            listOf(Point(0, 3), Point(2, 3)),
            Point(0, 3),
        )
        check(
            listOf(Point(0, 4), Point(2, 6)),
            listOf(Point(0, 2), Point(0, 3), Point(2, 5)),
            listOf(Point(0, 1), Point(2, 4)),
            Point(2, 4),
        )
    }

    @Test
    fun `normal level consumes fallback pick before later preference`() {
        var found = false
        for (gameNumber in 0 until 120) {
            val board = Board(8)
            var color = Color.BLACK
            var passes = 0
            var moveNumber = 0
            while (passes < 2 && !found) {
                if (color == Color.BLACK) {
                    val moves = board.legalMoves(color)
                    val regular = moves.filterNot { board.edgeTier(it) == 1 }
                    if (regular.isNotEmpty() && regular.none { board.mark(color, it) == Mark.BEST }) {
                        val picker = RecordingPicker()
                        val selected = chooseCpuMove(board, Level.NORMAL, color, 1, picker)
                        assertTrue(selected in moves)
                        assertEquals(listOf(moves.size, regular.size), picker.calls)
                        found = true
                        break
                    }
                }
                val moves = board.legalMoves(color)
                if (moves.isEmpty()) {
                    passes++
                } else {
                    val chosen = (moveNumber * 7 + gameNumber * 3) % moves.size
                    board.play(color, moves[chosen])
                    passes = 0
                    moveNumber++
                }
                color = color.opponent()
            }
        }
        assertTrue(found)
    }

    private fun sparseBoard(
        size: Int,
        stones: List<Pair<Color, Point>>,
    ): Board {
        val board = Board(size)
        for (y in 0 until size) for (x in 0 until size) board.setForcibly(null, Point(y, x))
        for ((color, point) in stones) board.setForcibly(color, point)
        return board
    }
}
