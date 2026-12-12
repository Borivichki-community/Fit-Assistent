package dev.andre.nutritionist.presentation.mealplans

import dev.andre.nutritionist.domain.model.ExerciseCardId
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.isHiddenFromOthers
import dev.andre.nutritionist.presentation.model.LinkShare
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.itemsOfDay
import dev.andre.nutritionist.presentation.formatters.MoneyFormatter
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter
import dev.andre.nutritionist.presentation.formatters.PopularityFormatter
import dev.andre.nutritionist.presentation.mappers.MealRecordUiMapper.toUiModel
import dev.andre.nutritionist.presentation.model.DiaryMealSectionUiModel
import kotlin.math.roundToInt
import kotlin.time.Instant
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import dev.andre.nutritionist.domain.model.isFreeToCopy

class MealPlansUiStateMapper(
    private val paidAccessEnabled: Boolean = true,
    private val today: () -> LocalDate = { Clock.System.todayIn(TimeZone.currentSystemDefault()) },
) : UiStateMapper<MealPlansState, MealPlansUiState> {

    override fun map(state: MealPlansState): MealPlansUiState {
        val content = when (val c = state.content) {
            MealPlansState.Content.Loading -> MealPlansUiState.Content.Loading
            // Показаны планы выбранного вида: питания или упражнений.
            MealPlansState.Content.Loaded -> success(
                state.copy(
                    plans = state.plans.filter { it.kind == state.kind },
                    selectedPlanId = state.selectedPlanId?.takeIf { id -> state.plans.any { it.id == id && it.kind == state.kind } },
                ),
            )
            is MealPlansState.Content.Error -> MealPlansUiState.Content.Error(c.message)
        }
        return MealPlansUiState(
            searchQuery = state.searchQuery,
            isSubmitting = state.isSubmitting,
            sheet = sheet(state),
            content = content,
        )
    }

    private fun success(state: MealPlansState): MealPlansUiState.Content.Success {
        val selected = state.selectedPlan
        val tabPlans = state.plans.filter { state.isOwn(it) || it.id == state.selectedPlanId }
        return MealPlansUiState.Content.Success(
            header = header(state, selected),
            tabs = tabPlans.map { plan ->
                PlanTabUiModel(
                    id = plan.id,
                    title = plan.title.uppercase(),
                    isSelected = plan.id == state.selectedPlanId,
                    isActive = plan.id in state.activePlanIds,
                    // Свой план удаляется, чужой — убирается из списка.
                    canDelete = true,
                )
            },
            plan = selected?.let { selectedPlan(state, it) },
            isSearchOpen = state.isSearchOpen,
            canAddShared = state.clientId != null && state.sharedPlans.isNotEmpty(),
            community = state.plans
                .filter { it.title.contains(state.searchQuery.trim(), ignoreCase = true) }
                .map { plan ->
                    MealPlanCardUiModel(
                        id = plan.id,
                        title = plan.title,
                        metaLabel = listOfNotNull(
                            durationLabel(plan.durationDays),
                            "упражнения".takeIf { plan.kind == dev.andre.nutritionist.domain.model.PlanKind.WORKOUT },
                            accessLabel(plan.accessMode, plan.price),
                            plan.avgDailyNutrition.calories.takeIf { it > 0.0 }
                                ?.let { "${NutritionFormatter.formatCalories(it)} в день" },
                        ).plus(PopularityFormatter.labels(plan.visibility, plan.likesCount, plan.copiesCount))
                            .joinToString(" · "),
                        canCopy = !state.isOwn(plan) && !state.clientPlansOnly && plan.isFreeToCopy,
                        canSubscribe = !state.isOwn(plan) && !plan.isFreeToCopy,
                        isWorkout = plan.kind == dev.andre.nutritionist.domain.model.PlanKind.WORKOUT,
                    )
                },
        )
    }

    private fun header(state: MealPlansState, plan: MealPlanTemplate?): PlanHeaderUiModel {
        if (plan == null) {
            val title = when {
                !state.clientPlansOnly -> "Мои планы"
                state.clientId == null -> "Общие планы"
                else -> "Планы клиента"
            }
            return PlanHeaderUiModel(title = title, subtitle = "Создайте первый план")
        }
        val description = plan.description?.takeIf { it.isNotBlank() }
        val subtitle = when {
            description == null -> "${durationLabel(plan.durationDays)} · ${visibilityLabel(plan.visibility)}"
            description.startsWith("Цель", ignoreCase = true) -> description
            else -> "Цель: $description"
        }
        return PlanHeaderUiModel(
            title = plan.title,
            subtitle = subtitle,
            planId = plan.id,
            isActive = plan.id in state.activePlanIds,
            canEdit = state.isOwn(plan),
            share = CardLink.OfPlan(plan.id)
                // Пока план не ушёл на сервер, по ссылке его не откроют.
                .takeIf { it.isOnServer && !plan.isPendingSync }
                ?.let { LinkShare(plan.title, it, plan.visibility.isHiddenFromOthers) },
        )
    }

    private fun exercisesWord(count: Int): String = when {
        count % 100 in 11..14 -> "упражнений"
        count % 10 == 1 -> "упражнение"
        count % 10 in 2..4 -> "упражнения"
        else -> "упражнений"
    }

    private fun selectedPlan(state: MealPlansState, plan: MealPlanTemplate): SelectedPlanUiModel {
        val day = state.selectedDay.coerceIn(1, plan.durationDays.coerceAtLeast(1))
        val items = plan.itemsOfDay(day)
        val canEdit = state.isOwn(plan)
        return SelectedPlanUiModel(
            id = plan.id,
            summary = summary(state, items, canEdit),
            // Выбор дня нужен только многодневному плану.
            days = List(if (plan.durationDays > 1) plan.durationDays else 0) { index ->
                val number = index + 1
                PlanDayUiModel(
                    number = number,
                    label = "День $number",
                    isSelected = number == day,
                    hasItems = plan.itemsOfDay(number).isNotEmpty(),
                )
            },
            // В плане упражнений приёмов пищи нет: только раздел «Тренировка».
            sections = if (plan.kind == dev.andre.nutritionist.domain.model.PlanKind.WORKOUT) emptyList() else MealType.entries.map { slot ->
                section(state, slot, items.filter { it.mealSlot == slot && it.itemType != PlanItemType.EXERCISE }, canEdit)
            },
            selectedDay = day,
            canEdit = canEdit,
            workout = items.filter { it.itemType == PlanItemType.EXERCISE }.map { item ->
                PlanWorkoutItemUiModel(
                    id = item.id,
                    exerciseId = item.itemId.takeIf { it.isNotBlank() }?.let(::ExerciseCardId),
                    title = item.nameSnapshot,
                    subtitle = "${item.weightGrams.toInt()} мин",
                )
            },
            isWorkout = plan.kind == dev.andre.nutritionist.domain.model.PlanKind.WORKOUT,
            workoutTitle = plan.title,
            workoutSummary = items.filter { it.itemType == PlanItemType.EXERCISE }.let { list ->
                if (list.isEmpty()) {
                    "Пока пусто: добавьте упражнения из каталога"
                } else {
                    "${list.size} ${exercisesWord(list.size)} · ${list.sumOf { it.weightGrams.toInt() }} мин" +
                        if (plan.durationDays > 1) " · день $day из ${plan.durationDays}" else ""
                }
            },
        )
    }

    private fun summary(state: MealPlansState, items: List<MealPlanItem>, canEdit: Boolean): PlanSummaryUiModel {
        val total = items.fold(NutritionFacts.ZERO) { acc, item -> acc + item.nutrition }
        val proteinEnergy = total.proteins * PROTEIN_KCAL
        val fatEnergy = total.fats * FAT_KCAL
        val carbEnergy = total.carbs * CARB_KCAL
        val energy = proteinEnergy + fatEnergy + carbEnergy
        fun share(value: Double): Float = if (energy > 0.0) (value / energy).toFloat() else 0f
        return PlanSummaryUiModel(
            caloriesValue = NutritionFormatter.formatCaloriesNumber(total.calories),
            caloriesTargetLabel = if (state.clientPlansOnly) "ккал"
            else "из ${NutritionFormatter.formatCalories(state.targets.calories.toDouble())}",
            // Целые граммы помещаются в плитку сводки без обрезания.
            macrosLabel = listOf(total.proteins, total.fats, total.carbs)
                .joinToString(" / ") { "${NutritionFormatter.formatCaloriesNumber(it)}г" },
            proteinsShare = share(proteinEnergy),
            fatsShare = share(fatEnergy),
            carbsShare = share(carbEnergy),
            totalCostLabel = costLabel(state, items) ?: "нет цен",
            budgetLabel = state.targets.dailyBudget?.takeUnless { state.clientPlansOnly }
                ?.let { "Бюджет: ~${MoneyFormatter.format(it)}" },
            canAddDish = canEdit,
            canActivate = !state.clientPlansOnly,
            isActive = state.selectedPlan?.id?.let { it in state.activePlanIds } == true,
        )
    }

    private fun section(
        state: MealPlansState,
        slot: MealType,
        items: List<MealPlanItem>,
        canEdit: Boolean,
    ): PlanSectionUiModel {
        val total = items.fold(NutritionFacts.ZERO) { acc, item -> acc + item.nutrition }
        val calories = total.calories
        val isExpanded = slot !in state.collapsedSlots
        return PlanSectionUiModel(
            section = DiaryMealSectionUiModel(
                type = slot,
                title = slotLabel(slot),
                caloriesTotal = calories.roundToInt(),
                caloriesLabel = NutritionFormatter.formatCalories(calories),
                entries = items.map { record(state, it, canEdit) },
                isExpanded = isExpanded,
                summaryLabel = if (isExpanded && items.isNotEmpty()) {
                    NutritionFormatter.formatSlotSummary(total, costLabel(state, items))
                } else {
                    null
                },
            ),
            countLabel = items.size.takeIf { it > 0 }?.let(::dishCountLabel),
        )
    }

    /** Карточка блюда плана рисуется той же моделью, что и запись дневника. */
    private fun record(state: MealPlansState, item: MealPlanItem, canEdit: Boolean) = run {
        val extras = state.itemExtras[item.id] ?: PlanItemExtras(cost = item.estimatedCost)
        val sourceType = when (item.itemType) {
            PlanItemType.RECIPE -> EntrySourceType.RECIPE
            PlanItemType.PRODUCT -> EntrySourceType.PRODUCT
            PlanItemType.UNSPECIFIED, PlanItemType.EXERCISE -> EntrySourceType.CUSTOM
        }
        val record = MealRecord(
            id = MealRecordId(item.id.raw),
            mealType = item.mealSlot,
            recordedAt = Instant.fromEpochMilliseconds(0L),
            sourceType = sourceType,
            sourceId = item.itemId,
            nameSnapshot = item.nameSnapshot,
            weightGrams = item.weightGrams,
            nutrition = item.nutrition,
            cost = extras.cost,
            idempotencyKey = IdempotencyKey(item.id.raw),
            syncStatus = SyncStatus.SYNCED,
        )
        val model = record.toUiModel(
            targetCalories = state.targets.calories.takeUnless { state.clientPlansOnly } ?: 0,
            recipePortionWeight = extras.portionWeightGrams,
            productPieceWeight = extras.portionWeightGrams?.takeIf { extras.isCountedInPieces },
        )
        model.copy(
            isFavorite = item.itemId in state.favoriteIds,
            canScalePortions = canEdit && extras.portionWeightGrams != null,
        )
    }

    private fun costLabel(state: MealPlansState, items: List<MealPlanItem>): String? {
        val costs = items.map { state.itemExtras[it.id]?.cost ?: it.estimatedCost }
        val known = costs.filterNotNull()
        if (known.isEmpty()) return null
        val total = MoneyFormatter.format(Money.fromMinor(known.sumOf { it.amountMinor }))
        // Знак «≈» показывает, что часть цен неизвестна и сумма неполная.
        return if (known.size == costs.size) total else "≈ $total"
    }

    private fun sheet(state: MealPlansState): PlanSheetUiModel? {
        val plan = state.selectedPlan
        return when (val sheet = state.sheet) {
            null -> null
            MealPlansSheet.Create -> PlanSheetUiModel.Create(
                titleInput = state.titleInput,
                descriptionInput = state.descriptionInput,
                durationDays = state.durationDays,
                accessOptions = accessOptions(state),
                priceRubInput = state.priceRubInput,
                showPrice = state.accessMode == AccessMode.PAID,
            )
            MealPlansSheet.Edit -> PlanSheetUiModel.Edit(state.titleInput, state.descriptionInput)
            MealPlansSheet.SharedPlans -> PlanSheetUiModel.SharedPlans(
                state.sharedPlans.map {
                    SharedPlanOptionUiModel(it.id, it.title, durationLabel(it.durationDays))
                },
            )
            MealPlansSheet.Menu -> plan?.let {
                PlanSheetUiModel.Menu(
                    planId = it.id,
                    title = it.title,
                    selectedDay = state.selectedDay,
                    canEdit = state.isOwn(it),
                    isPublic = it.visibility == ContentVisibility.PUBLIC,
                    canSetActive = !state.clientPlansOnly && it.id !in state.activePlanIds,
                    canApply = !state.clientPlansOnly && it.days.any { day -> day.items.isNotEmpty() },
                    canCopy = !state.isOwn(it) && !state.clientPlansOnly && it.isFreeToCopy,
                )
            }
            MealPlansSheet.Settings -> plan?.let {
                PlanSheetUiModel.Settings(
                    planId = it.id,
                    statusLabel = "${visibilityLabel(it.visibility)} · ${accessLabel(it.accessMode, it.price)}",
                    isPublic = it.visibility == ContentVisibility.PUBLIC,
                    accessOptions = accessOptions(state),
                    priceRubInput = state.priceRubInput,
                    showPrice = state.accessMode == AccessMode.PAID,
                )
            }
            is MealPlansSheet.AddDish -> {
                val query = state.searchQuery.trim()
                PlanSheetUiModel.AddDish(
                    slots = MealType.entries.map { SlotOptionUiModel(it, slotLabel(it), it == sheet.slot) },
                    query = state.searchQuery,
                    recipes = state.recipes
                        .filter { query.isEmpty() || it.title.contains(query, ignoreCase = true) }
                        .map { recipeOption(state, it) },
                )
            }
            is MealPlansSheet.AddOptions -> PlanSheetUiModel.AddOptions(sheet.slot, slotLabel(sheet.slot))
            is MealPlansSheet.ApplyDates -> state.plans.firstOrNull { it.id == sheet.planId }
                ?.let { applyDates(it, sheet.dates) }
            is MealPlansSheet.ConfirmDelete -> state.plans.firstOrNull { it.id == sheet.planId }
                ?.let { PlanSheetUiModel.ConfirmDelete(it.title) }
        }
    }

    /** Две недели вперёд плюс даты, выбранные в календаре за их пределами. */
    private fun applyDates(plan: MealPlanTemplate, selected: Set<LocalDate>): PlanSheetUiModel.ApplyDates {
        val start = today()
        val dates = (List(APPLY_DAYS_AHEAD) { start.plus(it, DateTimeUnit.DAY) } + selected).distinct().sorted()
        val last = selected.maxOrNull()?.plus(plan.durationDays - 1, DateTimeUnit.DAY)
        val hint = if (plan.durationDays > 1) {
            val period = if (last == null) "" else " · по ${DateFormatter.formatDayMonth(last)}"
            "План на ${plan.durationDays} дн.: выберите первый день$period"
        } else {
            "Можно отметить несколько дней"
        }
        return PlanSheetUiModel.ApplyDates(
            title = plan.title,
            hint = hint,
            days = dates.map { date ->
                val label = when (date) {
                    start -> "Сегодня"
                    start.plus(1, DateTimeUnit.DAY) -> "Завтра"
                    else -> DateFormatter.formatWeekDayTitle(date)
                }
                ApplyDateUiModel(date, label, date in selected)
            },
            canConfirm = selected.isNotEmpty(),
        )
    }

    private fun recipeOption(state: MealPlansState, recipe: Recipe): PlanRecipeOptionUiModel {
        val own = recipe.authorId == state.currentUserId
        val weight = recipe.totalWeightGrams.takeIf { it > 0.0 } ?: recipe.ingredients.sumOf { it.weightGrams }
        val portion = weight / recipe.servingsCount.coerceAtLeast(1)
        val meta = if (portion > 0.0) {
            "${NutritionFormatter.formatCalories(recipe.nutrition.calories * portion / 100.0)} · " +
                "порция ${NutritionFormatter.formatGram(portion)}"
        } else {
            "${NutritionFormatter.formatCalories(recipe.nutrition.calories)} на 100 г"
        }
        return PlanRecipeOptionUiModel(
            id = recipe.id,
            title = recipe.title,
            metaLabel = meta,
            canPublish = own && recipe.visibility != ContentVisibility.PUBLIC,
            canFork = !own,
        )
    }

    private fun accessOptions(state: MealPlansState): List<AccessOptionUiModel> {
        val modes = when {
            state.clientPlansOnly -> listOf(AccessMode.COACH_ASSIGNED)
            state.isCoach && paidAccessEnabled -> listOf(AccessMode.FREE, AccessMode.PAID)
            else -> listOf(AccessMode.FREE)
        }
        return modes.map { AccessOptionUiModel(it, accessName(it), it == state.accessMode) }
    }

    private fun accessName(mode: AccessMode): String = when (mode) {
        AccessMode.FREE -> "Бесплатно"
        AccessMode.COACH_ASSIGNED -> "От тренера"
        AccessMode.PAID -> "Платный"
        AccessMode.UNSPECIFIED -> "Не задано"
    }

    private fun accessLabel(mode: AccessMode, price: Money): String =
        if (mode == AccessMode.PAID) "${accessName(mode)} · ${MoneyFormatter.format(price)}" else accessName(mode)

    private fun visibilityLabel(visibility: ContentVisibility): String = when (visibility) {
        ContentVisibility.PUBLIC -> "Опубликован"
        ContentVisibility.LINK_ONLY -> "По ссылке"
        ContentVisibility.PRIVATE, ContentVisibility.UNSPECIFIED -> "Черновик"
    }

    private fun durationLabel(days: Int): String = if (days == 1) "1 день" else "$days дн."

    private fun dishCountLabel(count: Int): String {
        val tail = count % 100
        val word = when {
            tail in 11..14 -> "блюд"
            count % 10 == 1 -> "блюдо"
            count % 10 in 2..4 -> "блюда"
            else -> "блюд"
        }
        return "$count $word"
    }

    // Названия те же, что в дневнике.
    private fun slotLabel(slot: MealType): String = when (slot) {
        MealType.BREAKFAST -> "Утренний слот"
        MealType.LUNCH -> "Дневной приём"
        MealType.DINNER -> "Вечерний приём"
        MealType.SNACK -> "Перекус & Другое"
    }

    private companion object {
        const val APPLY_DAYS_AHEAD = 14
        const val PROTEIN_KCAL = 4.0
        const val FAT_KCAL = 9.0
        const val CARB_KCAL = 4.0
    }
}
