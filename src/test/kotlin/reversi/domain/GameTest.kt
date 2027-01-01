package reversi.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameTest {
    private class FirstPicker : Picker {
        var calls = 0

        override fun pick(n: Int): Int {
            calls++
            return 0
        }
    }

    @Test
    fun `reset draw and moves events follow page order`() {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS, assist = false))
        val events = game.takeEvents()
        assertEquals(2 * 64, events.count { it is Event.DrawSingle })
        assertEquals(Event.LastMove(null), events[128])
        assertEquals(Event.Moves("", false), events[129])
        assertEquals(Event.CurColMsg("プレイヤー1の番です "), events[130])
        assertEquals(Event.CurStsMsg("プレイヤー1 = 2 プレイヤー2 = 2"), events[131])
        assertTrue(game.takeEvents().isEmpty())
    }

    @Test
    fun `play illegal move replay and undo preserve history`() {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS, assist = false, endAnimation = false))
        game.takeEvents()
        game.play(2, 4)
        assertEquals(listOf(Move(Color.BLACK, Point(2, 4))), game.moves)
        assertTrue(game.takeEvents().contains(Event.Wait(0)))
        game.play(0, 0)
        assertTrue(game.takeEvents().contains(Event.ViewMsgDlg("エラー", "そのマスには置けません。")))
        val replayed = Game.replay(Setting(mode = Mode.TWO_PLAYERS, assist = false), listOf(Point(2, 4)), false, FirstPicker())
        assertEquals(listOf(Move(Color.BLACK, Point(2, 4))), replayed?.moves)
        assertNull(Game.replay(Setting(mode = Mode.TWO_PLAYERS), listOf(Point(0, 0)), false, FirstPicker()))
        game.undo()
        assertTrue(game.undone)
        assertTrue(game.moves.isEmpty())
    }

    @Test
    fun `white CPU opening consumes exactly one pick and continuation applies settings`() {
        val picker = FirstPicker()
        val game = Game(picker)
        game.start(Setting(player = Color.WHITE, level = Level.WEAK, assist = false))
        assertEquals(1, picker.calls)
        assertEquals(Color.BLACK, game.moves.single().color)
        val changed = game.setting.copy(assist = false, speed = Speed.FAST, endAnimation = false)
        assertTrue(game.continueWith(changed))
        assertEquals(changed, game.setting)
        assertFalse(game.continueWith(changed.copy(boardSize = 10)))
    }

    @Test
    fun `play records a complete move history string`() {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS, assist = false))
        game.takeEvents()
        game.play(2, 4)
        assertEquals(Event.Moves("1e3", true), game.takeEvents().filterIsInstance<Event.Moves>().last())
    }
}
