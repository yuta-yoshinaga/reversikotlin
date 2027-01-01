package reversi.domain

/** Game mode. */
enum class Mode(
    /** Page protocol number for this setting. */
    val number: Int,
) {
    /** Human versus CPU. */
    CPU(0),

    /** Two human players. */
    TWO_PLAYERS(1),
}

/** CPU strength. */
enum class Level(
    /** Page protocol number for this difficulty. */
    val number: Int,
) {
    /** Random moves. */
    WEAK(0),

    /** Normal search. */
    NORMAL(1),

    /** Strong search. */
    STRONG(2),

    /** Intermediate search. */
    FAIRLY_STRONG(3),
}

/** Animation speed. */
enum class Speed(
    /** Page protocol number for this animation speed. */
    val number: Int,
) {
    /** No drawing delay. */
    FAST(0),

    /** Default speed. */
    NORMAL(1),

    /** Slow animation. */
    SLOW(2),
}

/** Game settings and page colors. */
data class Setting(
    /** Game mode. */
    val mode: Mode = Mode.CPU,
    /** CPU difficulty. */
    val level: Level = Level.NORMAL,
    /** Human color in CPU mode. */
    val player: Color = Color.BLACK,
    /** Whether legal move guidance is shown. */
    val assist: Boolean = true,
    /** Animation speed. */
    val speed: Speed = Speed.NORMAL,
    /** Whether the final board animation is shown. */
    val endAnimation: Boolean = true,
    /** Selected board size menu option. */
    val boardSizeMenu: Int = 1,
    /** Number of rows and columns on the board. */
    val boardSize: Int = 8,
    /** Delay before the end animation, in milliseconds. */
    val endInterval: Long = 500,
    /** Display color for the first player. */
    val playerColor1: String = "#000000",
    /** Display color for the second player. */
    val playerColor2: String = "#FFFFFF",
    /** Board background color. */
    val backgroundColor: String = "#00FF00",
    /** Board border color. */
    val borderColor: String = "#000000",
) {
    /** Returns an error for unsupported board sizes or colors over 64 UTF-8 bytes. */
    fun validate(): String? {
        if (boardSize !in 6..20) return "MasuCnt $boardSize is outside the allowed range 6-20"
        for ((name, value) in listOf(
            "PlayerColor1" to playerColor1,
            "PlayerColor2" to playerColor2,
            "BackGroundColor" to backgroundColor,
            "BorderColor" to borderColor,
        )) {
            val bytes = value.toByteArray(Charsets.UTF_8).size
            if (bytes > 64) return "$name length $bytes exceeds maximum 64 bytes"
        }
        return null
    }

    /** CPU move delay in milliseconds. */
    fun playCpuInterval(): Long =
        when (speed) {
            Speed.FAST -> 0
            Speed.NORMAL -> 500
            Speed.SLOW -> 1000
        }

    /** Move drawing delay in milliseconds. */
    fun playDrawInterval(): Long =
        when (speed) {
            Speed.FAST -> 0
            Speed.NORMAL -> 50
            Speed.SLOW -> 100
        }

    /** End animation step delay in milliseconds. */
    fun endDrawInterval(): Long =
        (
            when (speed) {
                Speed.FAST -> 1000L
                Speed.NORMAL -> 3000L
                Speed.SLOW -> 6000L
            }
        ) / (boardSize * boardSize)
}
