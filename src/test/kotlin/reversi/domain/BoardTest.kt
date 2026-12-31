package reversi.domain

import org.junit.jupiter.api.Test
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
}
