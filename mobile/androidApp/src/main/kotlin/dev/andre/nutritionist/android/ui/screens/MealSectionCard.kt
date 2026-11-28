package dev.andre.nutritionist.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.model.DiaryMealSectionUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel

/**
 * Сворачиваемая секция приёма пищи в дизайне fitapp_1:
 * - Заголовок слота (цветной бейдж времени суток + точка + подпись + `+` и шеврон)
 * - Карточки блюд ([MealItemRow]) в раскрытом слоте.
 */
@Composable
fun MealSectionCard(
    meal: DiaryMealSectionUiModel,
    onAddMealClick: (MealType) -> Unit,
    onScaleMeal: (MealRecordId, Double) -> Unit = { _, _ -> },
    onGenerateBreakfast: () -> Unit = {},
    onToggleExpand: (MealType) -> Unit,
    onMealItemClick: (MealRecordId) -> Unit,
    onDeleteRecordClick: (MealRecordId) -> Unit = {},
    onToggleFavoriteClick: (MealRecordId) -> Unit = {},
    isDropHighlighted: Boolean = false,
    draggingRecordId: MealRecordId? = null,
    onItemDragStart: (MealRecordUiModel, Offset) -> Unit = { _, _ -> },
    onItemDragDelta: (Offset) -> Unit = {},
    onItemDragEnd: () -> Unit = {},
    onItemDragCancel: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors

    val slotIcon = when (meal.type) {
        MealType.BREAKFAST -> FitIcons.Sun
        MealType.LUNCH -> FitIcons.Noon
        MealType.DINNER -> FitIcons.Sunset
        MealType.SNACK -> FitIcons.Moon
    }

    val slotAccent = when (meal.type) {
        MealType.BREAKFAST -> extendedColors.activityAccent
        MealType.LUNCH -> extendedColors.budgetAccent
        MealType.DINNER -> extendedColors.sunsetAccent
        MealType.SNACK -> extendedColors.planAccent
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isDropHighlighted) {
                    Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(extendedColors.emeraldAccent.copy(alpha = 0.09f))
                        .padding(8.dp)
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isDropHighlighted) {
            Text(
                text = stringResource(R.string.diary_drop_here_hint),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = extendedColors.emeraldAccent,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        // Внешняя панель заголовка слота
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .clickable { onToggleExpand(meal.type) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = slotAccent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, slotAccent.copy(alpha = 0.25f)),
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = slotIcon,
                            contentDescription = meal.title,
                            tint = slotAccent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )

                Text(
                    text = meal.title,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = { onAddMealClick(meal.type) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("add_meal_${meal.type.name}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.Plus,
                            contentDescription = "+",
                            tint = extendedColors.emeraldAccent,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                Surface(
                    onClick = { onToggleExpand(meal.type) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("toggle_meal_${meal.type.name}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (meal.isExpanded) FitIcons.ChevronUp else FitIcons.ChevronDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }

        if (meal.isExpanded && meal.entries.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                meal.entries.forEach { entry ->
                    MealItemRow(
                        entry = entry,
                        onClick = { onMealItemClick(entry.id) },
                        onDeleteClick = { onDeleteRecordClick(entry.id) },
                        onFavoriteClick = { onToggleFavoriteClick(entry.id) },
                        onScalePortion = { onScaleMeal(entry.id, it) },
                        isDragging = draggingRecordId == entry.id,
                        onDragStart = { pointerWindow -> onItemDragStart(entry, pointerWindow) },
                        onDragDelta = onItemDragDelta,
                        onDragEnd = onItemDragEnd,
                        onDragCancel = onItemDragCancel,
                    )
                }
            }
        }
        if (meal.isExpanded && meal.type == MealType.BREAKFAST && meal.entries.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(stringResource(R.string.diary_empty_ai_subtitle))
                    Column {
                        TextButton(onClick = onGenerateBreakfast) {
                            Text(stringResource(R.string.diary_btn_ai_generate))
                        }
                        TextButton(onClick = { onAddMealClick(meal.type) }) {
                            Text(stringResource(R.string.diary_btn_create_manually))
                        }
                    }
                }
            }
        }
    }
}
