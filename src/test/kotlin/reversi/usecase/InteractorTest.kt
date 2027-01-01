package reversi.usecase

import reversi.domain.Event
import reversi.domain.Game
import reversi.domain.Picker
import reversi.domain.Setting
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

class InteractorTest {
    private class FirstPicker : Picker {
        override fun pick(n: Int): Int = 0
    }

    private class Capture : Presenter {
        val events = mutableListOf<List<Event>>()
        var unknownCalls = 0

        override fun output(events: List<Event>): String {
            this.events += events
            return "ok"
        }

        override fun outputUnknown(): String {
            unknownCalls++
            return "unknown"
        }
    }

    @Test
    fun `commands forward game events and unknown separately`() {
        val game = Game(FirstPicker())
        val presenter = Capture()
        val interactor = Interactor(game, presenter)
        assertEquals("ok", interactor.setSetting(Setting()))
        assertEquals("ok", interactor.resume(Setting()))
        assertEquals("ok", interactor.reset())
        assertEquals("ok", interactor.redraw())
        assertEquals("ok", interactor.play(2, 4))
        assertEquals("ok", interactor.undo())
        assertEquals("unknown", interactor.unknown())
        assertEquals(6, presenter.events.size)
        assertEquals(1, presenter.unknownCalls)
        assertEquals(emptyList(), game.takeEvents())
    }

    @Test
    fun `invalid settings fail before events are presented`() {
        val game = Game(FirstPicker())
        val presenter = Capture()
        val interactor = Interactor(game, presenter)
        assertFails { interactor.setSetting(Setting(boardSize = 21)) }
        assertFails { interactor.resume(Setting(boardSize = 21)) }
        assertEquals(0, presenter.events.size)
        assertEquals(8, game.setting.boardSize)
    }
}
