package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.model.isCoachingPlanOf
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.findItem
import dev.andre.nutritionist.domain.model.withItem
import dev.andre.nutritionist.domain.model.withoutItem
import dev.andre.nutritionist.domain.model.calorieTarget
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import dev.andre.nutritionist.domain.model.isFreeToCopy
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter

/** Тренерские рационы длятся от 1 до 30 дней: больший срок сервер не примет. */
private const val MAX_PLAN_DAYS = 30
private const val OFFLINE_MESSAGE = "Нет сети: показаны сохранённые планы"
private const val OFFLINE_EMPTY_MESSAGE = "Нет сети: новый план сохранится на устройстве и отправится позже"
private const val PLAN_UNAVAILABLE_MESSAGE = "План недоступен: автор его не опубликовал или нет сети"
private const val NOT_SAVED_OFFLINE_MESSAGE = "Нет сети: изменение не сохранено"
private const val SAVED_OFFLINE_MESSAGE = "Сохранено на устройстве, отправится при появлении сети"

class MealPlansUpdate : DslUpdate<MealPlansState, MealPlansEvent, MealPlansCommand, MealPlansNews>() {

    override fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.update(event: MealPlansEvent) {
        when (event) {
            is MealPlansEvent.Ui -> onUi(event)
            is MealPlansEvent.Internal -> onInternal(event)
        }
    }

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.onUi(event: MealPlansEvent.Ui) {
        when (event) {
            is MealPlansEvent.Ui.Load -> {
                state {
                    copy(
                        currentUserId = event.userId,
                        isCoach = event.isCoach,
                        clientPlansOnly = event.clientPlansOnly,
                        clientId = event.clientId,
                        initialPlanId = event.initialPlanId,
                        content = if (content == MealPlansState.Content.Loaded) content else MealPlansState.Content.Loading,
                    )
                }
                commands(MealPlansCommand.LoadAll(event.userId, state.searchQuery.trim(), event.initialPlanId, event.clientPlansOnly))
            }

            MealPlansEvent.Ui.Retry -> {
                state { copy(content = MealPlansState.Content.Loading) }
                commands(loadAll())
            }

            MealPlansEvent.Ui.SearchClicked -> commands(loadAll())

            is MealPlansEvent.Ui.TitleChanged -> state { copy(titleInput = event.value) }
            is MealPlansEvent.Ui.DescriptionChanged -> state { copy(descriptionInput = event.value) }
            is MealPlansEvent.Ui.DurationDaysSelected -> state { copy(durationDays = event.days.coerceIn(1, MAX_PLAN_DAYS)) }
            is MealPlansEvent.Ui.AccessModeSelected -> {
                val allowed = when {
                    state.clientPlansOnly -> AccessMode.COACH_ASSIGNED
                    !state.isCoach -> AccessMode.FREE
                    // Планы для клиентов создаются в разделе «Клиенты».
                    event.mode == AccessMode.COACH_ASSIGNED -> return
                    else -> event.mode
                }
                state { copy(accessMode = allowed) }
            }

            is MealPlansEvent.Ui.PriceRubChanged -> {
                state { copy(priceRubInput = event.value.filter(Char::isDigit).take(6)) }
            }

            is MealPlansEvent.Ui.SearchQueryChanged -> state { copy(searchQuery = event.value) }

            MealPlansEvent.Ui.SearchToggled -> {
                val isClosing = state.isSearchOpen
                val hadQuery = state.searchQuery.isNotBlank()
                state { copy(isSearchOpen = !isSearchOpen, searchQuery = "") }
                if (isClosing && hadQuery) commands(loadAll())
            }

            is MealPlansEvent.Ui.CopyPlanClicked -> {
                val plan = state.plans.firstOrNull { it.id == event.planId } ?: return
                if (state.isSubmitting || state.isOwn(plan) || !plan.isFreeToCopy) return
                val hadQuery = state.searchQuery.isNotBlank()
                state { copy(isSubmitting = true, sheet = null, isSearchOpen = false, searchQuery = "") }
                commands(MealPlansCommand.CopyPlan(state.currentUserId, state.isCoach, plan.id))
                if (hadQuery) commands(loadAll())
            }

            is MealPlansEvent.Ui.PlanSelected -> {
                if (state.plans.none { it.id == event.planId }) return
                val hadQuery = state.searchQuery.isNotBlank()
                state {
                    copy(
                        selectedPlanId = event.planId,
                        selectedDay = 1,
                        sheet = null,
                        removedItem = null,
                        isSearchOpen = false,
                        searchQuery = "",
                    )
                }
                commands(MealPlansCommand.LoadPlanDetails(event.planId))
                // Список был отфильтрован запросом: после выбора он снова нужен целиком.
                if (hadQuery) commands(loadAll())
            }

            is MealPlansEvent.Ui.DaySelected -> {
                val duration = state.selectedPlan?.durationDays ?: return
                state { copy(selectedDay = event.day.coerceIn(1, duration), removedItem = null) }
            }

            is MealPlansEvent.Ui.SlotToggled -> state {
                val collapsed = if (event.slot in collapsedSlots) collapsedSlots - event.slot else collapsedSlots + event.slot
                copy(collapsedSlots = collapsed)
            }

            MealPlansEvent.Ui.NewPlanClicked -> state {
                copy(
                    sheet = MealPlansSheet.Create,
                    titleInput = "",
                    descriptionInput = "",
                    accessMode = if (clientPlansOnly) AccessMode.COACH_ASSIGNED else AccessMode.FREE,
                )
            }

            MealPlansEvent.Ui.EditClicked -> {
                val plan = ownSelectedPlan() ?: return
                state {
                    copy(
                        sheet = MealPlansSheet.Edit,
                        titleInput = plan.title,
                        descriptionInput = plan.description.orEmpty(),
                    )
                }
            }

            MealPlansEvent.Ui.EditSaved -> {
                val plan = ownSelectedPlan() ?: return
                val title = state.titleInput.trim()
                if (title.isEmpty()) {
                    news(MealPlansNews.ShowSnackbar("Введите название плана"))
                    return
                }
                save(plan.copy(title = title, description = state.descriptionInput.trim().ifEmpty { null }), "План обновлён")
            }

            MealPlansEvent.Ui.MenuClicked -> if (state.selectedPlan != null) state { copy(sheet = MealPlansSheet.Menu) }

            MealPlansEvent.Ui.SettingsClicked -> {
                val plan = ownSelectedPlan() ?: return
                state {
                    copy(
                        sheet = MealPlansSheet.Settings,
                        accessMode = plan.accessMode,
                        priceRubInput = (plan.price.amountMinor / 100L).takeIf { it > 0L }?.toString() ?: priceRubInput,
                    )
                }
            }

            MealPlansEvent.Ui.SettingsSaved -> {
                val plan = ownSelectedPlan() ?: return
                val priceMinor = priceMinor() ?: return
                save(
                    plan.copy(accessMode = state.accessMode, price = Money.fromMinor(priceMinor)),
                    "Настройки плана сохранены",
                )
            }

            MealPlansEvent.Ui.SheetDismissed -> state { copy(sheet = null) }

            MealPlansEvent.Ui.CreatePlanClicked -> {
                val title = state.titleInput.trim()
                if (title.isEmpty()) {
                    news(MealPlansNews.ShowSnackbar("Введите название меню"))
                    return
                }
                if (state.isSubmitting) return
                val priceMinor = priceMinor() ?: return
                state { copy(isSubmitting = true) }
                commands(
                    MealPlansCommand.CreatePlan(
                        authorId = state.currentUserId,
                        isCoach = state.isCoach,
                        title = title,
                        description = state.descriptionInput.trim(),
                        durationDays = state.durationDays,
                        accessMode = state.accessMode,
                        priceMinor = priceMinor,
                        visibility = state.visibility,
                        clientId = state.clientId,
                    ),
                )
            }

            is MealPlansEvent.Ui.AddDishClicked -> {
                if (ownSelectedPlan() == null) return
                state { copy(sheet = MealPlansSheet.AddDish(event.slot)) }
            }

            is MealPlansEvent.Ui.SlotAddClicked -> {
                if (ownSelectedPlan() == null) return
                // Из кабинета тренера каталог недоступен: там остаётся поиск рецептов внутри экрана.
                val sheet = if (state.clientPlansOnly) {
                    MealPlansSheet.AddDish(event.slot)
                } else {
                    MealPlansSheet.AddOptions(event.slot)
                }
                state { copy(sheet = sheet) }
            }

            is MealPlansEvent.Ui.AddFromCatalogClicked -> {
                val placement = pendingPlacement() ?: return
                state { copy(sheet = null, collapsedSlots = collapsedSlots - placement.meal) }
                news(MealPlansNews.NavigateToCatalog(placement, event.tab))
            }

            MealPlansEvent.Ui.GenerateDaysClicked -> {
                val plan = ownSelectedPlan() ?: return
                // В кабинете тренера генератора нет: там «+» добавляет рецепт, как раньше.
                if (state.clientPlansOnly) {
                    state { copy(sheet = MealPlansSheet.AddDish(MealType.BREAKFAST)) }
                    return
                }
                news(
                    MealPlansNews.NavigateToPlanGenerator(
                        planId = plan.id,
                        dayNumber = state.selectedDay.coerceIn(1, plan.durationDays.coerceAtLeast(1)),
                        durationDays = plan.durationDays.coerceAtLeast(1),
                        targetCalories = state.targets.calories,
                    ),
                )
            }

            MealPlansEvent.Ui.AddWithAiClicked -> {
                val placement = pendingPlacement() ?: return
                val calories = placement.meal.calorieTarget(state.targets.calories)
                state { copy(sheet = null, collapsedSlots = collapsedSlots - placement.meal) }
                news(MealPlansNews.NavigateToAiGenerator(placement, calories))
            }

            MealPlansEvent.Ui.Refresh -> if (state.content == MealPlansState.Content.Loaded) commands(loadAll())

            is MealPlansEvent.Ui.DishPicked -> {
                val plan = ownSelectedPlan() ?: return
                val slot = (state.sheet as? MealPlansSheet.AddDish)?.slot ?: return
                val recipe = state.recipes.firstOrNull { it.id == event.recipeId } ?: return
                if (state.isSubmitting) return
                state { copy(isSubmitting = true, sheet = null, collapsedSlots = collapsedSlots - slot) }
                commands(MealPlansCommand.AddDish(state.currentUserId, plan.id, state.selectedDay, slot, recipe))
            }

            is MealPlansEvent.Ui.ItemRemoveClicked -> {
                val plan = ownSelectedPlan() ?: return
                val item = plan.findItem(event.itemId) ?: return
                if (state.isSubmitting) return
                val updated = plan.withoutItem(item.id)
                state {
                    copy(
                        isSubmitting = true,
                        removedItem = item,
                        plans = plans.replace(updated),
                        unsavedEdit = PlanEditBackup(plan, itemExtras),
                    )
                }
                commands(MealPlansCommand.UpdatePlan(updated, message = null))
                news(MealPlansNews.ShowUndoRemove("«${item.nameSnapshot}» удалено из плана", "Вернуть"))
            }

            MealPlansEvent.Ui.UndoRemoveClicked -> {
                val plan = ownSelectedPlan() ?: return
                val item = state.removedItem?.takeIf { it.planId == plan.id } ?: return
                val updated = plan.withItem(item)
                state {
                    copy(
                        isSubmitting = true,
                        removedItem = null,
                        plans = plans.replace(updated),
                        unsavedEdit = PlanEditBackup(plan, itemExtras),
                    )
                }
                commands(MealPlansCommand.UpdatePlan(updated, "Блюдо возвращено"))
            }

            is MealPlansEvent.Ui.ItemScaled -> scale(event.itemId, event.portionsDelta)

            is MealPlansEvent.Ui.FavoriteClicked -> {
                val item = state.selectedPlan?.findItem(event.itemId) ?: return
                commands(MealPlansCommand.ToggleFavorite(item))
            }

            is MealPlansEvent.Ui.PublishPlanClicked -> setVisibility(
                event.planId,
                ContentVisibility.PUBLIC,
                "Меню опубликовано в общий доступ",
            )

            is MealPlansEvent.Ui.UnpublishPlanClicked -> setVisibility(
                event.planId,
                ContentVisibility.PRIVATE,
                "Меню снято с публикации",
            )

            is MealPlansEvent.Ui.SetActiveClicked -> {
                if (state.clientPlansOnly) return
                state { copy(sheet = null) }
                // Повторное нажатие на активном плане убирает его из дневника.
                commands(MealPlansCommand.SetPlanShown(event.planId, event.planId !in state.activePlanIds))
            }

            is MealPlansEvent.Ui.DeleteClicked -> {
                val plan = state.plans.firstOrNull { it.id == event.planId } ?: return
                if (state.isOwn(plan)) state { copy(sheet = MealPlansSheet.ConfirmDelete(plan.id)) }
            }

            MealPlansEvent.Ui.DeleteConfirmed -> {
                val planId = (state.sheet as? MealPlansSheet.ConfirmDelete)?.planId ?: return
                if (state.isSubmitting) return
                state { copy(isSubmitting = true, sheet = null) }
                commands(MealPlansCommand.DeletePlan(planId))
            }

            is MealPlansEvent.Ui.SubscribeToPlanClicked -> {
                if (state.isSubmitting) return
                state { copy(isSubmitting = true, sheet = null) }
                commands(MealPlansCommand.SubscribeToPlan(state.currentUserId, event.planId))
            }

            is MealPlansEvent.Ui.ApplyToDatesClicked -> {
                if (state.clientPlansOnly) return
                val plan = state.plans.firstOrNull { it.id == event.planId } ?: return
                if (plan.days.all { it.items.isEmpty() }) return
                state { copy(sheet = MealPlansSheet.ApplyDates(plan.id)) }
            }

            is MealPlansEvent.Ui.ApplyDateToggled -> chooseApplyDate(event.date, canRemove = true)

            is MealPlansEvent.Ui.ApplyDatePicked -> chooseApplyDate(
                date = Instant.fromEpochMilliseconds(event.utcEpochMs).toLocalDateTime(TimeZone.UTC).date,
                canRemove = false,
            )

            MealPlansEvent.Ui.ApplyDatesConfirmed -> {
                val sheet = state.sheet as? MealPlansSheet.ApplyDates ?: return
                val plan = state.plans.firstOrNull { it.id == sheet.planId } ?: return
                if (sheet.dates.isEmpty() || state.isSubmitting) return
                state { copy(isSubmitting = true, sheet = null) }
                commands(MealPlansCommand.ApplyPlanToDates(plan, sheet.dates.sorted()))
            }

            is MealPlansEvent.Ui.PublishRecipeClicked -> submit(MealPlansCommand.PublishRecipe(event.recipeId))

            is MealPlansEvent.Ui.ForkRecipeClicked -> submit(MealPlansCommand.ForkRecipe(event.recipeId))

            is MealPlansEvent.Ui.LogRecipeToDiaryClicked -> {
                val recipe = state.recipes.firstOrNull { it.id == event.recipeId } ?: return
                submit(MealPlansCommand.LogRecipeToDiary(recipe))
            }

            MealPlansEvent.Ui.AddSharedClicked -> if (state.clientId != null) {
                state { copy(sheet = MealPlansSheet.SharedPlans) }
            }

            is MealPlansEvent.Ui.SharedPlanPicked -> {
                val client = state.clientId ?: return
                if (state.isSubmitting || state.sharedPlans.none { it.id == event.planId }) return
                state { copy(isSubmitting = true, sheet = null) }
                commands(MealPlansCommand.CopyToClient(event.planId, client))
            }

            MealPlansEvent.Ui.CreateQuickRecipeClicked -> {
                if (state.isSubmitting) return
                state { copy(isSubmitting = true) }
                commands(MealPlansCommand.CreateQuickRecipe(state.currentUserId, state.isCoach))
            }
        }
    }

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.onInternal(
        event: MealPlansEvent.Internal,
    ) {
        when (event) {
            is MealPlansEvent.Internal.DataLoaded -> {
                val snapshot = event.snapshot
                if (snapshot.isInitialPlanMissing) {
                    news(MealPlansNews.ShowSnackbar(PLAN_UNAVAILABLE_MESSAGE))
                } else if (snapshot.isFromCache) {
                    val message = if (snapshot.plans.isEmpty()) OFFLINE_EMPTY_MESSAGE else OFFLINE_MESSAGE
                    news(MealPlansNews.ShowSnackbar(message))
                }
                val initial = snapshot.initialPlan
                val loadedPlans = if (initial == null) snapshot.plans else snapshot.plans.replaceOrAppend(initial)
                val coaching = loadedPlans.filter { it.isCoachingPlanOf(state.currentUserId) }
                val plans = if (state.clientPlansOnly) {
                    coaching.filter { it.clientId == state.clientId }
                } else {
                    loadedPlans - coaching.toSet()
                }
                val shared = if (state.clientId == null) emptyList() else coaching.filter { it.clientId == null }
                val ids = plans.map { it.id }.toSet()
                val selected = state.selectedPlanId?.takeIf { it in ids }
                    ?: state.initialPlanId?.takeIf { it in ids }
                    ?: snapshot.activePlanIds.firstOrNull { it in ids }
                    ?: plans.firstOrNull { it.authorId == state.currentUserId }?.id
                state {
                    copy(
                        plans = plans,
                        sharedPlans = shared,
                        selectedPlanId = selected,
                        activePlanIds = snapshot.activePlanIds,
                        recipes = snapshot.recipes,
                        targets = snapshot.targets,
                        favoriteIds = snapshot.favoriteIds,
                        isSubmitting = false,
                        content = MealPlansState.Content.Loaded,
                    )
                }
                if (selected != null) commands(MealPlansCommand.LoadPlanDetails(selected))
            }

            is MealPlansEvent.Internal.LoadFailed -> {
                state {
                    copy(
                        isSubmitting = false,
                        content = MealPlansState.Content.Error(
                            ErrorMessageFormatter.format(event.error, "Не удалось загрузить планы и рецепты"),
                        ),
                    )
                }
            }

            is MealPlansEvent.Internal.PlanSaved -> {
                val isNew = state.plans.none { it.id == event.plan.id }
                state {
                    copy(
                        plans = if (isNew) listOf(event.plan) + plans else plans.replace(event.plan),
                        unsavedEdit = null,
                        selectedPlanId = if (isNew) event.plan.id else selectedPlanId,
                        selectedDay = if (isNew) 1 else selectedDay,
                        itemExtras = itemExtras + event.extras,
                        sheet = if (sheet is MealPlansSheet.AddDish) sheet else null,
                        isSubmitting = false,
                        content = MealPlansState.Content.Loaded,
                    )
                }
                val message = if (event.plan.isPendingSync) SAVED_OFFLINE_MESSAGE else event.message
                message?.let { news(MealPlansNews.ShowSnackbar(it)) }
            }

            is MealPlansEvent.Internal.PlanDetailsLoaded -> {
                if (state.clientPlansOnly && state.plans.none { it.id == event.plan.id }) return
                state {
                    copy(
                        plans = plans.replaceOrAppend(event.plan),
                        itemExtras = itemExtras + event.extras,
                    )
                }
            }

            is MealPlansEvent.Internal.PlanDeleted -> {
                val remaining = state.plans.filterNot { it.id == event.planId }
                val next = if (state.selectedPlanId == event.planId) {
                    remaining.firstOrNull { it.authorId == state.currentUserId }?.id
                } else {
                    state.selectedPlanId
                }
                state { copy(plans = remaining, selectedPlanId = next, selectedDay = 1, isSubmitting = false) }
                next?.let { commands(MealPlansCommand.LoadPlanDetails(it)) }
                news(MealPlansNews.ShowSnackbar("План удалён"))
            }

            is MealPlansEvent.Internal.PlanShownChanged -> {
                state {
                    val others = activePlanIds - event.planId
                    copy(activePlanIds = if (event.isShown) others + event.planId else others)
                }
                news(
                    MealPlansNews.ShowSnackbar(
                        if (event.isShown) "План показан в дневнике" else "План убран из дневника",
                    ),
                )
            }

            is MealPlansEvent.Internal.FavoriteChanged -> {
                state {
                    copy(favoriteIds = if (event.isFavorite) favoriteIds + event.sourceId else favoriteIds - event.sourceId)
                }
                news(
                    MealPlansNews.ShowSnackbar(
                        if (event.isFavorite) "Добавлено в избранное" else "Удалено из избранного",
                    ),
                )
            }

            is MealPlansEvent.Internal.RecipeUpdated -> {
                val updated = listOf(event.recipe) + state.recipes.filterNot { it.id == event.recipe.id }
                state { copy(isSubmitting = false, recipes = updated) }
                news(MealPlansNews.ShowSnackbar(event.message))
            }

            is MealPlansEvent.Internal.ActionSucceeded -> {
                state { copy(isSubmitting = false) }
                news(MealPlansNews.ShowSnackbar(event.message))
            }

            is MealPlansEvent.Internal.ActionFailed -> {
                val backup = state.unsavedEdit
                state {
                    if (backup == null) {
                        copy(isSubmitting = false)
                    } else {
                        copy(
                            isSubmitting = false,
                            plans = plans.replace(backup.plan),
                            itemExtras = backup.itemExtras,
                            removedItem = null,
                            unsavedEdit = null,
                        )
                    }
                }
                val message = if (event.error is DomainError.NetworkUnavailable) {
                    NOT_SAVED_OFFLINE_MESSAGE
                } else {
                    ErrorMessageFormatter.format(event.error, "Операция завершилась с ошибкой")
                }
                news(MealPlansNews.ShowSnackbar(message))
            }
        }
    }

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.loadAll(): MealPlansCommand.LoadAll =
        MealPlansCommand.LoadAll(state.currentUserId, state.searchQuery.trim(), state.initialPlanId, state.clientPlansOnly)

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.ownSelectedPlan(): MealPlanTemplate? =
        state.selectedPlan?.takeIf { state.isOwn(it) }

