package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MenuDraft
import kotlinx.datetime.daysUntil
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

enum class AiPlanPeriod(val days: Int) { DAY(1), WEEK(7) }
enum class AiNutritionField(val label: String) {
    CALORIES("Калории"), PROTEINS("Белки, г"), FATS("Жиры, г"), CARBS("Углеводы, г"),
}

data class AiRecipePrompt(
    val mealType: MealType,
    val targetCalories: Int,
    val targetBudgetRub: Int = AUTO_BUDGET,
    val query: String = "",
    val dietaryPreference: String = "",
    val remainingNutrition: NutritionFacts = NutritionFacts.ZERO,
    val fitRemaining: Boolean = true,
    val manualNutrition: Map<AiNutritionField, String> = emptyMap(),
    val planPeriod: AiPlanPeriod? = null,
    /** Даты меню, выбранные в календаре; пусто — подряд по длине периода. */
    val planDates: List<LocalDate> = emptyList(),
    /** Остаток, посчитанный по норме профиля и уже добавленной еде; null, пока он неизвестен. */
    val fitted: NutritionFacts? = null,
) {
    private val automaticNutrition: NutritionFacts
        get() = if (fitRemaining && fitted != null) {
            fitted
        } else if (fitRemaining && remainingNutrition.calories > 0) {
            // Остаток дня делится на четыре приёма пищи, одно блюдо получает четверть.
            remainingNutrition * REMAINDER_SHARE_PER_SLOT
        } else {
            NutritionFacts(calories = targetCalories.toDouble())
        }

    private fun manualValue(field: AiNutritionField): Double? = manualNutrition[field]
        ?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

    val nutritionTarget: NutritionFacts
        get() = automaticNutrition.let {
            NutritionFacts(
                calories = manualValue(AiNutritionField.CALORIES) ?: it.calories,
                proteins = manualValue(AiNutritionField.PROTEINS) ?: it.proteins,
                fats = manualValue(AiNutritionField.FATS) ?: it.fats,
                carbs = manualValue(AiNutritionField.CARBS) ?: it.carbs,
            )
        }

    val hasInvalidNutrition: Boolean
        get() = manualNutrition.any { (field, input) -> input.isNotBlank() && manualValue(field) == null } ||
            nutritionTarget.calories !in 1.0..10_000.0

    companion object {
        val PREFERENCES = listOf("⚡ До 15 мин", "🌾 Без глютена", "💪 Высокий белок", "🥬 Из простых продуктов")
        const val NO_BUDGET_LIMIT = 0

        /** Бюджет из профиля за вычетом уже добавленного; без бюджета в профиле — [DEFAULT_BUDGET_RUB]. */
        const val AUTO_BUDGET = -1
        const val DEFAULT_BUDGET_RUB = 350

        /** Совпадает с ограничением `excluded_titles` в recipe-ai-service. */
        const val MAX_EXCLUDED_TITLES = 50

        /** Каждый день — отдельный запрос к ИИ, поэтому за раз не больше недели. */
        const val MAX_PLAN_DAYS = 7
        const val MAX_SUPPORTED_BUDGET_RUB = 10_000_000
        private const val REMAINDER_SHARE_PER_SLOT = 0.25
    }
}

/** Пожелания к блюду, которое подбирается в слот меню; [replaceMeal] — номер заменяемого, null — слот пуст. */
data class SlotRequest(
    val day: Int,
    val mealType: MealType,
    val replaceMeal: Int?,
    val calories: String,
    val note: String = "",
    val preference: String = "",
) {
    val caloriesValue: Int? get() = calories.toIntOrNull()?.takeIf { it in CALORIES }

    companion object {
        val CALORIES = 50..5_000
        const val MAX_NOTE = 200
    }
}

/** План, дни которого заполняет генератор. */
data class PlanDaysTarget(
    val planId: MealPlanTemplateId,
    val startDay: Int,
    val durationDays: Int,
)

