package dev.andre.nutritionist.presentation.progress

import dev.andre.nutritionist.domain.model.ProgressMetric
import kotlin.math.abs
import kotlin.math.roundToInt

/** Названия, единицы и числа замеров. */
internal object ProgressNumberFormatter {
    private const val TENTHS = 10

    /** До десятых, с запятой и без нулевого хвоста: «80», «80,5». */
    fun format(value: Double): String {
        val tenths = abs((value * TENTHS).roundToInt())
        val fraction = tenths % TENTHS
        val sign = if (value < 0 && tenths != 0) "−" else ""
        return sign + (tenths / TENTHS) + if (fraction == 0) "" else ",$fraction"
    }

    fun title(metric: ProgressMetric): String = when (metric) {
        ProgressMetric.WEIGHT -> "Вес"
        ProgressMetric.WAIST -> "Талия"
        ProgressMetric.HIPS -> "Бёдра"
        ProgressMetric.CHEST -> "Грудь"
    }

    fun unit(metric: ProgressMetric): String = when (metric) {
        ProgressMetric.WEIGHT -> "кг"
        ProgressMetric.WAIST, ProgressMetric.HIPS, ProgressMetric.CHEST -> "см"
    }

    fun withUnit(metric: ProgressMetric, value: Double): String = "${format(value)} ${unit(metric)}"
}
