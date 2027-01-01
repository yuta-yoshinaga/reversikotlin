package reversi.adapter

import reversi.domain.Game
import reversi.domain.Picker
import reversi.domain.Setting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class WebControllerTest {
    private class FirstPicker : Picker {
        override fun pick(n: Int): Int = 0
    }

    @Test
    fun `commands settings lost state and atoi follow contract`() {
        val game = Game(FirstPicker())
        assertEquals(Status.OK, execute(mapOf("func" to "what"), game, false).status)
        assertEquals(Status.BAD_REQUEST, execute(mapOf("func" to "setSetting", "para" to "{"), game, false).status)
        assertEquals(Status.BAD_REQUEST, execute(mapOf("func" to "setSetting"), game, false).status)
        assertEquals(Status.OK, execute(mapOf("func" to "setSetting", "para" to "null"), game, false).status)
        assertEquals(Setting(), game.setting)
        for (command in listOf("reset", "redraw", "reversiPlay", "undo")) {
            assertEquals(Status.CONFLICT, execute(mapOf("func" to command), game, true).status)
        }
        val invalidSetting = execute(mapOf("func" to "setSetting"), game, true)
        assertEquals(Status.BAD_REQUEST, invalidSetting.status)
        assertEquals("{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}", invalidSetting.body)
        assertEquals(Status.OK, execute(mapOf("func" to "unknown"), game, true).status)
    }

    @Test
    fun `invalid setting and conflict return unknown without changing the game`() {
        val game = Game(FirstPicker())
        execute(mapOf("func" to "setSetting", "para" to "null"), game, false)
        execute(mapOf("func" to "reversiPlay", "y" to "2", "x" to "4"), game, false)
        val settingBefore = game.setting
        val movesBefore = game.moves
        val unknown = "{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}"

        val invalid = execute(mapOf("func" to "setSetting", "para" to "{"), game, false)
        assertEquals(Status.BAD_REQUEST, invalid.status)
        assertEquals(unknown, invalid.body)
        assertEquals(settingBefore, game.setting)
        assertEquals(movesBefore, game.moves)

        val conflict = execute(mapOf("func" to "undo"), game, true)
        assertEquals(Status.CONFLICT, conflict.status)
        assertEquals(unknown, conflict.body)
        assertEquals(settingBefore, game.setting)
        assertEquals(movesBefore, game.moves)
    }

    @Test
    fun `atoi coordinate cases match Go conversion without integer wrap`() {
        val cases =
            listOf(
                "" to false,
                "abc" to false,
                "+2" to true,
                "-1" to false,
                "99999999999999999999" to false,
                "4294967298" to false,
                " 2" to false,
            )
        for ((value, legalMove) in cases) {
            val game = Game(FirstPicker())
            execute(mapOf("func" to "setSetting", "para" to "null"), game, false)
            execute(mapOf("func" to "reversiPlay", "y" to value, "x" to "4"), game, false)
            assertEquals(legalMove, game.moves.isNotEmpty(), "value=$value")
        }
    }
}
