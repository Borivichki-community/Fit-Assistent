package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.domain.model.ExtraTags
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionGoal
import dev.andre.nutritionist.domain.model.Price
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.Recipe
import dev.andre.nutritionist.domain.model.RecipeAuthorType
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.RecipeIngredient
import dev.andre.nutritionist.domain.model.UserId

import dev.andre.nutritionist.presentation.model.DetailPlanPicker

data class RecipeDetailState(
    val planPicker: DetailPlanPicker = DetailPlanPicker.Closed,
    val recipeId: RecipeId? = null,
    val isEditable: Boolean = false,
    val mealRecordId: MealRecordId? = null,
    val targetMealType: MealType = MealType.LUNCH,
    /** Слот задан извне или выбран пользователем, поэтому загрузка блюда его не меняет. */
    val isMealTypeChosen: Boolean = false,
    val dateEpochMs: Long = 0L,
    val currentUserId: UserId? = null,
    val authorId: UserId? = null,
    val authorType: RecipeAuthorType = RecipeAuthorType.USER,
    val originRecipeId: RecipeId? = null,
    val visibility: ContentVisibility = ContentVisibility.PRIVATE,
    val version: Long = 0L,
    val isFavorite: Boolean = false,
    val dailyTargetCalories: Int = 2000,
    val dailyGoal: NutritionGoal? = null,
    val title: String = "",
    val description: String = "",
    val instructions: String = "",
    val servingsCount: Int = 1,
    val cookingTimeMinutes: Int = 0,
    val ingredients: List<RecipeIngredient> = emptyList(),
    val ingredientUnitPrices: Map<ProductId, Money> = emptyMap(),
    val ingredientPrices: Map<ProductId, Price> = emptyMap(),
    val portionGrams: Double = 0.0,
    val draftPortionMultiplier: Double = 1.0,
    val manualNutritionOverride: Boolean = false,
    val caloriesPer100gInput: String = "",
    val proteinsPer100gInput: String = "",
    val fatsPer100gInput: String = "",
    val carbsPer100gInput: String = "",
    val fallbackTotalWeightGrams: Double = 0.0,
    val fallbackCostMinor: Long = 0L,
    val originalRecipe: Recipe? = null,
    val originalMealRecord: MealRecord? = null,
    val lastRemovedIngredient: RemovedIngredientSnapshot? = null,
    val content: Content = Content.Loading,
    /** Уход с карточки ждёт окончания сохранения. */
    val isLeaving: Boolean = false,
    /** Сохранить при уходе не вышло: следующий уход не удерживает пользователя на экране. */
    val leaveFailed: Boolean = false,
    val dietTags: Set<DietTag> = emptySet(),
    val extraTags: ExtraTags = ExtraTags.NONE,
    val tagInput: String = "",
    val imageId: ImageId? = null,
    /** Идентификатор, который получит копия чужого рецепта при первом изменении. */
    val copyId: RecipeId? = null,
    /** Копия открытого рецепта, уже сделанная пользователем. */
    val ownCopyId: RecipeId? = null,
    /** Рецепт в том виде, в каком его показали: с ним сравнивается правка. */
    val loadedDraft: Recipe? = null,
) {
    val isCreating: Boolean
        get() = recipeId == null && mealRecordId == null

    val basePortionGrams: Double
        get() = (if (ingredients.isEmpty()) fallbackTotalWeightGrams else ingredients.sumOf { it.weightGrams }) /
            servingsCount.coerceAtLeast(1)

    val isOwnedByCurrentUser: Boolean
        get() = recipeId == null || (currentUserId != null && authorId == currentUserId)

    /** Свой рецепт, опубликованный в общем каталоге. */
    val isOwnPublication: Boolean
        get() = recipeId != null && originalRecipe != null && isOwnedByCurrentUser &&
            visibility == ContentVisibility.PUBLIC

    /**
     * Чужой или опубликованный рецепт, открытый на изменение: правка уходит в копию, а оригинал
     * (и публикация) остаётся прежним.
     */
    val isCopiedOnChange: Boolean
        get() = isEditable && originalRecipe != null && (!isOwnedByCurrentUser || isOwnPublication)

    data class RemovedIngredientSnapshot(
        val ingredient: RecipeIngredient,
        val index: Int,
    )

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
