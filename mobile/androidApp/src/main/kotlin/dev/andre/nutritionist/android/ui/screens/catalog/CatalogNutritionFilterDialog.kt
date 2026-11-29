package dev.andre.nutritionist.android.ui.screens.catalog

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.DietTagPicker
import dev.andre.nutritionist.presentation.catalog.CatalogEvent
import dev.andre.nutritionist.presentation.catalog.CatalogFilterSheet
import dev.andre.nutritionist.presentation.catalog.CatalogMealFilter
import dev.andre.nutritionist.presentation.catalog.CatalogNutritionField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogNutritionFilterDialog(
    sheet: CatalogFilterSheet,
    mealFilter: CatalogMealFilter,
    showMealFilter: Boolean,
    onEvent: (CatalogEvent.Ui) -> Unit,
    filters: @Composable () -> Unit,
) {
    val editing = sheet as? CatalogFilterSheet.Editing ?: return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onEvent(CatalogEvent.Ui.CloseFilters) },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .testTag("catalog_advanced_filters"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.catalog_nutrition_filters), style = MaterialTheme.typography.titleLarge)
            filters()
            Text(stringResource(R.string.diet_tags_title))
            DietTagPicker(
                options = editing.tagOptions,
                onToggle = { onEvent(CatalogEvent.Ui.DietTagFilterToggled(it)) },
            )
            Text(stringResource(R.string.catalog_nutrition_basis))
            val rows = listOf(
                Triple(R.string.catalog_macro_calories, CatalogNutritionField.MIN_CALORIES, CatalogNutritionField.MAX_CALORIES),
                Triple(R.string.catalog_macro_proteins, CatalogNutritionField.MIN_PROTEINS, CatalogNutritionField.MAX_PROTEINS),
                Triple(R.string.catalog_macro_fats, CatalogNutritionField.MIN_FATS, CatalogNutritionField.MAX_FATS),
                Triple(R.string.catalog_macro_carbs, CatalogNutritionField.MIN_CARBS, CatalogNutritionField.MAX_CARBS),
            )
            rows.forEach { (label, min, max) ->
                Text(stringResource(label))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(min to R.string.catalog_filter_min, max to R.string.catalog_filter_max).forEach { (field, bound) ->
                        OutlinedTextField(
                            value = editing.values[field].orEmpty(),
                            onValueChange = { onEvent(CatalogEvent.Ui.NutritionInputChanged(field, it)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            label = { Text(stringResource(bound)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("catalog_nutrition_${field.name}"),
                        )
                    }
                }
            }
            if (editing.invalid) Text(stringResource(R.string.catalog_filter_invalid))
            if (showMealFilter) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatalogMealFilter.entries.forEach { meal ->
                        val label = when (meal) {
                            CatalogMealFilter.ALL -> R.string.catalog_meal_all
                            CatalogMealFilter.BREAKFAST -> R.string.meal_breakfast
                            CatalogMealFilter.LUNCH -> R.string.meal_lunch
                            CatalogMealFilter.DINNER -> R.string.meal_dinner
                            CatalogMealFilter.SNACK -> R.string.meal_snack
                        }
                        FilterChip(
                            selected = mealFilter == meal,
                            onClick = { onEvent(CatalogEvent.Ui.MealFilterSelected(meal)) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onEvent(CatalogEvent.Ui.ClearNutritionFilters) }) {
                    Text(stringResource(R.string.catalog_filter_clear))
                }
                Button(onClick = { onEvent(CatalogEvent.Ui.ApplyNutritionFilters) }) {
                    Text(stringResource(R.string.catalog_filter_apply))
                }
            }
        }
    }
}
