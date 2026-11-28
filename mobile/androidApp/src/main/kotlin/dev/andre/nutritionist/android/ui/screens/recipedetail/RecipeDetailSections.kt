package dev.andre.nutritionist.android.ui.screens.recipedetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.RecipeIngredientId
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailEvent
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailUiState
import dev.andre.nutritionist.presentation.recipedetail.RecipeIngredientUiModel

@Composable
internal fun RecipeTitleAndMealEditorCard(
    uiState: RecipeDetailUiState,
    onEvent: (RecipeDetailEvent.Ui) -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = uiState.title,
                onValueChange = { onEvent(RecipeDetailEvent.Ui.TitleChanged(it)) },
                label = { Text(stringResource(R.string.recipe_detail_title_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("recipe_title_input"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MealType.entries.forEach { meal ->
                    val labelRes = when (meal) {
                        MealType.BREAKFAST -> R.string.meal_breakfast
                        MealType.LUNCH -> R.string.meal_lunch
                        MealType.DINNER -> R.string.meal_dinner
                        MealType.SNACK -> R.string.meal_snack
                    }
                    FilterChip(
                        selected = uiState.selectedMealType == meal,
                        onClick = { onEvent(RecipeDetailEvent.Ui.MealTypeSelected(meal)) },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun RecipePortionStepperCard(
    portionSummaryLabel: String,
    multiplierLabel: String,
    unitPriceLabel: String?,
    isEditable: Boolean,
    isEditingServings: Boolean,
    servingsLabel: String,
    onToggleServingsEdit: () -> Unit,
    onServingsDelta: (Int) -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.detail_portion_size_label),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = portionSummaryLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("detail_portion_weight"),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            onClick = onDecrement,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "−",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        Text(
                            text = multiplierLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = extendedColors.emeraldAccent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(42.dp),
                        )

                        Surface(
                            onClick = onIncrement,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("detail_portion_plus50"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = FitIcons.Plus,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (unitPriceLabel != null) {
                    Text(
                        text = unitPriceLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        ),
                        color = extendedColors.emeraldAccent,
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                if (isEditable) {
                    Surface(
                        onClick = onToggleServingsEdit,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = FitIcons.Edit,
                                contentDescription = null,
                                tint = extendedColors.emeraldAccent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (isEditingServings) R.string.detail_done_mini else R.string.recipe_detail_servings_label,
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            if (isEditable && isEditingServings) {
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.recipe_detail_servings_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onServingsDelta(-1) }) { Text("−") }
                        Text(
                            text = servingsLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        TextButton(onClick = { onServingsDelta(1) }) { Text("+") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecipeIngredientsCard(
    ingredients: List<RecipeIngredientUiModel>,
    ingredientsCountLabel: String,
    isEditable: Boolean,
    onIngredientClick: (RecipeIngredientUiModel) -> Unit,
    onWeightDelta: (RecipeIngredientUiModel, Double) -> Unit,
    onRemove: (RecipeIngredientUiModel) -> Unit,
    onAddClick: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    var expandedWeightEditId by remember { mutableStateOf<RecipeIngredientId?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = FitIcons.MenuLines,
                    contentDescription = null,
                    tint = extendedColors.emeraldAccent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.recipe_detail_ingredients_section),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = ingredientsCountLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                ),
                color = extendedColors.emeraldAccent,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ingredients.forEachIndexed { index, ing ->
                val itemAccent = when (index % 3) {
                    0 -> extendedColors.emeraldAccent
                    1 -> MaterialTheme.colorScheme.error
                    else -> extendedColors.budgetAccent
                }
                val isEditingThis = isEditable && expandedWeightEditId == ing.id

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).then(
                                    if (ing.canOpenProduct) Modifier.clickable { onIngredientClick(ing) } else Modifier,
                                ),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = FitIcons.Bowl,
                                            contentDescription = null,
                                            tint = itemAccent,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = ing.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val statsText = buildAnnotatedString {
                                        append(ing.nutritionSummaryLabel)
                                        val cost = ing.costLabel
                                        if (cost != null) {
                                            append(" · ")
                                            withStyle(
                                                SpanStyle(
                                                    color = extendedColors.emeraldAccent,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                            ) {
                                                append(cost)
                                            }
                                        }
                                    }
                                    Text(
                                        text = statsText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Surface(
                                    onClick = {
                                        if (isEditable) {
                                            expandedWeightEditId = if (expandedWeightEditId == ing.id) null else ing.id
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isEditingThis) extendedColors.emeraldAccent.copy(alpha = 0.5f) else extendedColors.glassBorderLevel1,
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = ing.weightLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                        if (isEditable) {
                                            Icon(
                                                imageVector = FitIcons.Edit,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                }

                                if (isEditable) {
                                    IconButton(
                                        onClick = { onRemove(ing) },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(
                                            imageVector = FitIcons.Close,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if (isEditingThis) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(onClick = { onWeightDelta(ing, -50.0) }) { Text("-50 г") }
                                TextButton(onClick = { onWeightDelta(ing, -10.0) }) { Text("-10 г") }
                                TextButton(onClick = { onWeightDelta(ing, 10.0) }) { Text("+10 г") }
                                TextButton(onClick = { onWeightDelta(ing, 50.0) }) { Text("+50 г") }
                            }
                        }
                    }
                }
            }

            if (isEditable) {
                Surface(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recipe_add_ingredient_btn"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = FitIcons.Plus,
                            contentDescription = null,
                            tint = extendedColors.emeraldAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.recipe_detail_add_ingredient),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                            ),
                            color = extendedColors.emeraldAccent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecipeCookingStepsCard(
    cookingTimeLabel: String,
    description: String,
    steps: List<String>,
    isEditable: Boolean,
    isEditingMetadata: Boolean,
    onToggleEdit: () -> Unit,
    editableContent: @Composable () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = FitIcons.Document,
                    contentDescription = null,
                    tint = extendedColors.emeraldAccent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.recipe_detail_instructions_label),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = FitIcons.Clock,
                        contentDescription = null,
                        tint = extendedColors.emeraldAccent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = cookingTimeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                        ),
                        color = extendedColors.emeraldAccent,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                if (isEditable) {
                    Surface(
                        onClick = onToggleEdit,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = FitIcons.Edit,
                                contentDescription = null,
                                tint = extendedColors.emeraldAccent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (isEditingMetadata) R.string.detail_done_mini else R.string.detail_edit_mini,
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isEditable && isEditingMetadata) {
                    editableContent()
                } else {
                    if (description.isNotBlank()) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (steps.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
                        }
                    }

                    if (steps.isEmpty() && description.isBlank()) {
                        Text(
                            text = "Шаги приготовления не указаны",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            steps.forEachIndexed { idx, stepText ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = extendedColors.emeraldAccent.copy(alpha = 0.18f),
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                ),
                                                color = extendedColors.emeraldAccent,
                                            )
                                        }
                                    }
                                    Text(
                                        text = stepText,
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(top = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Редактор ТОЛЬКО приготовления рецепта (описание, время готовки и шаги инструкции).
 * Название/тип приёма пищи, порции и ингредиенты редактируются каждый в своей секции-плажке;
 * КБЖУ рассчитывается строго автоматически из ингредиентов.
 */
@Composable
internal fun RecipeCookingOnlyEditorSection(
    uiState: RecipeDetailUiState,
    onEvent: (RecipeDetailEvent.Ui) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = uiState.description,
            onValueChange = { onEvent(RecipeDetailEvent.Ui.DescriptionChanged(it)) },
            label = { Text(stringResource(R.string.recipe_detail_description_label)) },
            minLines = 2,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = if (uiState.cookingTimeMinutes == 0) "" else uiState.cookingTimeMinutes.toString(),
            onValueChange = {
                val minutes = it.filter(Char::isDigit).toIntOrNull() ?: 0
                onEvent(RecipeDetailEvent.Ui.CookingTimeChanged(minutes))
            },
            label = { Text(stringResource(R.string.recipe_detail_cooking_time_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = uiState.instructions,
            onValueChange = { onEvent(RecipeDetailEvent.Ui.InstructionsChanged(it)) },
            label = { Text(stringResource(R.string.recipe_detail_instructions_label)) },
            minLines = 3,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
