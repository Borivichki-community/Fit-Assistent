package dev.andre.nutritionist.presentation.dashboard

import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.usecase.MealPlanTitles
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.isCoachingPlanOf
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.data.local.DiaryInitialSeeder
import dev.andre.nutritionist.domain.calculator.DailyNutritionBalanceCalculator
import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.AccessMode
import dev.andre.nutritionist.domain.model.ConsumedNutrition
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.domain.model.PhotoKind
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Profile
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.domain.repository.RecipeRepository
import dev.andre.nutritionist.domain.settings.AppSettingsRepository
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import dev.andre.nutritionist.domain.usecase.ApplyMealPlanDayToDiaryUseCase
import dev.andre.nutritionist.domain.usecase.ExerciseCalorieCredit
import dev.andre.nutritionist.domain.model.scheduleOn
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant

class DiaryCommandsFlowHandler(
    private val diaryRepository: DiaryRepository,
    private val dispatchers: CoroutineDispatchers,
    private val profileRepository: ProfileRepository? = null,
    private val userIdProvider: () -> UserId? = { null },
    private val diaryInitialSeeder: DiaryInitialSeeder? = null,
    private val catalogRepository: CatalogRepository? = null,
    private val recipeRepository: RecipeRepository? = null,
    private val recipeCatalogRepository: RecipeCatalogRepository? = null,
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
    private val mealPlanRepository: MealPlanRepository? = null,
    /** Сожжённое в упражнениях добавляется к норме калорий дня. */
    private val exerciseRepository: dev.andre.nutritionist.domain.repository.ExerciseRepository? = null,
    private val settingsRepository: AppSettingsRepository? = null,
    private val applyPlanDay: ApplyMealPlanDayToDiaryUseCase? = null,
) : CommandsFlowHandler<DiaryCommand, DiaryEvent> {

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    override fun handle(commands: Flow<DiaryCommand>): Flow<DiaryEvent> = channelFlow {
        val observeChannel = Channel<DiaryCommand.ObserveDate>(Channel.UNLIMITED)
        val favoritesChannel = Channel<Unit>(Channel.CONFLATED)
        val plansChannel = Channel<DiaryCommand.ObservePlans>(Channel.CONFLATED)
        val actionChannel = Channel<DiaryCommand>(Channel.UNLIMITED)
        // Карточки докачиваются своей очередью: медленная сеть не задерживает действия пользователя.
        val cardsChannel = Channel<DiaryCommand>(Channel.UNLIMITED)
        // Удаления идут своей очередью: иначе они ждут, пока соседнее действие дождётся ответа сервера.
        val deleteChannel = Channel<DiaryCommand.DeleteRecord>(Channel.UNLIMITED)
        // Избранное хранится на устройстве, поэтому его тоже не задерживают действия, ждущие сервер.
        val likeChannel = Channel<DiaryCommand.ToggleFavorite>(Channel.UNLIMITED)

        launch {
            commands.collect { command ->
                when (command) {
                    is DiaryCommand.ObserveDate -> observeChannel.send(command)
                    DiaryCommand.ObserveFavorites -> favoritesChannel.trySend(Unit)
                    is DiaryCommand.ObservePlans -> plansChannel.trySend(command)
                    is DiaryCommand.DeleteRecord -> deleteChannel.send(command)
                    is DiaryCommand.ToggleFavorite -> likeChannel.send(command)
                    is DiaryCommand.KeepProductCards,
                    is DiaryCommand.KeepRecipeCards,
                    is DiaryCommand.PriceRecords -> cardsChannel.send(command)
                    is DiaryCommand.RestoreRecord,
                    is DiaryCommand.ScaleRecord,
                    is DiaryCommand.MoveRecordToMeal,
                    is DiaryCommand.SetPlanShown,
                    is DiaryCommand.ApplyPlan,
                    is DiaryCommand.RemoveApplied,
                    is DiaryCommand.CopyDayToPlan,
                    DiaryCommand.SyncPending -> actionChannel.send(command)
                }
            }
            observeChannel.close()
            favoritesChannel.close()
            plansChannel.close()
            actionChannel.close()
            deleteChannel.close()
            likeChannel.close()
            cardsChannel.close()
        }

        launch {
            likeChannel.receiveAsFlow()
                .flatMapConcat { executeToggleFavorite(it) }
                .collect { send(it) }
        }

        launch {
            deleteChannel.receiveAsFlow()
                .flatMapConcat { executeDelete(it) }
                .collect { send(it) }
        }

        launch {
            // Один раз за подписку: вернуть свои старые записи и дослать неотправленные.
            runCatching { diaryRepository.resumeOwnRecords() }
                .onFailure { if (it is CancellationException) throw it }
        }

        launch {
            observeChannel.receiveAsFlow()
                .flatMapLatest { cmd -> observeDate(cmd.dateEpochMs, cmd.userId) }
                .collect { send(it) }
        }

        launch {
            favoritesChannel.receiveAsFlow()
                .flatMapLatest { observeFavorites() }
                .collect { send(it) }
        }

        launch {
            plansChannel.receiveAsFlow()
                .flatMapLatest { observePlans(it.userId) }
                .collect { send(it) }
        }

        launch {
            cardsChannel.receiveAsFlow()
                .flatMapConcat { command ->
                    when (command) {
                        is DiaryCommand.KeepProductCards -> keepProductCards(command)
                        is DiaryCommand.KeepRecipeCards -> keepRecipeCards(command)
                        is DiaryCommand.PriceRecords -> priceRecords(command)
                        is DiaryCommand.RestoreRecord,
                        is DiaryCommand.ScaleRecord,
                        is DiaryCommand.MoveRecordToMeal,
                        DiaryCommand.SyncPending,
                        is DiaryCommand.SetPlanShown,
                        is DiaryCommand.ApplyPlan,
                        is DiaryCommand.RemoveApplied,
                        is DiaryCommand.CopyDayToPlan,
                        is DiaryCommand.ToggleFavorite,
                        is DiaryCommand.DeleteRecord,
                        is DiaryCommand.ObserveDate,
                        is DiaryCommand.ObservePlans,
                        DiaryCommand.ObserveFavorites -> flow { }
                    }
                }
                .collect { send(it) }
        }

        launch {
            actionChannel.receiveAsFlow()
                .flatMapConcat { command ->
                    when (command) {
                        is DiaryCommand.RestoreRecord -> executeRestore(command)
                        is DiaryCommand.ScaleRecord -> executeScaleRecord(command)
                        is DiaryCommand.MoveRecordToMeal -> executeMoveRecordToMeal(command)
                        DiaryCommand.SyncPending -> executeSync()
                        is DiaryCommand.SetPlanShown -> setPlanShown(command)
                        is DiaryCommand.ApplyPlan -> flow { emit(applyPlan(command)) }
                        is DiaryCommand.RemoveApplied -> removeApplied(command)
                        is DiaryCommand.CopyDayToPlan -> copyDayToPlan(command)
                        is DiaryCommand.KeepProductCards,
                        is DiaryCommand.KeepRecipeCards,
                        is DiaryCommand.PriceRecords,
                        is DiaryCommand.ToggleFavorite,
                        is DiaryCommand.DeleteRecord,
                        is DiaryCommand.ObserveDate,
                        is DiaryCommand.ObservePlans,
                        DiaryCommand.ObserveFavorites -> flow { }
                    }
                }
                .collect { send(it) }
        }
    }

    /** Чужой личный план, оставшийся от другой учётной записи, в дневник не попадает. */
    private fun observePlans(commandUserId: UserId?): Flow<DiaryEvent> {
        val settings = settingsRepository ?: return emptyFlow()
        val plans = mealPlanRepository ?: return emptyFlow()
        val userId = commandUserId ?: userIdProvider()
        return combine(
            settings.settings.map { it.shownMealPlanIds }.distinctUntilChanged(),
            plans.observeCachedMealPlans(),
        ) { shownIds, cached ->
            val visible = cached.filter { plan ->
                // Планы, составленные тренером клиентам, в его собственный дневник не попадают.
                (userId == null || !plan.isCoachingPlanOf(userId)) &&
                    (
                        plan.authorId == userId ||
                            plan.visibility == ContentVisibility.PUBLIC ||
                            plan.accessMode == AccessMode.COACH_ASSIGNED
                    )
            }
            DiaryEvent.Internal.PlansLoaded(
                shown = shownIds.mapNotNull { id -> visible.firstOrNull { it.id == id } },
                hidden = visible.filterNot { it.id in shownIds },
            )
        }
            .distinctUntilChanged()
            .map<DiaryEvent.Internal.PlansLoaded, DiaryEvent> { it }
            .catch { emit(DiaryEvent.Internal.PlansLoaded(emptyList(), emptyList())) }
            .flowOn(dispatchers.io)
    }

    private suspend fun applyPlan(command: DiaryCommand.ApplyPlan): DiaryEvent {
        val apply = applyPlanDay
            ?: return DiaryEvent.Internal.PlanApplyFailed(IllegalStateException("Планы недоступны"))
        // Сохранённая копия содержит и неотправленные правки; без блюд план запрашивается целиком.
        val plan = command.plan.takeIf { saved -> saved.days.any { it.items.isNotEmpty() } }
            ?: mealPlanRepository?.getMealPlanById(command.plan.id)?.getOrNull()
            ?: command.plan
        val schedule = plan.scheduleOn(command.dates)
        if (schedule.isEmpty()) {
            return DiaryEvent.Internal.PlanApplyFailed(IllegalStateException("В плане нет блюд"))
        }
        // mutable by design: ids of the records added so far, needed to undo them.
        val added = mutableListOf<MealRecordId>()
        for ((date, day) in schedule) {
            // Полдень выбранной даты: запись не уедет в соседний день при смене часового пояса.
            val noon = date.atTime(LocalTime(hour = 12, minute = 0)).toInstant(timeZone)
            val records = apply(day = day, recordedAt = noon).getOrElse { error ->
                if (error is CancellationException) throw error
                added.forEach { diaryRepository.deleteEntry(it) }
                return DiaryEvent.Internal.PlanApplyFailed(error)
            }
            added += records.map { it.id }
        }
        return DiaryEvent.Internal.PlanApplied(plan.title, added.toList(), schedule.size)
    }

    private fun removeApplied(command: DiaryCommand.RemoveApplied): Flow<DiaryEvent> = flow {
        command.records.forEach { id ->
            diaryRepository.deleteEntry(id).onFailure { if (it is CancellationException) throw it }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    /** Собирает из записей выбранного дня свой план на один день. */
    private fun copyDayToPlan(command: DiaryCommand.CopyDayToPlan): Flow<DiaryEvent> = flow {
        val plans = mealPlanRepository
        val user = command.userId ?: userIdProvider()
        if (plans == null || user == null) {
            emit(DiaryEvent.Internal.DayCopyFailed("Войдите в аккаунт, чтобы сохранять планы"))
            return@flow
        }
        val known = plans.getCachedMealPlans().getOrDefault(emptyList())
        if (MealPlanTitles.isTaken(command.title, user, known)) {
            emit(DiaryEvent.Internal.DayCopyFailed(MealPlanTitles.TAKEN_MESSAGE))
            return@flow
        }
        val (start, end) = DateFormatter.dayRangeEpochMs(command.dateEpochMs, timeZone)
        val records = diaryRepository.getDailyRecords(start, end).getOrDefault(emptyList())
        val planId = MealPlanTemplateId(Uuid.random().toString())
        val items = records.mapNotNull { record ->
            if (!CopyDayToPlanRules.isCopyable(record.sourceType, record.sourceId)) return@mapNotNull null
            val sourceId = record.sourceId ?: return@mapNotNull null
            val type = when (record.sourceType) {
                EntrySourceType.PRODUCT -> PlanItemType.PRODUCT
                EntrySourceType.RECIPE -> PlanItemType.RECIPE
                EntrySourceType.CUSTOM, EntrySourceType.UNSPECIFIED -> return@mapNotNull null
            }
            MealPlanItem(
                id = MealPlanItemId(Uuid.random().toString()),
                planId = planId,
                dayNumber = 1,
                mealSlot = record.mealType,
                itemType = type,
                itemId = sourceId,
                nameSnapshot = record.nameSnapshot,
                weightGrams = record.weightGrams,
                nutrition = record.nutrition,
                estimatedCost = record.cost,
            )
        }
        if (items.isEmpty()) {
            emit(DiaryEvent.Internal.DayCopyFailed("В этом дне нет блюд из карточек: копировать нечего"))
            return@flow
        }
        val plan = MealPlanTemplate(
            id = planId,
            authorId = user,
            authorType = RecipeAuthorType.USER,
            title = command.title,
            durationDays = 1,
            days = listOf(MealPlanDay(dayNumber = 1, items = items)),
        )
        plans.saveMealPlan(plan).fold(
            onSuccess = { emit(DiaryEvent.Internal.DayCopied(command.title, records.size - items.size)) },
            onFailure = {
                if (it is CancellationException) throw it
                emit(DiaryEvent.Internal.DayCopyFailed("Не удалось сохранить план"))
            },
        )
    }.flowOn(dispatchers.io)

    private fun setPlanShown(command: DiaryCommand.SetPlanShown): Flow<DiaryEvent> = flow {
        settingsRepository?.update {
            val others = it.shownMealPlanIds - command.planId
            it.copy(shownMealPlanIds = if (command.isShown) others + command.planId else others)
        }
    }

    private fun observeDate(
        dateEpochMs: Long,
        commandUserId: UserId?,
    ): Flow<DiaryEvent> {
        val (dayStart, dayEnd) = DateFormatter.dayRangeEpochMs(dateEpochMs, timeZone)
        val (weekStart, weekEnd) = DateFormatter.weekRangeEpochMs(dateEpochMs, timeZone)
        val (monthGridStart, monthGridEnd) = DateFormatter.monthGridRangeEpochMs(dateEpochMs, timeZone)
        val effectiveUserId = commandUserId ?: userIdProvider()

        val weekRecordsFlow = diaryRepository.observeDailyRecords(
            minOf(weekStart, monthGridStart),
            maxOf(weekEnd, monthGridEnd),
        )
            .onStart {
                diaryInitialSeeder?.ensureSeeded()
            }

        val cardInfo = combine(
            recipeRepository?.observeSavedRecipes() ?: flowOf(emptyList()),
            recipeCatalogRepository?.observeCachedRecipes() ?: flowOf(emptyList()),
            catalogRepository?.observeDeviceProducts() ?: flowOf(emptyList()),
            catalogRepository?.observeFavoriteProducts() ?: flowOf(emptyList()),
        ) { saved, owned, devices, favorites ->
            val recipes = saved + owned
            val products = favorites + devices
            CardInfo(
                productIds = products.mapTo(HashSet()) { it.id.raw },
                recipeIdsWithIngredients = recipes.filter { it.ingredients.isNotEmpty() }.mapTo(HashSet()) { it.id.raw },
                pieceWeights = products.mapNotNull { product -> product.pieceWeightGrams?.let { product.id.raw to it } }.toMap(),
                portionWeights = recipes.associate { recipe ->
                    recipe.id to (recipe.totalWeightGrams / recipe.servingsCount.coerceAtLeast(1))
                },
                photos = buildMap {
                    // Карточка с устройства новее копии в избранном, поэтому кладётся позже.
                    (favorites + devices).forEach { product ->
                        product.imageId?.let { put(cardPhotoKey(PhotoKind.PRODUCT, product.id.raw), PhotoRef(PhotoKind.PRODUCT, it)) }
                    }
                    recipes.forEach { recipe ->
                        recipe.imageId?.let { put(cardPhotoKey(PhotoKind.RECIPE, recipe.id.raw), PhotoRef(PhotoKind.RECIPE, it)) }
                    }
                },
            )
        }.catch { error ->
            if (error is CancellationException) throw error
            emit(CardInfo())
        }
        val dayDate = Instant.fromEpochMilliseconds(dateEpochMs).toLocalDateTime(timeZone).date
        val burnedFlow = (exerciseRepository?.observeDay(dayDate) ?: flowOf(emptyList()))
            .map { exercises -> exercises.sumOf { it.caloriesBurned } }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(0)
            }
        val recordsWithPortionWeights = combine(weekRecordsFlow, cardInfo, burnedFlow) { week, cards, burned ->
            Triple(week, cards, burned)
        }

        val combinedFlow: Flow<DiaryEvent> = if (profileRepository != null && effectiveUserId != null) {
            channelFlow {
                launch {
                    // Подтягиваем профиль с бэкенда в фоне, не блокируя показ локального дневника из Room
                    runCatching { profileRepository.getProfile(effectiveUserId) }
                        .onFailure { if (it is CancellationException) throw it }
                }
                combine(
                    recordsWithPortionWeights,
                    profileRepository.observeProfile(effectiveUserId),
                ) { (weekRecords, cards, burned), profile ->
                    val dayRecords = weekRecords.filter {
                        it.recordedAt.toEpochMilliseconds() in dayStart..dayEnd
                    }
                    buildLoadedEvent(
                        dayRecords = dayRecords,
                        weekRecords = weekRecords,
                        profile = profile,
                        cards = cards,
                        burnedCalories = burned,
                    )
                }.collect { send(it) }
            }
        } else {
            recordsWithPortionWeights.map { (weekRecords, cards, burned) ->
                val dayRecords = weekRecords.filter {
                    it.recordedAt.toEpochMilliseconds() in dayStart..dayEnd
                }
                buildLoadedEvent(
                    dayRecords = dayRecords,
                    weekRecords = weekRecords,
                    profile = null,
                    cards = cards,
                    burnedCalories = burned,
                )
            }
        }

        return combinedFlow
            .catch { error ->
                if (error is CancellationException) throw error
                emit(DiaryEvent.Internal.Failed(error))
            }
            .flowOn(dispatchers.io)
    }

    private fun observeFavorites(): Flow<DiaryEvent> {
        if (catalogRepository == null && recipeRepository == null) return flowOf()
        val prodFlow = catalogRepository?.observeFavoriteProducts() ?: flowOf(emptyList())
        val recFlow = recipeRepository?.observeSavedRecipes() ?: flowOf(emptyList())
        return combine(prodFlow, recFlow) { products, recipes ->
            DiaryEvent.Internal.FavoritesUpdated(
                productIds = products.mapTo(HashSet()) { it.id },
                recipeIds = recipes.mapTo(HashSet()) { it.id },
            ) as DiaryEvent
        }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(DiaryEvent.Internal.Failed(error))
            }
            .flowOn(dispatchers.io)
    }

    private fun executeDelete(command: DiaryCommand.DeleteRecord): Flow<DiaryEvent> = flow {
        val snapshot = diaryRepository.getEntryById(command.id)
        diaryRepository.deleteEntry(command.id)
            .onSuccess {
                if (snapshot != null) {
                    emit(DiaryEvent.Internal.RecordDeleted(snapshot))
                }
            }
            .onFailure { error ->
                if (error is CancellationException) throw error
                emit(DiaryEvent.Internal.Failed(error))
            }
    }.flowOn(dispatchers.io)

    @OptIn(ExperimentalUuidApi::class)
    private fun executeRestore(command: DiaryCommand.RestoreRecord): Flow<DiaryEvent> = flow {
        val freshRecord = command.record.copy(
            id = MealRecordId(Uuid.random().toString()),
            idempotencyKey = IdempotencyKey(Uuid.random().toString()),
            syncStatus = SyncStatus.PENDING,
        )
        diaryRepository.addEntry(freshRecord)
            .onSuccess { emit(DiaryEvent.Internal.RecordRestored) }
            .onFailure { error ->
                if (error is CancellationException) throw error
                emit(DiaryEvent.Internal.Failed(error))
            }
    }.flowOn(dispatchers.io)

    /** Полная карточка желательна, но ждать ради неё молчащий сервер нельзя. */
    private suspend fun <T> quickLookup(block: suspend () -> T?): T? = withTimeoutOrNull(CARD_LOOKUP_MS) { block() }

    private fun executeToggleFavorite(command: DiaryCommand.ToggleFavorite): Flow<DiaryEvent> = flow {
        val record = diaryRepository.getEntryById(command.id) ?: return@flow
        val effectiveId = record.sourceId?.takeIf { it.isNotBlank() } ?: "diary_${record.id.raw}"
        val factor = if (record.weightGrams > 0.0) 100.0 / record.weightGrams else 1.0
        val per100g = NutritionFacts(
            calories = record.nutrition.calories * factor,
            proteins = record.nutrition.proteins * factor,
            fats = record.nutrition.fats * factor,
            carbs = record.nutrition.carbs * factor,
        )

        when (record.sourceType) {
            EntrySourceType.PRODUCT -> {
                val repo = catalogRepository ?: return@flow
                val prodId = ProductId(effectiveId)
                val existing = repo.getFavoriteProductById(prodId)
                val target = existing ?: run {
                    val remote = record.sourceId?.takeIf { it.isNotBlank() }
                        ?.let { id -> quickLookup { repo.getProduct(ProductId(id)).getOrNull() } }
                    remote ?: run {
                        val pricePer100gMinor = record.cost?.amountMinor?.let { (it * factor).roundToLong() }
                        val prices = pricePer100gMinor?.let { minor ->
                            listOf(
                                RegionalPrice(
                                    id = "price_${prodId.raw}",
                                    productId = prodId,
                                    regionId = RegionId("RU-MOW"),
                                    price = Price(
                                        amount = Money.fromMinor(minor),
                                        unit = "100G",
                                    ),
                                ),
                            )
                        }.orEmpty()
                        Product(
                            id = prodId,
                            name = record.nameSnapshot,
                            category = "OTHER",
                            nutritionPer100g = per100g,
                            prices = prices,
                            visibility = ContentVisibility.PUBLIC,
                        )
                    }
                }
                repo.toggleFavoriteProduct(target)
                    .onSuccess { isFav -> emit(DiaryEvent.Internal.FavoriteToggled(isFav)) }
                    .onFailure { error ->
                        if (error is CancellationException) throw error
                        emit(DiaryEvent.Internal.Failed(error))
                    }
            }

            EntrySourceType.RECIPE,
            EntrySourceType.CUSTOM,
            EntrySourceType.UNSPECIFIED,
            -> {
                val repo = recipeRepository ?: return@flow
                val recId = RecipeId(effectiveId)
                val existing = repo.getSavedRecipeById(recId)
                val target = existing ?: run {
                    val remote = record.sourceId?.takeIf { it.isNotBlank() }
                        ?.let { id -> quickLookup { recipeCatalogRepository?.getRecipeById(RecipeId(id))?.getOrNull() } }
                    // Без связи полная карточка может уже лежать среди своих рецептов на устройстве.
                    remote ?: recipeCatalogRepository?.observeMyRecipes()?.firstOrNull()?.firstOrNull { it.id == recId }
                    ?: Recipe(
                        id = recId,
                        title = record.nameSnapshot,
                        authorType = RecipeAuthorType.USER,
                        visibility = ContentVisibility.PRIVATE,
                        servingsCount = 1,
                        totalWeightGrams = record.weightGrams.takeIf { it > 0.0 } ?: 100.0,
                        nutrition = per100g,
                        mealType = record.mealType,
                        estimatedCost = record.cost ?: Money.ZERO,
                    )
                }
                repo.toggleFavoriteRecipe(target)
                    .onSuccess { isFav -> emit(DiaryEvent.Internal.FavoriteToggled(isFav)) }
                    .onFailure { error ->
                        if (error is CancellationException) throw error
                        emit(DiaryEvent.Internal.Failed(error))
                    }
            }
        }
    }.flowOn(dispatchers.io)

    private fun executeScaleRecord(command: DiaryCommand.ScaleRecord): Flow<DiaryEvent> = flow {
        val record = diaryRepository.getEntryById(command.recordId) ?: return@flow
        if (record.weightGrams <= 0.0 || !command.delta.isFinite()) return@flow
        val portionWeight = command.portionWeight ?: record.sourceId?.let { id ->
            val recipe = recipeCatalogRepository?.getRecipeById(RecipeId(id))?.getOrNull()
            recipe?.let { it.totalWeightGrams / it.servingsCount.coerceAtLeast(1) }
        }
        if (portionWeight == null || !portionWeight.isFinite() || portionWeight <= 0.0) {
            emit(DiaryEvent.Internal.Failed(IllegalStateException("Не удалось определить вес порции рецепта")))
            return@flow
        }
        val nextWeight = (record.weightGrams / portionWeight + command.delta)
            .coerceIn(0.5, 20.0) * portionWeight
        if (nextWeight == record.weightGrams) return@flow
        val factor = nextWeight / record.weightGrams
        diaryRepository.updateEntry(record.copy(
            weightGrams = nextWeight,
            nutrition = record.nutrition * factor,
            cost = record.cost?.times(factor),
        )).onFailure { error ->
            if (error is CancellationException) throw error
            emit(DiaryEvent.Internal.Failed(error))
        }
    }.flowOn(dispatchers.io)

    /** Карточки продуктов из записей другого устройства: без них не узнать вес штуки и не открыть их без связи. */
    private fun keepProductCards(command: DiaryCommand.KeepProductCards): Flow<DiaryEvent> = flow<DiaryEvent> {
        val repository = catalogRepository ?: return@flow
        command.ids.take(MAX_CARDS_AT_ONCE).forEach { id ->
            val product = quickLookup { repository.getProduct(ProductId(id)).getOrNull() }
            if (product != null) repository.keepProductOnDevice(product)
        }
    }.catch { error -> if (error is CancellationException) throw error }.flowOn(dispatchers.io)

    /** Состав блюд из записей: полученный один раз, он открывается и без связи. */
    private fun keepRecipeCards(command: DiaryCommand.KeepRecipeCards): Flow<DiaryEvent> = flow<DiaryEvent> {
        val repository = recipeCatalogRepository ?: return@flow
        command.ids.take(MAX_CARDS_AT_ONCE).forEach { id ->
            // Репозиторий сам сохраняет полученный рецепт на устройстве.
            quickLookup { repository.getRecipeById(RecipeId(id)).getOrNull() }
        }
    }.catch { error -> if (error is CancellationException) throw error }.flowOn(dispatchers.io)

    /** Блюдо записали без цены (сервер её не хранит): она досчитывается по ценам ингредиентов рецепта. */
    private fun priceRecords(command: DiaryCommand.PriceRecords): Flow<DiaryEvent> = flow<DiaryEvent> {
        val repository = recipeCatalogRepository ?: return@flow
        command.ids.take(MAX_CARDS_AT_ONCE).forEach { id ->
            val record = diaryRepository.getEntryById(id) ?: return@forEach
            if ((record.cost?.amountMinor ?: 0L) > 0L || record.weightGrams <= 0.0) return@forEach
            val recipeId = record.sourceId?.takeIf { it.isNotBlank() } ?: return@forEach
            // Фоновый досчёт: рецепт и цены его ингредиентов могут идти дольше, чем ждёт показ карточки.
            val recipe = withTimeoutOrNull(PRICE_LOOKUP_MS) { repository.getRecipeById(RecipeId(recipeId)).getOrNull() }
                ?: return@forEach
            val totalWeight = recipe.totalWeightGrams.takeIf { it > 0.0 }
                ?: RecipeNutritionCalculator.calculateSummary(recipe.ingredients).totalWeightGrams
            val cost = RecipeNutritionCalculator.calculatePortionCost(recipe.estimatedCost, totalWeight, record.weightGrams)
                ?.takeIf { it.amountMinor > 0L } ?: return@forEach
            diaryRepository.updateEntry(record.copy(cost = cost))
                .onFailure { if (it is CancellationException) throw it }
        }
    }.catch { error -> if (error is CancellationException) throw error }.flowOn(dispatchers.io)

    private fun executeMoveRecordToMeal(command: DiaryCommand.MoveRecordToMeal): Flow<DiaryEvent> = flow {
        val record = diaryRepository.getEntryById(command.recordId) ?: return@flow
        if (record.mealType == command.targetMealType) return@flow
        diaryRepository.updateEntry(record.copy(mealType = command.targetMealType))
            .onSuccess { emit(DiaryEvent.Internal.RecordMoved(command.targetMealType)) }
            .onFailure { error ->
                if (error is CancellationException) throw error
                emit(DiaryEvent.Internal.Failed(error))
            }
    }.flowOn(dispatchers.io)

    private fun executeSync(): Flow<DiaryEvent> = flow {
        diaryRepository.syncPendingRecords()
            .onSuccess { syncedCount ->
                emit(DiaryEvent.Internal.SyncFinished(syncedCount))
            }
            .onFailure { error ->
                if (error is CancellationException) throw error
                emit(DiaryEvent.Internal.Failed(error))
            }
    }.flowOn(dispatchers.io)

    private fun buildLoadedEvent(
        dayRecords: List<MealRecord>,
        weekRecords: List<MealRecord>,
        profile: Profile?,
        cards: CardInfo,
        burnedCalories: Int = 0,
    ): DiaryEvent.Internal.RecordsLoaded {
        val baseGoal = profile?.nutritionGoal?.takeIf { it.targetCalories > 0 } ?: DEFAULT_GOAL
        // Сожжённые в упражнениях калории увеличивают норму дня: съеденное сравнивается с нормой плюс расход.
        val effectiveGoal = baseGoal.copy(
            targetCalories = baseGoal.targetCalories + ExerciseCalorieCredit.credited(burnedCalories, profile?.goalType),
        )
        val consumed = ConsumedNutrition(
            calories = dayRecords.sumOf { it.nutrition.calories }.roundToInt(),
            proteinsGrams = dayRecords.sumOf { it.nutrition.proteins },
            fatsGrams = dayRecords.sumOf { it.nutrition.fats },
            carbsGrams = dayRecords.sumOf { it.nutrition.carbs },
        )
        val balance = DailyNutritionBalanceCalculator.calculate(
            goal = effectiveGoal,
            consumed = consumed,
        )
        val totalCost = NutritionCalculator.sumMealCost(dayRecords)
        val loggedDates = weekRecords.mapTo(HashSet()) { record ->
            record.recordedAt.toLocalDateTime(timeZone).date
        }
        val showBanner = profile == null || profile.heightCm <= 0 || profile.weightKg <= 0.0

        return DiaryEvent.Internal.RecordsLoaded(
            records = dayRecords,
            balance = balance,
            totalCost = totalCost,
            weeklyBudget = profile?.weeklyBudget ?: 0.0,
            targetCalories = effectiveGoal.targetCalories,
            loggedDatesInWeek = loggedDates,
            showCompleteProfileBanner = showBanner,
            recipePortionWeights = cards.portionWeights,
            productPieceWeights = cards.pieceWeights,
            missingProductCards = if (catalogRepository == null) {
                emptyList()
            } else {
                dayRecords.filter { it.sourceType == EntrySourceType.PRODUCT }
                    .mapNotNull { record -> record.sourceId?.takeIf { it.isNotBlank() && it !in cards.productIds } }
                    .distinct()
            },
            cardPhotos = cards.photos,
            unpricedRecords = if (recipeCatalogRepository == null) {
                emptyList()
            } else {
                dayRecords.filter { record ->
                    record.sourceType == EntrySourceType.RECIPE && (record.cost?.amountMinor ?: 0L) <= 0L &&
                        !record.sourceId.isNullOrBlank()
                }.map { it.id }
            },
            missingRecipeCards = if (recipeCatalogRepository == null) {
                emptyList()
            } else {
                dayRecords.filter { it.sourceType == EntrySourceType.RECIPE }
                    .mapNotNull { record ->
                        record.sourceId?.takeIf { it.isNotBlank() && it !in cards.recipeIdsWithIngredients }
                    }
                    .distinct()
            },
        )
    }

    /** Сведения о карточках на устройстве, нужные записям дневника. */
    private data class CardInfo(
        val portionWeights: Map<RecipeId, Double> = emptyMap(),
        val photos: Map<String, PhotoRef> = emptyMap(),
        val pieceWeights: Map<String, Double> = emptyMap(),
        val productIds: Set<String> = emptySet(),
        val recipeIdsWithIngredients: Set<String> = emptySet(),
    )

    companion object {
        private const val CARD_LOOKUP_MS = 1_500L
        private const val PRICE_LOOKUP_MS = 8_000L
        private const val MAX_CARDS_AT_ONCE = 20

        val DEFAULT_GOAL = NutritionGoal(
            targetCalories = 2000,
            targetProteinsGrams = 120.0,
            targetFatsGrams = 70.0,
            targetCarbsGrams = 250.0,
        )
    }
}
