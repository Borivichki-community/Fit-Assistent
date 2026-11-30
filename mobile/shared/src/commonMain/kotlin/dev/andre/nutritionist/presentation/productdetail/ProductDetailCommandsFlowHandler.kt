package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.repository.CardMarkKind
import dev.andre.nutritionist.domain.repository.CardMarkRepository
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.DiaryRepository
import dev.andre.nutritionist.domain.repository.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase
import dev.andre.nutritionist.domain.usecase.PlannedFood
import dev.andre.nutritionist.domain.usecase.PlannedFoodSource
import dev.andre.nutritionist.presentation.model.loadDetailPlanPicker

class ProductDetailCommandsFlowHandler(
    private val catalogRepository: CatalogRepository,
    private val diaryRepository: DiaryRepository,
    private val profileRepository: ProfileRepository,
    private val userIdProvider: UserIdProvider,
    private val dispatchers: CoroutineDispatchers,
    private val nowProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val timeZone: TimeZone = TimeZone.currentSystemDefault(),
    private val placeFoodInMealPlans: PlaceFoodInMealPlansUseCase? = null,
    private val cardMarks: CardMarkRepository? = null,
) : CommandsFlowHandler<ProductDetailCommand, ProductDetailEvent> {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun handle(commands: Flow<ProductDetailCommand>): Flow<ProductDetailEvent> = channelFlow {
        val actionChannel = Channel<ProductDetailCommand>(Channel.UNLIMITED)

        launch {
            commands.collect { actionChannel.send(it) }
            actionChannel.close()
        }

        launch {
            actionChannel.receiveAsFlow()
                .flatMapMerge { cmd ->
                    when (cmd) {
                        is ProductDetailCommand.Load -> executeLoad(cmd)
                        ProductDetailCommand.LoadPlans -> flow {
                            emit(ProductDetailEvent.Internal.PlansLoaded(loadDetailPlanPicker(placeFoodInMealPlans, userIdProvider.getUserId())))
                        }
                        is ProductDetailCommand.ToggleFavorite -> executeToggleFavorite(cmd.product)
                        is ProductDetailCommand.Save -> executeSave(cmd)
                        is ProductDetailCommand.Publish -> executePublish(cmd)
                        is ProductDetailCommand.Unpublish -> executeUnpublish(cmd)
                        is ProductDetailCommand.CloneToMine -> executeCloneToMine(cmd.product)
                        is ProductDetailCommand.AddToDiary -> executeAddToDiary(cmd)
                    }
                }
                .collect { send(it) }
        }
    }.flowOn(dispatchers.io)

    private fun executeLoad(cmd: ProductDetailCommand.Load): Flow<ProductDetailEvent> = flow {
        val currentUserId = userIdProvider.getUserId()
        val profile = currentUserId?.let { profileRepository.observeProfile(it).firstOrNull() }
        val profileGoal = profile?.nutritionGoal
        val regionId = profile?.regionId
        val dailyTarget = profileGoal?.targetCalories ?: 2000
        val mealRecord = cmd.mealRecordId?.let { diaryRepository.getEntryById(it) }

        val targetProductId = cmd.productId
        if (targetProductId == null) {
            emit(
                ProductDetailEvent.Internal.Loaded(
                    product = null,
                    mealRecord = mealRecord,
                    currentUserId = currentUserId,
                    isFavorite = false,
                    dailyTargetCalories = dailyTarget,
                    dailyGoal = profileGoal,
                ),
            )
            return@flow
        }

        val favoriteSnapshot = catalogRepository.getFavoriteProductById(targetProductId)
        val remoteResult = catalogRepository.getProduct(targetProductId, regionId = regionId)

        val resolvedProduct = remoteResult.fold(
            onSuccess = { remote ->
                if (favoriteSnapshot != null) {
                    catalogRepository.saveFavoriteProductSnapshot(remote)
                }
                remote
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                favoriteSnapshot
            },
        )

        if (resolvedProduct == null && mealRecord == null) {
            val error = remoteResult.exceptionOrNull()
                ?: NoSuchElementException("Продукт не найден")
            emit(ProductDetailEvent.Internal.LoadFailed(error))
            return@flow
        }

        emit(
            ProductDetailEvent.Internal.Loaded(
                product = resolvedProduct,
                mealRecord = mealRecord,
                currentUserId = currentUserId,
                isFavorite = favoriteSnapshot != null,
                dailyTargetCalories = dailyTarget,
                dailyGoal = profileGoal,
            ),
        )
    }

    private fun executeToggleFavorite(product: Product): Flow<ProductDetailEvent> = flow {
        catalogRepository.toggleFavoriteProduct(product)
            .onSuccess { isFav -> emit(ProductDetailEvent.Internal.FavoriteToggled(isFav)) }
            .onFailure { err ->
                if (err is CancellationException) throw err
                emit(ProductDetailEvent.Internal.ActionFailed(err))
            }
    }

    private fun executeSave(cmd: ProductDetailCommand.Save): Flow<ProductDetailEvent> = flow {
        val regionId = userIdProvider.getUserId()
            ?.let { profileRepository.observeProfile(it).firstOrNull() }
            ?.regionId
        val savedResult = when {
            !cmd.persistDraft -> Result.success(cmd.product)
            cmd.existingProductId == null -> {
                catalogRepository.createProduct(
                    product = cmd.product.copy(visibility = ContentVisibility.PRIVATE),
                    priceRubles = cmd.priceRubles,
                    unit = cmd.priceUnit,
                    regionId = regionId,
                )
            }
            cmd.isOwnedByUser -> {
                catalogRepository.updateProduct(
                    product = cmd.product,
                    priceRubles = cmd.priceRubles,
                    unit = cmd.priceUnit,
                    regionId = regionId,
                )
            }
            else -> {
                catalogRepository.createProduct(
                    product = cmd.product.copy(visibility = ContentVisibility.PRIVATE),
                    priceRubles = cmd.priceRubles,
                    unit = cmd.priceUnit,
                    regionId = regionId,
                )
            }
        }

        val savedProduct = savedResult.getOrElse { err ->
            if (err is CancellationException) throw err
            // Keep offline edits in favorite snapshot if offline or favorited
            if (cmd.isFavorite && cmd.existingProductId != null) {
                catalogRepository.saveFavoriteProductSnapshot(cmd.product)
                cmd.product
            } else {
                emit(ProductDetailEvent.Internal.ActionFailed(err))
                return@flow
            }
        }

        if (cmd.isFavorite) {
            catalogRepository.saveFavoriteProductSnapshot(savedProduct)
        }

        var updatedRecord: MealRecord? = null
        if (cmd.originalMealRecord != null) {
            val portionNutrition = NutritionCalculator.calculatePortion(
                nutritionPer100g = savedProduct.nutritionPer100g,
                weightGrams = cmd.portionGrams,
            )
            val portionCost = computePortionCost(cmd.priceRubles, cmd.priceUnit, cmd.portionGrams, cmd.originalMealRecord.cost)
            val newRecord = cmd.originalMealRecord.copy(
                sourceId = savedProduct.id.raw.ifBlank { cmd.originalMealRecord.sourceId },
                nameSnapshot = savedProduct.name,
                weightGrams = cmd.portionGrams,
                nutrition = portionNutrition,
                cost = portionCost,
            )
            diaryRepository.updateEntry(newRecord)
                .onSuccess { updatedRecord = it }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    emit(ProductDetailEvent.Internal.ActionFailed(err))
                    return@flow
                }
        }

        val placement = cmd.placement
        if (placement != null) {
            val user = userIdProvider.getUserId()
            val place = placeFoodInMealPlans
            val result = if (user != null && place != null) {
                place(
                    userId = user,
                    food = PlannedFood(
                        source = PlannedFoodSource.Product(savedProduct.id),
                        name = savedProduct.name,
                        grams = cmd.portionGrams,
                        nutrition = NutritionCalculator.calculatePortion(savedProduct.nutritionPer100g, cmd.portionGrams),
                        cost = computePortionCost(cmd.priceRubles, cmd.priceUnit, cmd.portionGrams, null),
                    ),
                    placement = placement,
                )
            } else {
                Result.failure(IllegalStateException("Meal plans are unavailable"))
            }
            if (cmd.persistDraft) {
            emit(ProductDetailEvent.Internal.Saved(product = savedProduct, updatedMealRecord = updatedRecord))
            }
            result.fold(
                onSuccess = { emit(ProductDetailEvent.Internal.AddedToPlans) },
                onFailure = { emit(ProductDetailEvent.Internal.ActionFailed(it)) },
            )
        } else {
            emit(ProductDetailEvent.Internal.Saved(product = savedProduct, updatedMealRecord = updatedRecord))
        }
    }

    private fun executePublish(cmd: ProductDetailCommand.Publish): Flow<ProductDetailEvent> = flow {
        val regionId = userIdProvider.getUserId()
            ?.let { profileRepository.observeProfile(it).firstOrNull() }
            ?.regionId
        val result = if (cmd.existingProductId != null && cmd.isOwnedByUser) {
            val updateFirst = catalogRepository.updateProduct(
                product = cmd.product,
                priceRubles = cmd.priceRubles,
                unit = cmd.priceUnit,
                regionId = regionId,
            )
            val updated = updateFirst.getOrElse { err ->
                if (err is CancellationException) throw err
                emit(ProductDetailEvent.Internal.ActionFailed(err))
                return@flow
            }
            catalogRepository.publishProduct(updated.id, ContentVisibility.PUBLIC)
        } else {
            catalogRepository.createProduct(
                product = cmd.product.copy(visibility = ContentVisibility.PUBLIC),
                priceRubles = cmd.priceRubles,
                unit = cmd.priceUnit,
                regionId = regionId,
            )
        }

        result
            .onSuccess { published ->
                if (cmd.isFavorite) {
                    catalogRepository.saveFavoriteProductSnapshot(published)
                }
                emit(ProductDetailEvent.Internal.Published(published))
            }
            .onFailure { err ->
                if (err is CancellationException) throw err
                emit(ProductDetailEvent.Internal.ActionFailed(err))
            }
    }

    private fun executeUnpublish(cmd: ProductDetailCommand.Unpublish): Flow<ProductDetailEvent> = flow {
        catalogRepository.publishProduct(cmd.productId, ContentVisibility.PRIVATE)
            .onSuccess { emit(ProductDetailEvent.Internal.Unpublished(it)) }
            .onFailure { err ->
                if (err is CancellationException) throw err
                emit(ProductDetailEvent.Internal.ActionFailed(err))
            }
    }

    private fun executeCloneToMine(product: Product): Flow<ProductDetailEvent> = flow {
        val currentUserId = userIdProvider.getUserId()
        val regionId = currentUserId?.let { profileRepository.observeProfile(it).firstOrNull() }?.regionId
        val primaryPrice = product.prices.firstOrNull()?.price
        val created = catalogRepository.createProduct(
            product = product.copy(visibility = ContentVisibility.PRIVATE),
            priceRubles = primaryPrice?.amount?.let { it.amountMinor / 100.0 },
            unit = primaryPrice?.unit ?: "100G",
            regionId = regionId,
        ).onSuccess {
            cardMarks?.mark(CardLink.OfProduct(product.id), CardMarkKind.COPY, active = true)
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            product.copy(authorId = currentUserId, visibility = ContentVisibility.PRIVATE)
        }
        catalogRepository.saveFavoriteProductSnapshot(created)
        emit(ProductDetailEvent.Internal.Cloned(created))
    }

    private fun executeAddToDiary(cmd: ProductDetailCommand.AddToDiary): Flow<ProductDetailEvent> = flow {
        val product = if (cmd.product.id.raw.isBlank()) {
            val region = userIdProvider.getUserId()?.let { profileRepository.observeProfile(it).firstOrNull()?.regionId }
            catalogRepository.createProduct(
                product = cmd.product.copy(visibility = ContentVisibility.PRIVATE),
                priceRubles = cmd.priceRubles,
                unit = cmd.priceUnit,
                regionId = region,
            ).getOrElse { error ->
                if (error is CancellationException) throw error
                emit(ProductDetailEvent.Internal.ActionFailed(error))
                return@flow
            }.also { emit(ProductDetailEvent.Internal.Saved(product = it, updatedMealRecord = null)) }
        } else {
            cmd.product
        }
        val nutrition = NutritionCalculator.calculatePortion(
            nutritionPer100g = cmd.product.nutritionPer100g,
            weightGrams = cmd.portionGrams,
        )
        val cost = computePortionCost(cmd.priceRubles, cmd.priceUnit, cmd.portionGrams, null)
        val dates = (listOf(cmd.dateEpochMs) + cmd.additionalDatesEpochMs).distinct()
        val saved = dates.map { dateEpochMs ->
            saveDiaryRecord(cmd.copy(product = product), dateEpochMs, nutrition, cost).getOrElse { error ->
                if (error is CancellationException) throw error
                emit(ProductDetailEvent.Internal.ActionFailed(error))
                return@flow
            }
        }
        emit(ProductDetailEvent.Internal.AddedToDiary(saved.last()))
    }

    private suspend fun saveDiaryRecord(
        cmd: ProductDetailCommand.AddToDiary,
        dateEpochMs: Long,
        nutrition: dev.andre.nutritionist.domain.model.NutritionFacts,
        cost: Money?,
    ): Result<MealRecord> {
        val record = MealRecord(
            id = MealRecordId.generate(),
            mealType = cmd.mealType,
            recordedAt = resolveRecordedAt(dateEpochMs),
            sourceType = EntrySourceType.PRODUCT,
            sourceId = cmd.product.id.raw.ifBlank { null },
            nameSnapshot = cmd.product.name,
            weightGrams = cmd.portionGrams,
            nutrition = nutrition,
            cost = cost,
            idempotencyKey = IdempotencyKey.generate(),
            syncStatus = SyncStatus.PENDING,
        )
        return diaryRepository.addEntry(record)
    }

    private fun computePortionCost(
        unitPriceRubles: Double?,
        unit: String,
        portionGrams: Double,
        fallback: Money?,
    ): Money? {
        if (unitPriceRubles == null || unitPriceRubles <= 0.0) return fallback
        return ProductPriceCalculator.calculatePortionCostFromRubles(
            priceRubles = unitPriceRubles,
            unit = unit,
            weightGrams = portionGrams,
        )
    }

    private fun resolveRecordedAt(dateEpochMs: Long): Instant {
        val nowInstant = Instant.fromEpochMilliseconds(nowProvider())
        if (dateEpochMs <= 0L) return nowInstant
        val targetDate = Instant.fromEpochMilliseconds(dateEpochMs).toLocalDateTime(timeZone).date
        val nowDateTime = nowInstant.toLocalDateTime(timeZone)
        if (targetDate == nowDateTime.date) return nowInstant
        return Instant.fromEpochMilliseconds(dateEpochMs + NOON_OFFSET_MILLIS)
    }

    companion object {
        private const val NOON_OFFSET_MILLIS: Long = 12L * 3_600_000L
    }
}
