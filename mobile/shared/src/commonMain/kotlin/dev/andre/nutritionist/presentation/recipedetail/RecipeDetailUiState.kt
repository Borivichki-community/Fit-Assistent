package dev.andre.nutritionist.presentation.recipedetail

import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.domain.model.RecipeIngredientId
import dev.andre.nutritionist.presentation.formatters.DietTagOption
import dev.andre.nutritionist.presentation.formatters.TagEditorUiModel
import dev.andre.nutritionist.presentation.model.DetailNutritionMatrixUiModel
import dev.andre.nutritionist.presentation.model.DetailPlanPicker
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.model.DishShare

data class RecipeIngredientUiModel(
    val id: RecipeIngredientId,
    val name: String,
    val weightGrams: Double,
    val weightLabel: String,
    val nutritionSummaryLabel: String,
    val costLabel: String?,
    val canOpenProduct: Boolean = false,
)

data class RecipeDetailUiState(
    val planPicker: DetailPlanPicker = DetailPlanPicker.Closed,
    val title: String = "",
    val headerTitle: String = "",
    val headerOverline: String = "РЕЦЕПТ · ОБЕД",
    val isCreateMode: Boolean = false,
    val isEditable: Boolean = false,
    val isOwnedByCurrentUser: Boolean = false,
    val isPublic: Boolean = false,
    val isFavorite: Boolean = false,
    val isDiaryEditMode: Boolean = false,
    /** Запись дневника ссылается на карточку, которую можно положить в план. */
    val canPlanDiaryEntry: Boolean = false,
    /** Чужой автор карточки: по нему показывается аватар с переходом в профиль. */
    val foreignAuthorId: UserId? = null,
    /** Пометка о значениях, не прошедших проверку. */
    val nutritionWarning: String? = null,
    /** Рецепт из справочника приложения. */
    val isSystem: Boolean = false,
    /** Null, пока карточка не загружена или без названия. */
    val share: DishShare? = null,
    val description: String = "",
    val instructions: String = "",
    val cookingSteps: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    /** Варианты отметок для редактора; пусто, когда карточку нельзя редактировать. */
    val tagOptions: List<DietTagOption> = emptyList(),
    /** null — карточку нельзя редактировать. */
    val tagEditor: TagEditorUiModel? = null,
    val photo: PhotoRef? = null,
    /** Карточка, фото которой пользователь может менять; null, если менять нельзя. */
    val photoTarget: PhotoTarget? = null,
    /** Что произойдёт с рецептом при изменении; null, если пояснять нечего. */
    val ownershipNotice: String? = null,
    /** Чужой рецепт из поиска можно скопировать себе кнопкой. */
    val canMakeOwnCopy: Boolean = false,
    /** У открытого чужого рецепта уже есть копия пользователя. */
    val hasOwnCopy: Boolean = false,
    /** Чужой рецепт публиковать нечего. */
    val canPublish: Boolean = true,
    /** Новая карточка получает фото после первого сохранения. */
    val isPhotoAvailableAfterSave: Boolean = false,
    val selectedMealType: MealType = MealType.LUNCH,
    val initialDateEpochMs: Long = 0L,
    val cookingTimeMinutes: Int = 0,
    val cookingTimeLabel: String = "0 мин",
    val servingsCount: Int = 1,
    val servingsLabel: String = "1 порция",
    val basePortionGrams: Double = 100.0,
    val portionMultiplierLabel: String = "1",
    val portionSummaryLabel: String = "1 × 0 г",
    val totalWeightLabel: String = "0 г",
    val totalCostLabel: String? = null,
    val portionGrams: Double = 100.0,
    val portionWeightLabel: String = "100 г",
    val portionCaloriesLabel: String = "0 ккал",
    val portionProteinsLabel: String = "0 г",
    val portionFatsLabel: String = "0 г",
    val portionCarbsLabel: String = "0 г",
    val portionCostLabel: String? = null,
    val portionUnitPriceLabel: String? = null,
    val dailyShareLabel: String = "0% от суточной нормы",
    val nutritionMatrix: DetailNutritionMatrixUiModel = DetailNutritionMatrixUiModel(),
    val manualNutritionOverride: Boolean = false,
    val caloriesPer100gInput: String = "",
    val proteinsPer100gInput: String = "",
    val fatsPer100gInput: String = "",
    val carbsPer100gInput: String = "",
    val per100gSummaryLabel: String = "0 ккал / 100 г",
    val ingredients: List<RecipeIngredientUiModel> = emptyList(),
    val ingredientsCountLabel: String = "0 компонентов",
    val content: Content = Content.Loading,
) {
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
