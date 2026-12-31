package reversi.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingTest {
    @Test fun `defaults and speed intervals`() {
        val s = Setting()
        assertEquals(Mode.CPU, s.mode)
        assertEquals(Level.NORMAL, s.level)
        assertEquals(8, s.boardSize)
        assertEquals(500, s.playCpuInterval())
        assertEquals(50, s.playDrawInterval())
        assertEquals(46, s.endDrawInterval())
        assertEquals(166, s.copy(speed = Speed.SLOW, boardSize = 6).endDrawInterval())
    }

    @Test fun `validate board range and utf8 byte lengths`() {
        assertNotNull(Setting(boardSize = 5).validate())
        assertNull(Setting(boardSize = 20).validate())
        assertNull(Setting(playerColor1 = "é".repeat(32)).validate())
        assertNotNull(Setting(playerColor1 = "é".repeat(33)).validate())
    }
}
