package reversi.domain

import kotlin.random.Random

/** Selects an integer from a caller-defined range. */
fun interface Picker {
    /** Picks a value in the range from zero (inclusive) to [n] (exclusive). */
    fun pick(n: Int): Int
}

/** A [Picker] that selects values using Kotlin's default random generator. */
object RandomPicker : Picker {
    override fun pick(n: Int): Int = Random.nextInt(n)
}
