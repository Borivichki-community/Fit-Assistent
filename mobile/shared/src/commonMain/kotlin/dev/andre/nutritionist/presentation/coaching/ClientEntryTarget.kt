package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.EatenFood
import kotlinx.datetime.LocalDate

/**
 * Какую запись клиента тренер открывает; [record] == null — новую. Новая добавляется меню «+», существующая
 * правится теми же экранами блюда и продукта, что в своём дневнике.
 */
data class ClientEntryTarget(
    val clientId: UserId,
    val date: LocalDate,
    val mealType: MealType,
    val record: MealRecord?,
    /** Нормы клиента и уже съеденное за день: по ним ИИ подбирает блюдо на остаток. null - ИИ недоступен. */
    val context: ClientDayContext? = null,
)

/** Что известно о дне клиента для подбора блюда ИИ. */
data class ClientDayContext(
    val goal: NutritionFacts,
    val goalType: GoalType,
    val dailyBudget: Money?,
    val eaten: List<EatenFood>,
)
