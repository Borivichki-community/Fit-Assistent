package dev.andre.nutritionist.presentation.coaching

import dev.andre.nutritionist.core.kotea.CommandsFlowHandler
import dev.andre.nutritionist.core.kotea.DslUpdate
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.calculator.RecipeNutritionCalculator
import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.GoalType
import dev.andre.nutritionist.domain.model.MealPlan
import dev.andre.nutritionist.domain.model.TargetPeriod
import dev.andre.nutritionist.domain.usecase.EatenFood
import dev.andre.nutritionist.domain.usecase.GenerateBudgetMenuParams
import dev.andre.nutritionist.domain.usecase.GenerateBudgetMenuUseCase
import dev.andre.nutritionist.domain.usecase.GenerationAllowanceCalculator
import dev.andre.nutritionist.domain.usecase.MenuGenerationProgress
import dev.andre.nutritionist.domain.model.IdempotencyKey
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeSearchCriteria
import dev.andre.nutritionist.domain.model.SyncStatus
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.CatalogRepository
import dev.andre.nutritionist.domain.repository.ClientDiaryRepository
import dev.andre.nutritionist.domain.repository.RecipeCatalogRepository
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Какую запись клиента редактирует тренер; [record] == null — новую. */
data class ClientEntryTarget(
    val clientId: UserId,
    val date: LocalDate,
    val mealType: MealType,
    val record: MealRecord?,
    /** Нормы клиента и уже съеденное за день: по ним ИИ подбирает блюдо на остаток. null - ИИ недоступен. */
    val context: ClientDayContext? = null,
)

/** Что известно о дне клиента для подбора блюда ИИ. */
data class ClientDayContext(
    val goal: NutritionFacts,
    val goalType: GoalType,
    val dailyBudget: Money?,
    val eaten: List<EatenFood>,
)

enum class EntryField { NAME, WEIGHT, CALORIES, PROTEINS, FATS, CARBS }

/** Состав и цена одного грамма: по ним пересчитывается порция при смене веса. */
data class PortionBase(val perGram: NutritionFacts, val costMinorPerGram: Double?)

/** Найденный продукт или рецепт, который можно положить клиенту в дневник. */
data class FoodOption(
    val sourceType: EntrySourceType,
    /** null у личной карточки тренера: клиент не сможет её открыть. */
    val sourceId: String?,
    val title: String,
    val per100g: NutritionFacts,
    val defaultWeightGrams: Double,
    val costMinorPerGram: Double?,
)

data class ClientEntryForm(
    val target: ClientEntryTarget,
    val recordId: MealRecordId,
    val key: IdempotencyKey,
    val mealType: MealType,
    val fields: Map<EntryField, String>,
    val sourceType: EntrySourceType,
    val sourceId: String?,
    val portion: PortionBase?,
    val cost: Money?,
    val query: String = "",
    val search: Search = Search.Idle,
    val isSaving: Boolean = false,
    val wasSent: Boolean = false,
    val isDeleteAsked: Boolean = false,
    val error: String? = null,
) {
    sealed interface Search {
        data object Idle : Search
        data object Running : Search
        data class Found(val options: List<FoodOption>) : Search
        data object Failed : Search
    }

    fun text(field: EntryField): String = fields[field].orEmpty()
}

data class ClientEntryState(val form: ClientEntryForm? = null)

sealed interface ClientEntryEvent {
    sealed interface Ui : ClientEntryEvent {
        data class Open(val target: ClientEntryTarget) : Ui
        data object Close : Ui
        data class FieldChanged(val field: EntryField, val text: String) : Ui
        data class MealTypeSelected(val type: MealType) : Ui
        data class QueryChanged(val text: String) : Ui
        data object SearchClicked : Ui

        /** Показать избранные продукты и свои рецепты тренера без поиска. */
        data object FavoritesClicked : Ui

        /** Подобрать блюдо ИИ на остаток нормы клиента в этом приёме пищи. */
        data object GenerateClicked : Ui
        data class OptionPicked(val index: Int) : Ui
        data object SaveClicked : Ui
        data object DeleteClicked : Ui
        data object DeleteConfirmed : Ui
        data object DeleteDismissed : Ui
    }

