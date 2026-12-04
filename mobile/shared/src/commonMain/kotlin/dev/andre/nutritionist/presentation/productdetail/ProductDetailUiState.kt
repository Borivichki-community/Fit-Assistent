package dev.andre.nutritionist.presentation.productdetail

import dev.andre.nutritionist.domain.model.ContentVisibility
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.presentation.formatters.DietTagOption
import dev.andre.nutritionist.presentation.formatters.TagEditorUiModel
import dev.andre.nutritionist.presentation.model.DetailNutritionMatrixUiModel

import dev.andre.nutritionist.presentation.model.DetailPlanPicker
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.model.DishShare

data class ProductDetailUiState(
    val planPicker: DetailPlanPicker = DetailPlanPicker.Closed,
    val title: String = "",
    val categoryOverline: String = "ПРОДУКТ · ИНГРЕДИЕНТ",
    val isCreateMode: Boolean = false,
    val isEditable: Boolean = false,
    val isOwnedByCurrentUser: Boolean = false,
    val visibility: ContentVisibility = ContentVisibility.PUBLIC,
    val isPublic: Boolean = false,
    val isVerified: Boolean = false,
    val isFavorite: Boolean = false,
    val name: String = "",
    val category: String = "",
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
    val priceBasisLabel: String = "на 100 г",
    val portionWeightLabel: String = "100 г",
    val portionGrams: Double = 100.0,
    val canCountPieces: Boolean = false,
    val isPortionInPieces: Boolean = false,
    val portionAmountInput: String = "100",
    /** «1 шт = 60 г»; null у того, что считают только граммами. */
    val pieceHint: String? = null,
    val pieceWeightInput: String = "",
    val portionCaloriesLabel: String = "0 ккал",
    val portionProteinsLabel: String = "0 г",
    val portionFatsLabel: String = "0 г",
    val portionCarbsLabel: String = "0 г",
    val portionPriceLabel: String? = null,
    val pricePer100gLabel: String? = null,
    val dailyShareLabel: String = "0% от суточной нормы",
    val per100gSummaryLabel: String = "0 ккал / 100 г",
    val nutritionMatrix: DetailNutritionMatrixUiModel = DetailNutritionMatrixUiModel(),
    val tags: List<String> = emptyList(),
    /** Варианты отметок для редактора; пусто, когда карточку нельзя редактировать. */
    val tagOptions: List<DietTagOption> = emptyList(),
    /** null — карточку нельзя редактировать. */
    val tagEditor: TagEditorUiModel? = null,
    val photo: PhotoRef? = null,
    /** Карточка, фото которой пользователь может менять; null, если менять нельзя. */
    val photoTarget: PhotoTarget? = null,
    /** Новая карточка получает фото после первого сохранения. */
    val isPhotoAvailableAfterSave: Boolean = false,
    val selectedMealType: MealType = MealType.LUNCH,
    val initialDateEpochMs: Long = 0L,
    val isDiaryEditMode: Boolean = false,
    /** Запись дневника ссылается на карточку, которую можно положить в план. */
    val canPlanDiaryEntry: Boolean = false,
    /** Чужой автор карточки: по нему показывается аватар с переходом в профиль. */
    val foreignAuthorId: UserId? = null,
    /** Что произойдёт с карточкой при изменении; null, если пояснять нечего. */
    val ownershipNotice: String? = null,
    /** Чужую карточку из поиска можно скопировать себе кнопкой. */
    val canMakeOwnCopy: Boolean = false,
    /** У открытой чужой карточки уже есть копия пользователя. */
    val hasOwnCopy: Boolean = false,
    /** Чужую карточку публиковать нечего. */
    val canPublish: Boolean = true,
    /** Пометка о значениях, не прошедших проверку. */
    val nutritionWarning: String? = null,
    /** Null, пока карточка не загружена или без названия. */
    val share: DishShare? = null,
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
