package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.calculator.PieceSteps
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.presentation.mappers.DailyNutritionUiMapper.toUiModel
import dev.andre.nutritionist.presentation.mappers.MealRecordUiMapper.toUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import kotlinx.datetime.TimeZone
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.datesNeeded
import dev.andre.nutritionist.domain.model.isMultiDay
import dev.andre.nutritionist.domain.model.isRepeatable
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime

private const val MAX_REPEAT_DATES = 31

private val MealPlanTemplate.dateLimit: Int
    get() = if (isRepeatable) MAX_REPEAT_DATES else datesNeeded

class DiaryUpdate(
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
) : DslUpdate<DiaryState, DiaryEvent, DiaryCommand, DiaryNews>() {

    override fun NextBuilder<DiaryState, DiaryCommand, DiaryNews>.update(event: DiaryEvent) {
        when (event) {
            is DiaryEvent.Ui.DateSelected -> {
                val effectiveUserId = event.userId ?: state.currentUserId
                state {
                    copy(
                        selectedDateEpochMs = event.dateEpochMs,
                        currentUserId = effectiveUserId,
                        content = DiaryState.Content.Loading,
                    )
                }
                commands(
                    DiaryCommand.ObserveDate(dateEpochMs = event.dateEpochMs, userId = effectiveUserId),
                    DiaryCommand.ObserveFavorites,
                    DiaryCommand.ObservePlans(effectiveUserId),
                )
            }

            DiaryEvent.Ui.PreviousWeekClicked -> {
                val currentEpochMs = state.selectedDateEpochMs
                if (currentEpochMs > 0L) {
                    val shiftedEpochMs = DateFormatter.shiftDaysEpochMs(currentEpochMs, -DAYS_IN_WEEK, timeZone)
                    val userId = state.currentUserId
                    state {
                        copy(
                            selectedDateEpochMs = shiftedEpochMs,
                            content = DiaryState.Content.Loading,
                        )
                    }
                    commands(DiaryCommand.ObserveDate(dateEpochMs = shiftedEpochMs, userId = userId))
                }
            }

            DiaryEvent.Ui.NextWeekClicked -> {
                val currentEpochMs = state.selectedDateEpochMs
                if (currentEpochMs > 0L) {
                    val shiftedEpochMs = DateFormatter.shiftDaysEpochMs(currentEpochMs, DAYS_IN_WEEK, timeZone)
                    val userId = state.currentUserId
                    state {
                        copy(
                            selectedDateEpochMs = shiftedEpochMs,
                            content = DiaryState.Content.Loading,
                        )
                    }
                    commands(DiaryCommand.ObserveDate(dateEpochMs = shiftedEpochMs, userId = userId))
                }
            }

            DiaryEvent.Ui.Retry -> {
                val currentEpochMs = state.selectedDateEpochMs
                if (currentEpochMs > 0L) {
                    val userId = state.currentUserId
                    state { copy(content = DiaryState.Content.Loading) }
                    commands(DiaryCommand.ObserveDate(dateEpochMs = currentEpochMs, userId = userId))
                }
            }

            DiaryEvent.Ui.PlanPickerOpened -> state { copy(isPlanPickerOpen = true) }

            DiaryEvent.Ui.PlanPickerClosed -> state { copy(isPlanPickerOpen = false) }

            is DiaryEvent.Ui.PlanShown -> {
                state { copy(isPlanPickerOpen = false) }
                commands(DiaryCommand.SetPlanShown(event.planId, isShown = true))
                // Выбранный план на несколько дней сразу спрашивает, на какие даты его добавить.
                val chosen = state.hiddenPlans.firstOrNull { it.id == event.planId && it.isMultiDay }
                if (chosen != null && !state.isApplyingPlan && state.selectedDateEpochMs > 0L) {
                    val epochMs = state.selectedDateEpochMs
                    val day = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date
                    state { copy(planCalendar = DiaryState.PlanCalendar(chosen, setOf(day), epochMs)) }
                }
            }

            is DiaryEvent.Ui.PlanHidden -> commands(DiaryCommand.SetPlanShown(event.planId, isShown = false))

            is DiaryEvent.Internal.PlansLoaded -> state { copy(shownPlans = event.shown, hiddenPlans = event.hidden) }

            is DiaryEvent.Ui.PlanChipClicked -> {
                val plan = state.shownPlans.firstOrNull { it.id == event.planId } ?: return
                if (state.isApplyingPlan || state.selectedDateEpochMs <= 0L) return
                val day = Instant.fromEpochMilliseconds(state.selectedDateEpochMs).toLocalDateTime(timeZone).date
                if (!plan.isMultiDay) {
                    state { copy(isApplyingPlan = true) }
                    commands(DiaryCommand.ApplyPlan(plan, listOf(day)))
                } else {
                    val month = state.selectedDateEpochMs
                    state { copy(planCalendar = DiaryState.PlanCalendar(plan, setOf(day), month)) }
                }
            }

            is DiaryEvent.Ui.PlanDateToggled -> {
                val calendar = state.planCalendar ?: return
                val selected = when {
                    event.date in calendar.selected -> calendar.selected - event.date
                    calendar.selected.size < calendar.plan.dateLimit -> calendar.selected + event.date
                    // Дат не больше, чем дней в плане: лишнюю сначала нужно снять.
                    else -> return
                }
                state { copy(planCalendar = calendar.copy(selected = selected)) }
            }

            is DiaryEvent.Ui.PlanMonthShifted -> {
                val calendar = state.planCalendar ?: return
                val month = DateFormatter.shiftMonthsEpochMs(calendar.monthEpochMs, event.months, timeZone)
                state { copy(planCalendar = calendar.copy(monthEpochMs = month)) }
            }

            DiaryEvent.Ui.PlanDatesConfirmed -> {
                val calendar = state.planCalendar ?: return
                val isComplete = if (calendar.plan.isRepeatable) {
                    calendar.selected.isNotEmpty()
                } else {
                    calendar.selected.size == calendar.plan.datesNeeded
                }
                if (!isComplete || state.isApplyingPlan) return
                state { copy(planCalendar = null, isApplyingPlan = true) }
                commands(DiaryCommand.ApplyPlan(calendar.plan, calendar.selected.sorted()))
            }

            DiaryEvent.Ui.PlanCalendarDismissed -> state { copy(planCalendar = null) }

            is DiaryEvent.Internal.PlanApplied -> {
                state { copy(isApplyingPlan = false) }
                val where = if (event.days > 1) " на ${event.days} дн." else ""
                news(
                    DiaryNews.ShowUndoPlan(
                        message = "План «${event.title}» добавлен$where: блюд ${event.records.size}",
                        records = event.records,
                    ),
                )
            }

            is DiaryEvent.Internal.PlanApplyFailed -> {
                state { copy(isApplyingPlan = false) }
                news(DiaryNews.ShowSnackbar(ErrorMessageFormatter.format(event.error, "Не удалось добавить план")))
            }

            is DiaryEvent.Ui.UndoPlanApply -> commands(DiaryCommand.RemoveApplied(event.records))

            is DiaryEvent.Ui.ToggleMealSection -> {
                val currentExpanded = state.expandedMeals
                val updated = if (currentExpanded.contains(event.mealType)) {
                    currentExpanded - event.mealType
                } else {
                    currentExpanded + event.mealType
                }
                state { copy(expandedMeals = updated) }
            }

            is DiaryEvent.Ui.DeleteRecord -> {
                commands(DiaryCommand.DeleteRecord(event.id))
            }

            DiaryEvent.Ui.UndoDeleteRecord -> {
                val record = state.lastDeletedRecord ?: return
                state { copy(lastDeletedRecord = null) }
                commands(DiaryCommand.RestoreRecord(record))
            }

            is DiaryEvent.Ui.ShowExternalDeletedRecord -> {
                state { copy(lastDeletedRecord = event.record) }
                news(
                    DiaryNews.ShowUndoDeleteRecord(
                        message = "Блюдо «${event.record.nameSnapshot}» удалено",
                        record = event.record,
                    ),
                )
            }

            is DiaryEvent.Ui.ToggleFavorite -> {
                commands(DiaryCommand.ToggleFavorite(event.id))
            }

            is DiaryEvent.Ui.ScaleRecord -> {
                val entry = state.items.firstOrNull { it.id == event.recordId && it.canScalePortions } ?: return
                val portionWeight = entry.portionWeight
                // Штуки меняются по одной, а не по половине.
                val delta = if (entry.isCountedInPieces && portionWeight != null) {
                    val pieces = entry.weightGrams / portionWeight
                    PieceSteps.next(pieces, isUp = event.delta > 0) - pieces
                } else {
                    event.delta
                }
                commands(DiaryCommand.ScaleRecord(event.recordId, delta, portionWeight))
            }

            is DiaryEvent.Ui.MoveRecordToMeal -> {
                val current = state.items.firstOrNull { it.id == event.recordId }
                if (current == null || current.mealType == event.targetMealType) return
                state { copy(expandedMeals = expandedMeals + event.targetMealType) }
                commands(
                    DiaryCommand.MoveRecordToMeal(
                        recordId = event.recordId,
                        targetMealType = event.targetMealType,
                    ),
                )
            }

            DiaryEvent.Ui.CopyDayClicked -> {
                if (state.items.isEmpty()) {
                    news(DiaryNews.ShowSnackbar("В этом дне пока нет блюд"))
                } else {
                    state { copy(isCopyDayOpen = true) }
                }
            }

            DiaryEvent.Ui.CopyDayDismissed -> state { copy(isCopyDayOpen = false) }

            is DiaryEvent.Ui.CopyDayConfirmed -> {
                val title = event.title.trim()
                if (!state.isCopyDayOpen || title.isEmpty()) return
                state { copy(isCopyDayOpen = false) }
                commands(DiaryCommand.CopyDayToPlan(state.selectedDateEpochMs, state.currentUserId, title))
            }

            is DiaryEvent.Internal.DayCopied -> {
                val note = if (event.skipped > 0) ". Записей без карточки пропущено: ${event.skipped}" else ""
                news(DiaryNews.ShowSnackbar("План «${event.title}» сохранён в «Моих планах»$note"))
            }

            is DiaryEvent.Internal.DayCopyFailed -> news(DiaryNews.ShowSnackbar(event.reason))

            DiaryEvent.Ui.ManualSyncClicked -> {
                commands(DiaryCommand.SyncPending)
            }

            is DiaryEvent.Internal.RecordsLoaded -> {
                // Каждая карточка запрашивается один раз за жизнь экрана.
                val unknown = event.missingProductCards.filterNot { it in state.requestedProductCards }
                if (unknown.isNotEmpty()) {
                    state { copy(requestedProductCards = requestedProductCards + unknown) }
                    commands(DiaryCommand.KeepProductCards(unknown))
                }
                val unopened = event.missingRecipeCards.filterNot { it in state.requestedRecipeCards }
                if (unopened.isNotEmpty()) {
                    state { copy(requestedRecipeCards = requestedRecipeCards + unopened) }
                    commands(DiaryCommand.KeepRecipeCards(unopened))
                }
                val unpriced = event.unpricedRecords.filterNot { it in state.requestedPrices }
                if (unpriced.isNotEmpty()) {
                    state { copy(requestedPrices = requestedPrices + unpriced) }
                    commands(DiaryCommand.PriceRecords(unpriced))
                }
                val uiItems = event.records.map {
                    it.toUiModel(
                        targetCalories = event.targetCalories,
                        timeZone = timeZone,
                        recipePortionWeight = it.sourceId?.let { id -> event.recipePortionWeights[RecipeId(id)] },
                        productPieceWeight = it.sourceId?.let { id -> event.productPieceWeights[id] },
                    ).withFavoriteFlag(
                        favoriteProductIds = state.favoriteProductIds,
                        favoriteRecipeIds = state.favoriteRecipeIds,
                    ).withCardPhoto(event.cardPhotos)
                }
                val summaryUi = event.balance.toUiModel(
                    totalCost = event.totalCost,
                    weeklyBudgetRubles = event.weeklyBudget,
                )
                state {
                    copy(
                        items = uiItems,
                        dailySummary = summaryUi,
                        loggedDatesInWeek = event.loggedDatesInWeek,
                        showCompleteProfileBanner = event.showCompleteProfileBanner,
                        content = if (uiItems.isEmpty()) {
                            DiaryState.Content.Empty
                        } else {
                            DiaryState.Content.Success
                        },
                    )
                }
            }

            is DiaryEvent.Internal.FavoritesUpdated -> {
                state {
                    val updatedItems = items.map {
                        it.withFavoriteFlag(
                            favoriteProductIds = event.productIds,
                            favoriteRecipeIds = event.recipeIds,
                        )
                    }
                    copy(
                        favoriteProductIds = event.productIds,
                        favoriteRecipeIds = event.recipeIds,
                        items = updatedItems,
                    )
                }
            }

            is DiaryEvent.Internal.FavoriteToggled -> {
                val message = if (event.isFavorite) "Добавлено в избранное" else "Удалено из избранного"
                news(DiaryNews.ShowSnackbar(message))
            }

            is DiaryEvent.Internal.RecordMoved -> {
                val mealTitle = when (event.targetMealType) {
                    MealType.BREAKFAST -> "Завтрак"
                    MealType.LUNCH -> "Обед"
                    MealType.DINNER -> "Ужин"
                    MealType.SNACK -> "Перекус"
                }
                news(DiaryNews.ShowSnackbar("Перенесено в: $mealTitle"))
            }

            is DiaryEvent.Internal.RecordDeleted -> {
                state { copy(lastDeletedRecord = event.record) }
                news(
                    DiaryNews.ShowUndoDeleteRecord(
                        message = "Блюдо «${event.record.nameSnapshot}» удалено",
                        record = event.record,
                    ),
                )
            }

            DiaryEvent.Internal.RecordRestored -> {
                news(DiaryNews.ShowSnackbar("Блюдо восстановлено"))
            }

            is DiaryEvent.Internal.SyncFinished -> {
                val message = if (event.syncedCount > 0) {
                    "Синхронизировано записей: ${event.syncedCount}"
                } else {
                    "Все записи синхронизированы"
                }
                news(DiaryNews.ShowSnackbar(message))
            }

            is DiaryEvent.Internal.Failed -> {
                val message = ErrorMessageFormatter.format(event.error, "Ошибка при работе с дневником")
                if (state.items.isEmpty()) {
                    state { copy(content = DiaryState.Content.Error(message)) }
                }
                news(DiaryNews.ShowSnackbar(message))
            }
        }
    }

    private fun MealRecordUiModel.withCardPhoto(photos: Map<String, PhotoRef>): MealRecordUiModel {
        val id = sourceId?.takeIf { it.isNotBlank() } ?: return this
        val kind = when (sourceType) {
            EntrySourceType.PRODUCT -> PhotoKind.PRODUCT
            EntrySourceType.RECIPE -> PhotoKind.RECIPE
            EntrySourceType.CUSTOM,
            EntrySourceType.UNSPECIFIED,
            -> return this
        }
        return copy(photo = photos[cardPhotoKey(kind, id)])
    }

    private fun MealRecordUiModel.withFavoriteFlag(
        favoriteProductIds: Set<ProductId>,
        favoriteRecipeIds: Set<RecipeId>,
    ): MealRecordUiModel {
        val effectiveId = sourceId?.takeIf { it.isNotBlank() } ?: "diary_${id.raw}"
        val fav = when (sourceType) {
            EntrySourceType.PRODUCT -> ProductId(effectiveId) in favoriteProductIds
            EntrySourceType.RECIPE,
            EntrySourceType.CUSTOM,
            EntrySourceType.UNSPECIFIED,
            -> RecipeId(effectiveId) in favoriteRecipeIds
        }
        return copy(isFavorite = fav)
    }

    private companion object {
        const val DAYS_IN_WEEK = 7
    }
}
