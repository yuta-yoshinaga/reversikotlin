package reversi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MainTest {
    @Test
    fun `port parsing accepts only the supported range`() {
        assertEquals(80, readPort(null))
        assertEquals(80, readPort(""))
        assertEquals(1, readPort("1"))
        assertEquals(65_535, readPort("65535"))
        for (value in listOf("0", "65536", "-1", "abc", "999999999999")) assertNull(readPort(value))
    }
}
