package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.domain.calculator.PieceSteps
import dev.andre.nutritionist.domain.model.CustomTag
import dev.andre.nutritionist.domain.calculator.ProductPriceCalculator
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RegionId
import dev.andre.nutritionist.domain.model.RegionalPrice
import dev.andre.nutritionist.domain.model.asOwnCopy
import dev.andre.nutritionist.domain.model.isPendingUpload
import dev.andre.nutritionist.presentation.formatters.NutritionFormatter

import dev.andre.nutritionist.presentation.model.DetailPlanPicker
import dev.andre.nutritionist.presentation.formatters.ErrorMessageFormatter

class ProductDetailUpdate :
    DslUpdate<ProductDetailState, ProductDetailEvent, ProductDetailCommand, ProductDetailNews>() {

    override fun NextBuilder<ProductDetailState, ProductDetailCommand, ProductDetailNews>.update(
        event: ProductDetailEvent,
    ) {
        when (event) {
            is ProductDetailEvent.Ui.Init -> {
                val initialWeight = event.initialWeightGrams?.takeIf { it > 0.0 } ?: 100.0
                if (event.productId == null && event.mealRecordId == null) {
                    state {
                        ProductDetailState(
                            productId = null,
                            isEditable = true,
                            mealRecordId = null,
                            targetMealType = event.mealType,
                            dateEpochMs = event.dateEpochMs,
                            visibility = ContentVisibility.PRIVATE,
                            caloriesInput = "0",
                            proteinsInput = "0",
                            fatsInput = "0",
                            carbsInput = "0",
                            portionGrams = initialWeight,
                            content = ProductDetailState.Content.Ready(),
                        )
                    }
                    commands(ProductDetailCommand.Load(productId = null, mealRecordId = null))
                } else {
                    state {
                        ProductDetailState(
                            productId = event.productId,
                            isEditable = event.isEditable,
                            mealRecordId = event.mealRecordId,
                            targetMealType = event.mealType,
                            dateEpochMs = event.dateEpochMs,
                            portionGrams = initialWeight,
                            hasChosenPortion = event.initialWeightGrams != null,
                            content = ProductDetailState.Content.Loading,
                        )
                    }
                    commands(
                        ProductDetailCommand.Load(
                            productId = event.productId,
                            mealRecordId = event.mealRecordId,
                            isMine = event.isEditable || event.mealRecordId != null,
                        ),
                    )
                }
            }

            is ProductDetailEvent.Ui.NameChanged -> ifEditable { copy(name = event.value) }
            is ProductDetailEvent.Ui.CategoryChanged -> ifEditable { copy(category = event.value) }
            is ProductDetailEvent.Ui.BarcodeChanged -> ifEditable { copy(barcode = event.value) }
            is ProductDetailEvent.Ui.DescriptionChanged -> ifEditable { copy(description = event.value) }
            is ProductDetailEvent.Ui.ManufacturerChanged -> ifEditable { copy(manufacturer = event.value) }
            is ProductDetailEvent.Ui.CountryChanged -> ifEditable { copy(country = event.value) }
            is ProductDetailEvent.Ui.ShelfLifeChanged -> ifEditable { copy(shelfLife = event.value) }
            is ProductDetailEvent.Ui.StorageConditionsChanged -> ifEditable { copy(storageConditions = event.value) }
            is ProductDetailEvent.Ui.CaloriesChanged -> ifEditable { copy(caloriesInput = event.value) }
            is ProductDetailEvent.Ui.ProteinsChanged -> ifEditable { copy(proteinsInput = event.value) }
            is ProductDetailEvent.Ui.FatsChanged -> ifEditable { copy(fatsInput = event.value) }
            is ProductDetailEvent.Ui.CarbsChanged -> ifEditable { copy(carbsInput = event.value) }
            is ProductDetailEvent.Ui.PriceChanged -> ifEditable { copy(priceInput = event.value) }
            is ProductDetailEvent.Ui.PriceUnitChanged -> Unit

            is ProductDetailEvent.Ui.PortionDelta -> {
                val updated = (state.portionGrams + event.deltaGrams).coerceIn(10.0, 2000.0)
                state { copy(portionGrams = updated, portionAmountInput = null, hasChosenPortion = true) }
            }

            is ProductDetailEvent.Ui.PortionSet -> {
                if (event.grams > 0.0) {
                    state {
                        copy(portionGrams = event.grams.coerceIn(1.0, MAX_PORTION_GRAMS), portionAmountInput = null, hasChosenPortion = true)
                    }
                }
            }

            is ProductDetailEvent.Ui.PortionUnitSelected -> {
                val piece = state.pieceWeightGrams
                if (event.inPieces && piece == null) return
                state {
                    copy(
                        isPortionInPieces = event.inPieces,
                        // В штуках количество круглое: 100 г яиц превращаются в 1,5 штуки, а не в 1,67.
                        portionGrams = if (event.inPieces && piece != null) {
                            PieceSteps.nearestHalf(portionGrams / piece) * piece
                        } else {
                            portionGrams
                        },
                        portionAmountInput = null,
                        hasChosenPortion = true,
                    )
                }
            }

            is ProductDetailEvent.Ui.PortionAmountChanged -> {
                val typed = event.value.filter { it.isDigit() || it == ',' || it == '.' }.take(MAX_AMOUNT_LENGTH)
                val unit = state.pieceWeightGrams?.takeIf { state.isPortionInPieces } ?: 1.0
                val grams = parseDecimal(typed)?.times(unit)?.takeIf { it > 0.0 }?.coerceAtMost(MAX_PORTION_GRAMS)
                state { copy(portionAmountInput = typed, portionGrams = grams ?: portionGrams, hasChosenPortion = true) }
            }

            is ProductDetailEvent.Ui.PortionStepped -> {
                val piece = state.pieceWeightGrams?.takeIf { state.isPortionInPieces }
                val grams = if (piece != null) {
                    PieceSteps.next(state.portionGrams / piece, event.isUp) * piece
                } else {
                    (state.portionGrams + if (event.isUp) GRAM_STEP else -GRAM_STEP).coerceIn(GRAM_STEP, MAX_PORTION_GRAMS)
                }
                state { copy(portionGrams = grams, portionAmountInput = null, hasChosenPortion = true) }
            }

            is ProductDetailEvent.Ui.PieceWeightChanged -> ifEditable {
                copy(
                    pieceWeightInput = event.value.filter { it.isDigit() || it == ',' || it == '.' }.take(MAX_AMOUNT_LENGTH),
                    isPortionInPieces = false,
                    portionAmountInput = null,
                )
            }

            is ProductDetailEvent.Ui.MealTypeSelected -> {
                state { copy(targetMealType = event.mealType) }
            }

            ProductDetailEvent.Ui.ToggleFavorite -> {
                // Новая карточка, ещё не сохранённая, целиком становится своей: в «Избранное» уходит не пустой снимок.
                if (state.productId == null && state.mealRecordId == null && !state.isFavorite) {
                    val ready = state.content as? ProductDetailState.Content.Ready ?: return
                    if (ready.isSaving) return
                    if (state.name.isBlank()) {
                        news(ProductDetailNews.ShowSnackbar("Введите название продукта"))
                        return
                    }
                    val product = buildDraftProduct(state) ?: return
                    state { copy(isFavorite = true, content = ready.copy(isSaving = true)) }
                    commands(saveCommand(state, product, null).copy(isFavorite = true, persistDraft = true))
                    return
                }
                val draftProduct = buildDraftProduct(state) ?: return
                state { copy(isFavorite = !isFavorite) }
                commands(ProductDetailCommand.ToggleFavorite(draftProduct))
            }

            ProductDetailEvent.Ui.AddToDiaryClicked -> {
                val ready = state.content as? ProductDetailState.Content.Ready ?: return
                if (ready.isLoggingToDiary) return
                if (state.name.isBlank()) {
                    news(ProductDetailNews.ShowSnackbar("Введите название продукта"))
                    return
                }
                val product = buildDraftProduct(state) ?: return
                val mealType = state.targetMealType ?: dev.andre.nutritionist.domain.model.MealType.LUNCH
                state { copy(content = ready.copy(isLoggingToDiary = true)) }
                commands(
                    ProductDetailCommand.AddToDiary(
                        product = product,
                        portionGrams = state.portionGrams,
                        priceRubles = parseDecimal(state.priceInput),
                        priceUnit = state.priceUnit,
                        mealType = mealType,
                        dateEpochMs = state.dateEpochMs,
                    ),
                )
            }

            is ProductDetailEvent.Ui.AddToDiaryConfirmed -> {
                val ready = state.content as? ProductDetailState.Content.Ready ?: return
                if (ready.isLoggingToDiary || state.name.isBlank()) return
                val product = buildDraftProduct(state) ?: return
                state {
                    copy(
                        targetMealType = event.mealType,
                        dateEpochMs = event.dateEpochMs,
                        content = ready.copy(isLoggingToDiary = true),
                    )
                }
                commands(
                    ProductDetailCommand.AddToDiary(
                        product = product,
                        portionGrams = state.portionGrams,
                        priceRubles = parseDecimal(state.priceInput),
                        priceUnit = state.priceUnit,
                        mealType = event.mealType,
                        dateEpochMs = event.dateEpochMs,
                        additionalDatesEpochMs = event.additionalDatesEpochMs,
                    ),
                )
            }

            ProductDetailEvent.Ui.CloneToMineClicked -> {
                val ready = state.content as? ProductDetailState.Content.Ready ?: return
                if (ready.isSaving) return
                val originId = state.productId ?: return
                val product = buildDraftProduct(state) ?: return
                state { copy(content = ready.copy(isSaving = true)) }
                commands(ProductDetailCommand.CloneToMine(copyOf(state, product, originId), originId))
            }

            ProductDetailEvent.Ui.OpenOwnCopyClicked ->
                state.ownCopyId?.let { news(ProductDetailNews.OpenProduct(it)) }

            ProductDetailEvent.Ui.OpenPlans -> {
                state { copy(planPicker = DetailPlanPicker.Loading) }
                commands(ProductDetailCommand.LoadPlans)
            }

            ProductDetailEvent.Ui.ClosePlans -> state { copy(planPicker = DetailPlanPicker.Closed) }

            is ProductDetailEvent.Ui.PhotoChanged -> {
                val originId = state.productId
                val ready = state.content as? ProductDetailState.Content.Ready
                val isNewPhoto = event.imageId != state.imageId
                val isCopied = state.isCopiedOnChange || state.isOwnPublication
                if (isCopied && originId != null && ready != null && isNewPhoto) {
                    // Фото чужой и опубликованной карточки не меняется: оно достаётся копии, которая тут же
                    // сохраняется.
                    val draft = buildDraftProduct(state)?.copy(imageId = event.imageId) ?: return
                    state { copy(imageId = event.imageId, content = ready.copy(isSaving = true)) }
                    commands(saveCommand(state, copyOf(state, draft, originId), copiedFrom = originId))
                } else {
                    state {
                        copy(imageId = event.imageId, originalProduct = originalProduct?.copy(imageId = event.imageId))
                    }
                }
            }

            is ProductDetailEvent.Ui.DietTagToggled -> ifEditable {
                copy(dietTags = if (event.tag in dietTags) dietTags - event.tag else dietTags + event.tag)
            }

            is ProductDetailEvent.Ui.TagInputChanged -> ifEditable {
                copy(tagInput = event.input.take(CustomTag.MAX_LENGTH + 1))
            }

            ProductDetailEvent.Ui.CustomTagAdded -> ifEditable {
                val added = extraTags.adding(CustomTag.normalize(tagInput))
                // Непринятый ввод остаётся, чтобы его можно было поправить.
                if (added == extraTags) this else copy(extraTags = added, tagInput = "")
            }

            is ProductDetailEvent.Ui.CustomTagRemoved -> ifEditable { copy(extraTags = extraTags.removing(event.tag)) }

            is ProductDetailEvent.Ui.AutoTagToggled -> ifEditable { copy(extraTags = extraTags.toggling(event.tag)) }

            ProductDetailEvent.Ui.SaveClicked, is ProductDetailEvent.Ui.AddToPlansConfirmed -> {
                val placement = (event as? ProductDetailEvent.Ui.AddToPlansConfirmed)?.placement
                val ready = state.content as? ProductDetailState.Content.Ready ?: return
                if ((placement == null && !state.isEditable) || ready.isSaving) return
                if (state.name.isBlank()) {
                    news(ProductDetailNews.ShowSnackbar("Введите название продукта"))
                    return
                }
                val product = buildDraftProduct(state) ?: return
                // «В планы» из записи дневника ничего не меняет ни в дневнике, ни в самой карточке.
                val isOnlyPlanning = placement != null && state.mealRecordId != null
                val originId = state.productId
                val isChanged = isCardChanged(state)
                val isPersisted = state.isEditable && !isOnlyPlanning && isChanged
                val copiedFrom = originId.takeIf { isPersisted && state.isCopiedOnChange }
                val saved = if (copiedFrom != null) copyOf(state, product, copiedFrom) else product
                state { copy(content = ready.copy(isSaving = true)) }
                commands(
                    saveCommand(state, saved, copiedFrom).copy(
                        originalMealRecord = state.originalMealRecord.takeUnless { isOnlyPlanning },
                        placement = placement,
                        persistDraft = isPersisted,
                    ),
                )
            }

            ProductDetailEvent.Ui.PublishClicked -> {
                val ready = state.content as? ProductDetailState.Content.Ready ?: return
                // Чужую карточку публиковать нечего: сначала появляется своя копия.
                if (!state.isEditable || state.isCopiedOnChange || ready.isPublishing) return
                if (state.name.isBlank()) {
                    news(ProductDetailNews.ShowSnackbar("Введите название продукта перед публикацией"))
                    return
                }
                val product = buildDraftProduct(state) ?: return
                state { copy(content = ready.copy(isPublishing = true)) }
                commands(
                    ProductDetailCommand.Publish(
                        existingProductId = state.productId,
                        isOwnedByUser = state.isOwnedByCurrentUser,
                        product = product,
                        priceRubles = parseDecimal(state.priceInput),
                        priceUnit = state.priceUnit,
                        isFavorite = state.isFavorite,
                    ),
                )
            }

            ProductDetailEvent.Ui.UnpublishClicked -> {
                val ready = state.content as? ProductDetailState.Content.Ready ?: return
                val id = state.productId ?: return
                if (!state.isOwnedByCurrentUser || ready.isPublishing) return
                if (state.visibility != ContentVisibility.PUBLIC) return
                state { copy(content = ready.copy(isPublishing = true)) }
                commands(ProductDetailCommand.Unpublish(id))
            }

            ProductDetailEvent.Ui.BackRequested -> {
                val ready = state.content as? ProductDetailState.Content.Ready
                if (ready == null || state.leaveFailed) {
                    news(ProductDetailNews.Leave)
                    return
                }
                if (ready.isSaving) {
                    state { copy(isLeaving = true) }
                    return
                }
                val command = autoSaveCommand(state)
                if (command == null) {
                    news(ProductDetailNews.Leave)
                    return
                }
                state { copy(isLeaving = true, content = ready.copy(isSaving = true)) }
                commands(command)
            }

            ProductDetailEvent.Ui.Retry -> {
                state { copy(content = ProductDetailState.Content.Loading) }
                commands(
                    ProductDetailCommand.Load(
                        productId = state.productId,
                        mealRecordId = state.mealRecordId,
                        isMine = state.isEditable || state.mealRecordId != null,
                    ),
                )
            }

            is ProductDetailEvent.Internal.PlansLoaded -> {
                if (state.planPicker == DetailPlanPicker.Loading) state { copy(planPicker = event.picker) }
            }

            ProductDetailEvent.Internal.AddedToPlans -> {
                state { copy(planPicker = DetailPlanPicker.Closed, content = ProductDetailState.Content.Ready()) }
                // Сначала переход: показ сообщения задержал бы возврат к плану.
                news(ProductDetailNews.AddedToPlans, ProductDetailNews.ShowSnackbar("Добавлено в мои планы"))
            }

            is ProductDetailEvent.Internal.Loaded -> {
                val p = event.product
                val rec = event.mealRecord
                if (p != null) {
                    val primaryPrice = p.prices.firstOrNull()?.price
                    val piece = p.pieceWeightGrams
                    // Новую порцию яйца или банана начинаем с одной штуки.
                    val initialPortion = rec?.weightGrams?.takeIf { it > 0.0 }
                        ?: piece?.takeUnless { state.hasChosenPortion }
                        ?: state.portionGrams
                    state {
                        copy(
                            productId = p.id,
                            currentUserId = event.currentUserId,
                            authorId = p.authorId,
                            visibility = p.visibility,
                            isVerified = p.isVerified,
                            isFavorite = event.isFavorite,
                            dailyTargetCalories = event.dailyTargetCalories.coerceAtLeast(1),
                            dailyGoal = event.dailyGoal,
                            name = p.name,
                            category = p.category,
                            barcode = p.barcode.orEmpty(),
                            description = p.description.orEmpty(),
                            manufacturer = p.manufacturer.orEmpty(),
                            country = p.country.orEmpty(),
                            shelfLife = p.shelfLife.orEmpty(),
                            storageConditions = p.storageConditions.orEmpty(),
                            dietTags = p.tags,
                            extraTags = p.extraTags,
                            tagInput = "",
                            imageId = p.imageId,
                            caloriesInput = NutritionFormatter.formatMacroValue(p.nutritionPer100g.calories),
                            proteinsInput = NutritionFormatter.formatMacroValue(p.nutritionPer100g.proteins),
                            fatsInput = NutritionFormatter.formatMacroValue(p.nutritionPer100g.fats),
                            carbsInput = NutritionFormatter.formatMacroValue(p.nutritionPer100g.carbs),
                            priceInput = primaryPrice?.let { formatRublesInput(ProductPriceCalculator.per100gCost(it)) }.orEmpty(),
                            priceUnit = "100G",
                            portionGrams = initialPortion,
                            pieceWeightInput = pieceInput(piece),
                            isPortionInPieces = piece != null && PieceSteps.isWholeHalves(initialPortion / piece),
                            portionAmountInput = null,
                            targetMealType = rec?.mealType ?: targetMealType,
                            originalProduct = p,
                            originalMealRecord = rec,
                            copyId = event.copyId,
                            ownCopyId = event.ownCopyId,
                            content = ProductDetailState.Content.Ready(),
                        )
                    }
                } else if (rec != null) {
                    val factor = if (rec.weightGrams > 0.0) 100.0 / rec.weightGrams else 1.0
                    state {
                        copy(
                            currentUserId = event.currentUserId,
                            isFavorite = event.isFavorite,
                            dailyTargetCalories = event.dailyTargetCalories.coerceAtLeast(1),
                            dailyGoal = event.dailyGoal,
                            name = rec.nameSnapshot,
                            caloriesInput = NutritionFormatter.formatMacroValue(rec.nutrition.calories * factor),
                            proteinsInput = NutritionFormatter.formatMacroValue(rec.nutrition.proteins * factor),
                            fatsInput = NutritionFormatter.formatMacroValue(rec.nutrition.fats * factor),
                            carbsInput = NutritionFormatter.formatMacroValue(rec.nutrition.carbs * factor),
                            priceInput = rec.cost?.let { formatRublesInput(it * factor) }.orEmpty(),
                            portionGrams = rec.weightGrams.takeIf { it > 0.0 } ?: 100.0,
                            targetMealType = rec.mealType,
                            originalMealRecord = rec,
                            content = ProductDetailState.Content.Ready(),
                        )
                    }
                } else {
                    state {
                        copy(
                            currentUserId = event.currentUserId,
                            dailyTargetCalories = event.dailyTargetCalories.coerceAtLeast(1),
                            dailyGoal = event.dailyGoal,
                            content = ProductDetailState.Content.Ready(),
                        )
                    }
                }
            }

            is ProductDetailEvent.Internal.LoadFailed -> {
                val message = ErrorMessageFormatter.format(event.error, "Не удалось загрузить продукт")
                state { copy(content = ProductDetailState.Content.Error(message)) }
            }

            is ProductDetailEvent.Internal.FavoriteToggled -> {
                state { copy(isFavorite = event.isFavorite) }
                val msg = if (event.isFavorite) "Добавлено в избранное" else "Удалено из избранного"
                news(ProductDetailNews.ShowSnackbar(msg))
            }

            is ProductDetailEvent.Internal.Saved -> {
                val isLeaving = state.isLeaving
                val saved = event.product
                val primaryPrice = saved.prices.firstOrNull()?.price
                val isUnpublished = event.copiedFrom == null && state.productId == saved.id &&
                    state.visibility == ContentVisibility.PUBLIC && saved.visibility != ContentVisibility.PUBLIC
                val isPublicationCopied = event.copiedFrom != null && state.isOwnPublication
                state {
                    copy(
                        productId = saved.id,
                        authorId = saved.authorId ?: currentUserId,
                        visibility = saved.visibility,
                        originalProduct = saved,
                        isVerified = saved.isVerified,
                        barcode = saved.barcode.orEmpty(),
                        dietTags = saved.tags,
                        extraTags = saved.extraTags,
                        tagInput = "",
                        // Ещё не отправленное фото новее того, что вернулось с карточкой.
                        imageId = imageId?.takeIf { it.isPendingUpload } ?: saved.imageId,
                        ownCopyId = null,
                        originalMealRecord = event.updatedMealRecord ?: originalMealRecord,
                        priceInput = primaryPrice?.let { formatRublesInput(ProductPriceCalculator.per100gCost(it)) } ?: priceInput,
                        content = ProductDetailState.Content.Ready(),
                    )
                }
                val message = when {
                    isPublicationCopied -> "Сохранена копия. Опубликованная карточка не изменилась"
                    event.copiedFrom != null -> "Сохранена ваша копия. Оригинал не изменился"
                    isUnpublished -> "Изменения сохранены. Продукт снят с публикации"
                    event.updatedMealRecord != null -> "Изменения сохранены"
                    state.isFavorite -> "Продукт сохранён и добавлен в избранное"
                    else -> "Продукт сохранён"
                }
                if (isLeaving) {
                    state { copy(isLeaving = false) }
                    val record = event.updatedMealRecord
                    news(if (record != null) ProductDetailNews.DiaryEntryUpdated(record) else ProductDetailNews.Leave)
                } else if (event.updatedMealRecord != null) {
                    news(
                        ProductDetailNews.DiaryEntryUpdated(event.updatedMealRecord),
                        ProductDetailNews.ShowSnackbar(message),
                    )
                } else {
                    news(
                        ProductDetailNews.SavedAndUpdated(saved.id),
                        ProductDetailNews.ShowSnackbar(message),
                    )
                }
            }

            is ProductDetailEvent.Internal.Published -> {
                // Поля показывают опубликованную карточку: иначе уход с неё принял бы расхождение за правку.
                val draftPrices = buildDraftProduct(state)?.prices.orEmpty()
                val published = event.product.let { it.copy(prices = it.prices.ifEmpty { draftPrices }) }
                val price = published.prices.firstOrNull()?.price
                state {
                    copy(
                        productId = published.id,
                        authorId = published.authorId ?: currentUserId,
                        visibility = published.visibility,
                        name = published.name,
                        category = published.category,
                        barcode = published.barcode.orEmpty(),
                        description = published.description.orEmpty(),
                        manufacturer = published.manufacturer.orEmpty(),
                        country = published.country.orEmpty(),
                        shelfLife = published.shelfLife.orEmpty(),
                        storageConditions = published.storageConditions.orEmpty(),
                        pieceWeightInput = pieceInput(published.pieceWeightGrams),
                        caloriesInput = NutritionFormatter.formatMacroValue(published.nutritionPer100g.calories),
                        proteinsInput = NutritionFormatter.formatMacroValue(published.nutritionPer100g.proteins),
                        fatsInput = NutritionFormatter.formatMacroValue(published.nutritionPer100g.fats),
                        carbsInput = NutritionFormatter.formatMacroValue(published.nutritionPer100g.carbs),
                        priceInput = price?.let { formatRublesInput(ProductPriceCalculator.per100gCost(it)) }.orEmpty(),
                        priceUnit = "100G",
                        dietTags = published.tags,
                        extraTags = published.extraTags,
                        tagInput = "",
                        originalProduct = published,
                        copyId = event.nextCopyId,
                        ownCopyId = null,
                        content = ProductDetailState.Content.Ready(),
                    )
                }
                news(ProductDetailNews.ShowSnackbar("Продукт опубликован в общий каталог"))
            }

            is ProductDetailEvent.Internal.Unpublished -> {
                state {
                    copy(
                        visibility = event.product.visibility,
                        originalProduct = event.product,
                        content = ProductDetailState.Content.Ready(),
                    )
                }
                news(ProductDetailNews.ShowSnackbar("Продукт снят с публикации"))
            }

            is ProductDetailEvent.Internal.Cloned -> {
                val cloned = event.product
                state {
                    copy(
                        productId = cloned.id,
                        isEditable = true,
                        authorId = cloned.authorId ?: currentUserId,
                        visibility = cloned.visibility,
                        isFavorite = true,
                        dietTags = cloned.tags,
                        extraTags = cloned.extraTags,
                        tagInput = "",
                        imageId = cloned.imageId,
                        pieceWeightInput = pieceInput(cloned.pieceWeightGrams),
                        originalProduct = cloned,
                        isVerified = cloned.isVerified,
                        content = ProductDetailState.Content.Ready(),
                    )
                }
                news(ProductDetailNews.ShowSnackbar("Ваша копия добавлена в «Избранное»"))
            }

            is ProductDetailEvent.Internal.AddedToDiary -> {
                state { copy(content = ProductDetailState.Content.Ready()) }
                news(
                    ProductDetailNews.DiaryEntryAdded(event.record),
                    ProductDetailNews.ShowSnackbar("Добавлено в рацион"),
                )
            }

            is ProductDetailEvent.Internal.ActionFailed -> {
                if (state.isLeaving) state { copy(isLeaving = false, leaveFailed = true) }
                val message = ErrorMessageFormatter.format(event.error, "Не удалось выполнить операцию")
                state {
                    copy(
                        content = if (content is ProductDetailState.Content.Ready) {
                            ProductDetailState.Content.Ready()
                        } else {
                            content
                        },
                    )
                }
                news(ProductDetailNews.ShowSnackbar(message))
            }
        }
    }

    /** Что сохранить при уходе с карточки; null — изменений нет или сохранять нечего. */
    private fun autoSaveCommand(state: ProductDetailState): ProductDetailCommand.Save? {
        if (state.name.isBlank()) return null
        val record = state.originalMealRecord
        val mealType = state.targetMealType ?: record?.mealType
        val isRecordMoved = record != null && (state.portionGrams != record.weightGrams || mealType != record.mealType)
        val isCardEdited = state.isEditable && when {
            state.productId != null -> isCardChanged(state)
            // Запись без карточки: изменением считается то, что поменяли в самих полях.
            record != null -> isRecordEdited(state, record)
            // Новая карточка добавляется явно, а не при уходе.
            else -> false
        }
        if (!isCardEdited && (!isRecordMoved || record == null)) return null
        val product = buildDraftProduct(state) ?: return null
        val copiedFrom = state.productId?.takeIf { isCardEdited && state.isCopiedOnChange }
        val saved = if (copiedFrom != null) copyOf(state, product, copiedFrom) else product
        return saveCommand(state, saved, copiedFrom).copy(
            originalMealRecord = record?.copy(mealType = mealType ?: record.mealType),
            persistDraft = isCardEdited,
        )
    }

    private fun isRecordEdited(state: ProductDetailState, record: MealRecord): Boolean {
        val factor = if (record.weightGrams > 0.0) 100.0 / record.weightGrams else 1.0
        return state.name != record.nameSnapshot ||
            state.caloriesInput != NutritionFormatter.formatMacroValue(record.nutrition.calories * factor) ||
            state.proteinsInput != NutritionFormatter.formatMacroValue(record.nutrition.proteins * factor) ||
            state.fatsInput != NutritionFormatter.formatMacroValue(record.nutrition.fats * factor) ||
            state.carbsInput != NutritionFormatter.formatMacroValue(record.nutrition.carbs * factor)
    }

    private fun saveCommand(state: ProductDetailState, product: Product, copiedFrom: ProductId?) =
        ProductDetailCommand.Save(
            existingProductId = state.productId.takeIf { copiedFrom == null },
            isOwnedByUser = state.isOwnedByCurrentUser,
            product = product,
            priceRubles = parseDecimal(state.priceInput),
            priceUnit = state.priceUnit,
            portionGrams = state.portionGrams,
            mealRecordId = state.mealRecordId,
            originalMealRecord = state.originalMealRecord,
            isFavorite = state.isFavorite,
            copiedFrom = copiedFrom,
        )

    private fun copyOf(state: ProductDetailState, draft: Product, originId: ProductId): Product {
        val copy = draft.asOwnCopy(state.copyId ?: ProductId(""), state.currentUserId, source = originId)
        // Свой штрихкод, введённый вместо чужого, остаётся за копией.
        val ownBarcode = draft.barcode?.takeIf { it != state.originalProduct?.barcode }
        return copy.copy(barcode = ownBarcode)
    }

    /** Поля сравниваются в том виде, в каком их показали, чтобы округление не считалось изменением. */
    private fun isCardChanged(s: ProductDetailState): Boolean {
        if (s.productId == null) return true
        val original = s.originalProduct ?: return false
        val price = original.prices.firstOrNull()?.price
            ?.let { formatRublesInput(ProductPriceCalculator.per100gCost(it)) }.orEmpty()
        val per100g = original.nutritionPer100g
        return s.name != original.name ||
            s.category != original.category ||
            s.barcode != original.barcode.orEmpty() ||
            s.description != original.description.orEmpty() ||
            s.manufacturer != original.manufacturer.orEmpty() ||
            s.country != original.country.orEmpty() ||
            s.shelfLife != original.shelfLife.orEmpty() ||
            s.storageConditions != original.storageConditions.orEmpty() ||
            s.pieceWeightInput != pieceInput(original.pieceWeightGrams) ||
            s.caloriesInput != NutritionFormatter.formatMacroValue(per100g.calories) ||
            s.proteinsInput != NutritionFormatter.formatMacroValue(per100g.proteins) ||
            s.fatsInput != NutritionFormatter.formatMacroValue(per100g.fats) ||
            s.carbsInput != NutritionFormatter.formatMacroValue(per100g.carbs) ||
            s.priceInput != price ||
            s.dietTags != original.tags ||
            s.extraTags.adding(CustomTag.normalize(s.tagInput)) != original.extraTags
    }

    private inline fun NextBuilder<ProductDetailState, ProductDetailCommand, ProductDetailNews>.ifEditable(
        transform: ProductDetailState.() -> ProductDetailState,
    ) {
        if (!state.isEditable) return
        state(transform)
    }

    private fun buildDraftProduct(s: ProductDetailState): Product? {
        val calories = parseDecimal(s.caloriesInput) ?: s.originalProduct?.nutritionPer100g?.calories ?: 0.0
        val proteins = parseDecimal(s.proteinsInput) ?: s.originalProduct?.nutritionPer100g?.proteins ?: 0.0
        val fats = parseDecimal(s.fatsInput) ?: s.originalProduct?.nutritionPer100g?.fats ?: 0.0
        val carbs = parseDecimal(s.carbsInput) ?: s.originalProduct?.nutritionPer100g?.carbs ?: 0.0
        val id = s.productId ?: ProductId("")
        val parsedPrice = parseDecimal(s.priceInput)
        val prices = if (parsedPrice != null && parsedPrice > 0.0) {
            listOf(
                RegionalPrice(
                    id = s.originalProduct?.prices?.firstOrNull()?.id ?: "",
                    productId = id,
                    regionId = s.originalProduct?.prices?.firstOrNull()?.regionId ?: RegionId(""),
                    price = Price(amount = Money.fromRubles(parsedPrice), unit = s.priceUnit),
                ),
            )
        } else {
            s.originalProduct?.prices.orEmpty()
        }

        return Product(
            id = id,
            name = s.name.trim(),
            barcode = s.barcode.trim().ifEmpty { null },
            category = s.category.trim().ifEmpty { "OTHER" },
            nutritionPer100g = NutritionFacts(
                calories = calories.coerceAtLeast(0.0),
                proteins = proteins.coerceAtLeast(0.0),
                fats = fats.coerceAtLeast(0.0),
                carbs = carbs.coerceAtLeast(0.0),
            ),
            prices = prices,
            authorId = s.authorId,
            visibility = s.visibility,
            description = s.description.trim().ifEmpty { null },
            manufacturer = s.manufacturer.trim().ifEmpty { null },
            country = s.country.trim().ifEmpty { null },
            shelfLife = s.shelfLife.trim().ifEmpty { null },
            storageConditions = s.storageConditions.trim().ifEmpty { null },
            isVerified = s.isVerified,
            tags = s.dietTags,
            // Набранный, но не добавленный кнопкой хэштег тоже сохраняется.
            extraTags = s.extraTags.adding(CustomTag.normalize(s.tagInput)),
            imageId = s.imageId,
            pieceWeightGrams = s.pieceWeightGrams,
        )
    }

    private fun pieceInput(grams: Double?): String =
        grams?.let { NutritionFormatter.formatMacroValue(it).filter { char -> char.isDigit() || char == ',' } }.orEmpty()

    companion object {
        private const val MAX_PORTION_GRAMS = 5000.0
        private const val GRAM_STEP = 10.0
        private const val MAX_AMOUNT_LENGTH = 6

        fun parseDecimal(raw: String): Double? =
            raw.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.toDoubleOrNull()

        private fun formatRublesInput(money: Money): String {
            val whole = money.amountMinor / 100L
            val cents = (money.amountMinor % 100L).toInt()
            return if (cents == 0) {
                whole.toString()
            } else {
                "$whole.${cents.toString().padStart(2, '0')}"
            }
        }
    }
}