    sealed interface Internal : ClientEntryEvent {
        data class Found(val query: String, val options: List<FoodOption>) : Internal
        data class SearchFailed(val query: String) : Internal
        data class GenerationFailed(val message: String) : Internal
        data class Done(val id: MealRecordId, val message: String) : Internal
        data class Failed(val id: MealRecordId, val message: String) : Internal
    }
}

sealed interface ClientEntryCommand {
    data class Search(val query: String) : ClientEntryCommand
    data object LoadFavorites : ClientEntryCommand
    data class Generate(
        val context: ClientDayContext,
        val mealType: MealType,
        val shownTitles: List<String>,
    ) : ClientEntryCommand
    data class Save(val clientId: UserId, val record: MealRecord, val isNew: Boolean) : ClientEntryCommand
    data class Delete(val clientId: UserId, val id: MealRecordId) : ClientEntryCommand
}

sealed interface ClientEntryNews {
    data class Done(val message: String) : ClientEntryNews
}

class ClientEntryUpdate(
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : DslUpdate<ClientEntryState, ClientEntryEvent, ClientEntryCommand, ClientEntryNews>() {

    override fun NextBuilder<ClientEntryState, ClientEntryCommand, ClientEntryNews>.update(event: ClientEntryEvent) {
        when (event) {
            is ClientEntryEvent.Ui.Open -> state { ClientEntryState(open(event.target)) }

            ClientEntryEvent.Ui.Close -> if (state.form?.isSaving != true) state { ClientEntryState() }

            is ClientEntryEvent.Ui.FieldChanged -> edit { it.changed(event.field, event.text) }

            is ClientEntryEvent.Ui.MealTypeSelected -> edit { it.touched().copy(mealType = event.type) }

            is ClientEntryEvent.Ui.QueryChanged -> edit { it.copy(query = event.text.take(MAX_QUERY)) }

            ClientEntryEvent.Ui.SearchClicked -> {
                val form = state.form ?: return
                val query = form.query.trim()
                if (query.length < MIN_QUERY || form.isSaving) return
                state { copy(form = form.copy(query = query, search = ClientEntryForm.Search.Running)) }
                commands(ClientEntryCommand.Search(query))
            }

            ClientEntryEvent.Ui.FavoritesClicked -> {
                val form = state.form ?: return
                if (form.isSaving) return
                state { copy(form = form.copy(query = "", search = ClientEntryForm.Search.Running)) }
                commands(ClientEntryCommand.LoadFavorites)
            }

            ClientEntryEvent.Ui.GenerateClicked -> {
                val form = state.form ?: return
                if (form.isSaving || form.search == ClientEntryForm.Search.Running) return
                val context = form.target.context
                if (context == null) {
                    state { copy(form = form.copy(error = "Нормы клиента неизвестны: ИИ не может подобрать блюдо")) }
                    return
                }
                val shown = (form.search as? ClientEntryForm.Search.Found)?.options.orEmpty().map { it.title }
                state { copy(form = form.copy(query = "", search = ClientEntryForm.Search.Running, error = null)) }
                commands(ClientEntryCommand.Generate(context, form.mealType, shown))
            }

            is ClientEntryEvent.Internal.GenerationFailed -> {
                val form = state.form ?: return
                if (form.search == ClientEntryForm.Search.Running) {
                    state { copy(form = form.copy(search = ClientEntryForm.Search.Idle, error = event.message)) }
                }
            }

            is ClientEntryEvent.Ui.OptionPicked -> edit { form ->
                val options = (form.search as? ClientEntryForm.Search.Found)?.options
                options?.getOrNull(event.index)?.let { form.picked(it) } ?: form
            }

            ClientEntryEvent.Ui.SaveClicked -> {
                val form = state.form ?: return
                if (form.isSaving) return
                val problem = form.problem()
                if (problem != null) {
                    state { copy(form = form.copy(error = problem)) }
                    return
                }
                state { copy(form = form.copy(isSaving = true, wasSent = true, error = null)) }
                commands(
                    ClientEntryCommand.Save(form.target.clientId, form.toRecord(), isNew = form.target.record == null),
                )
            }

            ClientEntryEvent.Ui.DeleteClicked -> edit { if (it.target.record == null) it else it.copy(isDeleteAsked = true) }

            ClientEntryEvent.Ui.DeleteDismissed -> edit { it.copy(isDeleteAsked = false) }

            ClientEntryEvent.Ui.DeleteConfirmed -> {
                val form = state.form ?: return
                if (!form.isDeleteAsked || form.isSaving) return
                state { copy(form = form.copy(isDeleteAsked = false, isSaving = true, error = null)) }
                commands(ClientEntryCommand.Delete(form.target.clientId, form.recordId))
            }

            is ClientEntryEvent.Internal.Found -> answer(event.query, ClientEntryForm.Search.Found(event.options))

            is ClientEntryEvent.Internal.SearchFailed -> answer(event.query, ClientEntryForm.Search.Failed)

            is ClientEntryEvent.Internal.Done -> {
                if (state.form?.recordId == event.id) state { ClientEntryState() }
                news(ClientEntryNews.Done(event.message))
            }

            is ClientEntryEvent.Internal.Failed -> {
                val form = state.form ?: return
                if (form.recordId == event.id) state { copy(form = form.copy(isSaving = false, error = event.message)) }
            }
        }
    }

    private fun NextBuilder<ClientEntryState, ClientEntryCommand, ClientEntryNews>.edit(
        change: (ClientEntryForm) -> ClientEntryForm,
    ) {
        val form = state.form ?: return
        if (!form.isSaving) state { copy(form = change(form)) }
    }

    private fun NextBuilder<ClientEntryState, ClientEntryCommand, ClientEntryNews>.answer(
        query: String,
        search: ClientEntryForm.Search,
    ) {
        val form = state.form ?: return
        if (form.search == ClientEntryForm.Search.Running && form.query.trim() == query) {
            state { copy(form = form.copy(search = search)) }
        }
    }

    private fun open(target: ClientEntryTarget): ClientEntryForm {
        val record = target.record
            ?: return ClientEntryForm(
                target = target,
                recordId = MealRecordId.generate(),
                key = IdempotencyKey.generate(),
                mealType = target.mealType,
                fields = emptyMap(),
                sourceType = EntrySourceType.CUSTOM,
                sourceId = null,
                portion = null,
                cost = null,
            )
        val weight = record.weightGrams
        return ClientEntryForm(
            target = target,
            recordId = record.id,
            key = IdempotencyKey.generate(),
            mealType = record.mealType,
            fields = mapOf(EntryField.NAME to record.nameSnapshot, EntryField.WEIGHT to number(weight)) +
                nutritionFields(record.nutrition),
            sourceType = record.sourceType,
            sourceId = record.sourceId,
            portion = if (weight > 0.0) {
                PortionBase(record.nutrition * (1.0 / weight), record.cost?.let { it.amountMinor / weight })
            } else {
                null
            },
            cost = record.cost,
        )
    }

    /** Изменённая форма — это уже другой запрос, прежний ключ повтора к нему не относится. */
    private fun ClientEntryForm.touched(): ClientEntryForm =
        if (wasSent) copy(key = IdempotencyKey.generate(), wasSent = false, error = null) else copy(error = null)

    private fun ClientEntryForm.changed(field: EntryField, text: String): ClientEntryForm {
        val changed = touched().copy(fields = fields + (field to text.take(MAX_NAME)))
        return when (field) {
            EntryField.NAME -> changed
            EntryField.WEIGHT -> changed.scaled()
            EntryField.CALORIES, EntryField.PROTEINS, EntryField.FATS, EntryField.CARBS -> {
                // Исправленный вручную состав становится новой основой пересчёта.
                val weight = parse(changed.text(EntryField.WEIGHT))?.takeIf { it > 0.0 } ?: return changed
                val nutrition = changed.nutrition() ?: return changed
                changed.copy(portion = PortionBase(nutrition * (1.0 / weight), portion?.costMinorPerGram))
            }
        }
    }

    private fun ClientEntryForm.scaled(): ClientEntryForm {
        val base = portion ?: return this
        val weight = parse(text(EntryField.WEIGHT))?.takeIf { it > 0.0 } ?: return this
        return copy(
            fields = fields + nutritionFields(base.perGram * weight),
            cost = base.costMinorPerGram?.let { Money((it * weight).roundToLong()) },
        )
    }

    private fun ClientEntryForm.picked(option: FoodOption): ClientEntryForm {
        val typed = parse(text(EntryField.WEIGHT))?.takeIf { it > 0.0 }
        val weight = typed ?: option.defaultWeightGrams
        return touched().copy(
            fields = fields + (EntryField.NAME to option.title) + (EntryField.WEIGHT to number(weight)),
            sourceType = if (option.sourceId == null) EntrySourceType.CUSTOM else option.sourceType,
            sourceId = option.sourceId,
            portion = PortionBase(option.per100g * (1.0 / GRAMS_IN_BASE), option.costMinorPerGram),
            search = ClientEntryForm.Search.Idle,
            query = "",
        ).scaled()
    }

    private fun ClientEntryForm.problem(): String? {
        val weight = parse(text(EntryField.WEIGHT))
        val nutrition = nutrition()
        return when {
            text(EntryField.NAME).isBlank() -> "Укажите название"
            weight == null || weight <= 0.0 || weight > MAX_WEIGHT -> "Укажите вес в граммах"
            text(EntryField.CALORIES).isBlank() -> "Укажите калории"
            nutrition == null || nutrition.calories > MAX_CALORIES ||
                listOf(nutrition.proteins, nutrition.fats, nutrition.carbs).any { it > MAX_MACRO } ->
                "Проверьте калории и БЖУ"
            else -> null
        }
    }

    /** Пустые белки, жиры и углеводы считаются нулём; null — введено не число. */
    private fun ClientEntryForm.nutrition(): NutritionFacts? {
        val values = listOf(EntryField.CALORIES, EntryField.PROTEINS, EntryField.FATS, EntryField.CARBS).map {
            val text = text(it)
            if (text.isBlank()) 0.0 else parse(text)?.takeIf { value -> value >= 0.0 } ?: return null
        }
        return NutritionFacts(values[0], values[1], values[2], values[3])
    }

    private fun ClientEntryForm.toRecord(): MealRecord {
        val original = target.record
        return MealRecord(
            id = recordId,
            mealType = mealType,
            recordedAt = original?.recordedAt
                ?: LocalDateTime(target.date, LocalTime(hourOf(mealType), 0)).toInstant(timeZone()),
            sourceType = sourceType,
            sourceId = sourceId,
            nameSnapshot = text(EntryField.NAME).trim(),
            weightGrams = parse(text(EntryField.WEIGHT)) ?: 0.0,
            nutrition = nutrition() ?: NutritionFacts.ZERO,
            cost = cost,
            idempotencyKey = key,
            syncStatus = SyncStatus.PENDING,
        )
    }

    private fun hourOf(type: MealType): Int = when (type) {
        MealType.BREAKFAST -> 9
        MealType.LUNCH -> 13
        MealType.SNACK -> 16
        MealType.DINNER -> 19
    }

    private fun nutritionFields(nutrition: NutritionFacts): Map<EntryField, String> = mapOf(
        EntryField.CALORIES to number(nutrition.calories),
        EntryField.PROTEINS to number(nutrition.proteins),
        EntryField.FATS to number(nutrition.fats),
        EntryField.CARBS to number(nutrition.carbs),
    )

    private companion object {
        const val GRAMS_IN_BASE = 100.0
        const val MAX_NAME = 255
        const val MAX_QUERY = 100
        const val MIN_QUERY = 2
        const val MAX_WEIGHT = 100_000.0
        const val MAX_CALORIES = 99_999.0
        const val MAX_MACRO = 9_999.0
    }
}

private fun parse(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** Не больше одного знака после запятой, без лишнего нуля. */
private fun number(value: Double): String {
    val tenths = (value * 10).roundToLong()
    return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10},${tenths % 10}"
}

class ClientEntryCommandsFlowHandler(
    private val diary: ClientDiaryRepository,
    private val products: CatalogRepository,
    private val recipes: RecipeCatalogRepository,
    private val generateMenu: GenerateBudgetMenuUseCase? = null,
) : CommandsFlowHandler<ClientEntryCommand, ClientEntryEvent> {

    override fun handle(commands: Flow<ClientEntryCommand>): Flow<ClientEntryEvent> = channelFlow {
        commands.collect { command ->
            launch {
                send(
                    when (command) {
                        is ClientEntryCommand.Search -> search(command.query)
                        ClientEntryCommand.LoadFavorites -> favorites()
                        is ClientEntryCommand.Generate -> generate(command)
                        is ClientEntryCommand.Save -> result(
                            command.record.id,
                            diary.save(command.clientId, command.record, command.isNew),
                            if (command.isNew) "Блюдо добавлено клиенту" else "Запись клиента изменена",
                        )

                        is ClientEntryCommand.Delete -> result(
                            command.id,
                            diary.delete(command.clientId, command.id),
                            "Запись удалена из дневника клиента",
                        )
                    },
                )
            }
        }
    }

    private fun result(id: MealRecordId, result: Result<Unit>, success: String): ClientEntryEvent = result.fold(
        onSuccess = { ClientEntryEvent.Internal.Done(id, success) },
        onFailure = {
            if (it is CancellationException) throw it
            ClientEntryEvent.Internal.Failed(id, "Не сохранилось. Нужны связь и доступ клиента к дневнику")
        },
    )

    private suspend fun search(query: String): ClientEntryEvent = coroutineScope {
        val foundRecipes = async { recipes.searchPublicRecipes(RecipeSearchCriteria(query = query, pageSize = PAGE)) }
        val foundProducts = async { products.searchProducts(query = query, pageSize = PAGE) }
        val recipeResult = foundRecipes.await()
        val productResult = foundProducts.await()
        listOf(recipeResult.exceptionOrNull(), productResult.exceptionOrNull())
            .forEach { if (it is CancellationException) throw it }
        if (recipeResult.isFailure && productResult.isFailure) {
            ClientEntryEvent.Internal.SearchFailed(query)
        } else {
            val options = recipeResult.getOrNull()?.items.orEmpty().map { it.toOption() } +
                productResult.getOrNull()?.first.orEmpty().map { it.toOption() }
            ClientEntryEvent.Internal.Found(query, options)
        }
    }

    /** Блюдо на остаток нормы клиента в этом приёме пищи: тренер видит его как найденное и сам решает, добавить ли. */
    private suspend fun generate(command: ClientEntryCommand.Generate): ClientEntryEvent {
        val useCase = generateMenu ?: return ClientEntryEvent.Internal.GenerationFailed("ИИ недоступен")
        val context = command.context
        val allowance = GenerationAllowanceCalculator.forMeal(
            context.goal,
            context.dailyBudget,
            context.eaten,
            command.mealType,
        )
        if (allowance.nutrition.calories < MIN_GENERATED_CALORIES) {
            return ClientEntryEvent.Internal.GenerationFailed("Норма этого приёма пищи у клиента уже набрана")
        }
        val params = GenerateBudgetMenuParams(
            period = when (command.mealType) {
                MealType.BREAKFAST -> TargetPeriod.BREAKFAST
                MealType.LUNCH -> TargetPeriod.LUNCH
                MealType.DINNER -> TargetPeriod.DINNER
                MealType.SNACK -> TargetPeriod.SNACK
            },
            targetCalories = allowance.nutrition.calories,
            targetProteinsGrams = allowance.nutrition.proteins,
            targetFatsGrams = allowance.nutrition.fats,
            targetCarbsGrams = allowance.nutrition.carbs,
            maxBudget = allowance.budget ?: Money.fromRubles(DEFAULT_BUDGET_RUB),
            goal = context.goalType,
            excludedTitles = command.shownTitles,
        )
        val flow = useCase(params).getOrElse {
            if (it is CancellationException) throw it
            return ClientEntryEvent.Internal.GenerationFailed("Не удалось подобрать блюдо. Нужна связь")
        }
        var plan: MealPlan? = null // mutable by design: последний ответ потока подбора
        try {
            flow.collect { progress -> if (progress is MenuGenerationProgress.Completed) plan = progress.plan }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return ClientEntryEvent.Internal.GenerationFailed("Не удалось подобрать блюдо. Нужна связь")
        }
        val meal = plan?.meals?.firstOrNull()
            ?: return ClientEntryEvent.Internal.GenerationFailed("ИИ не предложил блюдо, попробуйте ещё раз")
        // Блюдо ИИ нет в каталоге: клиент получит запись без карточки.
        return ClientEntryEvent.Internal.Found("", listOf(meal.toOption().copy(sourceId = null)))
    }

    /** Избранные продукты и собственные рецепты тренера; хранятся на устройстве, связь не нужна. */
    private suspend fun favorites(): ClientEntryEvent {
        val favoriteProducts = runCatching { products.observeFavoriteProducts().first() }
            .onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyList())
        val ownRecipes = runCatching { recipes.observeMyRecipes().first() }
            .onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyList())
        return ClientEntryEvent.Internal.Found("", ownRecipes.map { it.toOption() } + favoriteProducts.map { it.toOption() })
    }

    private fun Product.toOption() = FoodOption(
        sourceType = EntrySourceType.PRODUCT,
        sourceId = id.raw.takeIf { visibility == ContentVisibility.PUBLIC && it.isNotBlank() },
        title = name,
        per100g = nutritionPer100g,
        defaultWeightGrams = pieceWeightGrams ?: DEFAULT_WEIGHT,
        costMinorPerGram = null,
    )

    private fun Recipe.toOption(): FoodOption {
        val totalWeight = totalWeightGrams.takeIf { it > 0.0 }
            ?: RecipeNutritionCalculator.calculateSummary(ingredients).totalWeightGrams
        return FoodOption(
            sourceType = EntrySourceType.RECIPE,
            sourceId = id.raw.takeIf { visibility == ContentVisibility.PUBLIC && it.isNotBlank() },
            title = title,
            per100g = nutrition.takeIf { it != NutritionFacts.ZERO }
                ?: RecipeNutritionCalculator.calculatePer100g(ingredients),
            defaultWeightGrams = if (totalWeight > 0.0) totalWeight / servingsCount.coerceAtLeast(1) else DEFAULT_WEIGHT,
            costMinorPerGram = estimatedCost.amountMinor.takeIf { it > 0 && totalWeight > 0.0 }?.let { it / totalWeight },
        )
    }

    private companion object {
        const val PAGE = 10
        const val MIN_GENERATED_CALORIES = 150.0
        const val DEFAULT_BUDGET_RUB = 300.0
        const val DEFAULT_WEIGHT = 100.0
    }
}

