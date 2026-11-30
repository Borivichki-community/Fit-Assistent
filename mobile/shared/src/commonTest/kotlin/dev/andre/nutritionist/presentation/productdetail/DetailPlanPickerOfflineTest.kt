package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.error.DomainError
import dev.andre.nutritionist.domain.model.MealPlanTemplate
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.PlaceFoodInMealPlansUseCase
import dev.andre.nutritionist.fake.FakeMealPlanRepository
import dev.andre.nutritionist.presentation.model.DetailPlanPicker
import dev.andre.nutritionist.presentation.model.loadDetailPlanPicker
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DetailPlanPickerOfflineTest {

    @Test
    fun `without network the picker offers saved own plans`() = runTest {
        val me = UserId("me")
        val own = MealPlanTemplate(MealPlanTemplateId("own"), me, title = "Мой план")
        val foreign = own.copy(id = MealPlanTemplateId("foreign"), authorId = UserId("other"))
        val repository = FakeMealPlanRepository().apply {
            errorToThrow = DomainError.NetworkUnavailable("offline")
            cachedPlans.addAll(listOf(own, foreign))
        }

        val picker = loadDetailPlanPicker(PlaceFoodInMealPlansUseCase(repository), me)

        assertEquals(DetailPlanPicker.Ready(listOf(DetailPlanPicker.Option(own.id, "Мой план"))), picker)
        repository.cachedPlans.clear()
        assertEquals(DetailPlanPicker.Error, loadDetailPlanPicker(PlaceFoodInMealPlansUseCase(repository), me))
    }
}
