package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.UserId

/** Правило названий: у одного автора два плана не называются одинаково (регистр и пробелы не в счёт). */
object MealPlanTitles {

    fun isTaken(
        title: String,
        authorId: UserId,
        existing: List<MealPlanTemplate>,
        exceptId: MealPlanTemplateId? = null,
    ): Boolean {
        val wanted = normalize(title)
        return existing.any { it.authorId == authorId && it.id != exceptId && normalize(it.title) == wanted }
    }

    private fun normalize(title: String): String = title.trim().split(' ').filter { it.isNotEmpty() }.joinToString(" ").lowercase()

    const val TAKEN_MESSAGE: String = "План с таким названием уже есть. Выберите другое название"
}
