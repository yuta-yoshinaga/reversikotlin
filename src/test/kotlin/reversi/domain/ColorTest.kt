package reversi.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class ColorTest {
    @Test
    fun `protocol numbers and opponents`() {
        assertEquals(Color.BLACK, Color.fromNumber(1))
        assertEquals(Color.WHITE, Color.fromNumber(2))
        assertEquals(null, Color.fromNumber(0))
        assertEquals(null, Color.fromNumber(3))
        assertEquals(Color.WHITE, Color.BLACK.opponent())
        assertEquals(Color.BLACK, Color.WHITE.opponent())
        assertEquals(1, Color.BLACK.number)
        assertEquals(2, Color.WHITE.number)
    }
}
