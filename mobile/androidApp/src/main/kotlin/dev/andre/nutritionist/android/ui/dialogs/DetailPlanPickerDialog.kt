package dev.andre.nutritionist.android.ui.dialogs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.model.DetailPlanPicker

@Composable
fun DetailPlanPickerDialog(
    picker: DetailPlanPicker,
    initialMeal: MealType,
    busy: Boolean,
    onConfirm: (MealPlanPlacement) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (picker == DetailPlanPicker.Closed) return
    var selected by remember { mutableStateOf(emptySet<MealPlanTemplateId>()) }
    var meal by remember(initialMeal) { mutableStateOf(initialMeal) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.detail_add_to_plans)) },
        text = {
            when (picker) {
                DetailPlanPicker.Closed -> Unit
                DetailPlanPicker.Loading -> CircularProgressIndicator()
                DetailPlanPicker.Error -> Text(stringResource(R.string.detail_plans_load_error))
                is DetailPlanPicker.Ready -> {
                    if (picker.plans.isEmpty()) {
                        Text(stringResource(R.string.detail_plans_empty))
                    } else {
                        Column {
                            Text(stringResource(R.string.detail_plan_first_day))
                            Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())) {
                                picker.plans.forEach { option ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = option.id in selected,
                                            onCheckedChange = { checked ->
                                                selected = if (checked) selected + option.id else selected - option.id
                                            },
                                            enabled = !busy,
                                        )
                                        Text(option.title)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MealType.entries.forEach { type ->
                                    val label = when (type) {
                                        MealType.BREAKFAST -> R.string.meal_breakfast
                                        MealType.LUNCH -> R.string.meal_lunch
                                        MealType.DINNER -> R.string.meal_dinner
                                        MealType.SNACK -> R.string.meal_snack
                                    }
                                    FilterChip(
                                        selected = meal == type,
                                        onClick = { meal = type },
                                        enabled = !busy,
                                        label = { Text(stringResource(label)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (picker == DetailPlanPicker.Error) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry_button)) }
            } else {
                TextButton(
                    onClick = { onConfirm(MealPlanPlacement(selected, meal)) },
                    enabled = picker is DetailPlanPicker.Ready && selected.isNotEmpty() && !busy,
                ) { Text(stringResource(R.string.common_save)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
