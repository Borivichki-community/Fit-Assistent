package dev.andre.nutritionist.presentation.airecipe

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.model.calorieTarget
import dev.andre.nutritionist.presentation.airecipe.AiRecipeState.Content
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Ui
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Internal
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter
import kotlinx.datetime.TimeZone
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MenuDraft
import dev.andre.nutritionist.domain.model.MenuDraftDay
import kotlinx.datetime.LocalDate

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
                loadAllowance(state.copy(prompt = state.prompt.copy(planPeriod = event.period, planDates = emptyList())))
            }
            is Ui.PlanDateToggled -> if (current == Content.Configuring && state.prompt.planPeriod != null) {
                val selected = state.planDates(timeZone)
                when {
                    // Меню без единой даты составить не из чего.
                    event.date in selected -> if (selected.size > 1) {
                        val next = state.copy(prompt = state.prompt.copy(planDates = selected - event.date))
                        state { next }
                        loadAllowance(next)
                    }
                    selected.size >= AiRecipePrompt.MAX_PLAN_DAYS ->
                        news(AiRecipeNews.ShowSnackbar("За один раз — не больше ${AiRecipePrompt.MAX_PLAN_DAYS} дней"))
                    else -> {
                        val next = state.copy(prompt = state.prompt.copy(planDates = (selected + event.date).sorted()))
                        state { next }
                        loadAllowance(next)
                    }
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
            is Ui.MealTypeSelected -> if (current == Content.Configuring) {
                val next = state.copy(prompt = state.prompt.copy(mealType = event.mealType))
                state { next }
                loadAllowance(next)
            }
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
                commands(AiRecipeCommand.Generate(prompt, previous, state.copy(prompt = prompt).generationDays(timeZone)))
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
                        AiRecipeCommand.AddRecipeToDiary(current.recipe, state.prompt.mealType, state.dateEpochMs, current.parts)
                    } else {
                        AiRecipeCommand.AddRecipeToPlan(current.recipe, planTarget, current.parts)
                    },
                )
                state { copy(content = current.copy(isSaving = true)) }
            }
            is Ui.PlanDayRegenerateClicked -> if (
                current is Content.PlanSuccess && !current.isBusy && event.day in current.days.indices
            ) {
                val previous = (state.excludedTitles + current.days.flatten().map { it.title })
                    .distinct().takeLast(AiRecipePrompt.MAX_EXCLUDED_TITLES)
                val target = current.dates.getOrNull(event.day)?.let { state.generationDay(it, timeZone) }
                commands(AiRecipeCommand.RegenerateDay(state.prompt, event.day, previous, target))
                state { copy(content = current.copy(regeneratingDay = event.day), excludedTitles = previous) }
            }
            is Ui.PlanDayShown -> if (current is Content.PlanSuccess && event.day in current.days.indices) {
                state { copy(content = current.copy(selectedDay = event.day)) }
            }
            // Прежде чем подбирать блюдо, спрашиваем, чего хочется.
            is Ui.PlanSlotGenerateClicked -> if (
                current is Content.PlanSuccess && !current.isBusy && event.day in current.days.indices
            ) {
                val calories = event.mealType.calorieTarget(state.prompt.targetCalories)
                val request = SlotRequest(event.day, event.mealType, event.replaceMeal, calories.toString())
                state { copy(content = current.copy(slotRequest = request)) }
            }
            is Ui.SlotNoteChanged -> updateSlot { it.copy(note = event.note.take(SlotRequest.MAX_NOTE)) }
            is Ui.SlotCaloriesChanged -> updateSlot { it.copy(calories = event.calories.filter(Char::isDigit).take(4)) }
            is Ui.SlotPreferenceSelected -> updateSlot {
                it.copy(preference = event.preference.takeUnless { chosen -> chosen == it.preference }.orEmpty())
            }
            Ui.SlotDismissed -> if (current is Content.PlanSuccess) {
                state { copy(content = current.copy(slotRequest = null)) }
            }
            Ui.SlotConfirmed -> if (current is Content.PlanSuccess && !current.isBusy) {
                val request = current.slotRequest ?: return
                val calories = request.caloriesValue
                if (calories == null) {
                    news(AiRecipeNews.ShowSnackbar("Укажите калории блюда: от 50 до 5000"))
                    return
                }
                val previous = (state.excludedTitles + current.days.flatten().map { it.title })
                    .distinct().takeLast(AiRecipePrompt.MAX_EXCLUDED_TITLES)
                commands(
                    AiRecipeCommand.GenerateSlot(
                        prompt = state.prompt,
                        day = request.day,
                        mealType = request.mealType,
                        replaceMeal = request.replaceMeal,
                        excludedTitles = previous,
                        note = request.note,
                        calories = calories,
                        preference = request.preference,
                        target = current.dates.getOrNull(request.day)?.let { state.generationDay(it, timeZone) },
                        planned = current.days.getOrNull(request.day).orEmpty()
                            .filterIndexed { index, _ -> index != request.replaceMeal },
                    ),
                )
                state {
                    copy(content = current.copy(slotRequest = null, regeneratingDay = request.day), excludedTitles = previous)
                }
            }
            is Internal.SlotGenerated -> if (current is Content.PlanSuccess && current.regeneratingDay == event.day) {
                val days = current.days.mapIndexed { day, meals ->
                    val replaced = event.replaceMeal
                    when {
                        day != event.day -> meals
                        replaced != null && replaced in meals.indices ->
                            meals.mapIndexed { index, meal -> if (index == replaced) event.recipe else meal }
                        else -> meals + event.recipe
                    }
                }
                keep(current.copy(days = days, regeneratingDay = null))
            }
            is Ui.PlanMealRemoved -> if (current is Content.PlanSuccess && !current.isBusy) {
                val days = current.days.mapIndexed { day, meals ->
                    if (day == event.day) meals.filterIndexed { index, _ -> index != event.meal } else meals
                }
                keep(current.copy(days = days))
            }
            Ui.Opened -> if (current == Content.Configuring) {
                if (state.prompt.planPeriod != null && state.planTarget == null && state.planDays == null) {
                    commands(AiRecipeCommand.LoadDraft)
                }
                loadAllowance(state)
            }
            is Internal.AllowanceLoaded -> state {
                copy(prompt = prompt.copy(fitted = event.fitted), autoBudgetRub = event.budgetRub, allowanceNote = event.note)
            }
            // Окно всегда начинается с пожеланий: прежнее меню открывается кнопкой.
            is Internal.DraftLoaded -> if (current == Content.Configuring) state { copy(savedMenu = event.draft) }
            Ui.SavedMenuClicked -> if (current == Content.Configuring) state.savedMenu?.let { restore(it) }
            Ui.NewMenuClicked -> if (current is Content.PlanSuccess && !current.isBusy) {
                if (state.planDays == null) commands(AiRecipeCommand.SaveDraft(null))
                state {
                    copy(
                        content = Content.Configuring,
                        prompt = prompt.copy(planDates = emptyList()),
                        savedMenu = null,
                    )
                }
            }
            Ui.AddPlanToDiaryClicked -> if (current is Content.PlanSuccess && !current.isBusy) {
                val planned = current.dates.zip(current.days) { date, meals -> PlannedDay(date, meals) }
                if (planned.any { it.meals.isNotEmpty() }) {
                    val plan = state.planDays
                    commands(
                        if (plan == null) {
                            AiRecipeCommand.AddPlanToDiary(planned)
                        } else {
                            AiRecipeCommand.AddMenuToPlan(
                                days = planned,
                                dayNumbers = planned.map { state.dayNumberOf(it.date, timeZone) },
                                planId = plan.planId,
                            )
                        },
                    )
                    state { copy(content = current.copy(isSaving = true)) }
                }
            }
            Ui.CancelClicked, Ui.BackClicked -> when {
                current is Content.PlanSuccess && current.slotRequest != null ->
                    state { copy(content = current.copy(slotRequest = null)) }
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
                val dates = state.prompt.planDates
                keep(Content.PlanSuccess(event.days, event.templateDays, dates = dates, selectedDay = dayToShow(dates)))
                if (event.days.any { it.isEmpty() }) {
                    news(AiRecipeNews.ShowSnackbar("Где норма или бюджет уже набраны, блюда не добавлялись"))
                }
            }
            is Internal.RecipeGenerated -> if (current is Content.Generating) {
                state { copy(content = Content.Success(event.recipe, isTemplate = event.isTemplate, parts = event.parts)) }
            }
            is Internal.GenerationFailed -> if (current is Content.Generating) {
                state { copy(content = Content.Error(generationMessage(event.error))) }
            }
            is Internal.DayRegenerated -> if (
                current is Content.PlanSuccess && current.regeneratingDay == event.day
            ) {
                val days = current.days.mapIndexed { day, meals ->
                    if (day == event.day) event.meals else meals
                }
                val templates = current.templateDays - (event.day + 1) +
                    listOfNotNull((event.day + 1).takeIf { event.isTemplate })
                keep(current.copy(days = days, templateDays = templates.sorted(), regeneratingDay = null))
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
                keep(current.copy(days = event.remaining, isSaving = false))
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

    /** Показывает меню и запоминает его на случай закрытия окна. */
    private fun NextBuilder<AiRecipeState, AiRecipeCommand, AiRecipeNews>.keep(menu: Content.PlanSuccess) {
        state { copy(content = menu) }
        // Черновик хранится только у меню дневника: меню плана не должно его заменять.
        if (state.planDays != null || menu.dates.size != menu.days.size) return
        val prompt = state.prompt
        val draft = MenuDraft(
            days = menu.dates.zip(menu.days) { date, meals -> MenuDraftDay(date, meals) },
            templateDays = menu.templateDays,
            targetCalories = prompt.targetCalories,
            budgetRub = prompt.targetBudgetRub,
            query = prompt.query,
            dietaryPreference = prompt.dietaryPreference,
        )
        commands(AiRecipeCommand.SaveDraft(draft.takeIf { menu.days.any { it.isNotEmpty() } }))
    }

    private fun NextBuilder<AiRecipeState, AiRecipeCommand, AiRecipeNews>.restore(draft: MenuDraft) {
        val dates = draft.days.map { it.date }
        val shown = dayToShow(dates)
        state {
            copy(
                prompt = prompt.copy(
                    targetCalories = draft.targetCalories,
                    targetBudgetRub = draft.budgetRub,
                    query = draft.query,
                    dietaryPreference = draft.dietaryPreference,
                    planDates = dates,
                ),
                content = Content.PlanSuccess(
                    days = draft.days.map { it.meals },
                    templateDays = draft.templateDays,
                    dates = dates,
                    selectedDay = shown,
                ),
            )
        }
    }

    /** Предпросмотр считается по первому из дней: его остаток человек видит до генерации. */
    private fun NextBuilder<AiRecipeState, AiRecipeCommand, AiRecipeNews>.loadAllowance(next: AiRecipeState) {
        val day = next.generationDays(timeZone).firstOrNull() ?: return
        commands(AiRecipeCommand.LoadAllowance(next.prompt, day))
    }

    private fun NextBuilder<AiRecipeState, AiRecipeCommand, AiRecipeNews>.updateSlot(
        change: (SlotRequest) -> SlotRequest,
    ) {
        val menu = state.content as? Content.PlanSuccess ?: return
        val request = menu.slotRequest ?: return
        state { copy(content = menu.copy(slotRequest = change(request))) }
    }

    /** Меню открывается на дне, с которого пришли из дневника, или на ближайшем после него. */
    private fun NextBuilder<AiRecipeState, AiRecipeCommand, AiRecipeNews>.dayToShow(dates: List<LocalDate>): Int {
        val today = state.startDate(timeZone)
        return dates.indexOfFirst { it >= today }.coerceAtLeast(0)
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
