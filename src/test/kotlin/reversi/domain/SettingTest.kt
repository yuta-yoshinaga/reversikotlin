package reversi.domain

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SettingTest {
    @Test
    fun `defaults and speed intervals`() {
        val setting = Setting()
        assertEquals(Mode.CPU, setting.mode)
        assertEquals(Level.NORMAL, setting.level)
        assertEquals(Color.BLACK, setting.player)
        assertEquals(true, setting.assist)
        assertEquals(Speed.NORMAL, setting.speed)
        assertEquals(true, setting.endAnimation)
        assertEquals(1, setting.boardSizeMenu)
        assertEquals(8, setting.boardSize)
        assertEquals(500, setting.endInterval)
        assertEquals("#000000", setting.playerColor1)
        assertEquals("#FFFFFF", setting.playerColor2)
        assertEquals("#00FF00", setting.backgroundColor)
        assertEquals("#000000", setting.borderColor)
        assertEquals(0, setting.copy(speed = Speed.FAST).playCpuInterval())
        assertEquals(0, setting.copy(speed = Speed.FAST).playDrawInterval())
        assertEquals(15, setting.copy(speed = Speed.FAST).endDrawInterval())
        assertEquals(500, setting.playCpuInterval())
        assertEquals(50, setting.playDrawInterval())
        assertEquals(46, setting.endDrawInterval())
        assertEquals(1000, setting.copy(speed = Speed.SLOW).playCpuInterval())
        assertEquals(100, setting.copy(speed = Speed.SLOW).playDrawInterval())
        assertEquals(93, setting.copy(speed = Speed.SLOW).endDrawInterval())
        assertEquals(166, setting.copy(speed = Speed.SLOW, boardSize = 6).endDrawInterval())
    }

    @Test
    fun `validate board size boundaries`() {
        for ((size, valid) in listOf(5 to false, 6 to true, 20 to true, 21 to false, -1 to false, 0 to false, 1 to false, 7 to true)) {
            val error = Setting(boardSize = size).validate()
            assertEquals(valid, error == null, "boardSize=$size")
            if (!valid) {
                assertNotNull(error)
                assertEquals(true, error.contains("$size"))
                assertEquals(true, error.contains("6-20"))
            }
        }
    }

    @Test
    fun `validate each page color by utf8 byte length`() {
        val cases =
            listOf<(String) -> Setting>(
                { Setting(playerColor1 = it) },
                { Setting(playerColor2 = it) },
                { Setting(backgroundColor = it) },
                { Setting(borderColor = it) },
            )
        for (create in cases) {
            assertNull(create("x".repeat(64)).validate())
            assertNotNull(create("x".repeat(65)).validate())
            assertNull(create("é".repeat(32)).validate())
            assertNotNull(create("é".repeat(33)).validate())
        }
    }
}