data class AiRecipeState(
    val prompt: AiRecipePrompt,
    val dateEpochMs: Long,
    val content: Content = Content.Configuring,
    val excludedTitles: List<String> = emptyList(),
    /** Не null, когда блюдо генерируется для слота плана, а не для дневника. */
    val planTarget: MealPlanPlacement? = null,
    /** Составленное раньше меню, к которому можно вернуться из пожеланий. */
    val savedMenu: MenuDraft? = null,
    /** Не null, когда меню составляется для дней плана, а не для дат дневника. */
    val planDays: PlanDaysTarget? = null,
    /** Сколько рублей из бюджета профиля достанется генерации; null, когда бюджета в профиле нет. */
    val autoBudgetRub: Int? = null,
    /** Почему по остатку подбирать нечего, например норма уже набрана. */
    val allowanceNote: String? = null,
) {
    /** День дневника или плана, в который пойдёт блюдо за [date]. */
    fun generationDay(date: LocalDate, timeZone: TimeZone): AiGenerationDay {
        planTarget?.let { return AiGenerationDay(date, it.plans.first(), it.dayNumber) }
        planDays?.let { return AiGenerationDay(date, it.planId, dayNumberOf(date, timeZone)) }
        return AiGenerationDay(date)
    }

    /** Дни, по которым считается остаток: даты меню или день одного блюда. */
    fun generationDays(timeZone: TimeZone): List<AiGenerationDay> {
        val dates = if (prompt.planPeriod == null) listOf(startDate(timeZone)) else planDates(timeZone)
        return dates.map { generationDay(it, timeZone) }
    }

    fun startDate(timeZone: TimeZone): LocalDate =
        Instant.fromEpochMilliseconds(dateEpochMs).toLocalDateTime(timeZone).date

    /** Даты, для которых будет составлено меню; пусто вне генерации меню. */
    fun planDates(timeZone: TimeZone): List<LocalDate> {
        val period = prompt.planPeriod ?: return emptyList()
        return prompt.planDates.ifEmpty { periodDates(period, timeZone) }
    }

    /** Даты периода по умолчанию; у плана — начиная с выбранного дня и не дальше последнего. */
    fun periodDates(period: AiPlanPeriod, timeZone: TimeZone): List<LocalDate> {
        val plan = planDays ?: return List(period.days) { startDate(timeZone).plus(it, DateTimeUnit.DAY) }
        val last = minOf(plan.startDay + period.days - 1, plan.durationDays)
        return (plan.startDay..last).map { dateOfDay(it, timeZone) }
    }

    /** Дни плана внутри генератора считаются датами от сегодняшней: первый день — она сама. */
    fun dateOfDay(dayNumber: Int, timeZone: TimeZone): LocalDate =
        startDate(timeZone).plus(dayNumber - 1, DateTimeUnit.DAY)

    fun dayNumberOf(date: LocalDate, timeZone: TimeZone): Int = startDate(timeZone).daysUntil(date) + 1

    sealed interface Content {
        data object Configuring : Content
        data class Generating(val phaseText: String, val progress: Float) : Content
        /** [isTemplate]: ИИ не ответил, и сервер прислал шаблонное блюдо из справочника. */
        data class Success(
            val recipe: Recipe,
            val isSaving: Boolean = false,
            val isTemplate: Boolean = false,
            /** Блюда приёма пищи по отдельности: в дневник и план они попадают каждое своей записью. */
            val parts: List<Recipe> = emptyList(),
        ) : Content
        /** [templateDays]: номера дней (с единицы), для которых пришёл шаблон вместо ответа ИИ. */
        data class PlanSuccess(
            val days: List<List<Recipe>>,
            val templateDays: List<Int> = emptyList(),
            /** Дата каждого дня из [days]. */
            val dates: List<LocalDate> = emptyList(),
            val regeneratingDay: Int? = null,
            val isSaving: Boolean = false,
            /** Не null, пока спрашиваются пожелания к блюду для слота. */
            val slotRequest: SlotRequest? = null,
            /** День, открытый на экране. */
            val selectedDay: Int = 0,
        ) : Content {
            val isBusy: Boolean get() = regeneratingDay != null || isSaving
        }
        data class Error(val message: String) : Content
    }
}
