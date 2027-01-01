package reversi.adapter

import reversi.domain.Color
import reversi.domain.Event
import reversi.domain.Level
import reversi.domain.Mark
import reversi.domain.Point
import kotlin.test.Test
import kotlin.test.assertEquals

class WebPresenterTest {
    @Test
    fun outputsAllEventsWithExactFieldOrderAndEscaping() {
        val events =
            listOf(
                Event.ViewMsgDlg("t", "m"),
                Event.DrawSingle(Point(1, 2), Color.WHITE, Mark.BEST, 3),
                Event.CurColMsg("black"),
                Event.CurStsMsg("score"),
                Event.Wait(50),
                Event.LastMove(Point(6, 7)),
                Event.GameResult(Color.WHITE, Color.BLACK, Level.STRONG),
                Event.Moves("1e3 2f3", true),
            )
        assertEquals(
            """{"Auth":"[SUCCESS]","Callbacks":{"Funcs":[{"Function":"ViewMsgDlg","Param1":"t","Param2":"m","Param3":"","Param4":"","Param5":""},{"Function":"DrawSingle","Param1":"1","Param2":"2","Param3":"2","Param4":"2","Param5":"3"},{"Function":"CurColMsg","Param1":"black","Param2":"","Param3":"","Param4":"","Param5":""},{"Function":"CurStsMsg","Param1":"score","Param2":"","Param3":"","Param4":"","Param5":""},{"Function":"Wait","Param1":"50","Param2":"","Param3":"","Param4":"","Param5":""},{"Function":"LastMove","Param1":"6","Param2":"7","Param3":"","Param4":"","Param5":""},{"Function":"GameResult","Param1":"2","Param2":"1","Param3":"2","Param4":"","Param5":""},{"Function":"Moves","Param1":"1e3 2f3","Param2":"1","Param3":"","Param4":"","Param5":""}]}}""",
            WebPresenter.output(events),
        )
        assertEquals("{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}", WebPresenter.outputUnknown())
        assertEquals(
            """{"Auth":"[SUCCESS]","Callbacks":{"Funcs":[{"Function":"CurColMsg","Param1":"日本\u003c\u003e\u0026\u2028\u2029\"\\\n\r\t\b\f\u001f","Param2":"","Param3":"","Param4":"","Param5":""}]}}""",
            WebPresenter.output(listOf(Event.CurColMsg("日本<>&\u2028\u2029\"\\\n\r\t\b\u000c\u001f"))),
        )
    }
}
