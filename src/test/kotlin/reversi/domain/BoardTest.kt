package reversi.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BoardTest {
    @Test fun `initial state and row major moves`() {
        val b = Board(8)
        assertEquals(Color.BLACK, b.stone(Point(3, 3)))
        assertEquals(Color.WHITE, b.stone(Point(3, 4)))
        assertEquals(2, b.stoneCount(Color.BLACK))
        assertEquals(2, b.stoneCount(Color.WHITE))
        assertEquals(listOf(Point(2, 4), Point(3, 5), Point(4, 2), Point(5, 3)), b.legalMoves(Color.BLACK))
        assertEquals(Mark.BEST, b.mark(Color.BLACK, Point(2, 4)))
        assertEquals(1, b.captureCount(Color.BLACK, Point(2, 4)))
    }

    @Test fun `play rejects without mutation and updates old board`() {
        val b = Board(8)
        assertFalse(b.play(Color.BLACK, Point(0, 0)))
        assertTrue(b.play(Color.BLACK, Point(2, 4)))
        assertEquals(Color.BLACK, b.stone(Point(3, 4)))
        assertEquals(Color.WHITE, b.oldStone(Point(3, 4)))
        assertEquals(4, b.stoneCount(Color.BLACK))
    }

    @Test fun `forced placement preserves cached moves and counts`() {
        val b = Board(8)
        val moves = b.legalMoves(Color.BLACK)
        assertTrue(b.setForcibly(Color.BLACK, Point(2, 4)))
        assertEquals(Color.WHITE, b.stone(Point(3, 4)))
        assertEquals(moves, b.legalMoves(Color.BLACK))
        assertEquals(2, b.stoneCount(Color.BLACK))
    }

    @Test fun `edge tiers match Go map`() {
        val b = Board(8)
        val map = listOf("01233210", "11....11", "2.2..2.2", "3......3", "3......3", "2.2..2.2", "11....11", "01233210")
        for (y in map.indices) {
            for (x in map[y].indices) {
                assertEquals(
                    if (map[y][x] ==
                        '.'
                    ) {
                        null
                    } else {
                        map[y][x] - '0'
                    },
                    b.edgeTier(Point(y, x)),
                    "$y,$x",
                )
            }
        }
    }

    @Test fun `edge scan reaches far end of Go direction`() {
        val b = Board(6)
        val p = Point(1, 0)
        for (y in 0..5) for (x in 0..5) b.setForcibly(null, Point(y, x))
        b.setForcibly(Color.BLACK, Point(5, 0))
        assertTrue(b.checkEdge(Color.BLACK, p))
    }

    @Test
    fun `initial legal moves match Go for even and odd sizes`() {
        val expected = listOf(Point(1, 3), Point(2, 4), Point(3, 1), Point(4, 2))
        for (size in listOf(6, 7)) {
            val board = Board(size)
            assertEquals(expected, board.legalMoves(Color.BLACK))
            assertEquals(2, board.stoneCount(Color.BLACK))
            assertEquals(2, board.stoneCount(Color.WHITE))
            for (point in expected) {
                assertEquals(Mark.BEST, board.mark(Color.BLACK, point))
                assertEquals(1, board.captureCount(Color.BLACK, point))
            }
        }
    }

    @Test
    fun `play refreshes white legal moves and counts`() {
        val board = Board(8)
        assertTrue(board.play(Color.BLACK, Point(2, 4)))
        assertEquals(listOf(Point(2, 3), Point(2, 5), Point(4, 5)), board.legalMoves(Color.WHITE))
        assertEquals(4, board.stoneCount(Color.BLACK))
        assertEquals(1, board.stoneCount(Color.WHITE))
        assertEquals(Mark.BEST, board.mark(Color.WHITE, Point(2, 3)))
        assertEquals(Mark.BEST, board.mark(Color.WHITE, Point(2, 5)))
        assertEquals(Mark.BEST, board.mark(Color.WHITE, Point(4, 5)))
        assertNull(board.oldStone(Point(2, 4)))
        assertEquals(Color.WHITE, board.oldStone(Point(3, 4)))
    }

    @Test
    fun `bounds return empty results`() {
        val board = Board(8)
        val outside = Point(8, 0)
        val negative = Point(-1, 0)
        for (point in listOf(outside, negative)) {
            assertNull(board.stone(point))
            assertNull(board.oldStone(point))
            assertEquals(Mark.NONE, board.mark(Color.BLACK, point))
            assertNull(board.captureCount(Color.BLACK, point))
            assertFalse(board.play(Color.BLACK, point))
            assertFalse(board.setForcibly(Color.BLACK, point))
        }
        assertNull(board.edgeTier(outside))
        assertNull(board.edgeTier(negative))
    }

    @Test
    fun `board sizes initialize the center and edge tiers`() {
        for (size in listOf(6, 8, 20)) {
            val board = Board(size)
            val center = size / 2
            assertEquals(Color.BLACK, board.stone(Point(center - 1, center - 1)))
            assertEquals(Color.WHITE, board.stone(Point(center - 1, center)))
            assertEquals(Color.WHITE, board.stone(Point(center, center - 1)))
            assertEquals(Color.BLACK, board.stone(Point(center, center)))
            assertEquals(0, board.edgeTier(Point(0, 0)))
            assertEquals(1, board.edgeTier(Point(0, 1)))
            assertEquals(2, board.edgeTier(Point(0, 2)))
            assertEquals(if (size == 6) 2 else 3, board.edgeTier(Point(0, 3)))
            if (size > 6) {
                assertNull(board.edgeTier(Point(3, 3)))
            }
        }
    }

    @ParameterizedTest
    @MethodSource("edgeLines")
    internal fun `check edge detects safe lines and rejects opponent stones`(case: EdgeLine) {
        for ((endColor, expected) in listOf(Color.BLACK to true, Color.WHITE to false)) {
            val board = Board(case.size)
            for (y in 0 until case.size) {
                for (x in 0 until case.size) {
                    board.setForcibly(null, Point(y, x))
                }
            }
            val end = Point(case.point.y + case.direction.y * (case.size - 2), case.point.x + case.direction.x * (case.size - 2))
            val beforeEnd = Point(case.point.y + case.direction.y * (case.size - 3), case.point.x + case.direction.x * (case.size - 3))
            board.setForcibly(endColor, end)
            if (endColor == Color.WHITE) {
                board.setForcibly(Color.BLACK, beforeEnd)
            }
            assertEquals(expected, board.checkEdge(Color.BLACK, case.point), "${case.size}: ${case.point}")
        }
    }

    internal data class EdgeLine(
        val size: Int,
        val point: Point,
        val direction: Point,
    )

    companion object {
        @JvmStatic
        private fun edgeLines() =
            listOf(
                EdgeLine(8, Point(0, 1), Point(0, 1)),
                EdgeLine(8, Point(1, 0), Point(1, 0)),
                EdgeLine(8, Point(1, 1), Point(1, 1)),
                EdgeLine(8, Point(0, 6), Point(0, -1)),
                EdgeLine(8, Point(1, 7), Point(1, 0)),
                EdgeLine(8, Point(1, 6), Point(1, -1)),
                EdgeLine(8, Point(6, 0), Point(-1, 0)),
                EdgeLine(8, Point(7, 1), Point(0, 1)),
                EdgeLine(8, Point(6, 1), Point(-1, 1)),
                EdgeLine(8, Point(6, 7), Point(-1, 0)),
                EdgeLine(8, Point(7, 6), Point(0, -1)),
                EdgeLine(8, Point(6, 6), Point(-1, -1)),
            )
    }
}
