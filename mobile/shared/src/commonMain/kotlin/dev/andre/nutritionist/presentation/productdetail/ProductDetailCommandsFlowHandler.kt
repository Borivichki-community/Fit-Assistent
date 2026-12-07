package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.presentation.formatters.DateFormatter
import dev.andre.nutritionist.domain.model.DRAFT_CARD_ID
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.domain.auth.UserIdProvider
import dev.andre.nutritionist.domain.calculator.NutritionCalculator
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.coroutines.CoroutineDispatchers
import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.repository.PhotoRepository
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
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase
import dev.andre.nutritionist.domain.usecase.PlannedFood
import dev.andre.nutritionist.domain.usecase.PlannedFoodSource
import dev.andre.nutritionist.domain.usecase.ReplaceWithOwnCopyUseCase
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
    private val replaceWithOwnCopy: ReplaceWithOwnCopyUseCase? = null,
    private val photoRepository: PhotoRepository? = null,
    /** Тренер правит запись клиента: меняется только запись, карточка продукта тренеру не создаётся. */
    private val writeTarget: dev.andre.nutritionist.domain.coaching.DiaryWriteTarget? = null,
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
                        is ProductDetailCommand.CloneToMine -> executeCloneToMine(cmd)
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
        // Карточка, уже лежащая на устройстве, открывается сразу: молчащий сервер её не задерживает.
        val remoteResult = if (favoriteSnapshot != null || mealRecord != null) {
            withTimeoutOrNull(LOCAL_FIRST_MILLIS) { catalogRepository.getProduct(targetProductId, regionId = regionId) }
                ?: Result.failure(DomainError.NetworkUnavailable("The server has not answered yet"))
        } else {
            catalogRepository.getProduct(targetProductId, regionId = regionId)
        }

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

        if (cmd.isMine && resolvedProduct != null) catalogRepository.keepProductOnDevice(resolvedProduct)
        val ownCopy = resolvedProduct
            ?.takeIf { it.authorId != currentUserId || it.visibility == ContentVisibility.PUBLIC }
            ?.let { catalogRepository.findOwnCopy(it.id) }

        emit(
            ProductDetailEvent.Internal.Loaded(
                product = resolvedProduct,
                copyId = ProductId.generate(),
                ownCopyId = ownCopy?.id,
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

    private fun executeSave(command: ProductDetailCommand.Save): Flow<ProductDetailEvent> = flow {
        val clientRecord = writeTarget?.current?.value?.editing
            ?.takeIf { it.id == command.originalMealRecord?.id }
        val cmd = if (clientRecord == null) {
            command
        } else {
            val sourceId = clientRecord.sourceId?.takeIf { it.isNotBlank() }
            command.copy(
                product = sourceId?.let { command.product.copy(id = ProductId(it)) } ?: command.product,
                persistDraft = false,
                copiedFrom = null,
                isFavorite = false,
                placement = null,
            )
        }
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
            // Репозиторий без связи сохраняет сам; снимок избранного — запас на тот же случай.
            if (cmd.isFavorite && cmd.existingProductId != null && err is DomainError.NetworkUnavailable) {
                catalogRepository.saveFavoriteProductSnapshot(cmd.product)
                cmd.product
            } else {
                emit(ProductDetailEvent.Internal.ActionFailed(err))
                return@flow
            }
        }

        val isCreated = cmd.persistDraft && cmd.existingProductId == null
        if (cmd.copiedFrom != null) {
            replaceOrigin(cmd.copiedFrom, savedProduct)?.let { emit(ProductDetailEvent.Internal.ActionFailed(it)) }
        }
        // Своя новая карточка должна находиться и без связи, поэтому попадает в «Избранное».
        val isNewCard = isCreated && cmd.copiedFrom == null && cmd.placement == null &&
            cmd.originalMealRecord == null
        if (cmd.isFavorite || isNewCard) {
            catalogRepository.saveFavoriteProductSnapshot(savedProduct)
        }
        // С новой карточки сразу уходят в план: выбранное на ней фото переезжает к продукту здесь.
        if (isCreated && cmd.copiedFrom == null && cmd.placement != null) takeDraftPhoto(savedProduct.id)
        // Фото, выбранное до появления карточки на сервере, уходит сразу после неё.
        if (isCreated) photoRepository?.sendNewCardPhotos()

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
            catalogRepository.keepProductOnDevice(savedProduct)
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
                emit(ProductDetailEvent.Internal.Saved(savedProduct, updatedRecord, cmd.copiedFrom))
            }
            result.fold(
                onSuccess = { emit(ProductDetailEvent.Internal.AddedToPlans) },
                onFailure = { emit(ProductDetailEvent.Internal.ActionFailed(it)) },
            )
        } else {
            emit(ProductDetailEvent.Internal.Saved(savedProduct, updatedRecord, cmd.copiedFrom))
        }
    }

    /** Возвращает ошибку замены; сама копия к этому моменту уже сохранена. */
    private suspend fun replaceOrigin(originId: ProductId, copy: Product): Throwable? {
        val user = userIdProvider.getUserId() ?: return null
        return replaceWithOwnCopy?.invoke(originId, copy, user)?.exceptionOrNull()
    }

    private fun executePublish(cmd: ProductDetailCommand.Publish): Flow<ProductDetailEvent> = flow {
        val regionId = userIdProvider.getUserId()
            ?.let { profileRepository.observeProfile(it).firstOrNull() }
            ?.regionId
        // Сначала сохраняется карточка (изменение снимает прежнюю публикацию), затем она публикуется.
        val saveFirst = if (cmd.existingProductId != null && cmd.isOwnedByUser) {
            catalogRepository.updateProduct(
                product = cmd.product,
                priceRubles = cmd.priceRubles,
                unit = cmd.priceUnit,
                regionId = regionId,
            )
        } else {
            catalogRepository.createProduct(
                product = cmd.product.copy(visibility = ContentVisibility.PRIVATE),
                priceRubles = cmd.priceRubles,
                unit = cmd.priceUnit,
                regionId = regionId,
            )
        }
        val saved = saveFirst.getOrElse { err ->
            if (err is CancellationException) throw err
            emit(ProductDetailEvent.Internal.ActionFailed(err))
            return@flow
        }
        // Карточка должна дойти до сервера раньше фото: фото, отправленное после публикации, сняло бы её с неё.
        userIdProvider.getUserId()?.let { catalogRepository.syncPendingProducts(it) }
        photoRepository?.syncPendingCardPhotos()
        val result = catalogRepository.publishProduct(saved.id, ContentVisibility.PUBLIC)

        result
            .onSuccess { published ->
                if (cmd.isFavorite) {
                    catalogRepository.saveFavoriteProductSnapshot(published)
                }
                emit(ProductDetailEvent.Internal.Published(published, nextCopyId = ProductId.generate()))
            }
            .onFailure { err ->
                if (err is CancellationException) throw err
                // Карточка уже сохранена: показываем её как есть и объясняем, почему не опубликована.
                emit(ProductDetailEvent.Internal.Saved(product = saved, updatedMealRecord = null))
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

    private fun executeCloneToMine(cmd: ProductDetailCommand.CloneToMine): Flow<ProductDetailEvent> = flow {
        val currentUserId = userIdProvider.getUserId()
        val regionId = currentUserId?.let { profileRepository.observeProfile(it).firstOrNull() }?.regionId
        val primaryPrice = cmd.product.prices.firstOrNull()?.price
        val created = catalogRepository.createProduct(
            product = cmd.product,
            priceRubles = primaryPrice?.amount?.let { it.amountMinor / 100.0 },
            unit = primaryPrice?.unit ?: "100G",
            regionId = regionId,
        ).getOrElse { err ->
            if (err is CancellationException) throw err
            emit(ProductDetailEvent.Internal.ActionFailed(err))
            return@flow
        }
        replaceOrigin(cmd.originId, created)?.let { emit(ProductDetailEvent.Internal.ActionFailed(it)) }
        catalogRepository.saveFavoriteProductSnapshot(created)
        emit(ProductDetailEvent.Internal.Cloned(created))
    }

    private suspend fun takeDraftPhoto(id: ProductId) {
        photoRepository?.movePendingCardPhoto(
            PhotoTarget.OfProduct(ProductId(DRAFT_CARD_ID)),
            PhotoTarget.OfProduct(id),
        )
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
            }.also {
                takeDraftPhoto(it.id)
                photoRepository?.sendNewCardPhotos()
                emit(ProductDetailEvent.Internal.Saved(product = it, updatedMealRecord = null))
            }
        } else {
            cmd.product
        }
        // Запись дневника должна открывать карточку и без связи.
        catalogRepository.keepProductOnDevice(product)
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
        return DateFormatter.noonOfDay(dateEpochMs, timeZone)
    }

    companion object {
        /** Сколько открывающаяся карточка ждёт сервер, если её копия уже есть на устройстве. */
        private const val LOCAL_FIRST_MILLIS: Long = 2_000L
    }
}
