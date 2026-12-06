package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.domain.model.*
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter as N
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

data class AiRecipeUiState(val slot: String, val content: Content) {
    sealed interface Content {
        data class Configuring(
            val prompt: AiRecipePrompt,
            val budgetLabel: String,
            /** Сумма в поле бюджета; null, когда поле показывает только подпись. */
            val budgetInputRub: Int? = null,
            /** Почему по остатку подбирать нечего. */
            val allowanceNote: String? = null,
            val budgets: Map<Int, String>,
            val nutrition: List<Pair<String, String>>,
            val canFitRemaining: Boolean = true,
            /** Две недели от выбранного в дневнике дня; пусто вне генерации меню. */
            val dates: List<DateOption> = emptyList(),
            /** Период, с которым совпадают выбранные даты; null, когда даты выбраны вручную. */
            val preset: AiPlanPeriod? = null,
            /** Не null, когда есть составленное раньше меню. */
            val savedMenuLabel: String? = null,
        ) : Content
        data class Generating(val phase: String, val progress: Float, val percent: String) : Content
        data class Success(val title: String, val description: String, val badges: String, val macros: List<Pair<String,Float>>, val ingredients: List<String>, val instructions: String, val addLabel: String, val enabled: Boolean, val notice: String? = null) : Content
        data class PlanSuccess(
            val days: List<PlanDay>,
            val notice: String? = null,
            val addLabel: String = "",
            val canAdd: Boolean = false,
            val isBusy: Boolean = false,
            val slotSheet: SlotSheet? = null,
            /** Меню смотрят по одному дню. */
            val selectedDay: Int = 0,
        ) : Content
        data class Error(val message: String) : Content
    }

    data class DateOption(val date: LocalDate, val label: String, val selected: Boolean)

    data class PlanDay(val label: String, val chip: String, val slots: List<PlanSlot>, val isRegenerating: Boolean)

    /** Приём пищи дня: блюда с их номерами в дне; пустой слот можно подобрать. */
    data class PlanSlot(val type: MealType, val title: String, val meals: List<PlanMeal>)

    data class PlanMeal(val index: Int, val label: String)

    /** Пожелания к блюду слота; [replaced] — название блюда, которое меняют. */
    data class SlotSheet(
        val title: String,
        val replaced: String?,
        val note: String,
        val calories: String,
        val preferences: List<Pair<String, Boolean>>,
    )
}

