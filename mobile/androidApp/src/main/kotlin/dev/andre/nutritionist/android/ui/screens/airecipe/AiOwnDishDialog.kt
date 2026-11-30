package dev.andre.nutritionist.android.ui.screens.airecipe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.presentation.airecipe.AiRecipeEvent.Ui
import dev.andre.nutritionist.presentation.airecipe.AiRecipeUiState

/** Выбор своего или избранного рецепта для дня составленного меню. */
@Composable
internal fun AiOwnDishDialog(picker: AiRecipeUiState.OwnDishes, onEvent: (Ui) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(Ui.OwnDishDismissed) },
        title = { Text(picker.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    picker.meals.forEach { meal ->
                        FitChoiceChip(
                            label = meal.label,
                            selected = meal.selected,
                            onClick = { onEvent(Ui.OwnDishMealSelected(meal.type)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = picker.query,
                    onValueChange = { onEvent(Ui.OwnDishQueryChanged(it)) },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ai_own_search"),
                )
                picker.hint?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                    items(picker.dishes, key = { it.id.raw }) { dish ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEvent(Ui.OwnDishPicked(dish.id)) }
                                .padding(vertical = 10.dp)
                                .testTag("ai_own_dish_${dish.id.raw}"),
                        ) {
                            Text(dish.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                dish.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { onEvent(Ui.OwnDishDismissed) }) { Text("Отмена") } },
    )
}
