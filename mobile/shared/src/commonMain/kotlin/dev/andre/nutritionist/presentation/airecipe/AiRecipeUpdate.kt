package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.presentation.airecipe.AiRecipeState.Content
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Ui
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Internal

class AiRecipeUpdate : DslUpdate<AiRecipeState, AiRecipeEvent, AiRecipeCommand, AiRecipeNews>() {
    override fun NextBuilder<AiRecipeState, AiRecipeCommand, AiRecipeNews>.update(event: AiRecipeEvent) {
        val current = state.content
        when (event) {
            is Ui.NutritionChanged -> if (current == Content.Configuring) {
                state { copy(prompt = prompt.copy(manualNutrition = prompt.manualNutrition + (event.field to event.value))) }
            }
            is Ui.PlanPeriodChanged -> if (current == Content.Configuring && state.prompt.planPeriod != null) {
                state { copy(prompt = prompt.copy(planPeriod = event.period)) }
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
                commands(AiRecipeCommand.Generate(state.prompt, previous))
                state { copy(content = Content.Generating("Подготавливаем запрос…", 0f), excludedTitles = previous) }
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
            Ui.CancelClicked, Ui.BackClicked -> {
                if (current is Content.Generating) {
                    commands(AiRecipeCommand.Cancel)
                    state { copy(content = Content.Configuring) }
                } else if (current !is Content.Success || !current.isSaving) {
                    news(AiRecipeNews.Dismiss)
                }
            }
            is Internal.ProgressUpdated -> if (current is Content.Generating) {
                state { copy(content = Content.Generating(event.phaseText, event.progress)) }
            }
            is Internal.PlanGenerated -> if (current is Content.Generating) {
                state { copy(content = Content.PlanSuccess(event.days, event.templateDays)) }
            }
            is Internal.RecipeGenerated -> if (current is Content.Generating) {
                state { copy(content = Content.Success(event.recipe, isTemplate = event.isTemplate)) }
            }
            is Internal.GenerationFailed -> if (current is Content.Generating) {
                val message = when (val error = event.error as? dev.andre.nutritionist.domain.error.DomainError) {
                    is dev.andre.nutritionist.domain.error.DomainError.Unauthorized ->
                        "Не удалось подтвердить вход. Попробуйте войти снова."
                    is dev.andre.nutritionist.domain.error.DomainError.NetworkUnavailable ->
                        "Сервис генерации временно недоступен. Проверьте подключение и попробуйте ещё раз."
                    is dev.andre.nutritionist.domain.error.DomainError.BudgetExceededError ->
                        "Указанный бюджет слишком мал для подбора блюда. Попробуйте увеличить бюджет."
                    is dev.andre.nutritionist.domain.error.DomainError.LimitReached ->
                        "Лимит генераций на сегодня исчерпан. Попробуйте завтра."
                    is dev.andre.nutritionist.domain.error.DomainError.ValidationError ->
                        error.reason
                    is dev.andre.nutritionist.domain.error.DomainError.InvalidBudgetError,
                    is dev.andre.nutritionist.domain.error.DomainError.Forbidden,
                    is dev.andre.nutritionist.domain.error.DomainError.NotFound,
                    is dev.andre.nutritionist.domain.error.DomainError.Conflict,
                    is dev.andre.nutritionist.domain.error.DomainError.ConcurrentModification,
                    is dev.andre.nutritionist.domain.error.DomainError.Unknown,
                    null,
                    -> "Не удалось сгенерировать блюдо. Попробуйте ещё раз."
                }
                state { copy(content = Content.Error(message)) }
            }
            is Internal.RecipeAddedToDiary -> news(AiRecipeNews.RecipeAddedSuccess)
            Internal.RecipeAddedToPlan -> news(AiRecipeNews.RecipeAddedSuccess)
            is Internal.SaveFailed -> if (current is Content.Success) {
                state { copy(content = current.copy(isSaving = false)) }
                val message = if (event.error is dev.andre.nutritionist.domain.error.DomainError.NetworkUnavailable) {
                    "Нет связи с сервером. Повторите, когда появится сеть"
                } else {
                    event.error.message ?: "Не удалось сохранить блюдо"
                }
                news(AiRecipeNews.ShowSnackbar(message))
            }
        }
    }
}
