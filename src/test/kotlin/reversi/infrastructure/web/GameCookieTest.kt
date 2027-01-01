package reversi.infrastructure.web

import reversi.domain.Game
import reversi.domain.Mode
import reversi.domain.Picker
import reversi.domain.Setting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GameCookieTest {
    private object FirstPicker : Picker {
        override fun pick(n: Int): Int = 0
    }

    @Test
    fun cookie_round_trips_and_rejects_bad_state() {
        val game = Game(FirstPicker)
        game.start(Setting(mode = Mode.TWO_PLAYERS))
        game.play(2, 4)
        game.takeEvents()
        val saved = GameCookie.encode(game)
        val restored = GameCookie.decode(saved, FirstPicker)
        assertEquals(saved, restored?.let(GameCookie::encode))
        listOf("1.0.1.1.1.1.1.8.0.", "2.0.1.1.1.1.1.8.0.2z", "2.0.1.1.1.1.1.8.2.").forEach {
            assertNull(GameCookie.decode(it, FirstPicker))
        }
    }
}