    /** У многодневного плана дата одна — первый день, у однодневного можно отметить несколько. */
    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.chooseApplyDate(
        date: LocalDate,
        canRemove: Boolean,
    ) {
        val sheet = state.sheet as? MealPlansSheet.ApplyDates ?: return
        val plan = state.plans.firstOrNull { it.id == sheet.planId } ?: return
        val isSingleStart = plan.durationDays > 1
        val dates = when {
            date in sheet.dates && canRemove -> sheet.dates - date
            isSingleStart -> setOf(date)
            else -> sheet.dates + date
        }
        state { copy(sheet = sheet.copy(dates = dates)) }
    }

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.pendingPlacement(): MealPlanPlacement? {
        val slot = (state.sheet as? MealPlansSheet.AddOptions)?.slot ?: return null
        val plan = ownSelectedPlan() ?: return null
        return MealPlanPlacement(plans = setOf(plan.id), meal = slot, dayNumber = state.selectedDay)
    }

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.priceMinor(): Long? {
        if (state.accessMode != AccessMode.PAID) return 0L
        val minor = (state.priceRubInput.toLongOrNull() ?: 0L) * 100L
        if (minor <= 0L) {
            news(MealPlansNews.ShowSnackbar("Укажите цену больше 0 ₽"))
            return null
        }
        return minor
    }

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.save(
        plan: MealPlanTemplate,
        message: String,
    ) {
        if (state.isSubmitting) return
        state { copy(isSubmitting = true) }
        commands(MealPlansCommand.UpdatePlan(plan, message))
    }

