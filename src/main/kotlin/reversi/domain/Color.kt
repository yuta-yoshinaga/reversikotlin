package reversi.domain

/** A stone color with its page protocol number. */
enum class Color(
    /** Page protocol number for this color. */
    val number: Int,
) {
    /** First player color. */
    BLACK(1),

    /** Second player color. */
    WHITE(2),
    ;

    /** Returns the opposing color. */
    fun opponent(): Color = if (this == BLACK) WHITE else BLACK

    /** Converts page protocol values to colors. */
    companion object {
        /** Converts a page protocol number to a color. */
        fun fromNumber(number: Int): Color? = entries.firstOrNull { it.number == number }
    }
}
