package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.NutritionTag
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredientId
import dev.andre.nutritionist.domain.model.UserId

import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.model.DetailPlanPicker

sealed interface RecipeDetailEvent {

    sealed interface Ui : RecipeDetailEvent {
        data class Init(
            val recipeId: RecipeId? = null,
            val isEditable: Boolean = false,
            val mealRecordId: MealRecordId? = null,
            val initialWeightGrams: Double? = null,
            val mealType: MealType? = null,
            val dateEpochMs: Long = 0L,
        ) : Ui

        data class TitleChanged(val value: String) : Ui
        data class DescriptionChanged(val value: String) : Ui
        data class InstructionsChanged(val value: String) : Ui
        data class MealTypeSelected(val mealType: MealType) : Ui
        data class CookingTimeChanged(val minutes: Int) : Ui
        data class ServingsDelta(val delta: Int) : Ui
        data class PortionDelta(val delta: Double) : Ui
        data class CaloriesChanged(val value: String) : Ui
        data class ProteinsChanged(val value: String) : Ui
        data class FatsChanged(val value: String) : Ui
        data class CarbsChanged(val value: String) : Ui
        data object ResetManualNutritionClicked : Ui
        data class IngredientAdded(
            val product: Product,
            val weightGrams: Double = 100.0,
        ) : Ui

        data class IngredientWeightChanged(
            val ingredientId: RecipeIngredientId,
            val weightGrams: Double,
        ) : Ui

        data class IngredientRemoved(val ingredientId: RecipeIngredientId) : Ui
        data object UndoRemoveIngredient : Ui
        data class IngredientClicked(val ingredientId: RecipeIngredientId) : Ui
        data object AddIngredientClicked : Ui
        data object ToggleFavorite : Ui
        data object AddToDiaryClicked : Ui
        data class AddToDiaryConfirmed(
            val dateEpochMs: Long,
            val mealType: MealType,
            val additionalDatesEpochMs: List<Long> = emptyList(),
        ) : Ui
        data object ForkToMineClicked : Ui
        data object OpenOwnCopyClicked : Ui
        data object OpenPlans : Ui
        data object ClosePlans : Ui
        data class AddToPlansConfirmed(val placement: MealPlanPlacement) : Ui
        data class DietTagToggled(val tag: DietTag) : Ui
        data class TagInputChanged(val input: String) : Ui
        data object CustomTagAdded : Ui
        data class CustomTagRemoved(val tag: String) : Ui
        data class AutoTagToggled(val tag: NutritionTag) : Ui
        /** Фото карточки заменено или удалено редактором фото. */
        data class PhotoChanged(val imageId: ImageId?) : Ui
        data object SaveClicked : Ui
        /** Пользователь уходит с карточки: несохранённые изменения сохраняются без отдельной кнопки. */
        data object BackRequested : Ui
        data object PublishClicked : Ui
        data object UnpublishClicked : Ui
        data object DeleteFromDiaryClicked : Ui
        data object Retry : Ui
    }

    sealed interface Internal : RecipeDetailEvent {
        data class PlansLoaded(val picker: DetailPlanPicker) : Internal
        data object AddedToPlans : Internal
        data class Loaded(
            val recipe: Recipe?,
            val mealRecord: MealRecord?,
            val ingredientUnitPrices: Map<ProductId, Money>,
            val currentUserId: UserId?,
            val isFavorite: Boolean,
            val dailyTargetCalories: Int,
            val dailyGoal: NutritionGoal? = null,
            val ingredientPrices: Map<ProductId, Price> = emptyMap(),
            val copyId: RecipeId? = null,
            val ownCopyId: RecipeId? = null,
        ) : Internal

        data class LoadFailed(val error: Throwable) : Internal
        data class IngredientPriceResolved(
            val productId: ProductId,
            val unitPrice: Money,
            val price: Price = Price(amount = unitPrice, unit = "KG"),
        ) : Internal

        data class FavoriteToggled(val isFavorite: Boolean) : Internal
        data class Saved(
            val recipe: Recipe,
            val updatedMealRecord: MealRecord?,
            /** Рецепт, вместо которого сохранена копия. */
            val copiedFrom: RecipeId? = null,
        ) : Internal

        /** [nextCopyId] получит копия, если опубликованный рецепт потом изменят. */
        data class Published(val recipe: Recipe, val nextCopyId: RecipeId? = null) : Internal
        data class Unpublished(val recipe: Recipe) : Internal
        data class Forked(val recipe: Recipe) : Internal
        data class AddedToDiary(val record: MealRecord) : Internal
        data object DiaryEntryDeleted : Internal
        data class ActionFailed(val error: Throwable) : Internal
    }
}
