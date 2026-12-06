package dev.andre.nutritionist.recipe.domain.service

import com.budgetntr.proto.recipe.v1.MealType
import com.budgetntr.proto.recipe.v1.MenuSource
import dev.andre.nutritionist.recipe.domain.model.CatalogProduct
import dev.andre.nutritionist.recipe.domain.model.GeneratedMeal
import dev.andre.nutritionist.recipe.domain.model.GeneratedMealPlan
import dev.andre.nutritionist.recipe.domain.model.MealPlanRequest
import dev.andre.nutritionist.recipe.domain.model.MenuIngredient
import dev.andre.nutritionist.recipe.domain.model.ProductId
import dev.andre.nutritionist.recipe.domain.model.TargetNutrition
import dev.andre.nutritionist.recipe.domain.model.TargetPeriod
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Запасное меню без ИИ. Для каждого приёма пищи по очереди: готовое блюдо с названным в пожелании продуктом,
 * сам названный продукт, готовое блюдо под приём пищи, белковый продукт каталога. Запрещённое в пожелании
 * не предлагается, уже показанное — только когда ничего нового не осталось.
 */
class FallbackPlanner(
    private val request: MealPlanRequest,
    private val products: List<CatalogProduct>,
    private val prices: Map<String, Long>,
    private val dishes: List<ReadyDish>,
) {
    private class Choice(
        val meal: GeneratedMeal,
        val instructions: String,
    )

    private val keywords = NoteKeywords.parse(request.userNote)
    private val forbidden = request.excludedProducts.map { NoteKeywords.normalize(it) }.filter { it.isNotBlank() }

    fun plan(): GeneratedMealPlan {
        val shown = request.excludedTitles.map(::titleKey).toMutableList()
        val choices =
            slots(request.period).map { (mealType, share) ->
                choose(mealType, share, shown).also { shown.add(titleKey(it.meal.title)) }
            }
        val meals = choices.map { it.meal }
        return GeneratedMealPlan(
            planId = UUID.randomUUID().toString(),
            period = request.period,
            meals = meals,
            totalNutrition =
                TargetNutrition(
                    calories = meals.sumOf { it.nutrition.calories },
                    proteinsGrams = meals.sumOf { it.nutrition.proteinsGrams },
                    fatsGrams = meals.sumOf { it.nutrition.fatsGrams },
                    carbsGrams = meals.sumOf { it.nutrition.carbsGrams },
                ),
            estimatedCostMinor = meals.sumOf { it.estimatedCostMinor },
            currency = request.currency,
            cookingInstructions = choices.joinToString("\n") { it.instructions },
            source = MenuSource.MENU_SOURCE_FALLBACK,
        )
    }

    private fun choose(
        mealType: MealType,
        share: Double,
        shown: List<String>,
    ): Choice {
        val calories = request.targetNutrition.calories * share
        val budget = (request.maxBudgetMinor * share).toLong()
        val suitable =
            dishes
                .filter { titleKey(it.title) !in shown && isAllowed(texts(it)) }
                .mapNotNull { dish -> scaled(dish, mealType, calories)?.let { dish to it } }
                .filter { (_, choice) -> choice.meal.estimatedCostMinor <= budget }

        val wished =
            suitable
                .filter { (dish, _) -> keywords.wishesIn(texts(dish)) > 0 }
                .sortedWith(
                    compareByDescending<Pair<ReadyDish, Choice>> { keywords.wishesIn(texts(it.first)) }
                        .thenByDescending { fits(it.first, mealType) }
                        .thenBy { abs(it.second.meal.nutrition.calories - calories) },
                ).firstOrNull()
        if (wished != null) return wished.second

        named(shown)?.let { return product(it, mealType, calories) }

        suitable
            .filter { (dish, _) -> fits(dish, mealType) }
            .minByOrNull { (_, choice) -> abs(choice.meal.nutrition.calories - calories) }
            ?.let { return it.second }

        return product(proteinProduct(shown) ?: BASE_PRODUCT, mealType, calories)
    }

    /** Первый названный в пожелании продукт, которого ещё не показывали. */
    private fun named(shown: List<String>): CatalogProduct? =
        products
            .filter { it.caloriesPer100g > 0 && isAllowed(listOf(it.name)) && titleKey(productTitle(it)) !in shown }
            .mapNotNull { item -> keywords.wishRank(CatalogCandidate(item, ""))?.let { it to item } }
            .minByOrNull { it.first }
            ?.second

    /** Сначала белковые продукты, названия которых ещё не видели; когда все показаны, список идёт по кругу. */
    private fun proteinProduct(shown: List<String>): CatalogProduct? {
        val ordered =
            products
                .filter { it.caloriesPer100g > 0 && isAllowed(listOf(it.name)) }
                .sortedByDescending { it.proteinsPer100g >= MIN_PROTEINS }
        if (ordered.isEmpty()) return null
        return ordered.firstOrNull { titleKey(productTitle(it)) !in shown } ?: ordered[shown.size % ordered.size]
    }

    private fun product(
        item: CatalogProduct,
        mealType: MealType,
        calories: Double,
    ): Choice {
        val grams = ((calories / item.caloriesPer100g) * 100).toInt().coerceIn(50, 1000)
        val meal =
            GeneratedMeal(
                type = mealType,
                title = productTitle(item),
                ingredients =
                    listOf(
                        MenuIngredient(
                            item.id.raw,
                            item.name,
                            grams,
                            TargetNutrition(item.caloriesPer100g, item.proteinsPer100g, item.fatsPer100g, item.carbsPer100g),
                        ),
                    ),
                nutrition =
                    TargetNutrition(
                        calories = item.caloriesPer100g * grams / 100.0,
                        proteinsGrams = item.proteinsPer100g * grams / 100.0,
                        fatsGrams = item.fatsPer100g * grams / 100.0,
                        carbsGrams = item.carbsPer100g * grams / 100.0,
                    ),
                estimatedCostMinor = (item.pricePer100gMinor * grams + 50) / 100,
                cookingTimeMinutes = COOKING_MINUTES,
            )
        return Choice(meal, "${item.name} ($grams г): доведите до готовности привычным способом.")
    }

    /** Блюдо с граммовками под калории приёма пищи; блюдо без КБЖУ не годится. */
    private fun scaled(
        dish: ReadyDish,
        mealType: MealType,
        calories: Double,
    ): Choice? {
        val total = dish.ingredients.sumOf { (it.per100g?.calories ?: 0.0) * it.grams / 100.0 }
        if (total <= 0.0) return null
        val factor = (calories / total).coerceIn(MIN_PORTION, MAX_PORTION)
        val ingredients = dish.ingredients.map { it.copy(grams = (it.grams * factor).roundToInt().coerceAtLeast(1)) }

        fun sum(value: (TargetNutrition) -> Double): Double =
            ingredients.sumOf { item -> (item.per100g?.let(value) ?: 0.0) * item.grams / 100.0 }

        val meal =
            GeneratedMeal(
                type = mealType,
                title = dish.title,
                ingredients = ingredients,
                nutrition =
                    TargetNutrition(
                        calories = sum { it.calories },
                        proteinsGrams = sum { it.proteinsGrams },
                        fatsGrams = sum { it.fatsGrams },
                        carbsGrams = sum { it.carbsGrams },
                    ),
                estimatedCostMinor = ingredients.sumOf { ((prices[it.productId] ?: 0L) * it.grams + 50) / 100 },
                cookingTimeMinutes = COOKING_MINUTES,
            )
        return Choice(meal, "${dish.title}: ${dish.instructions}")
    }

    private fun isAllowed(texts: List<String>): Boolean =
        !keywords.forbids(texts) && texts.none { text -> forbidden.any { NoteKeywords.normalize(text).contains(it) } }

    private fun texts(dish: ReadyDish): List<String> = listOf(dish.title) + dish.ingredients.map { it.name }

    private fun fits(
        dish: ReadyDish,
        mealType: MealType,
    ): Boolean {
        val title = NoteKeywords.normalize(dish.title)
        return slotWords[mealType].orEmpty().any { title.contains(it) }
    }

    private fun slots(period: TargetPeriod): List<Pair<MealType, Double>> =
        when (period) {
            TargetPeriod.BREAKFAST -> {
                listOf(MealType.MEAL_TYPE_BREAKFAST to 1.0)
            }

            TargetPeriod.LUNCH -> {
                listOf(MealType.MEAL_TYPE_LUNCH to 1.0)
            }

            TargetPeriod.DINNER -> {
                listOf(MealType.MEAL_TYPE_DINNER to 1.0)
            }

            TargetPeriod.SNACK -> {
                listOf(MealType.MEAL_TYPE_SNACK to 1.0)
            }

            TargetPeriod.DAY, TargetPeriod.UNSPECIFIED -> {
                listOf(
                    MealType.MEAL_TYPE_BREAKFAST to 0.25,
                    MealType.MEAL_TYPE_LUNCH to 0.35,
                    MealType.MEAL_TYPE_DINNER to 0.30,
                    MealType.MEAL_TYPE_SNACK to 0.10,
                )
            }
        }

    private companion object {
        const val MIN_PROTEINS = 5.0
        const val MIN_PORTION = 0.3
        const val MAX_PORTION = 3.0
        const val COOKING_MINUTES = 20

        val BASE_PRODUCT = CatalogProduct(ProductId("fallback"), "Базовый продукт", 150.0, 10.0, 3.0, 20.0, 100L)

        /** У системных рецептов нет приёма пищи, поэтому он угадывается по названию. */
        val slotWords =
            mapOf(
                MealType.MEAL_TYPE_BREAKFAST to listOf("каша", "омлет", "яичн", "сырник", "творог", "тост", "мюсли", "блин", "овсян"),
                MealType.MEAL_TYPE_LUNCH to listOf("суп", "борщ", "щи ", "плов", "гречк", "рис", "паста", "макарон", "котлет"),
                MealType.MEAL_TYPE_DINNER to listOf("рыб", "треск", "лосос", "салат", "овощ", "курин", "индейк", "запеч", "тушен"),
                MealType.MEAL_TYPE_SNACK to listOf("салат", "творог", "йогурт", "фрукт", "яблок", "банан", "орех", "смузи", "бутерброд"),
            )

        fun productTitle(item: CatalogProduct): String = "Сбалансированное блюдо: ${item.name}"

        fun titleKey(title: String): String = title.trim().lowercase()
    }
}
