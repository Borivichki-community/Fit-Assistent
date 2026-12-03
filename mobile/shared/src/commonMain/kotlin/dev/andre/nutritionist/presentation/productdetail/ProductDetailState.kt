package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.ExtraTags
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.UserId

import dev.andre.nutritionist.presentation.model.DetailPlanPicker

data class ProductDetailState(
    val planPicker: DetailPlanPicker = DetailPlanPicker.Closed,
    val productId: ProductId? = null,
    val isEditable: Boolean = false,
    val mealRecordId: MealRecordId? = null,
    val targetMealType: MealType? = null,
    val dateEpochMs: Long = 0L,
    val currentUserId: UserId? = null,
    val authorId: UserId? = null,
    val visibility: ContentVisibility = ContentVisibility.PRIVATE,
    val isVerified: Boolean = false,
    val isFavorite: Boolean = false,
    val dailyTargetCalories: Int = 2000,
    val dailyGoal: NutritionGoal? = null,
    val name: String = "",
    val category: String = "OTHER",
    val barcode: String = "",
    val description: String = "",
    val manufacturer: String = "",
    val country: String = "",
    val shelfLife: String = "",
    val storageConditions: String = "",
    val caloriesInput: String = "",
    val proteinsInput: String = "",
    val fatsInput: String = "",
    val carbsInput: String = "",
    val priceInput: String = "",
    val priceUnit: String = "100G",
    val portionGrams: Double = 100.0,
    val originalProduct: Product? = null,
    val originalMealRecord: MealRecord? = null,
    val content: Content = Content.Loading,
    /** Уход с карточки ждёт окончания сохранения. */
    val isLeaving: Boolean = false,
    /** Сохранить при уходе не вышло: следующий уход не удерживает пользователя на экране. */
    val leaveFailed: Boolean = false,
    val dietTags: Set<DietTag> = emptySet(),
    val extraTags: ExtraTags = ExtraTags.NONE,
    val tagInput: String = "",
    val imageId: ImageId? = null,
    /** Идентификатор, который получит копия чужой карточки при первом изменении. */
    val copyId: ProductId? = null,
    /** Копия открытой карточки, уже сделанная пользователем. */
    val ownCopyId: ProductId? = null,
) {
    val isOwnedByCurrentUser: Boolean
        get() = productId == null || (currentUserId != null && authorId == currentUserId)

    /** Чужая карточка, открытая из дневника, планов или избранного: изменение создаёт копию. */
    val isCopiedOnChange: Boolean
        get() = isEditable && originalProduct != null && !isOwnedByCurrentUser

    sealed interface Content {
        data object Loading : Content
        data class Ready(
            val isSaving: Boolean = false,
            val isPublishing: Boolean = false,
            val isLoggingToDiary: Boolean = false,
        ) : Content

        data class Error(val message: String) : Content
    }
}
