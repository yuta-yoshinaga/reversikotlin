package reversi.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameHistoryTest {
    private class FirstPicker : Picker {
        override fun pick(n: Int): Int = 0
    }

    @Test
    fun `moves event tracks legal illegal and undone moves`() {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS, assist = false, endAnimation = false))
        assertEquals(Event.Moves("", false), game.takeEvents().filterIsInstance<Event.Moves>().last())
        game.play(2, 4)
        assertEquals(Event.Moves("1e3", true), game.takeEvents().filterIsInstance<Event.Moves>().last())
        game.play(2, 5)
        assertEquals(Event.Moves("1e3 2f3", true), game.takeEvents().filterIsInstance<Event.Moves>().last())
        game.play(0, 0)
        assertEquals(Event.Moves("1e3 2f3", true), game.takeEvents().filterIsInstance<Event.Moves>().last())
        game.undo()
        assertEquals(Event.Moves("1e3", true), game.takeEvents().filterIsInstance<Event.Moves>().last())
    }

    @Test
    fun `replay rejects invalid sequences and restores valid moves`() {
        val setting = Setting(mode = Mode.TWO_PLAYERS, assist = false)
        assertNull(Game.replay(setting, listOf(Point(0, 0)), false, FirstPicker()))
        val restored = assertNotNull(Game.replay(setting, listOf(Point(2, 4)), false, FirstPicker()))
        assertEquals(listOf(Move(Color.BLACK, Point(2, 4))), restored.moves)
        assertTrue(restored.takeEvents().isEmpty())
    }

    @Test
    fun `black moves first in a two player game`() {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS))
        assertEquals(Event.CurColMsg("プレイヤー1の番です "), game.takeEvents().last { it is Event.CurColMsg })
        assertTrue(game.moves.isEmpty())
    }

    @Test
    fun `undo against the cpu takes back the move and answer`() {
        val game = Game(FirstPicker())
        game.play(2, 4)
        assertTrue(game.moves.size >= 2)
        game.takeEvents()
        game.undo()
        assertTrue(game.moves.isEmpty())
        assertTrue(game.moves.isEmpty())
        assertTrue(game.undone)
        val fresh = Game(FirstPicker())
        fresh.undo()
        assertFalse(fresh.undone)
    }

    @Test
    fun `undo leaves an ended game ended`() {
        val game = endedTwoPlayerGame()
        val before = game.moves
        game.takeEvents()
        game.undo()
        assertTrue(game.ended)
        assertEquals(before, game.moves)
        assertTrue(game.takeEvents().any { it is Event.GameResult })
    }

    @Test
    fun `replay restores a cpu position and rejects invalid cpu turns`() {
        val setting = Setting(level = Level.WEAK, endAnimation = false)
        val original = Game(FirstPicker())
        original.start(setting)
        original.play(2, 4)
        val points = original.moves.map { it.point }
        val restored = assertNotNull(Game.replay(setting, points, false, FirstPicker()))
        assertEquals(original.moves, restored.moves)
        assertNull(Game.replay(setting, listOf(Point(2, 4)), false, FirstPicker()))
        assertNull(Game.replay(setting, listOf(Point(9, 9)), false, FirstPicker()))
    }

    @Test
    fun `replay rejects a finished game and accepts its unfinished prefix`() {
        val game = endedTwoPlayerGame()
        val points = game.moves.map { it.point }
        assertNull(Game.replay(game.setting, points, false, FirstPicker()))
        assertNotNull(Game.replay(game.setting, points.dropLast(2), false, FirstPicker()))
    }

    @Test
    fun `continue rejects identity changes and retains display preferences`() {
        val base = Setting(mode = Mode.TWO_PLAYERS)
        val game = Game(FirstPicker())
        game.start(base)
        for (altered in listOf(
            base.copy(mode = Mode.CPU),
            base.copy(level = Level.STRONG),
            base.copy(player = Color.WHITE),
            base.copy(boardSize = 10),
        )) {
            assertFalse(game.continueWith(altered))
        }
        val changed = base.copy(assist = false, speed = Speed.SLOW, endAnimation = false)
        assertTrue(game.continueWith(changed))
        assertEquals(changed, game.setting)
    }

    @Test
    fun `redraw repeats the result without legal move hints`() {
        val game = endedTwoPlayerGame()
        game.takeEvents()
        game.redraw()
        val events = game.takeEvents()
        assertEquals(1, events.count { it is Event.GameResult })
        assertEquals(1, events.count { it is Event.ViewMsgDlg && it.title == "ゲーム終了" })
        assertTrue(events.filterIsInstance<Event.DrawSingle>().all { it.mark == Mark.NONE })
    }

    @Test
    fun `last move follows play redraw and reset`() {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS, assist = false))
        assertTrue(game.takeEvents().contains(Event.LastMove(null)))
        game.play(2, 4)
        assertTrue(game.takeEvents().contains(Event.LastMove(Point(2, 4))))
        game.play(0, 0)
        assertFalse(game.takeEvents().any { it is Event.LastMove })
        game.redraw()
        assertTrue(game.takeEvents().contains(Event.LastMove(Point(2, 4))))
        game.reset()
        assertTrue(game.takeEvents().contains(Event.LastMove(null)))
    }

    @Test
    fun `end animation waits stay within configured duration`() {
        for (speed in Speed.entries) {
            val game = Game(FirstPicker())
            game.start(Setting(mode = Mode.TWO_PLAYERS, boardSize = 6, speed = speed, endAnimation = true))
            game.takeEvents()
            val finished = finishGame(game)
            val total = finished.filterIsInstance<Event.Wait>().sumOf { it.milliseconds }
            val limit =
                when (speed) {
                    Speed.FAST -> 1000L
                    Speed.NORMAL -> 3000L
                    Speed.SLOW -> 6000L
                }
            assertTrue(total > game.setting.endInterval)
            assertTrue(total <= game.setting.endInterval + limit)
        }
    }

    @Test
    fun `pass transitions preserve the player turn and show next legal moves`() {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS, boardSize = 6, assist = true, endAnimation = false))
        var sawPass = false
        repeat(100) {
            if (game.ended || sawPass) return@repeat
            val legal = gameMovesFor(game)
            if (legal.isEmpty()) return@repeat
            game.play(legal.first().y, legal.first().x)
            val events = game.takeEvents()
            sawPass = events.any { it is Event.ViewMsgDlg && it.text.endsWith("はパスです。") }
            if (sawPass) {
                assertNotNull(Game.replay(game.setting, game.moves.map { it.point }, false, FirstPicker()))
                assertTrue(events.any { it is Event.DrawSingle })
            }
        }
        assertTrue(sawPass)
    }

    @Test
    fun `undo result announcement excludes cpu records`() {
        val game = Game(FirstPicker())
        game.start(Setting(level = Level.WEAK, boardSize = 6, endAnimation = false, assist = false))
        game.play(2, 4)
        game.undo()
        assertTrue(game.undone)
        assertTrue(game.moves.isEmpty())
        val events = finishGame(game)
        val result = events.filterIsInstance<Event.GameResult>().single()
        assertNull(result.player)
        assertNull(result.level)
        assertTrue(events.any { it is Event.ViewMsgDlg && it.text.contains("待ったを使ったので、戦績には数えません。") })
    }

    @Test
    fun `cpu and two player completed games announce a winner record`() {
        for (setting in listOf(Setting(mode = Mode.TWO_PLAYERS), Setting(mode = Mode.CPU, level = Level.WEAK))) {
            val game = Game(FirstPicker())
            game.start(setting.copy(boardSize = 6, endAnimation = false, assist = false))
            val events = finishGame(game)
            val result = events.filterIsInstance<Event.GameResult>().single()
            if (setting.mode == Mode.CPU) {
                assertEquals(Color.BLACK, result.player)
                assertEquals(Level.WEAK, result.level)
            } else {
                assertNull(result.player)
                assertNull(result.level)
            }
            assertTrue(events.any { it is Event.ViewMsgDlg && it.title == "ゲーム終了" })
        }
    }

    @Test
    fun `pass messages name the mode and retain a legal turn`() {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS, boardSize = 6, assist = true, endAnimation = false))
        var pass: Event.ViewMsgDlg? = null
        repeat(100) {
            if (pass != null || game.ended) return@repeat
            val legal = gameMovesFor(game)
            if (legal.isNotEmpty()) {
                game.play(legal.first().y, legal.first().x)
                pass = game.takeEvents().filterIsInstance<Event.ViewMsgDlg>().firstOrNull { it.text.endsWith("はパスです。") }
            }
        }
        assertNotNull(pass)
        assertEquals("プレイヤー2はパスです。", pass.text)
    }

    private fun endedTwoPlayerGame(): Game {
        val game = Game(FirstPicker())
        game.start(Setting(mode = Mode.TWO_PLAYERS, boardSize = 6, endAnimation = false, assist = false))
        finishGame(game)
        return game
    }

    private fun finishGame(game: Game): List<Event> {
        var guard = 0
        while (!game.ended && guard < 100) {
            val legal = game.setting.let { gameMovesFor(game) }
            if (legal.isEmpty()) break
            game.play(legal.first().y, legal.first().x)
            if (!game.ended) game.takeEvents()
            guard++
        }
        return game.takeEvents()
    }

    private fun gameMovesFor(game: Game): List<Point> {
        val board = Board(game.setting.boardSize)
        game.moves.forEach { move -> check(board.play(move.color, move.point)) }
        val next =
            game.moves
                .lastOrNull()
                ?.color
                ?.opponent()
                ?: if (game.setting.mode == Mode.CPU) game.setting.player else Color.BLACK
        return if (board.legalMoves(next).isNotEmpty()) board.legalMoves(next) else board.legalMoves(next.opponent())
    }
}
