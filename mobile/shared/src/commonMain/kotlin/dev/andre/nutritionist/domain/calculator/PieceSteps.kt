package dev.andre.nutritionist.domain.calculator

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Как меняется количество у того, что считают штуками: по целой штуке, а меньше одной — половинами. */
object PieceSteps {
    const val MIN_PIECES = 0.5
    private const val MAX_PIECES = 100.0
    private const val TOLERANCE = 0.01

    fun next(pieces: Double, isUp: Boolean): Double {
        val stepped = if (isUp) floor(pieces + TOLERANCE) + 1 else ceil(pieces - TOLERANCE) - 1
        return stepped.coerceIn(MIN_PIECES, MAX_PIECES)
    }

    /** Вес приходит округлённым, поэтому количество приводится к ближайшей половине штуки, если оно рядом. */
    fun isWholeHalves(pieces: Double): Boolean {
        val doubled = pieces * 2
        return pieces >= MIN_PIECES - TOLERANCE && kotlin.math.abs(doubled - doubled.roundToInt()) < TOLERANCE * 2
    }

    fun nearestHalf(pieces: Double): Double = ((pieces * 2).roundToInt() / 2.0).coerceIn(MIN_PIECES, MAX_PIECES)
}
