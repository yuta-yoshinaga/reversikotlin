package reversi.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PickerTest {
    @Test
    fun `random picks stay within the requested range`() {
        repeat(200) {
            val picked = RandomPicker.pick(3)
            assertTrue(picked in 0 until 3)
        }
    }

    @Test
    fun `random picker produces all values for three choices`() {
        val picked = (0 until 200).map { RandomPicker.pick(3) }.toSet()
        assertEquals(setOf(0, 1, 2), picked)
    }
}
