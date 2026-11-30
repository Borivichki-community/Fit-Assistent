package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.screens.MealSectionCard
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealPlanItemId
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.PlanSectionUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel

/** Приём пищи плана: секция и карточки блюд из дневника плюс кнопка добавления. */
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
            onAddMealClick = { onEvent(MealPlansEvent.Ui.AddDishClicked(it)) },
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
        section.summaryLabel?.let { summary ->
            Text(
                text = summary,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("plan_summary_${meal.type.name}"),
            )
        }
        if (canEdit && meal.isExpanded) {
            AddDishRow(
                label = section.addLabel,
                onClick = { onEvent(MealPlansEvent.Ui.AddDishClicked(meal.type)) },
                modifier = Modifier.testTag("plan_add_${meal.type.name}"),
            )
        }
    }
}

@Composable
private fun AddDishRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = FitThemeTokens.colors
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, tokens.glassBorderLevel1),
    ) {
        Row(
            modifier = Modifier.padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(FitIcons.Plus, null, tint = tokens.emeraldAccent, modifier = Modifier.size(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
