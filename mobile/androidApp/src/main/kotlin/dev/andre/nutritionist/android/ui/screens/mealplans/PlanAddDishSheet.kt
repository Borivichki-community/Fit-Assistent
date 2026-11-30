package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.PlanRecipeOptionUiModel
import dev.andre.nutritionist.presentation.mealplans.PlanSheetUiModel

/** Выбор рецепта для приёма пищи; здесь же действия с самим рецептом. */
@Composable
fun PlanAddDishSheet(
    sheet: PlanSheetUiModel.AddDish,
    isSubmitting: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.85f)
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.plans_add_dish),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sheet.slots.forEach { option ->
                FitChoiceChip(
                    label = option.label,
                    selected = option.isSelected,
                    onClick = { onEvent(MealPlansEvent.Ui.AddDishClicked(option.slot)) },
                )
            }
        }
        OutlinedTextField(
            value = sheet.query,
            onValueChange = { onEvent(MealPlansEvent.Ui.SearchQueryChanged(it)) },
            placeholder = { Text(stringResource(R.string.plans_search_recipes)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            leadingIcon = { Icon(FitIcons.Search, contentDescription = null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onEvent(MealPlansEvent.Ui.SearchClicked) }),
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (sheet.recipes.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.plans_no_recipes),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { onEvent(MealPlansEvent.Ui.CreateQuickRecipeClicked) },
                            enabled = !isSubmitting,
                        ) {
                            Text(stringResource(R.string.plans_quick_recipe))
                        }
                    }
                }
            }
            items(sheet.recipes, key = { it.id.raw }) { recipe -> RecipeOptionCard(recipe, isSubmitting, onEvent) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeOptionCard(
    recipe: PlanRecipeOptionUiModel,
    isSubmitting: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = recipe.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = recipe.metaLabel,
                style = MaterialTheme.typography.bodySmall,
                color = FitThemeTokens.colors.emeraldAccent,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    onClick = { onEvent(MealPlansEvent.Ui.DishPicked(recipe.id)) },
                    enabled = !isSubmitting,
                    modifier = Modifier.testTag("pick_recipe_${recipe.id.raw}"),
                ) {
                    Text(stringResource(R.string.plans_add))
                }
                TextButton(
                    onClick = { onEvent(MealPlansEvent.Ui.LogRecipeToDiaryClicked(recipe.id)) },
                    enabled = !isSubmitting,
                ) {
                    Text(stringResource(R.string.plans_log))
                }
                if (recipe.canFork) {
                    TextButton(
                        onClick = { onEvent(MealPlansEvent.Ui.ForkRecipeClicked(recipe.id)) },
                        enabled = !isSubmitting,
                    ) {
                        Text(stringResource(R.string.plans_fork))
                    }
                }
                if (recipe.canPublish) {
                    TextButton(
                        onClick = { onEvent(MealPlansEvent.Ui.PublishRecipeClicked(recipe.id)) },
                        enabled = !isSubmitting,
                    ) {
                        Text(stringResource(R.string.plans_publish))
                    }
                }
            }
        }
    }
}
