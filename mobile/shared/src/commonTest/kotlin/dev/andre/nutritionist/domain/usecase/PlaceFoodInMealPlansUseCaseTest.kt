package dev.andre.nutritionist.domain.usecase

import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.fake.FakeMealPlanRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaceFoodInMealPlansUseCaseTest {
    @Test
    fun updatesSelectedPlansOnceAndUsesTheSelectedMeal() = runTest {
        val owner = UserId("owner")
        val first = MealPlanTemplateId("first")
        val second = MealPlanTemplateId("second")
        val other = MealPlanTemplateId("other")
        val repository = FakeMealPlanRepository().apply {
            plans += MealPlanTemplate(id = first, authorId = owner, title = "First")
            plans += MealPlanTemplate(id = second, authorId = owner, title = "Second")
            plans += MealPlanTemplate(id = other, authorId = UserId("another"), title = "Other")
        }
        val useCase = PlaceFoodInMealPlansUseCase(repository)
        val food = PlannedFood(PlannedFoodSource.Product(ProductId("oats")), "Oats", 100.0, NutritionFacts.ZERO, null)
        val placement = MealPlanPlacement(setOf(first, second), MealType.BREAKFAST)

        assertEquals(listOf(first, second), useCase.ownedPlans(owner).getOrThrow().map { it.id })
        useCase(owner, food, placement).getOrThrow()
        useCase(owner, food, placement).getOrThrow()

        for (id in placement.plans) {
            val item = repository.getMealPlanById(id).getOrThrow().days.single().items.single()
            assertEquals(MealType.BREAKFAST, item.mealSlot)
            assertEquals("oats", item.itemId)
        }
        assertEquals(emptyList(), repository.getMealPlanById(other).getOrThrow().days)
    }
}
