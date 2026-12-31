package reversi.usecase

import reversi.domain.Event

/** Formats domain events for a presentation protocol. */
interface Presenter {
    /** Returns the response for [events]. */
    fun output(events: List<Event>): String

    /** Returns the response for an unknown request. */
    fun outputUnknown(): String
}
