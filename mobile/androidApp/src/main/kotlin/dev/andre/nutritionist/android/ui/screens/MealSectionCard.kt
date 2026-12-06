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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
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
    showDeleteHint: Boolean = false,
    isDropHighlighted: Boolean = false,
    draggingRecordId: MealRecordId? = null,
    onItemDragStart: (MealRecordUiModel, Offset) -> Unit = { _, _ -> },
    onItemDragDelta: (Offset) -> Unit = {},
    onItemDragEnd: () -> Unit = {},
    onItemDragCancel: () -> Unit = {},
    badgeLabel: String? = null,
    canAdd: Boolean = true,
    canDelete: Boolean = true,
    showEmptyBreakfastCard: Boolean = true,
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
                modifier = Modifier.weight(1f),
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
                if (badgeLabel != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = extendedColors.emeraldAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.28f)),
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = extendedColors.emeraldAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            maxLines = 1,
                        )
                    }
                }
                if (canAdd) Surface(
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

        // Итог слота (ккал, БЖУ, цена) идёт первым: сначала общая картина, потом блюда и продукты.
        meal.summaryLabel?.let { summary ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
            ) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("slot_summary_${meal.type.name}"),
                )
            }
        }
        if (meal.isExpanded && meal.entries.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                meal.entries.forEachIndexed { index, entry ->
                    MealItemRow(
                        entry = entry,
                        onClick = { onMealItemClick(entry.id) },
                        onDeleteClick = { onDeleteRecordClick(entry.id) },
                        onFavoriteClick = { onToggleFavoriteClick(entry.id) },
                        onScalePortion = { onScaleMeal(entry.id, it) },
                        showDeleteHint = showDeleteHint && index == 0,
                        canDelete = canDelete,
                        isDragging = draggingRecordId == entry.id,
                        onDragStart = { pointerWindow -> onItemDragStart(entry, pointerWindow) },
                        onDragDelta = onItemDragDelta,
                        onDragEnd = onItemDragEnd,
                        onDragCancel = onItemDragCancel,
                    )
                }
            }
        }
        if (showEmptyBreakfastCard && meal.isExpanded && meal.type == MealType.BREAKFAST && meal.entries.isEmpty()) {
            EmptyBreakfastCard(
                onGenerate = onGenerateBreakfast,
                onCreateManually = { onAddMealClick(meal.type) },
            )
        }
    }
}

@Composable
private fun EmptyBreakfastCard(
    onGenerate: () -> Unit,
    onCreateManually: () -> Unit,
) {
    val tokens = FitThemeTokens.colors
    val accent = tokens.emeraldAccent

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, tokens.glassBorderLevel1),
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.07f), Color.Transparent)))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(16.dp),
                color = accent.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(FitIcons.MealForkKnife, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                }
            }
            Text(
                text = stringResource(R.string.diary_empty_ai_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.diary_empty_ai_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onGenerate,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF05140E)),
            ) {
                Icon(FitIcons.Sparkle, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.diary_btn_ai_generate),
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
            OutlinedButton(
                onClick = onCreateManually,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                border = BorderStroke(1.dp, tokens.glassBorderLevel1),
            ) {
                Text(stringResource(R.string.diary_btn_create_manually))
            }
        }
    }
}