    /** Пока действие выполняется, повторное нажатие его не повторяет. */
    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.submit(command: MealPlansCommand) {
        if (state.isSubmitting) return
        state { copy(isSubmitting = true) }
        commands(command)
    }

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.setVisibility(
        planId: MealPlanTemplateId,
        visibility: ContentVisibility,
        message: String,
    ) {
        val plan = state.plans.firstOrNull { it.id == planId }?.takeIf { state.isOwn(it) } ?: return
        save(plan.copy(visibility = visibility), message)
    }

    private fun NextBuilder<MealPlansState, MealPlansCommand, MealPlansNews>.scale(
        itemId: MealPlanItemId,
        portionsDelta: Double,
    ) {
        val plan = ownSelectedPlan() ?: return
        val item = plan.findItem(itemId) ?: return
        val portion = state.itemExtras[itemId]?.portionWeightGrams?.takeIf { it > 0.0 } ?: return
        val newWeight = item.weightGrams + portion * portionsDelta
        // Меньше половины порции не опускаемся: для удаления есть отдельное действие.
        if (state.isSubmitting || newWeight < portion * MIN_PORTIONS - WEIGHT_TOLERANCE || item.weightGrams <= 0.0) return
        val factor = newWeight / item.weightGrams
        val scaled = item.copy(
            weightGrams = newWeight,
            nutrition = item.nutrition * factor,
            estimatedCost = item.estimatedCost?.let { it * factor },
        )
        val extras = state.itemExtras.getValue(itemId)
        val scaledExtras = extras.copy(cost = extras.cost?.let { it * factor })
        val updated = plan.withItem(scaled)
        state {
            copy(
                isSubmitting = true,
                plans = plans.replace(updated),
                itemExtras = itemExtras + (itemId to scaledExtras),
                unsavedEdit = PlanEditBackup(plan, itemExtras),
            )
        }
        commands(MealPlansCommand.UpdatePlan(updated, message = null))
    }

    private fun List<MealPlanTemplate>.replace(plan: MealPlanTemplate): List<MealPlanTemplate> =
        map { if (it.id == plan.id) plan else it }

    private fun List<MealPlanTemplate>.replaceOrAppend(plan: MealPlanTemplate): List<MealPlanTemplate> =
        if (any { it.id == plan.id }) replace(plan) else this + plan

    private companion object {
        const val MIN_PORTIONS = 0.5
        const val WEIGHT_TOLERANCE = 0.001
    }
}
