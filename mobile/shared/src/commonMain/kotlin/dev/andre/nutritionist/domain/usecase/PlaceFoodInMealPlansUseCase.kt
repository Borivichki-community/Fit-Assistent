package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MealPlanDay
import dev.andre.nutritionist.domain.model.MealPlanItem
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.domain.model.MealPlanSearchCriteria
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PlanItemType
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.repository.MealPlanRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlin.uuid.Uuid

data class MealPlanPlacement(
    val plans: Set<MealPlanTemplateId>,
    val meal: MealType,
    val dayNumber: Int = 1,
)

sealed interface PlannedFoodSource {
    data class Product(val id: ProductId) : PlannedFoodSource
    data class Recipe(val id: RecipeId) : PlannedFoodSource

    /** Упражнение в плане: [PlannedFood.grams] — запланированные минуты, питания нет. */
    data class Exercise(val id: dev.andre.nutritionist.domain.model.ExerciseCardId) : PlannedFoodSource
}

data class PlannedFood(
    val source: PlannedFoodSource,
    val name: String,
    val grams: Double,
    val nutrition: NutritionFacts,
    val cost: Money?,
)

class PlaceFoodInMealPlansUseCase(private val repository: MealPlanRepository) {
    suspend fun ownedPlans(userId: UserId, query: String = ""): Result<List<MealPlanTemplate>> = result {
        val plans = linkedMapOf<MealPlanTemplateId, MealPlanTemplate>()
        val seenTokens = mutableSetOf<String>()
        // mutable by design: search pages are fetched sequentially using the cursor.
        var token: String? = null
        do {
            val page = repository.searchMealPlans(
                MealPlanSearchCriteria(query = query, pageSize = 50, pageToken = token),
            ).getOrThrow()
            page.items.filter { it.authorId == userId }.forEach { plans[it.id] = it }
            token = page.nextPageToken?.takeIf { it.isNotBlank() && seenTokens.add(it) }
        } while (token != null)
        plans.values.toList()
    }

    /** Свои планы из памяти устройства — для выбора плана без сети. */
    suspend fun savedOwnPlans(userId: UserId): List<MealPlanTemplate> =
        repository.getCachedMealPlans().getOrNull().orEmpty().filter { it.authorId == userId }

    suspend operator fun invoke(
        userId: UserId,
        food: PlannedFood,
        placement: MealPlanPlacement,
    ): Result<Unit> = result {
        require(food.grams.isFinite() && food.grams > 0)
        val (itemType, sourceId) = when (val source = food.source) {
            is PlannedFoodSource.Product -> PlanItemType.PRODUCT to source.id.raw
            is PlannedFoodSource.Recipe -> PlanItemType.RECIPE to source.id.raw
            is PlannedFoodSource.Exercise -> PlanItemType.EXERCISE to source.id.raw
        }
        require(sourceId.isNotBlank() && placement.plans.isNotEmpty() && placement.dayNumber >= 1)
        for (id in placement.plans) {
            // Сохранённый план берётся с устройства: добавление блюда не ждёт сервера.
            val cached = repository.getCachedMealPlans().getOrNull().orEmpty().firstOrNull { it.id == id }
            // Новый пустой план может ещё не дойти до сервера: тогда берётся его копия с устройства.
            val saved = cached?.takeIf { it.isPendingSync || it.days.any { day -> day.items.isNotEmpty() } }
            val plan = saved ?: repository.getMealPlanById(id).getOrElse { failure -> cached ?: throw failure }
            if (plan.authorId != userId) {
                throw DomainError.ValidationError(field = "plan", reason = "Plan must belong to the current user")
            }
            val dayNumber = placement.dayNumber
            val day = plan.days.firstOrNull { it.dayNumber == dayNumber } ?: MealPlanDay(dayNumber = dayNumber)
            if (day.items.any {
                it.mealSlot == placement.meal && it.itemType == itemType && it.itemId == sourceId &&
                    it.nameSnapshot == food.name && it.weightGrams == food.grams && it.nutrition == food.nutrition &&
                    it.estimatedCost == food.cost
            }) continue
            val item = MealPlanItem(
                id = MealPlanItemId(Uuid.random().toString()),
                planId = id,
                dayNumber = dayNumber,
                mealSlot = placement.meal,
                itemType = itemType,
                itemId = sourceId,
                nameSnapshot = food.name,
                weightGrams = food.grams,
                nutrition = food.nutrition,
                estimatedCost = food.cost,
            )
            val updatedDay = MealPlanDay(dayNumber = dayNumber, items = day.items + item)
            val updated = plan.copy(days = (plan.days.filterNot { it.dayNumber == dayNumber } + updatedDay).sortedBy { it.dayNumber })
            repository.updateMealPlan(updated).getOrThrow()
        }
    }

    private suspend fun <T> result(block: suspend () -> T): Result<T> =
        runCatching { block() }.onFailure { if (it is CancellationException) throw it }
}