data class MealTypeOptionUi(val type: MealType, val label: String, val isSelected: Boolean)

data class FoodOptionUi(val title: String, val subtitle: String)

data class ClientEntryFormUi(
    val title: String,
    val mealTypes: List<MealTypeOptionUi>,
    val fields: Map<EntryField, String>,
    val query: String,
    val options: List<FoodOptionUi>,
    val searchNotice: String?,
    val isSearching: Boolean,
    val canSearch: Boolean,
    val canDelete: Boolean,
    val canGenerate: Boolean,
    val isSaving: Boolean,
    val error: String?,
    val isDeleteAsked: Boolean,
)

data class ClientEntryUiState(val form: ClientEntryFormUi? = null)

class ClientEntryUiStateMapper : UiStateMapper<ClientEntryState, ClientEntryUiState> {
    override fun map(state: ClientEntryState): ClientEntryUiState = ClientEntryUiState(state.form?.let(::form))

    private fun form(form: ClientEntryForm): ClientEntryFormUi {
        val options = (form.search as? ClientEntryForm.Search.Found)?.options.orEmpty()
        return ClientEntryFormUi(
            title = (if (form.target.record == null) "Новое блюдо, " else "Запись, ") +
                DateFormatter.formatDayMonth(form.target.date),
            mealTypes = MealType.entries.map { MealTypeOptionUi(it, label(it), it == form.mealType) },
            fields = EntryField.entries.associateWith { form.text(it) },
            query = form.query,
            options = options.map {
                FoodOptionUi(
                    title = it.title,
                    subtitle = (if (it.sourceType == EntrySourceType.RECIPE) "Рецепт" else "Продукт") +
                        " · ${number(it.per100g.calories)} ккал на 100 г",
                )
            },
            searchNotice = when (val search = form.search) {
                ClientEntryForm.Search.Idle, ClientEntryForm.Search.Running -> null
                ClientEntryForm.Search.Failed -> "Поиск не получился. Проверьте связь"
                is ClientEntryForm.Search.Found -> if (search.options.isEmpty()) "Ничего не найдено" else null
            },
            isSearching = form.search == ClientEntryForm.Search.Running,
            canSearch = form.query.trim().length >= 2 && !form.isSaving,
            canDelete = form.target.record != null && !form.isSaving,
            canGenerate = form.target.context != null && !form.isSaving,
            isSaving = form.isSaving,
            error = form.error,
            isDeleteAsked = form.isDeleteAsked,
        )
    }

    private fun label(type: MealType): String = when (type) {
        MealType.BREAKFAST -> "Завтрак"
        MealType.LUNCH -> "Обед"
        MealType.DINNER -> "Ужин"
        MealType.SNACK -> "Перекус"
    }
}
