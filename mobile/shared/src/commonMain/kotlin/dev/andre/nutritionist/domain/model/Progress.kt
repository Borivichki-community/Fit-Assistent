package dev.andre.nutritionist.domain.model

import kotlinx.datetime.LocalDate

/** Замеры одного дня; отсутствующее число не измеряли. */
data class ProgressEntry(
    val day: LocalDate,
    val weightKg: Double? = null,
    val waistCm: Double? = null,
    val hipsCm: Double? = null,
    val chestCm: Double? = null,
    val comment: String = "",
) {
    /** День без единой отметки: так замеры дня удаляются. */
    val isEmpty: Boolean
        get() = weightKg == null && waistCm == null && hipsCm == null && chestCm == null && comment.isBlank()

    fun valueOf(metric: ProgressMetric): Double? = when (metric) {
        ProgressMetric.WEIGHT -> weightKg
        ProgressMetric.WAIST -> waistCm
        ProgressMetric.HIPS -> hipsCm
        ProgressMetric.CHEST -> chestCm
    }

    companion object {
        /** Пределы совпадают с сервером. */
        const val MAX_VALUE = 500.0
        const val MAX_COMMENT = 500
    }
}

enum class ProgressMetric {
    WEIGHT,
    WAIST,
    HIPS,
    CHEST,
}