class AiRecipeUiStateMapper(
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) {
    private val slots = mapOf(MealType.BREAKFAST to "Завтрак", MealType.LUNCH to "Обед", MealType.DINNER to "Ужин", MealType.SNACK to "Перекус")
    fun map(state: AiRecipeState): AiRecipeUiState {
        val slot = if (state.prompt.planPeriod == null) {
            slots.getValue(state.prompt.mealType)
        } else {
            when (matchingPeriod(state)) {
                AiPlanPeriod.DAY -> "На день"
                AiPlanPeriod.WEEK -> "На неделю"
                null -> "Выбрано дней: ${state.planDates(timeZone).size}"
            }
        }
        val content = when (val current = state.content) {
            AiRecipeState.Content.Configuring -> {
                val prompt = state.prompt
                val nutrition = prompt.nutritionTarget
                fun budgetLabel(amount: Int) = MoneyFormatter.format(Money.fromRubles(amount.toDouble()))
                val budgets = linkedMapOf(
                    AiRecipePrompt.AUTO_BUDGET to "Мой",
                    200 to "до " + budgetLabel(200),
                    350 to budgetLabel(350),
                    500 to budgetLabel(500),
                    AiRecipePrompt.NO_BUDGET_LIMIT to "Без лимита",
                )
                AiRecipeUiState.Content.Configuring(
                    prompt = prompt,
                    canFitRemaining = true,
                    budgetInputRub = when (prompt.targetBudgetRub) {
                        AiRecipePrompt.AUTO_BUDGET -> state.autoBudgetRub
                        AiRecipePrompt.NO_BUDGET_LIMIT -> null
                        else -> prompt.targetBudgetRub
                    },
                    allowanceNote = state.allowanceNote,
                    savedMenuLabel = state.savedMenu?.let(::savedMenuLabel),
                    dates = dateOptions(state),
                    preset = matchingPeriod(state),
                    budgetLabel = when (prompt.targetBudgetRub) {
                        AiRecipePrompt.NO_BUDGET_LIMIT -> budgets.getValue(AiRecipePrompt.NO_BUDGET_LIMIT)
                        AiRecipePrompt.AUTO_BUDGET -> state.autoBudgetRub?.let(::budgetLabel) ?: "Мой бюджет"
                        else -> budgetLabel(prompt.targetBudgetRub)
                    },
                    budgets = budgets,
                    nutrition = listOf(
                        "Ккал" to N.formatCaloriesNumber(nutrition.calories),
                        "Белки" to N.formatGram(nutrition.proteins).takeIf { nutrition.proteins > 0 }.orEmpty().ifEmpty { "—" },
                        "Жиры" to N.formatGram(nutrition.fats).takeIf { nutrition.fats > 0 }.orEmpty().ifEmpty { "—" },
                        "Углеводы" to N.formatGram(nutrition.carbs).takeIf { nutrition.carbs > 0 }.orEmpty().ifEmpty { "—" },
                    ),
                )
            }
            is AiRecipeState.Content.Generating -> AiRecipeUiState.Content.Generating(current.phaseText,current.progress,N.formatPercentage(current.progress.toDouble()))
            is AiRecipeState.Content.PlanSuccess -> {
                val labels = current.days.indices.map { index ->
                    current.dates.getOrNull(index)?.let(DateFormatter::formatDate) ?: "День ${index + 1}"
                }
                val count = current.days.sumOf { it.size }
                AiRecipeUiState.Content.PlanSuccess(
                    days = current.days.mapIndexed { index, meals ->
                        AiRecipeUiState.PlanDay(
                            label = labels[index],
                            chip = current.dates.getOrNull(index)?.let(DateFormatter::formatDayChip) ?: "День ${index + 1}",
                            slots = planSlots(meals),
                            isRegenerating = current.regeneratingDay == index,
                        )
                    },
                    notice = planNotice(current),
                    addLabel = when {
                        current.isSaving -> "Добавляем…"
                        state.planDays != null -> "Добавить в план ($count)"
                        else -> "Добавить в дневник ($count)"
                    },
                    canAdd = count > 0 && current.dates.size == current.days.size && !current.isBusy,
                    isBusy = current.isBusy,
                    slotSheet = current.slotRequest?.let { slotSheet(it, current) },
                    selectedDay = current.selectedDay.coerceIn(0, (current.days.size - 1).coerceAtLeast(0)),
                )
            }
            is AiRecipeState.Content.Error -> AiRecipeUiState.Content.Error(current.message)
            is AiRecipeState.Content.Success -> {
                val recipe = current.recipe
                val servings = recipe.servingsCount.coerceAtLeast(1)
                val weight = recipe.totalWeightGrams.takeIf { it > 0 } ?: recipe.ingredients.sumOf { it.weightGrams }
                val nutrition = recipe.nutrition * (weight / servings / 100)
                val energy = nutrition.proteins * 4 + nutrition.fats * 9 + nutrition.carbs * 4
                fun macro(label: String, grams: Double, factor: Int) = (label + " · " + N.formatGram(grams)) to
                    (if (energy > 0) grams * factor / energy else 0.0).toFloat()
                AiRecipeUiState.Content.Success(recipe.title,recipe.description.orEmpty(),
                    listOfNotNull(N.formatCalories(nutrition.calories),MoneyFormatter.format(recipe.estimatedCost / servings.toLong()),recipe.cookingTimeMinutes.takeIf { it > 0 }?.let { "$it мин" }).joinToString(" • "),
                    listOf(macro("Белки",nutrition.proteins,4),macro("Жиры",nutrition.fats,9),macro("Углеводы",nutrition.carbs,4)),
                    recipe.ingredients.map { listOfNotNull(it.name,N.formatGram(it.weightGrams),it.cost?.let(MoneyFormatter::format) ?: "Цена недоступна").joinToString(" · ") },
                    recipe.instructions.orEmpty(),if (state.planTarget != null) "Добавить в план" else "Добавить в " + slot.lowercase(),!current.isSaving,
                    notice = TEMPLATE_NOTICE.takeIf { current.isTemplate })
            }
        }
        return AiRecipeUiState(slot,content)
    }

    private fun savedMenuLabel(draft: MenuDraft): String? {
        val first = draft.days.firstOrNull() ?: return null
        val last = draft.days.last()
        val range = listOf(first.date, last.date).distinct().joinToString(" — ", transform = DateFormatter::formatDayChip)
        return "Открыть составленное меню · $range"
    }

    private fun slotSheet(request: SlotRequest, menu: AiRecipeState.Content.PlanSuccess): AiRecipeUiState.SlotSheet {
        val replaced = request.replaceMeal?.let { menu.days.getOrNull(request.day)?.getOrNull(it)?.title }
        return AiRecipeUiState.SlotSheet(
            title = (if (replaced == null) "Подобрать: " else "Заменить: ") + slots.getValue(request.mealType),
            replaced = replaced,
            note = request.note,
            calories = request.calories,
            preferences = AiRecipePrompt.PREFERENCES.map { it to (it == request.preference) },
        )
    }

    private fun matchingPeriod(state: AiRecipeState): AiPlanPeriod? {
        val selected = state.planDates(timeZone)
        return AiPlanPeriod.entries.firstOrNull { selected == state.periodDates(it, timeZone) }
    }

    private fun dateOptions(state: AiRecipeState): List<AiRecipeUiState.DateOption> {
        val selected = state.planDates(timeZone)
        if (selected.isEmpty()) return emptyList()
        val start = state.startDate(timeZone)
        val count = state.planDays?.durationDays ?: DATES_AHEAD
        val offered = (List(count) { start.plus(it, DateTimeUnit.DAY) } + selected).distinct().sorted()
        return offered.map { date ->
            val label = if (state.planDays == null) {
                DateFormatter.formatDayChip(date)
            } else {
                "День ${state.dayNumberOf(date, timeZone)}"
            }
            AiRecipeUiState.DateOption(date, label, date in selected)
        }
    }

    private fun planSlots(meals: List<Recipe>): List<AiRecipeUiState.PlanSlot> = MealType.entries.map { type ->
        AiRecipeUiState.PlanSlot(
            type = type,
            title = slots.getValue(type),
            meals = meals.withIndex().filter { it.value.mealType == type }
                .map { AiRecipeUiState.PlanMeal(it.index, planMealLabel(it.value)) },
        )
    }

    private fun planMealLabel(recipe: Recipe): String {
        val weight = recipe.totalWeightGrams.takeIf { it > 0 } ?: recipe.ingredients.sumOf { it.weightGrams }
        val portion = recipe.nutrition * (weight / recipe.servingsCount.coerceAtLeast(1) / 100)
        return listOfNotNull(recipe.title, N.formatCalories(portion.calories).takeIf { portion.calories > 0 })
            .joinToString(" · ")
    }

    private fun planNotice(plan: AiRecipeState.Content.PlanSuccess): String? = when {
        plan.templateDays.isEmpty() -> null
        plan.templateDays.size >= plan.days.size -> TEMPLATE_NOTICE
        else -> {
            val failed = plan.templateDays.joinToString("; ") { number ->
                plan.dates.getOrNull(number - 1)?.let(DateFormatter::formatDate) ?: number.toString()
            }
            "ИИ не ответил для дней: $failed. Там шаблонные блюда без учёта пожеланий."
        }
    }

    private companion object {
        const val DATES_AHEAD = 14
        const val TEMPLATE_NOTICE =
            "ИИ сейчас недоступен. Это шаблонное блюдо из справочника, пожелания не учтены."
    }
}

