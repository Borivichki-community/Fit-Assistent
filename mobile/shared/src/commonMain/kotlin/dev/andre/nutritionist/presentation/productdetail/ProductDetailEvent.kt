package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.NutritionTag
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.UserId

import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.model.DetailPlanPicker

sealed interface ProductDetailEvent {

    sealed interface Ui : ProductDetailEvent {
        data class Init(
            val productId: ProductId? = null,
            val isEditable: Boolean = false,
            val mealRecordId: MealRecordId? = null,
            val initialWeightGrams: Double? = null,
            val mealType: MealType? = null,
            val dateEpochMs: Long = 0L,
        ) : Ui

        data class NameChanged(val value: String) : Ui
        data class CategoryChanged(val value: String) : Ui
        data class BarcodeChanged(val value: String) : Ui
        data class DescriptionChanged(val value: String) : Ui
        data class ManufacturerChanged(val value: String) : Ui
        data class CountryChanged(val value: String) : Ui
        data class ShelfLifeChanged(val value: String) : Ui
        data class StorageConditionsChanged(val value: String) : Ui
        data class CaloriesChanged(val value: String) : Ui
        data class ProteinsChanged(val value: String) : Ui
        data class FatsChanged(val value: String) : Ui
        data class CarbsChanged(val value: String) : Ui
        data class PriceChanged(val value: String) : Ui
        data class PriceUnitChanged(val unit: String) : Ui
        data class PortionDelta(val deltaGrams: Double) : Ui
        data class PortionSet(val grams: Double) : Ui
        data class PortionUnitSelected(val inPieces: Boolean) : Ui
        data class PortionAmountChanged(val value: String) : Ui
        data class PortionStepped(val isUp: Boolean) : Ui
        data class PieceWeightChanged(val value: String) : Ui
        data class MealTypeSelected(val mealType: MealType) : Ui
        data object ToggleFavorite : Ui
        data object AddToDiaryClicked : Ui
        data class AddToDiaryConfirmed(
            val dateEpochMs: Long,
            val mealType: MealType,
            val additionalDatesEpochMs: List<Long> = emptyList(),
        ) : Ui
        data object CloneToMineClicked : Ui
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
        data object Retry : Ui
    }

    sealed interface Internal : ProductDetailEvent {
        data class PlansLoaded(val picker: DetailPlanPicker) : Internal
        data object AddedToPlans : Internal
        data class Loaded(
            val product: Product?,
            val mealRecord: MealRecord?,
            val currentUserId: UserId?,
            val isFavorite: Boolean,
            val dailyTargetCalories: Int,
            val dailyGoal: NutritionGoal? = null,
            val copyId: ProductId? = null,
            val ownCopyId: ProductId? = null,
        ) : Internal

        data class LoadFailed(val error: Throwable) : Internal
        data class FavoriteToggled(val isFavorite: Boolean) : Internal
        data class Saved(
            val product: Product,
            val updatedMealRecord: MealRecord?,
            /** Карточка, вместо которой сохранена копия. */
            val copiedFrom: ProductId? = null,
        ) : Internal

        /** [nextCopyId] получит копия, если опубликованную карточку потом изменят. */
        data class Published(val product: Product, val nextCopyId: ProductId? = null) : Internal
        data class Unpublished(val product: Product) : Internal
        data class Cloned(val product: Product) : Internal
        data class AddedToDiary(val record: MealRecord) : Internal
        data class ActionFailed(val error: Throwable) : Internal
    }
}
