package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProductDetailDiaryPlanTest {

    @Test
    fun `adding a diary entry to plans leaves the diary and the product untouched`() {
        val state = ProductDetailState(
            productId = ProductId("yogurt"),
            mealRecordId = MealRecordId("record"),
            name = "Йогурт",
            isEditable = true,
            content = ProductDetailState.Content.Ready(),
        )
        assertTrue(ProductDetailUiStateMapper().map(state).canPlanDiaryEntry)
        val placement = MealPlanPlacement(setOf(MealPlanTemplateId("plan")), MealType.LUNCH)

        val next = ProductDetailUpdate().update(state, ProductDetailEvent.Ui.AddToPlansConfirmed(placement))

        val command = assertIs<ProductDetailCommand.Save>(next.commands.single())
        assertEquals(placement, command.placement)
        assertEquals(false, command.persistDraft)
        assertNull(command.originalMealRecord)
    }
}
