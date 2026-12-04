package dev.andre.nutritionist.presentation.model

import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Money
import dev.andre.nutritionist.domain.model.NutritionFacts
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.domain.model.SyncStatus

data class MealRecordUiModel(
    val id: MealRecordId,
    val mealType: MealType,
    val mealTypeLabel: String,
    val title: String,
    val weightLabel: String,
    val caloriesLabel: String,
    val caloriesInt: Int = 0,
    val proteinsLabel: String,
    val fatsLabel: String,
    val carbsLabel: String,
    val macrosLabel: String,
    val compactMacrosLabel: String = macrosLabel,
    val costLabel: String?,
    val dailyBalanceShareLabel: String = "0% от суточной нормы",
    val syncStatus: SyncStatus,
    val syncStatusLabel: String,
    val timeLabel: String,
    val sourceType: EntrySourceType = EntrySourceType.UNSPECIFIED,
    val sourceId: String? = null,
    val weightGrams: Double = 0.0,
    val isFavorite: Boolean = false,
    val portionsLabel: String = "",
    val portionWeight: Double? = null,
    /** Количество этой записи считают штуками, а не порциями по весу. */
    val isCountedInPieces: Boolean = false,
    val canScalePortions: Boolean = false,
    /** Числа для суммы по слоту; готовые строки для показа лежат выше. */
    val nutrition: NutritionFacts = NutritionFacts.ZERO,
    val cost: Money? = null,
    /** Фото карточки блюда или продукта, из которой сделана запись; без него показывается значок. */
    val photo: PhotoRef? = null,
)
