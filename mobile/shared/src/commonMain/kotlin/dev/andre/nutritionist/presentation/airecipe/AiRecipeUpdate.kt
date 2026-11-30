package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.presentation.airecipe.AiRecipeState.Content
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Ui
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Internal
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter
import kotlinx.datetime.TimeZone
import dev.andre.nutritionist.domain.error.DomainError

class AiRecipeUpdate(
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : DslUpdate<AiRecipeState, AiRecipeEvent, AiRecipeCommand, AiRecipeNews>() {
    override fun NextBuilder<AiRecipeState, AiRecipeCommand, AiRecipeNews>.update(event: AiRecipeEvent) {
        val current = state.content
        when (event) {
            is Ui.NutritionChanged -> if (current == Content.Configuring) {
                state { copy(prompt = prompt.copy(manualNutrition = prompt.manualNutrition + (event.field to event.value))) }
            }
            is Ui.PlanPeriodChanged -> if (current == Content.Configuring && state.prompt.planPeriod != null) {
                state { copy(prompt = prompt.copy(planPeriod = event.period, planDates = emptyList())) }
            }
            is Ui.PlanDateToggled -> if (current == Content.Configuring && state.prompt.planPeriod != null) {
                val selected = state.planDates(timeZone)
                when {
                    // Меню без единой даты составить не из чего.
                    event.date in selected -> if (selected.size > 1) {
                        state { copy(prompt = prompt.copy(planDates = selected - event.date)) }
                    }
                    selected.size >= AiRecipePrompt.MAX_PLAN_DAYS ->
                        news(AiRecipeNews.ShowSnackbar("За один раз — не больше ${AiRecipePrompt.MAX_PLAN_DAYS} дней"))
                    else -> state { copy(prompt = prompt.copy(planDates = (selected + event.date).sorted())) }
                }
            }
            is Ui.QueryChanged -> if (current == Content.Configuring) state { copy(prompt = prompt.copy(query = event.query)) }
            // Калории, выбранные вручную, важнее расчёта «вписать в остаток».
            is Ui.CaloriesChanged -> if (current == Content.Configuring) {
                state { copy(prompt = prompt.copy(targetCalories = event.calories, fitRemaining = false)) }
            }
            is Ui.FitRemainingChanged -> if (current == Content.Configuring) {
                state { copy(prompt = prompt.copy(fitRemaining = event.enabled)) }
            }
            is Ui.BudgetChanged -> if (current == Content.Configuring) state { copy(prompt = prompt.copy(targetBudgetRub = event.budgetRub)) }
            is Ui.MealTypeSelected -> if (current == Content.Configuring) state { copy(prompt = prompt.copy(mealType = event.mealType)) }
            is Ui.DietaryPreferenceSelected -> if (current == Content.Configuring) state { copy(prompt = prompt.copy(dietaryPreference = event.preference.takeUnless { it == prompt.dietaryPreference }.orEmpty())) }
            Ui.GenerateClicked, Ui.RegenerateClicked -> {
                if (current is Content.Generating || current is Content.Success && current.isSaving) return
                if (current is Content.PlanSuccess && current.isBusy) return
                if (state.prompt.hasInvalidNutrition) {
                    news(AiRecipeNews.ShowSnackbar("Введите от 1 до 10 000 ккал и неотрицательные значения БЖУ"))
                    return
                }
                val shown = when (current) {
                    is Content.Success -> listOf(current.recipe.title)
                    is Content.PlanSuccess -> current.days.flatten().map { it.title }
                    is Content.Error, Content.Configuring, is Content.Generating -> emptyList()
                }
                // История копится, иначе вторая перегенерация вернула бы самое первое блюдо.
                val previous = (state.excludedTitles + shown).distinct().takeLast(AiRecipePrompt.MAX_EXCLUDED_TITLES)
                val prompt = state.prompt.copy(planDates = state.planDates(timeZone))
                commands(AiRecipeCommand.Generate(prompt, previous))
                state {
                    copy(
                        prompt = prompt,
                        content = Content.Generating("Подготавливаем запрос…", 0f),
                        excludedTitles = previous,
                    )
                }
            }
            Ui.AddRecipeToDiaryClicked -> if (current is Content.Success && !current.isSaving) {
                val planTarget = state.planTarget
                commands(
                    if (planTarget == null) {
                        AiRecipeCommand.AddRecipeToDiary(current.recipe, state.prompt.mealType, state.dateEpochMs)
                    } else {
                        AiRecipeCommand.AddRecipeToPlan(current.recipe, planTarget)
                    },
                )
                state { copy(content = current.copy(isSaving = true)) }
            }
            is Ui.PlanDayRegenerateClicked -> if (
                current is Content.PlanSuccess && !current.isBusy && event.day in current.days.indices
            ) {
                val previous = (state.excludedTitles + current.days.flatten().map { it.title })
                    .distinct().takeLast(AiRecipePrompt.MAX_EXCLUDED_TITLES)
                commands(AiRecipeCommand.RegenerateDay(state.prompt, event.day, previous))
                state { copy(content = current.copy(regeneratingDay = event.day), excludedTitles = previous) }
            }
            is Ui.PlanMealRemoved -> if (current is Content.PlanSuccess && !current.isBusy) {
                val days = current.days.mapIndexed { day, meals ->
                    if (day == event.day) meals.filterIndexed { index, _ -> index != event.meal } else meals
                }
                state { copy(content = current.copy(days = days)) }
            }
            Ui.AddPlanToDiaryClicked -> if (current is Content.PlanSuccess && !current.isBusy) {
                val planned = current.dates.zip(current.days) { date, meals -> PlannedDay(date, meals) }
                if (planned.any { it.meals.isNotEmpty() }) {
                    commands(AiRecipeCommand.AddPlanToDiary(planned))
                    state { copy(content = current.copy(isSaving = true)) }
                }
            }
            Ui.CancelClicked, Ui.BackClicked -> when {
                current is Content.Generating -> {
                    commands(AiRecipeCommand.Cancel)
                    state { copy(content = Content.Configuring) }
                }
                current is Content.PlanSuccess && current.regeneratingDay != null -> {
                    commands(AiRecipeCommand.Cancel)
                    state { copy(content = current.copy(regeneratingDay = null)) }
                }
                current is Content.Success && current.isSaving -> Unit
                current is Content.PlanSuccess && current.isSaving -> Unit
                else -> news(AiRecipeNews.Dismiss)
            }
            is Internal.ProgressUpdated -> if (current is Content.Generating) {
                state { copy(content = Content.Generating(event.phaseText, event.progress)) }
            }
            is Internal.PlanGenerated -> if (current is Content.Generating) {
                state {
                    copy(content = Content.PlanSuccess(event.days, event.templateDays, dates = prompt.planDates))
                }
            }
            is Internal.RecipeGenerated -> if (current is Content.Generating) {
                state { copy(content = Content.Success(event.recipe, isTemplate = event.isTemplate)) }
            }
            is Internal.GenerationFailed -> if (current is Content.Generating) {
                state { copy(content = Content.Error(generationMessage(event.error))) }
            }
            is Internal.DayRegenerated -> if (
                current is Content.PlanSuccess && current.regeneratingDay == event.day
            ) {
                val days = current.days.mapIndexed { day, meals -> if (day == event.day) event.meals else meals }
                val templates = current.templateDays - (event.day + 1) +
                    listOfNotNull((event.day + 1).takeIf { event.isTemplate })
                state {
                    copy(content = current.copy(days = days, templateDays = templates.sorted(), regeneratingDay = null))
                }
            }
            is Internal.DayRegenerationFailed -> if (
                current is Content.PlanSuccess && current.regeneratingDay != null
            ) {
                state { copy(content = current.copy(regeneratingDay = null)) }
                news(AiRecipeNews.ShowSnackbar(generationMessage(event.error)))
            }
            Internal.PlanAddedToDiary -> news(AiRecipeNews.RecipeAddedSuccess)
            is Internal.PlanSaveFailed -> if (current is Content.PlanSuccess) {
                // Добавленные блюда убираются, чтобы повтор не записал их второй раз.
                state { copy(content = current.copy(days = event.remaining, isSaving = false)) }
                val message = ErrorMessageFormatter.format(
                    event.error,
                    "Добавлено не всё. Оставшиеся блюда можно добавить ещё раз",
                )
                news(AiRecipeNews.ShowSnackbar(message))
            }
            is Internal.RecipeAddedToDiary -> news(AiRecipeNews.RecipeAddedSuccess)
            Internal.RecipeAddedToPlan -> news(AiRecipeNews.RecipeAddedSuccess)
            is Internal.SaveFailed -> if (current is Content.Success) {
                state { copy(content = current.copy(isSaving = false)) }
                val message = ErrorMessageFormatter.format(event.error, "Не удалось сохранить блюдо")
                news(AiRecipeNews.ShowSnackbar(message))
            }
        }
    }

    private fun generationMessage(failure: Throwable): String {
        return when (val error = failure as? DomainError) {
            is DomainError.Unauthorized ->
                "Не удалось подтвердить вход. Попробуйте войти снова."
            is DomainError.NetworkUnavailable ->
                "Сервис генерации временно недоступен. Проверьте подключение и попробуйте ещё раз."
            is DomainError.BudgetExceededError ->
                "Указанный бюджет слишком мал для подбора блюда. Попробуйте увеличить бюджет."
            is DomainError.LimitReached ->
                "Лимит генераций на сегодня исчерпан. Попробуйте завтра."
            is DomainError.ValidationError ->
                error.reason
            is DomainError.InvalidBudgetError,
            is DomainError.Forbidden,
            is DomainError.NotFound,
            is DomainError.Conflict,
            is DomainError.ConcurrentModification,
            is DomainError.Unknown,
            null,
            -> "Не удалось сгенерировать блюдо. Попробуйте ещё раз."
        }
    }
}
