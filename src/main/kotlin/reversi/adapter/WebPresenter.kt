package reversi.adapter

import reversi.domain.Event
import reversi.usecase.Presenter

/** Serializes events in the page's compact JSON protocol. */
object WebPresenter : Presenter {
    override fun output(events: List<Event>): String =
        "{\"Auth\":\"[SUCCESS]\",\"Callbacks\":{\"Funcs\":[${events.joinToString(",", transform = ::formatEvent)}]}}"

    override fun outputUnknown(): String = "{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}"

    private fun formatEvent(event: Event): String {
        val values =
            when (event) {
                is Event.ViewMsgDlg -> {
                    listOf("ViewMsgDlg", event.title, event.text, "", "", "")
                }

                is Event.DrawSingle -> {
                    listOf(
                        "DrawSingle",
                        event.point.y.toString(),
                        event.point.x.toString(),
                        (event.stone?.number ?: 0).toString(),
                        event.mark.number.toString(),
                        event.count.toString(),
                    )
                }

                is Event.CurColMsg -> {
                    listOf("CurColMsg", event.text, "", "", "", "")
                }

                is Event.CurStsMsg -> {
                    listOf("CurStsMsg", event.text, "", "", "", "")
                }

                is Event.Wait -> {
                    listOf("Wait", event.milliseconds.toString(), "", "", "", "")
                }

                is Event.LastMove -> {
                    listOf("LastMove", (event.point?.y ?: -1).toString(), (event.point?.x ?: -1).toString(), "", "", "")
                }

                is Event.GameResult -> {
                    listOf(
                        "GameResult",
                        (event.winner?.number ?: 0).toString(),
                        (event.player?.number ?: 0).toString(),
                        (event.level?.number ?: 0).toString(),
                        "",
                        "",
                    )
                }

                is Event.Moves -> {
                    listOf("Moves", event.text, if (event.canUndo) "1" else "", "", "", "")
                }
            }
        return "{\"Function\":\"${escape(
            values[0],
        )}\",\"Param1\":\"${escape(
            values[1],
        )}\",\"Param2\":\"${escape(
            values[2],
        )}\",\"Param3\":\"${escape(values[3])}\",\"Param4\":\"${escape(values[4])}\",\"Param5\":\"${escape(values[5])}\"}"
    }

    private fun escape(value: String): String =
        buildString {
            for (char in value) {
                when (char) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    '<' -> append("\\u003c")
                    '>' -> append("\\u003e")
                    '&' -> append("\\u0026")
                    '\u2028' -> append("\\u2028")
                    '\u2029' -> append("\\u2029")
                    else -> if (char.code < 0x20) append("\\u00${char.code.toString(16).uppercase().padStart(2, '0')}") else append(char)
                }
            }
        }
}
