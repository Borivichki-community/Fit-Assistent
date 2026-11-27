package dev.andre.nutritionist.android.ui.screens.recipedetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailEvent
import dev.andre.nutritionist.presentation.recipedetail.RecipeDetailUiState
import dev.andre.nutritionist.presentation.recipedetail.RecipeIngredientUiModel

@Composable
internal fun RecipeIngredientsCard(
    ingredients: List<RecipeIngredientUiModel>,
    isEditable: Boolean,
    totalWeightLabel: String,
    totalCostLabel: String?,
    onWeightDelta: (RecipeIngredientUiModel, Double) -> Unit,
    onRemove: (RecipeIngredientUiModel) -> Unit,
    onAddClick: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(22.dp),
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
                Text(
                    text = "${stringResource(R.string.recipe_detail_ingredients_section)} ($totalWeightLabel)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (totalCostLabel != null) {
                    Text(
                        text = totalCostLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = extendedColors.budgetAccent,
                    )
                }
            }

            ingredients.forEach { ing ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ing.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = buildString {
                                    append(ing.weightLabel)
                                    append(" • ")
                                    append(ing.nutritionSummaryLabel)
                                    if (ing.costLabel != null) {
                                        append(" • ")
                                        append(ing.costLabel)
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (isEditable) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { onWeightDelta(ing, -10.0) }) { Text("-10") }
                                TextButton(onClick = { onWeightDelta(ing, 10.0) }) { Text("+10") }
                                IconButton(
                                    onClick = { onRemove(ing) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = FitIcons.Trash,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isEditable) {
                OutlinedButton(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recipe_add_ingredient_btn"),
                ) {
                    Text(stringResource(R.string.recipe_detail_add_ingredient))
                }
            }
        }
    }
}

@Composable
internal fun RecipeEditableFieldsSection(
    uiState: RecipeDetailUiState,
    onEvent: (RecipeDetailEvent.Ui) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

        OutlinedTextField(
            value = uiState.description,
            onValueChange = { onEvent(RecipeDetailEvent.Ui.DescriptionChanged(it)) },
            label = { Text(stringResource(R.string.recipe_detail_description_label)) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MealType.entries.forEach { slot ->
                FilterChip(
                    selected = uiState.selectedMealType == slot,
                    onClick = { onEvent(RecipeDetailEvent.Ui.MealTypeSelected(slot)) },
                    label = {
                        Text(
                            when (slot) {
                                MealType.BREAKFAST -> "Завтрак"
                                MealType.LUNCH -> "Обед"
                                MealType.DINNER -> "Ужин"
                                MealType.SNACK -> "Перекус"
                            },
                        )
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = uiState.cookingTimeMinutes.takeIf { it > 0 }?.toString().orEmpty(),
                onValueChange = { raw ->
                    onEvent(RecipeDetailEvent.Ui.CookingTimeChanged(raw.toIntOrNull() ?: 0))
                },
                label = { Text(stringResource(R.string.recipe_detail_cooking_time_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = { onEvent(RecipeDetailEvent.Ui.ServingsDelta(-1)) }) { Text("-") }
                Text(uiState.servingsLabel, style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onEvent(RecipeDetailEvent.Ui.ServingsDelta(1)) }) { Text("+") }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.recipe_detail_manual_kbju),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            if (uiState.manualNutritionOverride && uiState.ingredients.isNotEmpty()) {
                TextButton(onClick = { onEvent(RecipeDetailEvent.Ui.ResetManualNutritionClicked) }) {
                    Text(stringResource(R.string.recipe_detail_auto_kbju))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = uiState.caloriesPer100gInput,
                onValueChange = { onEvent(RecipeDetailEvent.Ui.CaloriesChanged(it)) },
                label = { Text("Ккал") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("recipe_cal_input"),
            )
            OutlinedTextField(
                value = uiState.proteinsPer100gInput,
                onValueChange = { onEvent(RecipeDetailEvent.Ui.ProteinsChanged(it)) },
                label = { Text("Б") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = uiState.fatsPer100gInput,
                onValueChange = { onEvent(RecipeDetailEvent.Ui.FatsChanged(it)) },
                label = { Text("Ж") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = uiState.carbsPer100gInput,
                onValueChange = { onEvent(RecipeDetailEvent.Ui.CarbsChanged(it)) },
                label = { Text("У") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
        }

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
