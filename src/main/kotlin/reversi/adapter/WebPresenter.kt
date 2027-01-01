package reversi.adapter

import reversi.domain.Event
import reversi.usecase.Presenter

/** Serializes events in the page's compact JSON protocol. */
internal object WebPresenter : Presenter {
    override fun output(events: List<Event>): String =
        "{\"Auth\":\"[SUCCESS]\",\"Callbacks\":{\"Funcs\":[${events.joinToString(",", transform = ::formatEvent)}]}}"

    override fun outputUnknown(): String = "{\"Auth\":\"\",\"Callbacks\":{\"Funcs\":[]}}"

    private fun formatEvent(event: Event): String =
        when (event) {
            is Event.ViewMsgDlg -> {
                function("ViewMsgDlg", event.title, event.text)
            }

            is Event.DrawSingle -> {
                function(
                    "DrawSingle",
                    event.point.y.toString(),
                    event.point.x.toString(),
                    (event.stone?.number ?: 0).toString(),
                    event.mark.number.toString(),
                    event.count.toString(),
                )
            }

            is Event.CurColMsg -> {
                function("CurColMsg", event.text)
            }

            is Event.CurStsMsg -> {
                function("CurStsMsg", event.text)
            }

            is Event.Wait -> {
                function("Wait", event.milliseconds.toString())
            }

            is Event.LastMove -> {
                function(
                    "LastMove",
                    (event.point?.y ?: -1).toString(),
                    (event.point?.x ?: -1).toString(),
                )
            }

            is Event.GameResult -> {
                function(
                    "GameResult",
                    (event.winner?.number ?: 0).toString(),
                    (event.player?.number ?: 0).toString(),
                    (event.level?.number ?: 0).toString(),
                )
            }

            is Event.Moves -> {
                function("Moves", event.text, if (event.canUndo) "1" else "")
            }
        }

    private fun function(
        name: String,
        vararg values: String,
    ): String {
        val params = (values.toList() + List(5) { "" }).take(5)
        val fields = listOf("Function" to name) + params.mapIndexed { index, value -> "Param${index + 1}" to value }
        return fields.joinToString(",", "{", "}") { (key, value) -> "\"$key\":\"${escape(value)}\"" }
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
                    '\b' -> append("\\b")
                    '\u000c' -> append("\\f")
                    '<' -> append("\\u003c")
                    '>' -> append("\\u003e")
                    '&' -> append("\\u0026")
                    '\u2028' -> append("\\u2028")
                    '\u2029' -> append("\\u2029")
                    else -> if (char.code < 0x20) append("\\u00${char.code.toString(16).padStart(2, '0')}") else append(char)
                }
            }
        }
}
