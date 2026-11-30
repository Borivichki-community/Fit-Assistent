package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.screens.MealSectionCard
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.PlanSectionUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel

/** Приём пищи плана: секция и карточки блюд из дневника; блюдо добавляет «+» в заголовке. */
@Composable
fun PlanMealSection(
    section: PlanSectionUiModel,
    canEdit: Boolean,
    showDeleteHint: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
    onOpenItem: (MealRecordUiModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val meal = section.section
    Column(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MealSectionCard(
            meal = meal,
            onAddMealClick = { onEvent(MealPlansEvent.Ui.SlotAddClicked(it)) },
            onScaleMeal = { id, delta -> onEvent(MealPlansEvent.Ui.ItemScaled(MealPlanItemId(id.raw), delta)) },
            onToggleExpand = { onEvent(MealPlansEvent.Ui.SlotToggled(it)) },
            onMealItemClick = { id -> meal.entries.firstOrNull { it.id == id }?.let(onOpenItem) },
            onDeleteRecordClick = { onEvent(MealPlansEvent.Ui.ItemRemoveClicked(MealPlanItemId(it.raw))) },
            onToggleFavoriteClick = { onEvent(MealPlansEvent.Ui.FavoriteClicked(MealPlanItemId(it.raw))) },
            showDeleteHint = canEdit && showDeleteHint,
            badgeLabel = section.countLabel,
            canAdd = canEdit,
            canDelete = canEdit,
            showEmptyBreakfastCard = false,
        )
    }
}
