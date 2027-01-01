package reversi.infrastructure.web

import reversi.domain.Color
import reversi.domain.Event
import reversi.domain.Game
import reversi.domain.Mode
import reversi.domain.Picker
import reversi.domain.Setting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameCookieTest {
    private object FirstPicker : Picker {
        override fun pick(n: Int): Int = 0
    }

    private object LastPicker : Picker {
        override fun pick(n: Int): Int = n - 1
    }

    @Test
    fun `cookie round trips and rejects malformed game state`() {
        val game = Game(FirstPicker)
        game.start(Setting(mode = Mode.TWO_PLAYERS))
        game.play(2, 4)
        game.takeEvents()
        val saved = GameCookie.encode(game)
        val restored = GameCookie.decode(saved, FirstPicker)
        assertEquals(saved, restored?.let(GameCookie::encode))
        val prefix = "2.1.1.1.1.1.1.8.0."
        val invalid =
            listOf(
                "",
                "2.1.1.1.1.1.1.8.0",
                "$prefix.24",
                "$prefix.24.24",
                "2.9.1.1.1.1.1.8.0.24",
                "2.1.9.1.1.1.1.8.0.24",
                "2.1.1.1.1.1.1.5.0.24",
                "2.1.1.1.1.1.1.21.0.24",
                "$prefix.2",
                "$prefix.88",
                "$prefix.00",
                "$prefix.2A",
                "$prefix.2é",
                prefix + "24".repeat(500),
                "2.0.1.1.1.1.1.8.0.24",
            )
        invalid.forEach {
            assertNull(GameCookie.decode(it, FirstPicker))
        }
    }

    @Test
    fun `cookie preserves undo state and white cpu opening`() {
        val passed = Game(FirstPicker)
        passed.start(Setting(mode = Mode.TWO_PLAYERS))
        passed.play(2, 4)
        passed.play(2, 3)
        passed.undo()
        passed.takeEvents()
        assertTrue(GameCookie.decode(GameCookie.encode(passed), FirstPicker)?.undone == true)
        val whiteCpu = Game(FirstPicker)
        whiteCpu.start(Setting(mode = Mode.CPU, player = Color.WHITE))
        val restored = GameCookie.decode(GameCookie.encode(whiteCpu), FirstPicker)
        assertEquals(GameCookie.encode(whiteCpu), restored?.let(GameCookie::encode))
    }

    @Test
    fun `cookie rejects a completed game`() {
        val game = Game(FirstPicker)
        game.start(Setting(mode = Mode.TWO_PLAYERS, boardSize = 6, endAnimation = false))
        for (turn in 0 until 100) {
            for (square in 0 until 36) {
                game.play(square / 6, square % 6)
                game.takeEvents()
                if (game.ended) break
            }
            if (game.ended) break
        }
        assertTrue(game.ended)
        assertNull(GameCookie.decode(GameCookie.encode(game), FirstPicker))
    }

    @Test
    fun `cookie replay preserves a game after a pass`() {
        val game = Game(LastPicker)
        game.start(Setting(mode = Mode.TWO_PLAYERS, boardSize = 8, endAnimation = false))
        var passed = false
        for (turn in 0 until 100) {
            for (square in 0 until 64) {
                game.play(square / 8, square % 8)
                passed = passed || game.takeEvents().filterIsInstance<Event.ViewMsgDlg>().any { it.text.contains("パス") }
                if (passed || game.ended) break
            }
            if (passed || game.ended) break
        }
        assertTrue(passed)
        val restored = GameCookie.decode(GameCookie.encode(game), LastPicker)
        assertEquals(GameCookie.encode(game), restored?.let(GameCookie::encode))
    }
}
